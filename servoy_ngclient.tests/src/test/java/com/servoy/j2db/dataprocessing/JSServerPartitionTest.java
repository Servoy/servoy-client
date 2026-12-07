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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.rmi.RemoteException;
import java.util.Arrays;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;

import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.RepositoryException;

/**
 * SVY-21770 - scripting API {@code isPartitionedTable} / {@code getPartitionNames} of {@link JSServer}: delegation to the server and the
 * guards for missing names and failing servers.
 */
class JSServerPartitionTest
{
	private IServer server;
	private JSServer jsServer;

	@BeforeEach
	void setUp() throws Exception
	{
		server = mock(IServer.class);
		when(server.getName()).thenReturn("example_data");
		jsServer = new JSServer(server);
	}

	@Test
	@DisplayName("isPartitionedTable returns what the server says")
	void isPartitionedTableDelegates() throws Exception
	{
		when(server.isTablePartitioned("orders")).thenReturn(Boolean.TRUE);

		assertTrue(jsServer.js_isPartitionedTable("orders"));
		assertFalse(jsServer.js_isPartitionedTable("customers"));
	}

	@Test
	@DisplayName("getPartitionNames returns the names of the server, in the order of the server")
	void getPartitionNamesDelegates() throws Exception
	{
		when(server.getPartitionNames("orders")).thenReturn(Arrays.asList("orders_2025", "orders_2026"));

		assertArrayEquals(new String[] { "orders_2025", "orders_2026" }, jsServer.js_getPartitionNames("orders"));
	}

	@Test
	@DisplayName("getPartitionNames of a table that is not partitioned is an empty array")
	void getPartitionNamesNotPartitioned() throws Exception
	{
		when(server.getPartitionNames("customers")).thenReturn(java.util.Collections.emptyList());

		assertArrayEquals(new String[0], jsServer.js_getPartitionNames("customers"));
	}

	@Test
	@DisplayName("getTableNames asks the server without partitions and returns exactly that list")
	void getTableNamesExcludesPartitions() throws Exception
	{
		when(server.getTableNames(false)).thenReturn(Arrays.asList("orders", "orders_2025", "plain"));
		when(server.getTableNamesWithoutPartitions(false)).thenReturn(Arrays.asList("orders", "plain"));

		assertArrayEquals(new String[] { "orders", "plain" }, jsServer.js_getTableNames());
		verify(server).getTableNamesWithoutPartitions(false);
		verify(server, never()).getTableNames(false);
	}

	@Test
	@DisplayName("getTableNames gives an empty array when the server fails")
	void getTableNamesFailingServer() throws Exception
	{
		when(server.getTableNamesWithoutPartitions(false)).thenThrow(new RepositoryException("boom"));

		assertArrayEquals(new String[0], jsServer.js_getTableNames());
	}

	@ParameterizedTest
	@NullAndEmptySource
	@DisplayName("a null or empty table name is false / empty and never reaches the server")
	void blankTableName(String tableName) throws Exception
	{
		assertFalse(jsServer.js_isPartitionedTable(tableName));
		assertArrayEquals(new String[0], jsServer.js_getPartitionNames(tableName));
		verify(server, never()).isTablePartitioned(any());
		verify(server, never()).getPartitionNames(any());
	}

	@Test
	@DisplayName("a failing server gives false / an empty array instead of an exception")
	void failingServer() throws Exception
	{
		when(server.isTablePartitioned("orders")).thenThrow(new RepositoryException("boom"));
		when(server.getPartitionNames("orders")).thenThrow(new RemoteException("boom"));

		assertFalse(jsServer.js_isPartitionedTable("orders"));
		assertArrayEquals(new String[0], jsServer.js_getPartitionNames("orders"));
	}
}
