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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.base.query.IQueryConstants;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.QueryAggregate;
import com.servoy.j2db.scripting.GlobalScope;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The data providers of a foundset that are not of one record
 * ({@link FoundSet}): a global variable, the index names and an aggregate are
 * found and a global is set through the foundset, a column is set on the
 * selected record, a related foundset without records makes one when its
 * relation allows it, the editability of a record, the unrelated copy of a
 * related foundset, omitting by index and all the data providers of the table.
 */
@SuppressWarnings("nls")
class FoundSetSharedDataProvidersTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "counter", IColumnTypes.INTEGER)
				.setDefaultValue("1");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		orders.addRow(new Object[] { Integer.valueOf(1), "first" });
		orders.addRow(new Object[] { Integer.valueOf(2), "second" });
		orders.addRow(new Object[] { Integer.valueOf(3), "third" });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		BufferedDataSet lines = new BufferedDataSet(new String[] { "linepk", "orderpk", "product" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.TEXT });
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "mem:orders",
				"mem:lines", IQueryConstants.INNER_JOIN);
		relation.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:orders")).getColumn("pk"),
				IBaseSQLCondition.EQUALS_OPERATOR, ((Table) fsm.getTable("mem:lines")).getColumn("orderpk"));
		relation.setAllowCreationRelatedRecords(true);
		solution.createNewAggregateVariable(DummyValidator.INSTANCE, fsm.getTable("mem:orders"), "order_count",
				QueryAggregate.COUNT, "pk");
		solution.getOrCreateTableNode("mem:orders")
				.createNewScriptCalculation(DummyValidator.INSTANCE, "label", null, fsm.getTable("mem:orders"))
				.setDeclaration("function label() { return 'order ' + pk; }");
		fixture.useRealScriptEngine();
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

	private GlobalScope globals() {
		return fsm.getApplication().getScriptEngine().getScopesScope().getGlobalScope("globals");
	}

	@Test
	void sharedDataProvidersAreTheIndexNamesTheGlobalsAndTheAggregates() throws Exception {
		FoundSet foundSet = orders();
		for (String name : new String[] { "recordIndex", "selectedIndex", "maxRecordIndex", "serverURL",
				"scopes.globals.counter", "order_count" }) {
			assertTrue(foundSet.containsDataProvider(name), name);
		}
		assertFalse(foundSet.containsDataProvider("scopes.globals.missing"));
		assertFalse(foundSet.containsDataProvider("name"), "a column is a data provider of a record");
		foundSet.setFindMode();
		assertFalse(foundSet.containsDataProvider("order_count"), "in find mode an aggregate is not shared");
	}

	@Test
	void aGlobalIsSetThroughTheFoundSet() throws Exception {
		FoundSet foundSet = orders();
		Object old = foundSet.setDataProviderValue("scopes.globals.counter", Integer.valueOf(5));
		assertEquals(1, ((Number) org.mozilla.javascript.Context.jsToJava(old, Number.class)).intValue());
		assertEquals(5,
				((Number) org.mozilla.javascript.Context.jsToJava(globals().get("counter", globals()), Number.class))
						.intValue());
		foundSet.setSelectedIndex(1);
		assertEquals(2, ((Number) foundSet.setDataProviderValue("selectedIndex", Integer.valueOf(9))).intValue(),
				"the index names cannot be set, their value is given back (one based)");
		assertNull(foundSet.setDataProviderValue("scopes.globals.missing", "x"), "an unknown global is not set");
	}

	@Test
	void aColumnIsSetOnTheSelectedRecord() throws Exception {
		FoundSet foundSet = orders();
		foundSet.setSelectedIndex(1);
		assertEquals("second", foundSet.setDataProviderValue("name", "changed"));
		assertEquals("changed", foundSet.getRecord(1).getValue("name"));
		assertTrue(foundSet.getRecord(1).isEditing());
		assertEquals("changed", foundSet.setDataProviderValue("name", "changed"), "the same value: nothing changes");
	}

	@Test
	void anEmptyRelatedFoundSetMakesARecordWhenItsRelationAllowsIt() throws Exception {
		FoundSet foundSet = orders();
		IFoundSetInternal lines = foundSet.getRecord(0).getRelatedFoundSet("orders_to_lines");
		assertEquals(0, lines.getSize());
		assertNull(((FoundSet) lines).setDataProviderValue("product", "bolt"));
		assertEquals(1, lines.getSize(), "a new related record was made");
		assertEquals("bolt", lines.getRecord(0).getValue("product"));
		assertEquals(1, ((Number) lines.getRecord(0).getValue("orderpk")).intValue(), "it is related to its order");

		IFoundSetInternal unrelated = ((FoundSet) lines).js_unrelate();
		assertNotSame(lines, unrelated);
		assertNull(unrelated.getRelationName());
		assertSame(foundSet, foundSet.js_unrelate(), "a foundset that is not related is its own unrelated foundset");
	}

	@Test
	void aRecordIsEditableUnlessItIsLocked() throws Exception {
		FoundSet foundSet = orders();
		assertTrue(foundSet.isRecordEditable(0));
		assertFalse(foundSet.isRecordEditable(99), "no record");
		foundSet.setFindMode();
		assertTrue(foundSet.isRecordEditable(0), "find mode is always editable");
	}

	@Test
	void recordsAreOmittedByIndexAndAWrongIndexIsReported() throws Exception {
		FoundSet foundSet = orders();
		assertTrue(foundSet.omitState(new int[] { 0, 2 }));
		assertEquals(1, foundSet.getSize());
		assertEquals("second", foundSet.getRecord(0).getValue("name"));
		assertFalse(foundSet.omitState(new int[] { 5 }), "an index outside the foundset");
		assertEquals(1, foundSet.getSize());
	}

	@Test
	void allDataProvidersAreTheColumnsAggregatesAndCalculations() throws Exception {
		List<String> names = Arrays.asList(orders().alldataproviders());
		assertTrue(names.containsAll(List.of("pk", "name", "order_count", "label")), names.toString());
		assertEquals(names.size(), names.stream().distinct().count(), "no name twice");
	}
}
