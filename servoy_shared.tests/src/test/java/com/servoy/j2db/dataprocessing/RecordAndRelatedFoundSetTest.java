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

import static com.servoy.base.query.IQueryConstants.LEFT_OUTER_JOIN;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The {@link Record}s of an in memory foundset: their values, changes, revert
 * and save, and the {@link RelatedFoundSet} of a relation, whose new records
 * get the foreign key of the parent record.
 */
@SuppressWarnings("nls")
class RecordAndRelatedFoundSetTest {
	private static final String RELATION = "orders_to_lines";

	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();

		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "customer" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		orders.addRow(new Object[] { Integer.valueOf(1), "acme" });
		orders.addRow(new Object[] { Integer.valueOf(2), "globex" });
		orders.addRow(new Object[] { Integer.valueOf(3), "initech" });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		BufferedDataSet lines = new BufferedDataSet(new String[] { "linepk", "orderpk", "product" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.TEXT });
		lines.addRow(new Object[] { Integer.valueOf(10), Integer.valueOf(1), "bolt" });
		lines.addRow(new Object[] { Integer.valueOf(11), Integer.valueOf(1), "nut" });
		lines.addRow(new Object[] { Integer.valueOf(12), Integer.valueOf(2), "screw" });
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);

		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, RELATION, "mem:orders", "mem:lines",
				LEFT_OUTER_JOIN);
		Column primary = ((Table) fsm.getTable("mem:orders")).getColumn("pk");
		Column foreign = ((Table) fsm.getTable("mem:lines")).getColumn("orderpk");
		relation.createNewRelationItem(fsm, primary, IBaseSQLCondition.EQUALS_OPERATOR, foreign);
		relation.setAllowCreationRelatedRecords(true);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private FoundSet orders() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:orders"));
		foundSet.loadAllRecords();
		return foundSet;
	}

	private static List<Object> products(IFoundSetInternal foundSet) {
		List<Object> products = new ArrayList<>();
		for (int i = 0; i < foundSet.getSize(); i++) {
			products.add(foundSet.getRecord(i).getValue("product"));
		}
		return products;
	}

	@Test
	void aRecordHasTheValuesAndPkOfItsRow() throws Exception {
		Record record = (Record) orders().getRecord(0);
		assertEquals(Integer.valueOf(1), record.getValue("pk"));
		assertEquals("acme", record.getValue("customer"));
		assertArrayEquals(new Object[] { Integer.valueOf(1) }, record.getPK());
		assertTrue(record.existInDataSource());
		assertFalse(record.isNew());
		assertFalse(record.isEditing());
		assertFalse(record.hasChangedData());
		assertEquals("mem:orders", record.getDataSource());
		assertTrue(record.has("customer"));
		assertFalse(record.has("missing"));
		assertSame(org.mozilla.javascript.Scriptable.NOT_FOUND, record.getValue("missing"), "an unknown dataprovider");
	}

	@Test
	void aChangedValueIsTrackedUntilItIsReverted() throws Exception {
		Record record = (Record) orders().getRecord(0);
		record.startEditing();
		record.setValue("customer", "changed");
		assertTrue(record.isEditing());
		assertEquals("changed", record.getValue("customer"));
		assertTrue(record.hasChangedData());
		JSDataSet changed = assertInstanceOf(JSDataSet.class, (Object) record.getChangedData());
		assertEquals(1, changed.js_getMaxRowIndex());
		assertEquals("customer", changed.js_getValue(1, 1));
		assertEquals("acme", changed.js_getValue(1, 2), "the old value");
		assertEquals("changed", changed.js_getValue(1, 3), "the new value");

		record.revertChanges();
		assertEquals("acme", record.getValue("customer"));
		assertFalse(record.hasChangedData());
		assertFalse(record.isEditing());
	}

	@Test
	void aSavedRecordKeepsItsNewValue() throws Exception {
		Record record = (Record) orders().getRecord(1);
		record.startEditing();
		record.setValue("customer", "saved");
		assertTrue(record.save());
		assertFalse(record.isEditing());
		assertFalse(record.hasChangedData());
		assertEquals("saved", record.getValue("customer"));
	}

	@Test
	void aNewRecordIsNewUntilSaved() throws Exception {
		FoundSet orders = orders();
		Record record = (Record) orders.getRecord(orders.newRecord(false));
		assertTrue(record.isNew());
		assertFalse(record.existInDataSource());
		record.setValue("pk", Integer.valueOf(4));
		record.setValue("customer", "new");
		assertTrue(record.save());
		assertFalse(record.isNew());
		assertTrue(record.existInDataSource());
	}

	@Test
	void theRelatedFoundSetHasTheRecordsOfTheParent() throws Exception {
		FoundSet orders = orders();
		IRecordInternal first = orders.getRecord(0);
		RelatedFoundSet lines = assertInstanceOf(RelatedFoundSet.class, first.getRelatedFoundSet(RELATION));
		assertEquals(List.of("bolt", "nut"), products(lines));
		assertEquals(RELATION, lines.getRelationName());
		assertSame(lines, first.getRelatedFoundSet(RELATION), "cached on the record");
		assertTrue(first.isRelatedFoundSetLoaded(RELATION, null));
		assertArrayEquals(new Object[] { Integer.valueOf(1) }, lines.getWhereArgs(true));

		assertEquals(List.of("screw"), products(orders.getRecord(1).getRelatedFoundSet(RELATION)));
		assertEquals(0, orders.getRecord(2).getRelatedFoundSet(RELATION).getSize(), "no lines");
		assertFalse(orders.getRecord(2).isRelatedFoundSetLoaded("missing", null));
		assertNull(first.getRelatedFoundSet("missing"));
	}

	@Test
	void aNewRelatedRecordGetsTheForeignKeyOfTheParent() throws Exception {
		IRecordInternal order = orders().getRecord(2);
		IFoundSetInternal lines = order.getRelatedFoundSet(RELATION);
		int index = lines.newRecord(0, true);
		IRecordInternal line = lines.getRecord(index);
		assertEquals(Integer.valueOf(3), line.getValue("orderpk"), "the pk of the order");
		assertEquals(1, lines.getSize());
	}

	@Test
	void aRelatedValueIsReadThroughTheRelation() throws Exception {
		IRecordInternal first = orders().getRecord(0);
		assertEquals("bolt", first.getValue(RELATION + ".product"), "the value of the selected related record");
		assertNull(orders().getRecord(2).getValue(RELATION + ".product"), "no related record");
	}

	@Test
	void theRecordToStringShowsItsValues() throws Exception {
		Record record = (Record) orders().getRecord(0);
		String text = record.toString();
		assertTrue(text.contains("acme"), text);
		assertTrue(record.getAsTabSeparated().contains("acme"), record.getAsTabSeparated());
		assertEquals(record.getPKHashKey(), orders().getRecord(0).getPKHashKey());
	}
}
