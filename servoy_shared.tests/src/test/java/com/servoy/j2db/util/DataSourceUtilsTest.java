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

package com.servoy.j2db.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Properties;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.persistence.IServer;

/**
 * Tests for {@link DataSourceUtils}: the db:/, mem:, view: and menu: data source uris.
 */
@SuppressWarnings("nls")
class DataSourceUtilsTest
{
	@Test
	void dbDataSources()
	{
		assertEquals("db:/example/orders", DataSourceUtils.createDBTableDataSource("example", "orders"));
		assertEquals("db:/example/orders", DataSourceUtils.createDBTableDataSource("example", "ORDERS"), "the table name is normalized");
		assertEquals("db:/example/", DataSourceUtils.createDBTableDataSource("example", null));
		assertEquals("db://orders", DataSourceUtils.createDBTableDataSource(null, "orders"));
		assertNull(DataSourceUtils.createDBTableDataSource(null, null));

		assertArrayEquals(new String[] { "example", "orders" }, DataSourceUtils.getDBServernameTablename("db:/example/orders"));
		assertArrayEquals(new String[] { "example", null }, DataSourceUtils.getDBServernameTablename("db:/example/"));
		assertNull(DataSourceUtils.getDBServernameTablename("mem:orders"));
	}

	@Test
	void inMemoryDataSources()
	{
		assertEquals("mem:cache", DataSourceUtils.createInmemDataSource("cache"));
		assertNull(DataSourceUtils.createInmemDataSource(null));
		assertEquals("cache", DataSourceUtils.getInmemDataSourceName("mem:cache"));
		assertNull(DataSourceUtils.getInmemDataSourceName("db:/a/b"));
		assertArrayEquals(new String[] { "mem", "cache" }, DataSourceUtils.getMemServernameTablename("mem:cache"));
		assertNull(DataSourceUtils.getMemServernameTablename("view:x"));
		assertNull(DataSourceUtils.getMemServernameTablename(null));
	}

	@Test
	void viewDataSources()
	{
		assertEquals("view:overview", DataSourceUtils.createViewDataSource("overview"));
		assertNull(DataSourceUtils.createViewDataSource(null));
		assertEquals("overview", DataSourceUtils.getViewDataSourceName("view:overview"));
		assertNull(DataSourceUtils.getViewDataSourceName("mem:x"));
		assertArrayEquals(new String[] { "view", "overview" }, DataSourceUtils.getViewServernameTablename("view:overview"));
		assertNull(DataSourceUtils.getViewServernameTablename(null));
	}

	@Test
	void menuDataSources()
	{
		assertEquals("menu:main", DataSourceUtils.createMenuDataSource("main"));
		assertNull(DataSourceUtils.createMenuDataSource(null));
		assertEquals("main", DataSourceUtils.getMenuDataSourceName("menu:main"));
		assertNull(DataSourceUtils.getMenuDataSourceName("mem:main"));
		assertNull(DataSourceUtils.getMenuDataSourceName(null));
	}

	@Test
	void serverAndTableNameOfEveryKind()
	{
		assertEquals("example", DataSourceUtils.getDataSourceServerName("db:/example/orders"));
		assertEquals(IServer.INMEM_SERVER, DataSourceUtils.getDataSourceServerName("mem:cache"));
		assertEquals(IServer.VIEW_SERVER, DataSourceUtils.getDataSourceServerName("view:overview"));
		assertNull(DataSourceUtils.getDataSourceServerName("menu:main"), "a menu data source has no server");
		assertNull(DataSourceUtils.getDataSourceServerName("something else"));
		assertNull(DataSourceUtils.getDataSourceServerName(null));

		assertEquals("orders", DataSourceUtils.getDataSourceTableName("db:/example/orders"));
		assertEquals("cache", DataSourceUtils.getDataSourceTableName("mem:cache"));
		assertEquals("overview", DataSourceUtils.getDataSourceTableName("view:overview"));
		assertNull(DataSourceUtils.getDataSourceTableName("menu:main"));
		assertNull(DataSourceUtils.getDataSourceTableName(null));
	}

	@Test
	void serverNamesAndTableNamesOfASet()
	{
		Set<String> dataSources = Set.of("db:/b/t1", "db:/a/t2", "db:/b/t3", "mem:m", "menu:x");

		assertEquals(List.of("_sv_inmem", "a", "b"), List.copyOf(DataSourceUtils.getServerNames(dataSources)));
		assertEquals(Set.of("t1", "t3"), Set.copyOf(DataSourceUtils.getServerTablenames(dataSources, "b")));
		assertTrue(DataSourceUtils.getServerTablenames(dataSources, "unknown").isEmpty());
	}

	@Test
	void isSameServer()
	{
		assertTrue(DataSourceUtils.isSameServer("db:/a/t1", "db:/a/t2"));
		assertFalse(DataSourceUtils.isSameServer("db:/a/t1", "db:/b/t1"));
		assertTrue(DataSourceUtils.isSameServer("mem:x", "mem:y"));
		assertFalse(DataSourceUtils.isSameServer("db:/a/t1", "mem:t1"));
		assertFalse(DataSourceUtils.isSameServer("menu:x", "menu:x"), "a menu data source has no server");
		assertFalse(DataSourceUtils.isSameServer(null, "db:/a/t1"));
		assertFalse(DataSourceUtils.isSameServer("db:/a/t1", null));
	}

	@Test
	void isDatasourceUri()
	{
		assertTrue(DataSourceUtils.isDatasourceUri("db:/a/b"));
		assertTrue(DataSourceUtils.isDatasourceUri("mem:a"));
		assertTrue(DataSourceUtils.isDatasourceUri("view:a"));
		assertFalse(DataSourceUtils.isDatasourceUri("menu:a"), "not included in the check");
		assertFalse(DataSourceUtils.isDatasourceUri("orders"));
		assertFalse(DataSourceUtils.isDatasourceUri(null));
	}

	@Test
	void i18nDataSourceFromTheSettings()
	{
		Properties settings = new Properties();
		assertNull(DataSourceUtils.getI18NDataSource(null, settings));

		settings.setProperty("defaultMessagesServer", "i18n");
		settings.setProperty("defaultMessagesTable", "messages");
		assertNull(DataSourceUtils.getI18NDataSource(null, settings), "without a solution there is no i18n data source");
	}
}
