/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2026 Servoy BV

 This program is free software; you can redistribute it and/or modify it under
 the terms of the GNU Affero General Public License as published by the Free
 Software Foundation; either version 3 of the License, or (at your option) any
 later version.

 This program is distributed in the hope that it will be useful, but WITHOUT
 ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 FOR A PARTICULAR PURPOSE. See the GNU Affero General Public License for more details.

 You should have received a copy of the GNU Affero General Public License along
 with this program; if not, see http://www.gnu.org/licenses or write to the Free
 Software Foundation,Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301
 */

package com.servoy.j2db.dataprocessing;

import static com.servoy.base.query.IQueryConstants.INNER_JOIN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Date;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * A {@link Record} as a script object: which names it has (its columns,
 * foundset, exception, related columns), what a script puts in a column (a copy
 * of a date, the pks of a foundset, the record is put in edit), setting a value
 * on a column outside edit, setting a related value and the record markers, and
 * the text of a record with its edited columns.
 */
@SuppressWarnings("nls")
class RecordScriptableTest {
	private static final String RELATION = "orders_to_lines";

	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Record order;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "customer", "ordered" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.DATETIME });
		orders.addRow(new Object[] { Integer.valueOf(1), "acme", null });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		BufferedDataSet lines = new BufferedDataSet(new String[] { "linepk", "orderpk", "product" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.TEXT });
		lines.addRow(new Object[] { Integer.valueOf(10), Integer.valueOf(1), "bolt" });
		lines.addRow(new Object[] { Integer.valueOf(11), Integer.valueOf(1), "nut" });
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, RELATION, "mem:orders", "mem:lines",
				INNER_JOIN);
		relation.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:orders")).getColumn("pk"),
				IBaseSQLCondition.EQUALS_OPERATOR, ((Table) fsm.getTable("mem:lines")).getColumn("orderpk"));
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:orders"));
		foundSet.loadAllRecords();
		order = assertInstanceOf(Record.class, foundSet.getRecord(0));
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void aRecordHasItsColumnsAndTheColumnsOfItsRelatedRecords() {
		assertTrue(order.has("customer", order));
		assertTrue(order.has("foundset", order));
		assertTrue(order.has("exception", order));
		assertTrue(order.has(RELATION + ".product", order), "a column of the selected related record");
		assertFalse(order.has(RELATION + ".unknown", order));
		assertFalse(order.has("unknown", order));
		assertFalse(order.has("unknown.product", order), "no such relation");
		assertFalse(order.has((String) null, order));
		assertFalse(order.has(0, order));
	}

	@Test
	void aScriptThatPutsAValueInAColumnPutsTheRecordInEdit() {
		assertFalse(order.isEditing());
		order.put("customer", order, "globex");
		assertTrue(order.isEditing());
		assertEquals("globex", order.getValue("customer"));
	}

	@Test
	void aScriptCannotOverwriteTheFoundsetOrAFunction() {
		order.put("foundset", order, "x");
		order.put("exception", order, "x");
		order.put(0, order, "x");
		assertFalse(order.isEditing());
		assertSame(order.getParentFoundSet(), order.get("foundset", order));
	}

	@Test
	void aDatePutByAScriptIsCopied() {
		Date date = new Date(1_000_000L);
		order.put("ordered", order, date);
		Object stored = order.getValue("ordered");
		assertEquals(date.getTime(), ((Date) stored).getTime());
		assertNotSame(date, stored, "a change of the script's date does not change the record");
	}

	@Test
	void aFoundSetPutInATextColumnIsStoredAsTheListOfItsPks() {
		IFoundSetInternal lines = order.getRelatedFoundSet(RELATION);
		order.put("customer", order, lines);
		assertEquals("\n" + lines.getRecord(0).getPKHashKey() + "\n" + lines.getRecord(1).getPKHashKey() + "\n",
				order.getValue("customer"));
	}

	@Test
	void aColumnCanOnlyBeSetInEdit() {
		assertThrows(IllegalStateException.class, () -> order.setValue("customer", "globex"));
		assertEquals("acme", order.setValue("customer", "globex", false),
				"without the check the old value is returned");
	}

	@Test
	void aRelatedValueIsSetOnTheSelectedRelatedRecord() {
		IFoundSetInternal lines = order.getRelatedFoundSet(RELATION);
		lines.setSelectedIndex(1);
		assertTrue(lines.getRecord(1).startEditing());
		order.setValue(RELATION + ".product", "washer");
		assertEquals("washer", lines.getRecord(1).getValue("product"));
		assertEquals("bolt", lines.getRecord(0).getValue("product"));
		assertNull(order.setValue("unknown.product", "x"), "no such relation");
	}

	@Test
	void onlyTheMarkersOfTheRecordItselfCanBeSet() {
		JSRecordMarkers markers = new JSRecordMarkers(order, fsm.getApplication());
		assertNull(order.setValue("recordMarkers", markers));
		assertSame(markers, order.getRecordMarkers());
		assertSame(markers, order.setValue("recordMarkers", "something else"), "the previous markers");
		assertNull(order.getRecordMarkers());
	}

	@Test
	void theTextOfARecordShowsItsDataAndItsEditedColumns() {
		String unchanged = order.toString();
		assertTrue(unchanged.startsWith("Record[DATA:"), unchanged);
		assertTrue(unchanged.contains("COLUMNS: "), unchanged);
		assertFalse(unchanged.contains("EDITED_COLUMNS"), unchanged);

		assertTrue(order.startEditing());
		order.setValue("customer", "globex");
		String edited = order.toString();
		assertTrue(edited.contains("EDITED_COLUMNS"), edited);
		assertTrue(edited.contains("acme") && edited.contains("globex"), "the old and the new value: " + edited);
	}
}
