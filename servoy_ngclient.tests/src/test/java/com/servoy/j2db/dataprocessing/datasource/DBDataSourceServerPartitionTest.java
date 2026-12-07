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

import static org.junit.jupiter.api.Assertions.assertAll;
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
import java.util.Collections;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.SolutionScope;

/**
 * SVY-21770 - scripting API {@code isPartitionedTable} / {@code getPartitionNames} of {@link DBDataSourceServer}
 * (datasources.db.&lt;server&gt;): delegation to the server and the guards for missing names, unknown servers and failing servers.
 */
class DBDataSourceServerPartitionTest
{
	private static final String SERVER_NAME = "example_data";

	private IRepository repository;
	private IServer server;
	private DBDataSourceServer dataSourceServer;

	@BeforeEach
	void setUp() throws Exception
	{
		IExecutingEnviroment scriptEngine = mock(IExecutingEnviroment.class);
		when(scriptEngine.getSolutionScope()).thenReturn(mock(SolutionScope.class));
		repository = mock(IRepository.class);
		server = mock(IServer.class);
		when(repository.getServer(SERVER_NAME)).thenReturn(server);
		IApplication application = mock(IApplication.class);
		when(application.getScriptEngine()).thenReturn(scriptEngine);
		when(application.getRepository()).thenReturn(repository);
		dataSourceServer = new DBDataSourceServer(application, SERVER_NAME);
	}

	@Test
	@DisplayName("isPartitionedTable returns what the server says")
	void isPartitionedTableDelegates() throws Exception
	{
		when(server.isTablePartitioned("orders")).thenReturn(Boolean.TRUE);

		assertTrue(dataSourceServer.isPartitionedTable("orders"));
		assertFalse(dataSourceServer.isPartitionedTable("customers"));
	}

	@Test
	@DisplayName("getPartitionNames returns the names of the server, in the order of the server")
	void getPartitionNamesDelegates() throws Exception
	{
		when(server.getPartitionNames("orders")).thenReturn(Arrays.asList("orders_2025", "orders_2026"));

		assertArrayEquals(new String[] { "orders_2025", "orders_2026" }, dataSourceServer.getPartitionNames("orders"));
	}

	@Test
	@DisplayName("getPartitionNames of a table that is not partitioned is an empty array")
	void getPartitionNamesNotPartitioned() throws Exception
	{
		when(server.getPartitionNames("customers")).thenReturn(Collections.emptyList());

		assertArrayEquals(new String[0], dataSourceServer.getPartitionNames("customers"));
	}

	@Test
	@DisplayName("getTableNames asks the server without partitions and returns exactly that list")
	void getTableNamesExcludesPartitions() throws Exception
	{
		when(server.getTableNames(false)).thenReturn(Arrays.asList("orders", "orders_2025", "plain"));
		when(server.getTableNamesWithoutPartitions(false)).thenReturn(Arrays.asList("orders", "plain"));

		assertArrayEquals(new String[] { "orders", "plain" }, dataSourceServer.getTableNames());
		verify(server).getTableNamesWithoutPartitions(false);
		verify(server, never()).getTableNames(false);
	}

	@Test
	@DisplayName("getTableNames of a server that cannot be found, or a failing one, is an empty array")
	void getTableNamesUnknownOrFailingServer() throws Exception
	{
		when(server.getTableNamesWithoutPartitions(false)).thenThrow(new RepositoryException("boom"));
		assertArrayEquals(new String[0], dataSourceServer.getTableNames());

		when(repository.getServer(SERVER_NAME)).thenReturn(null);
		assertArrayEquals(new String[0], dataSourceServer.getTableNames());
	}

	@Test
	@DisplayName("fill still creates a datasource property for every table and view, partitions included")
	void fillKeepsPartitions() throws Exception
	{
		when(server.getTableAndViewNames(false)).thenReturn(Arrays.asList("orders", "orders_2025", "plain", "plain_view"));
		when(server.getTableNamesWithoutPartitions(false)).thenReturn(Arrays.asList("orders", "plain"));

		dataSourceServer.fill();

		assertAll(() -> assertTrue(dataSourceServer.has("orders", dataSourceServer), "orders"),
			() -> assertTrue(dataSourceServer.has("orders_2025", dataSourceServer), "the partition is reachable by name"),
			() -> assertTrue(dataSourceServer.has("plain", dataSourceServer), "plain"),
			() -> assertTrue(dataSourceServer.has("plain_view", dataSourceServer), "plain_view"),
			() -> assertFalse(dataSourceServer.has("unknown", dataSourceServer), "unknown"));
	}

	@ParameterizedTest
	@NullAndEmptySource
	@DisplayName("a null or empty table name is false / empty and never reaches the server")
	void blankTableName(String tableName) throws Exception
	{
		assertFalse(dataSourceServer.isPartitionedTable(tableName));
		assertArrayEquals(new String[0], dataSourceServer.getPartitionNames(tableName));
		verify(server, never()).isTablePartitioned(any());
		verify(server, never()).getPartitionNames(any());
	}

	@Test
	@DisplayName("a server that cannot be found gives false / an empty array")
	void unknownServer() throws Exception
	{
		when(repository.getServer(SERVER_NAME)).thenReturn(null);

		assertFalse(dataSourceServer.isPartitionedTable("orders"));
		assertArrayEquals(new String[0], dataSourceServer.getPartitionNames("orders"));
	}

	@Test
	@DisplayName("a failing repository gives false / an empty array instead of an exception")
	void failingRepository() throws Exception
	{
		when(repository.getServer(SERVER_NAME)).thenThrow(new RepositoryException("boom"));

		assertFalse(dataSourceServer.isPartitionedTable("orders"));
		assertArrayEquals(new String[0], dataSourceServer.getPartitionNames("orders"));
	}

	@Test
	@DisplayName("a failing server gives false / an empty array instead of an exception")
	void failingServer() throws Exception
	{
		when(server.isTablePartitioned("orders")).thenThrow(new RepositoryException("boom"));
		when(server.getPartitionNames("orders")).thenThrow(new RemoteException("boom"));

		assertFalse(dataSourceServer.isPartitionedTable("orders"));
		assertArrayEquals(new String[0], dataSourceServer.getPartitionNames("orders"));
	}
}
