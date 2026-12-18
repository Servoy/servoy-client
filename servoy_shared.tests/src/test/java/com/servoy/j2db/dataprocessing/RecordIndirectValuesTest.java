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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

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
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.QueryAggregate;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The values a record gives for its special and indirect data providers
 * ({@link Record#getValue(String)}): its index in the foundset, its foundset, a
 * global variable, an aggregate of its foundset, a related column of the
 * selected related record, the size of a related foundset, a calculation that
 * is calculated once and an unknown name.
 */
@SuppressWarnings("nls")
class RecordIndirectValuesTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "label", IColumnTypes.TEXT)
				.setDefaultValue("'hello'");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		orders.addRow(new Object[] { Integer.valueOf(1), "first" });
		orders.addRow(new Object[] { Integer.valueOf(2), "second" });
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
		solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "mem:orders", "mem:lines",
				IQueryConstants.INNER_JOIN).createNewRelationItem(fsm,
						((Table) fsm.getTable("mem:orders")).getColumn("pk"), IBaseSQLCondition.EQUALS_OPERATOR,
						((Table) fsm.getTable("mem:lines")).getColumn("orderpk"));
		solution.createNewAggregateVariable(DummyValidator.INSTANCE, fsm.getTable("mem:orders"), "order_count",
				QueryAggregate.COUNT, "pk");
		solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "calcs", IColumnTypes.INTEGER)
				.setDefaultValue("0");
		solution.getOrCreateTableNode("mem:orders")
				.createNewScriptCalculation(DummyValidator.INSTANCE, "title", null, fsm.getTable("mem:orders"))
				.setDeclaration("function title() { scopes.globals.calcs++; return 'order ' + name; }");
		fixture.useRealScriptEngine();
		fixture.answerQueryWith(select -> {
			if (select instanceof com.servoy.j2db.query.QuerySelect query && query.getColumns().size() == 1
					&& query.getColumns().get(0) instanceof QueryAggregate) {
				BufferedDataSet count = new BufferedDataSet(new String[] { "order_count" },
						new int[] { IColumnTypes.INTEGER });
				count.addRow(new Object[] { Integer.valueOf(2) });
				return count;
			}
			return null;
		});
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

	@Test
	void theSpecialNamesGiveTheIndexAndTheFoundSet() throws Exception {
		FoundSet foundSet = orders();
		IRecordInternal second = foundSet.getRecord(1);
		assertEquals(Integer.valueOf(2), second.getValue("currentRecordIndex"), "one based");
		assertSame(foundSet, second.getValue("foundset"));
		assertNull(second.getValue("exception"), "no save failed");
		assertNull(second.getValue((String) null));
	}

	@Test
	void aGlobalAndAnAggregateComeFromTheFoundSet() throws Exception {
		IRecordInternal first = orders().getRecord(0);
		assertEquals("hello", first.getValue("scopes.globals.label"));
		assertEquals(2, ((Number) first.getValue("order_count")).intValue());
	}

	@Test
	void aRelatedValueIsTheValueOfTheSelectedRelatedRecord() throws Exception {
		IRecordInternal first = orders().getRecord(0);
		assertEquals("bolt", first.getValue("orders_to_lines.product"));
		assertEquals(Integer.valueOf(2), first.getValue("orders_to_lines.maxRecordIndex"));
		IRecordInternal second = orders().getRecord(1);
		assertNull(second.getValue("orders_to_lines.product"), "no related record");
		assertNull(first.getValue("unknown_relation.product"));
	}

	@Test
	void aCalculationIsCalculatedOnceUntilItsDataChanges() throws Exception {
		IRecordInternal first = orders().getRecord(0);
		assertEquals("order first", first.getValue("title"));
		assertEquals("order first", first.getValue("title"));
		Object calcs = fsm.getApplication().getScriptEngine().getScopesScope().getGlobalScope("globals").get("calcs",
				fsm.getApplication().getScriptEngine().getScopesScope().getGlobalScope("globals"));
		assertEquals(1, ((Number) org.mozilla.javascript.Context.jsToJava(calcs, Number.class)).intValue(),
				"calculated once");
		first.startEditing();
		first.setValue("name", "changed");
		assertEquals("order changed", first.getValue("title"), "a changed column calculates it again");
	}

	@Test
	void anUnknownNameGivesNothing() throws Exception {
		assertSame(org.mozilla.javascript.Scriptable.NOT_FOUND, orders().getRecord(0).getValue("missing"),
				"the scripting not found value");
	}
}
