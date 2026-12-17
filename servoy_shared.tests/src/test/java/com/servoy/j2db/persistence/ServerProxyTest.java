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

package com.servoy.j2db.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The client side {@link ServerProxy} of a server: tables are cached by lower
 * case name and first looked up among the initialized tables of the server, a
 * table by sql name too, the name, settings, product name and type and the
 * valid state are asked once, the tables of another proxy are combined in, and
 * the cache survives serialization.
 */
@SuppressWarnings("nls")
class ServerProxyTest {
	private IServer server;
	private Table orders;
	private Table lines;
	private ServerProxy proxy;

	@BeforeEach
	void setUp() throws Exception {
		server = mock(IServer.class);
		orders = new Table("crm", "orders", true, ITable.TABLE, null, null);
		lines = new Table("crm", "lines", true, ITable.VIEW, null, null);
		when(server.getInitializedTables()).thenReturn(Map.of("orders", orders));
		when(server.getTable("Lines")).thenReturn(lines);
		when(server.getName()).thenReturn("crm");
		when(server.getDatabaseProductName()).thenReturn("PostgreSQL");
		when(server.getDatabaseType()).thenReturn("postgres");
		when(server.getSettings()).thenReturn(ServerSettings.DEFAULT);
		when(server.isValid()).thenReturn(Boolean.TRUE);
		proxy = new ServerProxy(server);
	}

	@Test
	void aTableIsFoundAmongTheInitializedOnesOrAskedAndCached() throws Exception {
		assertSame(orders, proxy.getTable("ORDERS"), "by lower case name");
		assertSame(lines, proxy.getTable("Lines"));
		assertSame(lines, proxy.getTable("lines"), "cached");
		verify(server, times(1)).getTable("Lines");
		assertNull(proxy.getTable("missing"));
		assertNull(proxy.getTable(null));
		assertEquals(ITable.VIEW, proxy.getTableType("lines"));
		assertEquals(ITable.UNKNOWN, proxy.getTableType("missing"));
	}

	@Test
	void aTableIsFoundBySqlName() throws Exception {
		assertSame(orders, proxy.getTableBySqlname("orders"), "among the initialized tables");
		Table other = new Table("crm", "Other", true, ITable.TABLE, null, null);
		when(server.getTableBySqlname("Other")).thenReturn(other);
		assertSame(other, proxy.getTableBySqlname("Other"));
		assertSame(other, proxy.getTable("other"), "and cached by its name");
		assertNull(proxy.getTableBySqlname(null));
		assertNull(proxy.getTableBySqlname("none"));
	}

	@Test
	void serverFactsAreAskedOnce() throws Exception {
		for (int i = 0; i < 2; i++) {
			assertEquals("crm", proxy.getName());
			assertEquals("PostgreSQL", proxy.getDatabaseProductName());
			assertEquals("postgres", proxy.getDatabaseType());
			assertTrue(proxy.isValid());
			proxy.getSettings();
		}
		verify(server, times(1)).getName();
		verify(server, times(1)).getDatabaseProductName();
		verify(server, times(1)).getDatabaseType();
		verify(server, times(1)).isValid();
		verify(server, times(1)).getSettings();
		assertEquals("crm", proxy.toString());
	}

	@Test
	void anInvalidServerIsAskedAgain() throws Exception {
		when(server.isValid()).thenReturn(Boolean.FALSE, Boolean.TRUE);
		assertFalse(proxy.isValid());
		assertTrue(proxy.isValid());
		assertTrue(proxy.isValid());
		verify(server, times(2)).isValid();
	}

	@Test
	void theTablesOfAnotherProxyAreCombined() throws Exception {
		ServerProxy other = new ServerProxy(mock(IServer.class));
		IServer otherServer = mock(IServer.class);
		when(otherServer.getTable("lines")).thenReturn(lines);
		other = new ServerProxy(otherServer);
		other.getTable("lines");
		proxy.combineTables(other);
		proxy.combineTables(null);
		proxy.combineTables(proxy);
		when(server.getInitializedTables()).thenReturn(Map.of());
		assertSame(lines, proxy.getTable("lines"), "without asking the server");
		verify(server, times(0)).getTable("lines");
	}

	/** a server that can be serialized with the proxy, it knows the orders table */
	private static final class SerializableServer implements java.lang.reflect.InvocationHandler, java.io.Serializable {
		private final Table table;

		SerializableServer(Table table) {
			this.table = table;
		}

		public Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args) {
			if (method.getName().equals("getTable"))
				return table;
			if (method.getName().equals("getInitializedTables"))
				return Map.of();
			return null;
		}
	}

	@Test
	void theCachedTablesSurviveSerialization() throws Exception {
		IServer serializable = (IServer) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { IServer.class }, new SerializableServer(orders));
		ServerProxy original = new ServerProxy(serializable);
		original.getTable("orders");
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
			out.writeObject(original);
		}
		ServerProxy copy;
		try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
			copy = (ServerProxy) in.readObject();
		}
		assertEquals("orders", copy.getTableBySqlname("orders").getName(), "found in the copied cache");
	}

	@Test
	void otherCallsGoToTheServer() throws Exception {
		when(server.getTableNames(true)).thenReturn(List.of("orders"));
		when(server.getViewNames(true)).thenReturn(List.of("v"));
		when(server.getTableAndViewNames(true)).thenReturn(List.of("orders", "v"));
		when(server.getQuotedIdentifier("t", "c")).thenReturn("\"t\".\"c\"");
		assertEquals(List.of("orders"), proxy.getTableNames(true));
		assertEquals(List.of("v"), proxy.getViewNames(true));
		assertEquals(List.of("orders", "v"), proxy.getTableAndViewNames(true));
		assertEquals("\"t\".\"c\"", proxy.getQuotedIdentifier("t", "c"));
		proxy.flagValid();
		verify(server).flagValid();
		proxy.dropClientDatasource("client");
		verify(server).dropClientDatasource("client");
	}
}
