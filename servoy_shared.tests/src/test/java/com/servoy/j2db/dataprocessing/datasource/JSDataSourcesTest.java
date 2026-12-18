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

package com.servoy.j2db.dataprocessing.datasource;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Menu;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The datasources tree of scripting ({@link JSDataSources}): the in memory,
 * menu, view, db and stored procedure datasources are made once, an in memory
 * or menu datasource is found by its name, a datasource is found for a record
 * or foundset, a db server lists its tables and defines a client connection,
 * and destroying the tree clears it.
 */
@SuppressWarnings("nls")
class JSDataSourcesTest {
	private static Object unwrap(Object value) {
		return value instanceof org.mozilla.javascript.Wrapper wrapper ? wrapper.unwrap() : value;
	}

	private Context cx;
	private InMemFoundSetFixture fixture;
	private IApplication application;
	private JSDataSources datasources;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		Menu menu = solution.createNewMenu(DummyValidator.INSTANCE, "main");
		menu.createNewMenuItem("orders").setText("Orders");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		FoundSetManager fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		orders.addRow(new Object[] { Integer.valueOf(1), "first" });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		java.util.concurrent.ConcurrentHashMap<String, IServer> serverProxies = new java.util.concurrent.ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		fixture.useRealScriptEngine();
		application = (IApplication) fsm.getApplication();
		datasources = new JSDataSources(application);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void eachKindOfDatasourceIsMadeOnce() {
		assertSame(datasources.mem(), datasources.mem());
		assertSame(datasources.menu(), datasources.menu());
		assertSame(datasources.view(), datasources.view());
		assertNotNull(datasources.db());
		assertSame(datasources.db(), datasources.db());
		assertSame(datasources.sp(), datasources.sp());
	}

	@Test
	void anInMemoryDatasourceIsFoundByItsName() {
		MemDataSource mem = datasources.mem();
		JSDataSource orders = assertInstanceOf(JSDataSource.class, unwrap(mem.get("orders", mem)));
		assertEquals("mem:orders", orders.getDataSource());
		assertSame(orders, unwrap(mem.get("orders", mem)), "kept once it is found");
		JSDataSource byUri = assertInstanceOf(JSDataSource.class, unwrap(mem.get("mem:orders", mem)),
				"the uri also works, with a warning");
		assertEquals("mem:orders", byUri.getDataSource());
		assertSame(Scriptable.NOT_FOUND, mem.get("missing", mem));
	}

	@Test
	void aMenuDatasourceIsFoundByTheNameOfTheMenu() throws Exception {
		MenuDataSource menus = datasources.menu();
		JSMenuDataSource main = assertInstanceOf(JSMenuDataSource.class, unwrap(menus.get("main", menus)));
		assertTrue(main.getDataSource().startsWith("menu:"), main.getDataSource());
		assertEquals(com.servoy.j2db.dataprocessing.MenuItemRecord.MENUITEM_RELATION_NAME,
				main.getParentToChildrenRelationName());
		assertTrue(main.toString().contains("main"), main.toString());
		assertSame(Scriptable.NOT_FOUND, menus.get("missing", menus));
	}

	@Test
	void aViewDatasourceThatIsNotThereIsNotFound() {
		ViewDataSource views = datasources.view();
		assertSame(Scriptable.NOT_FOUND, views.get("missing", views));
		assertSame(Scriptable.NOT_FOUND, views.get("view:missing", views), "by uri too");
		JSViewDataSource view = new JSViewDataSource(application, "view:orders_view");
		assertEquals("view:orders_view", view.getDataSource());
		assertTrue(view.toString().contains("view:orders_view"), view.toString());
		assertFalse(view.unregister(), "nothing registered under that name");
	}

	@Test
	void aDatasourceIsFoundForARecordAFoundSetOrItsName() throws Exception {
		com.servoy.j2db.dataprocessing.IFoundSet foundSet = application.getFoundSetManager()
				.getNewFoundSet("mem:orders");
		foundSet.loadAllRecords();
		assertEquals("mem:orders", datasources.get(foundSet).getDataSource());
		assertEquals("mem:orders", datasources.get(foundSet.getRecord(0)).getDataSource());
		assertEquals("db:/crm/orders", datasources.get("db:/crm/orders").getDataSource());
		assertNull(datasources.get("view:orders"), "not a db or in memory datasource");
		assertNull(datasources.get((Object) "text"));
		assertNull(datasources.get((String) null));
	}

	@Test
	void aDbServerListsItsTablesAndDefinesAClientConnection() throws Exception {
		IServer server = (IServer) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { IServer.class }, (proxy, method, args) -> switch (method.getName()) {
				case "getName" -> "crm";
				case "getTableAndViewNames" -> List.of("orders", "lines");
				case "getTableNamesWithoutPartitions" -> List.of("orders", "lines");
				case "isTablePartitioned" -> Boolean.valueOf("orders".equals(args[0]));
				case "getPartitionNames" -> List.of("orders_2025", "orders_2026");
				case "createClientDatasource" -> Boolean.TRUE;
				case "getProcedures" -> List.of();
				case "hashCode" -> Integer.valueOf(System.identityHashCode(proxy));
				case "equals" -> Boolean.valueOf(proxy == args[0]);
				default -> method.getReturnType() == boolean.class ? Boolean.FALSE : null;
				});
		IRepository repository = (IRepository) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { IRepository.class }, (proxy, method, args) -> switch (method.getName()) {
				case "getServerNames" -> new String[] { "crm" };
				case "getServer" -> "crm".equals(args[0]) ? server : null;
				default -> method.getReturnType() == boolean.class ? Boolean.FALSE : null;
				});
		when(application.getRepository()).thenReturn(repository);

		DBDataSource db = datasources.db();
		DBDataSourceServer crm = assertInstanceOf(DBDataSourceServer.class, unwrap(db.get("crm", db)));
		assertEquals("crm", crm.getServerName());
		assertEquals("DBDataSourceServer(crm)", crm.toString());
		JSDataSource orders = assertInstanceOf(JSDataSource.class, unwrap(crm.get("orders", crm)));
		assertEquals("db:/crm/orders", orders.getDataSource());
		assertArrayEquals(new String[] { "orders", "lines" }, crm.getTableNames());
		assertTrue(crm.isPartitionedTable("orders"));
		assertFalse(crm.isPartitionedTable("lines"));
		assertFalse(crm.isPartitionedTable(""));
		assertArrayEquals(new String[] { "orders_2025", "orders_2026" }, crm.getPartitionNames("orders"));
		assertArrayEquals(new String[0], crm.getPartitionNames(null));
		assertTrue(Arrays.asList(crm.getInitializedIds()).containsAll(List.of("lines", "orders")),
				Arrays.toString(crm.getInitializedIds()));

		JSConnectionDefinition connection = crm.defineClientConnection();
		assertEquals("testclient", connection.getClientId());
		assertSame(connection, connection.username("anna").password("secret").setProperty("schema", "sales"));
		assertEquals("anna", connection.username());
		assertEquals("secret", connection.password());
		assertEquals("sales", connection.getProperty("schema"));
		assertEquals(java.util.Map.of("schema", "sales"), connection.getProperties());
		assertSame(connection, connection.create());
		connection.destroy();

		SPDataSource sp = datasources.sp();
		SPDataSourceServer procedures = assertInstanceOf(SPDataSourceServer.class, unwrap(sp.get("crm", sp)));
		assertEquals("SPDataSourceServer(crm)", procedures.toString());
		assertFalse(Arrays.asList(procedures.getInitializedIds()).contains("orders"),
				"no procedures, only the scope functions");
		datasources.destroy();
	}
}
