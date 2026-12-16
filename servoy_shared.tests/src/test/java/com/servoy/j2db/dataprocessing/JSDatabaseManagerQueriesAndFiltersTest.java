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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.querybuilder.impl.QBSelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The query and table filter functions of the {@link JSDatabaseManager}: the
 * sql the data server is asked for, datasets from a sql string or a query
 * builder, the checks on a sql string and its arguments, the sql of a foundset
 * or query, and creating, adding, replacing, listing and removing the table
 * filters of a server.
 */
@SuppressWarnings("nls")
class JSDatabaseManagerQueriesAndFiltersTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private JSDatabaseManager databaseManager;
	private ITable orders;
	private String server;
	private final List<Object[]> customQueries = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet ds = new BufferedDataSet(new String[] { "pk", "customer" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		ds.addRow(new Object[] { Integer.valueOf(1), "acme" });
		fsm.insertToDataSource("orders", ds, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		orders = fsm.getTable("mem:orders");
		server = orders.getServerName();

		IServer serverProxy = InMemFoundSetFixture.inMemServer();
		when(serverProxy.getTable(anyString())).thenReturn(orders);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put(server, serverProxy);
		solution.setServerProxies(serverProxies);

		BufferedDataSet result = new BufferedDataSet(new String[] { "customer" }, new int[] { IColumnTypes.TEXT });
		result.addRow(new Object[] { "acme" });
		fixture.answerCustomQueryWith(args -> {
			customQueries.add(args);
			return result;
		});
		databaseManager = new JSDatabaseManager((IApplication) fsm.getApplication());
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void aSqlSelectGivesADatasetFromTheDataServer() throws Exception {
		JSDataSet dataset = databaseManager.js_getDataSetByQuery(server, "select customer from orders", null,
				Integer.valueOf(10));
		assertEquals(1, dataset.js_getMaxRowIndex());
		assertEquals("acme", dataset.js_getValue(1, 1));
		assertEquals(1, customQueries.size());
		assertEquals(server, customQueries.get(0)[1]);
	}

	@Test
	void onlyASelectCallWithOrDeclareStatementIsAccepted() throws Exception {
		assertEquals(1,
				databaseManager
						.js_getDataSetByQuery(server, "  /* comment */ select 1 from x", null, Integer.valueOf(1))
						.js_getMaxRowIndex());
		assertEquals(1,
				databaseManager.js_getDataSetByQuery(server, "-- first\nselect 1 from x", null, Integer.valueOf(1))
						.js_getMaxRowIndex());
		assertEquals(1,
				databaseManager
						.js_getDataSetByQuery(server, "with a as (select 1) select * from a", null, Integer.valueOf(1))
						.js_getMaxRowIndex());
		assertThrows(RuntimeException.class,
				() -> databaseManager.js_getDataSetByQuery(server, "delete from orders", null, Integer.valueOf(1)));
		assertThrows(RuntimeException.class,
				() -> databaseManager.js_getDataSetByQuery(server, null, null, Integer.valueOf(1)));
		assertThrows(RuntimeException.class,
				() -> databaseManager.js_getDataSetByQuery(null, "select 1", null, Integer.valueOf(1)), "no server");
	}

	@Test
	void argumentsAreConvertedAndAnUnsavedDbIdentStopsTheQuery() throws Exception {
		Object[] arguments = { new java.util.Date(1000), null, Integer.valueOf(3) };
		assertEquals(1,
				databaseManager.js_getDataSetByQuery(server, "select * from orders where a = ? and b = ? and c = ?",
						arguments, Integer.valueOf(1)).js_getMaxRowIndex());
		assertInstanceOf(java.sql.Timestamp.class, arguments[0], "a date is passed as a timestamp");
		assertInstanceOf(ValueFactory.NullValue.class, arguments[1], "a null is passed as a typed null value");
		assertEquals(Integer.valueOf(3), arguments[2]);

		customQueries.clear();
		Object[] unsaved = { ValueFactory.createDbIdentValue() };
		assertEquals(0,
				databaseManager
						.js_getDataSetByQuery(server, "select * from orders where pk = ?", unsaved, Integer.valueOf(1))
						.js_getMaxRowIndex(),
				"the pk of a record that is not saved yet: an empty dataset, the query is not run");
		assertTrue(customQueries.isEmpty());
	}

	@Test
	void aQueryBuilderOnADatabaseDatasourceGivesADatasetToo() throws Exception {
		QBSelect query = (QBSelect) fsm.getQueryFactory().createSelect("db:/" + server + "/" + orders.getName());
		query.result().add("customer");
		JSDataSet dataset = databaseManager.js_getDataSetByQuery(query, Integer.valueOf(5));
		assertEquals("acme", dataset.js_getValue(1, 1));
		assertEquals(1, customQueries.size());
	}

	@Test
	void theSqlOfAFoundSetOrQueryComesFromTheDataServer() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:orders"));
		foundSet.loadAllRecords();
		assertEquals("select from test", databaseManager.js_getSQL(foundSet));
		assertEquals("select from test", databaseManager.js_getSQL(foundSet, false));
		assertNull(databaseManager.js_getSQLParameters(foundSet),
				"the fake data server has no parameters for the query");
		assertNull(databaseManager.js_getSQL("not a foundset or query"));
		assertNull(databaseManager.js_getSQLParameters("not a foundset or query"));
	}

	@Test
	void aTableFilterIsCreatedForAKnownServerTableAndColumn() throws Exception {
		JSTableFilter filter = databaseManager.js_createTableFilterParam(server, orders.getName(), "customer", "=",
				"acme");
		assertNotNull(filter);
		assertEquals(server, filter.getServerName());
		assertEquals(orders, filter.getTable());

		assertNull(
				databaseManager.js_createTableFilterParam("unknown_server", orders.getName(), "customer", "=", "acme"));
		assertNull(databaseManager.js_createTableFilterParam(server, orders.getName(), "missing", "=", "acme"),
				"an unknown column");
		assertNull(databaseManager.js_createTableFilterParam(server, orders.getName(), "customer", "~~", "acme"),
				"an unknown operator");
		assertNotNull(databaseManager.js_createTableFilterParam(server, null, "customer", "=", "acme"),
				"a filter on all tables with the column");
	}

	@Test
	void namedTableFiltersAreAddedListedAndRemoved() throws Exception {
		assertTrue(
				databaseManager.js_addTableFilterParam(server, orders.getName(), "customer", "=", "acme", "onlyAcme"));
		Object[][] params = databaseManager.js_getTableFilterParams(server);
		assertEquals(1, params.length);
		assertEquals("customer", params[0][1]);
		assertEquals("onlyAcme", params[0][4]);
		assertEquals(1, databaseManager.js_getTableFilterParams(server, "onlyAcme").length);
		assertEquals(0, databaseManager.js_getTableFilterParams(server, "other").length);
		assertNull(databaseManager.js_getTableFilterParams(null, "onlyAcme"));

		assertTrue(databaseManager.js_updateTableFilterParam(server, "onlyAcme", orders.getName(), "customer", "=",
				"globex"));
		assertEquals("globex", databaseManager.js_getTableFilterParams(server, "onlyAcme")[0][3]);
		assertFalse(databaseManager.js_updateTableFilterParam(server, "missing", orders.getName(), "customer", "=",
				"globex"));

		assertTrue(databaseManager.js_removeTableFilterParam(server, "onlyAcme"));
		assertEquals(0, databaseManager.js_getTableFilterParams(server).length);
		assertFalse(databaseManager.js_removeTableFilterParam(null, "onlyAcme"));
		assertFalse(databaseManager.js_removeTableFilterParam(server, null));
	}

	@Test
	void aFilterOnAnUnknownColumnIsNotAdded() throws Exception {
		assertFalse(databaseManager.js_addTableFilterParam(server, orders.getName(), "missing", "=", "x", "bad"));
		assertEquals(0, databaseManager.js_getTableFilterParams(server).length);
	}

	@Test
	void settingTheFiltersOfANameReplacesThePreviousOnes() throws Exception {
		JSTableFilter first = databaseManager.js_createTableFilterParam(server, orders.getName(), "customer", "=",
				"acme");
		JSTableFilter second = databaseManager.js_createTableFilterParam(server, orders.getName(), "pk", ">",
				Integer.valueOf(0));
		assertTrue(databaseManager.js_setTableFilters("group", new JSTableFilter[] { first, second }));
		assertEquals(2, databaseManager.js_getTableFilterParams(server, "group").length);

		assertTrue(databaseManager.js_setTableFilters("group", new JSTableFilter[] { first }));
		assertEquals(1, databaseManager.js_getTableFilterParams(server, "group").length);

		assertTrue(databaseManager.js_setTableFilters("group", new JSTableFilter[0]));
		assertEquals(0, databaseManager.js_getTableFilterParams(server, "group").length,
				"an empty list removes the filters");
		assertFalse(databaseManager.js_setTableFilters("group", new JSTableFilter[] { null }),
				"a null filter is refused");
		assertArrayEquals(new Object[0][], databaseManager.js_getTableFilterParams(server));
	}
}
