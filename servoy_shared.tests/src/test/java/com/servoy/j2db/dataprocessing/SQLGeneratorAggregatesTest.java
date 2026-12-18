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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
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
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.QueryAggregate;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Searching on aggregates ({@link SQLGenerator}): a search on an aggregate of a
 * related table becomes an exists condition with the aggregate in its having
 * clause, and a search on an aggregate of the table itself or on an unknown
 * data provider is left out.
 */
@SuppressWarnings("nls")
class SQLGeneratorAggregatesTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private final List<QuerySelect> queries = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "customer" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		orders.addRow(new Object[] { Integer.valueOf(1), "acme" });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		BufferedDataSet lines = new BufferedDataSet(new String[] { "linepk", "orderpk", "amount" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.INTEGER });
		lines.addRow(new Object[] { Integer.valueOf(10), Integer.valueOf(1), Integer.valueOf(5) });
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "mem:orders", "mem:lines",
				IQueryConstants.INNER_JOIN).createNewRelationItem(fsm,
						((Table) fsm.getTable("mem:orders")).getColumn("pk"), IBaseSQLCondition.EQUALS_OPERATOR,
						((Table) fsm.getTable("mem:lines")).getColumn("orderpk"));
		solution.createNewAggregateVariable(DummyValidator.INSTANCE, fsm.getTable("mem:lines"), "line_total",
				QueryAggregate.SUM, "amount");
		solution.createNewAggregateVariable(DummyValidator.INSTANCE, fsm.getTable("mem:orders"), "order_count",
				QueryAggregate.COUNT, "pk");
		fixture.answerQueryWith(select -> {
			if (select instanceof QuerySelect query && "mem:orders".equals(query.getTable().getDataSource())) {
				queries.add(query);
				if (query.getColumns().size() > 1 && query.getJoins() != null) {
					// the pks, with the aggregate the sort selects
					BufferedDataSet pks = new BufferedDataSet(new String[] { "pk", "line_total" },
							new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER });
					pks.addRow(new Object[] { Integer.valueOf(1), Integer.valueOf(5) });
					return pks;
				}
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
		queries.clear();
		return foundSet;
	}

	@Test
	void aSearchOnARelatedAggregateIsAnExistsConditionWithTheAggregateInItsHaving() throws Exception {
		FoundSet foundSet = orders();
		foundSet.setFindMode();
		FindState state = assertInstanceOf(FindState.class, foundSet.getRecord(0));
		state.getRelatedFoundSet("orders_to_lines").getRecord(0).setValue("line_total", ">3");
		foundSet.performFind(true, true, true, false, null);
		String sql = queries.get(queries.size() - 1).toString();
		assertTrue(sql.contains("EXISTS (SELECT null FROM <mem:orders>"), sql);
		assertTrue(sql.contains("HAVING ((SUM(<mem:lines>.amount"), sql);
		assertTrue(sql.contains(">([3.0])"), sql);
		assertTrue(sql.contains("GROUP BY <mem:orders>.pk"), "the inner select groups on the pk: " + sql);
	}

	@Test
	void aSearchOnAnAggregateOfTheTableItselfOrAnUnknownDataProviderIsLeftOut() throws Exception {
		FoundSet foundSet = orders();
		foundSet.setFindMode();
		FindState state = assertInstanceOf(FindState.class, foundSet.getRecord(0));
		state.setValue("order_count", ">3");
		state.setValue("unknown_dp", "x");
		foundSet.performFind(true, true, true, false, null);
		String sql = queries.get(queries.size() - 1).toString();
		assertFalse(sql.contains("WHERE"), "no condition: " + sql);
		assertFalse(sql.contains("COUNT"), sql);
	}
}
