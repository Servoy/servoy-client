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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Properties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.persistence.Solution;

/**
 * SVY-21770 - {@link FoundSetManager#getTableNames(String)} (databaseManager.getTableNames): partitions are not listed, the
 * server is asked for the table names without partitions.
 */
class FoundSetManagerPartitionTest
{
	private static final String SERVER_NAME = "example_data";

	private Solution solution;
	private IServer server;
	private FoundSetManager foundSetManager;

	@BeforeEach
	void setUp() throws Exception
	{
		solution = mock(Solution.class);
		server = mock(IServer.class);
		when(solution.getServer(SERVER_NAME)).thenReturn(server);
		IApplication application = mock(IApplication.class);
		when(application.getSolution()).thenReturn(solution);
		foundSetManager = new FoundSetManager(application, new FoundSetManagerConfig(new Properties()), null);
	}

	@Test
	@DisplayName("getTableNames asks the server without partitions and returns exactly that list")
	void getTableNamesExcludesPartitions() throws Exception
	{
		when(server.getTableNames(false)).thenReturn(Arrays.asList("orders", "orders_2025", "plain"));
		when(server.getTableNamesWithoutPartitions(false)).thenReturn(Arrays.asList("orders", "plain"));

		assertArrayEquals(new String[] { "orders", "plain" }, foundSetManager.getTableNames(SERVER_NAME));
		verify(server).getTableNamesWithoutPartitions(false);
		verify(server, never()).getTableNames(false);
	}

	@Test
	@DisplayName("getTableNames of a server that cannot be found is null")
	void getTableNamesUnknownServer() throws Exception
	{
		assertNull(foundSetManager.getTableNames("unknown_server"));
	}

	@Test
	@DisplayName("getTableNames of a failing server is null instead of an exception")
	void getTableNamesFailingServer() throws Exception
	{
		when(server.getTableNamesWithoutPartitions(false)).thenThrow(new RepositoryException("boom"));

		assertNull(foundSetManager.getTableNames(SERVER_NAME));
	}
}
