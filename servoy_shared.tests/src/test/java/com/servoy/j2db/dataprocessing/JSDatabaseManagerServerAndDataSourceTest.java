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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * More of databaseManager ({@link JSDatabaseManager}): the server facts it asks
 * (data model clones, product name), an in memory datasource made from a
 * dataset with column types, and the five argument table filter that is read as
 * either a server and table or a datasource.
 */
@SuppressWarnings({ "nls", "deprecation" })
class JSDatabaseManagerServerAndDataSourceTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private IServer server;
	private JSDatabaseManager databaseManager;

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
		server = InMemFoundSetFixture.inMemServer();
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", server);
		solution.setServerProxies(serverProxies);
		databaseManager = new JSDatabaseManager((IApplication) fsm.getApplication());
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void serverFactsAreAskedFromTheServer() throws Exception {
		when(server.getDataModelClonesFrom()).thenReturn(new String[] { "crm_copy" });
		when(server.getDatabaseProductName()).thenReturn("PostgreSQL");
		assertArrayEquals(new String[] { "crm_copy" }, databaseManager.getDataModelClonesFrom("_sv_inmem"));
		assertEquals("PostgreSQL", databaseManager.js_getDatabaseProductName("_sv_inmem"));
		assertNull(databaseManager.getDataModelClonesFrom("unknown"));
		assertNull(databaseManager.js_getDatabaseProductName("unknown"));
		when(server.getDatabaseProductName()).thenThrow(new IllegalStateException("down"));
		assertNull(databaseManager.js_getDatabaseProductName("_sv_inmem"), "an error gives no name");
	}

	@Test
	void aDataSourceIsMadeFromADatasetWithColumnTypes() throws Exception {
		BufferedDataSet set = new BufferedDataSet(new String[] { "code", "label" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		set.addRow(new Object[] { Integer.valueOf(7), "seven" });
		String dataSource = databaseManager
				.js_createDataSource(new Object[] { "codes", new JSDataSet(fsm.getApplication(), set).getDataSet(),
						new Object[] { Integer.valueOf(IColumnTypes.INTEGER), Integer.valueOf(IColumnTypes.TEXT) } });
		assertEquals("mem:codes", dataSource);
		assertEquals(IColumnTypes.INTEGER, fsm.getTable("mem:codes").getColumn("code").getDataProviderType());
		assertNull(databaseManager.js_createDataSource(new Object[] { "x", "not a dataset", new Object[0] }));
		assertNull(databaseManager.js_createDataSource(new Object[] { "x" }), "too few arguments");
	}

	@Test
	void theFiveArgumentFilterIsAServerAndTableOrADatasource() throws Exception {
		// the server knows the table the filter is on
		com.servoy.j2db.persistence.ITable orders = fsm.getTable("mem:orders");
		when(server.getTable(org.mockito.ArgumentMatchers.anyString())).thenReturn(orders);
		assertFalse(fsm.hasTableFilter("_sv_inmem", "mem_orders"));
		assertTrue(databaseManager.js_addTableFilterParam("db:/_sv_inmem/mem_orders", "customer", "=", (Object) "acme",
				"byDatasource"), "a db datasource: datasource, column, operator, value, name");
		assertTrue(fsm.hasTableFilter("_sv_inmem", "mem_orders"));
		assertTrue(databaseManager.js_addTableFilterParam("_sv_inmem", "mem_orders", "customer", "=", (Object) "acme"),
				"server, table, column, operator, value");
		assertThrows(RuntimeException.class, () -> databaseManager.js_addTableFilterParam("_sv_inmem", "mem_orders",
				"customer", (Object) Integer.valueOf(1), "acme"), "the operator must be text");
		assertThrows(RuntimeException.class, () -> databaseManager.js_addTableFilterParam("db:/_sv_inmem/mem_orders",
				"customer", "=", "acme", Integer.valueOf(3)), "the filter name must be text");
	}
}
