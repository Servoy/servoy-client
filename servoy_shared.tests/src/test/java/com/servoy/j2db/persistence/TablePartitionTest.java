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

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * SVY-21770 - partition metadata: defaults of {@link Table} and of the default methods of {@link ITable}, {@link IServer} and
 * {@link IServerInternal} (used by every implementation that knows nothing about partitions).
 */
class TablePartitionTest
{
	private static Table newTable(String name)
	{
		return new Table("srv", name, true, ITable.TABLE, null, null);
	}

	@Nested
	class TableFlags
	{
		@Test
		@DisplayName("a new table is neither partitioned nor a partition")
		void defaults()
		{
			Table table = newTable("orders");

			assertAll(() -> assertFalse(table.isPartitioned()), () -> assertFalse(table.isPartition()), () -> assertNull(table.getPartitionParentName()));
		}

		@Test
		@DisplayName("a table with a partition parent is a partition and keeps its table type")
		void partition()
		{
			Table table = newTable("orders_2025");
			table.setPartitionParentNameInternal("orders");

			assertAll(() -> assertTrue(table.isPartition()), () -> assertEquals("orders", table.getPartitionParentName()),
				() -> assertFalse(table.isPartitioned()), () -> assertEquals(ITable.TABLE, table.getTableType()));
		}

		@Test
		@DisplayName("a partitioned table is not a partition, until it gets a parent: multi level partitioning")
		void partitionedAndPartition()
		{
			Table table = newTable("orders_2025");
			table.setPartitionedInternal(true);
			assertAll(() -> assertTrue(table.isPartitioned()), () -> assertFalse(table.isPartition()));

			table.setPartitionParentNameInternal("orders");
			assertAll(() -> assertTrue(table.isPartitioned()), () -> assertTrue(table.isPartition()),
				() -> assertEquals("orders", table.getPartitionParentName()));
		}

		@Test
		@DisplayName("clearing the parent and the flag makes the table a normal table again")
		void reset()
		{
			Table table = newTable("orders_2025");
			table.setPartitionedInternal(true);
			table.setPartitionParentNameInternal("orders");

			table.setPartitionedInternal(false);
			table.setPartitionParentNameInternal(null);

			assertAll(() -> assertFalse(table.isPartitioned()), () -> assertFalse(table.isPartition()), () -> assertNull(table.getPartitionParentName()));
		}

		@Test
		@DisplayName("the partition flags are independent of the hidden in developer flag")
		void independentOfHiddenFlag()
		{
			Table table = newTable("orders_2025");
			table.setPartitionParentNameInternal("orders");
			table.setMarkedAsHiddenInDeveloperInternal(true);
			assertTrue(table.isPartition());
			assertTrue(table.isMarkedAsHiddenInDeveloper());

			table.setMarkedAsHiddenInDeveloperInternal(false);
			assertTrue(table.isPartition());
			assertFalse(table.isMarkedAsHiddenInDeveloper());
		}
	}

	@Nested
	class InterfaceDefaults
	{
		@Test
		@DisplayName("ITable default methods: not partitioned, not a partition, no parent")
		void tableDefaults()
		{
			ITable table = mock(ITable.class, CALLS_REAL_METHODS);

			assertAll(() -> assertFalse(table.isPartitioned()), () -> assertFalse(table.isPartition()), () -> assertNull(table.getPartitionParentName()));
		}

		@Test
		@DisplayName("IServer default methods: not partitioned, no partitions (empty, not null), no parent")
		void serverDefaults() throws Exception
		{
			IServer server = mock(IServer.class, CALLS_REAL_METHODS);

			assertAll(() -> assertFalse(server.isTablePartitioned("orders")), () -> assertTrue(server.getPartitionNames("orders").isEmpty()),
				() -> assertNull(server.getPartitionParentName("orders_2025")));
		}

		@Test
		@DisplayName("IServer default getTableNamesWithoutPartitions(hideTemp) delegates to getTableNames(hideTemp)")
		void serverGetTableNamesWithoutPartitionsDefault() throws Exception
		{
			IServer server = mock(IServer.class, CALLS_REAL_METHODS);
			doReturn(java.util.Arrays.asList("orders", "plain")).when(server).getTableNames(false);
			doReturn(java.util.Arrays.asList("temp_x", "orders", "plain")).when(server).getTableNames(true);

			assertAll(() -> assertEquals(java.util.Arrays.asList("orders", "plain"), server.getTableNamesWithoutPartitions(false)),
				() -> assertEquals(java.util.Arrays.asList("temp_x", "orders", "plain"), server.getTableNamesWithoutPartitions(true)));
		}

		@Test
		@DisplayName("IServerInternal default getTableNames(hideTemp, skipSys, includePartitions) delegates to getTableNames(hideTemp), whatever the flags")
		void serverInternalGetTableNamesDefault() throws Exception
		{
			// IServerInternal does not extend IServer, so this default has to be tested on its own interface
			IServerInternal server = mock(IServerInternal.class, CALLS_REAL_METHODS);
			doReturn(java.util.Arrays.asList("orders", "plain")).when(server).getTableNames(false);
			doReturn(java.util.Arrays.asList("temp_x", "orders", "plain")).when(server).getTableNames(true);

			assertAll(() -> assertEquals(java.util.Arrays.asList("orders", "plain"), server.getTableNames(false, true, false)),
				() -> assertEquals(java.util.Arrays.asList("orders", "plain"), server.getTableNames(false, false, true)),
				() -> assertEquals(java.util.Arrays.asList("temp_x", "orders", "plain"), server.getTableNames(true, true, true)));
		}

		@Test
		@DisplayName("IServerInternal default getTableAndViewNames(hideTemp, hideHidden, includePartitions) delegates to the 2 argument method, whatever includePartitions")
		void serverInternalGetTableAndViewNamesDefault() throws Exception
		{
			IServerInternal server = mock(IServerInternal.class, CALLS_REAL_METHODS);
			doReturn(java.util.Arrays.asList("orders", "plain", "plain_view")).when(server).getTableAndViewNames(false, false);
			doReturn(java.util.Arrays.asList("orders")).when(server).getTableAndViewNames(true, true);

			assertAll(() -> assertEquals(java.util.Arrays.asList("orders", "plain", "plain_view"), server.getTableAndViewNames(false, false, true)),
				() -> assertEquals(java.util.Arrays.asList("orders", "plain", "plain_view"), server.getTableAndViewNames(false, false, false)),
				() -> assertEquals(java.util.Arrays.asList("orders"), server.getTableAndViewNames(true, true, false)),
				() -> assertEquals(java.util.Arrays.asList("orders"), server.getTableAndViewNames(true, true, true)));
		}

		@Test
		@DisplayName("IServerInternal default methods: no partitions; getTableUninitialized falls back to getTable")
		void serverInternalDefaults() throws Exception
		{
			IServerInternal server = mock(IServerInternal.class, CALLS_REAL_METHODS);
			ITable table = newTable("orders");
			doReturnTable(server, table);

			assertFalse(server.isTableMarkedAsPartition("orders_2025"));
			assertSame(table, server.getTableUninitialized("orders"));
		}

		private void doReturnTable(IServerInternal server, ITable table) throws Exception
		{
			org.mockito.Mockito.doReturn(table).when(server).getTable("orders");
		}
	}

	@Nested
	class ServerProxyDelegation
	{
		@Test
		@DisplayName("ServerProxy delegates getTableNames and getTableNamesWithoutPartitions to the wrapped server")
		void delegatesGetTableNames() throws Exception
		{
			IServer wrapped = mock(IServer.class);
			when(wrapped.getTableNamesWithoutPartitions(true)).thenReturn(java.util.Arrays.asList("orders", "plain"));
			when(wrapped.getTableNames(true)).thenReturn(java.util.Arrays.asList("orders", "orders_2025", "plain"));
			when(wrapped.getTableNamesWithoutPartitions(false)).thenReturn(java.util.Arrays.asList("everything_but_partitions"));
			ServerProxy proxy = new ServerProxy(wrapped);

			assertAll(() -> assertEquals(java.util.Arrays.asList("orders", "plain"), proxy.getTableNamesWithoutPartitions(true)),
				() -> assertEquals(java.util.Arrays.asList("orders", "orders_2025", "plain"), proxy.getTableNames(true)),
				() -> assertEquals(java.util.Arrays.asList("everything_but_partitions"), proxy.getTableNamesWithoutPartitions(false)));
			verify(wrapped).getTableNamesWithoutPartitions(true);
			verify(wrapped).getTableNames(true);
			verify(wrapped).getTableNamesWithoutPartitions(false);
		}

		@Test
		@DisplayName("ServerProxy delegates the partition questions to the wrapped server")
		void delegates() throws Exception
		{
			IServer wrapped = mock(IServer.class);
			when(wrapped.isTablePartitioned("orders")).thenReturn(Boolean.TRUE);
			when(wrapped.getPartitionNames("orders")).thenReturn(java.util.Arrays.asList("orders_2025", "orders_2026"));
			when(wrapped.getPartitionParentName("orders_2025")).thenReturn("orders");
			ServerProxy proxy = new ServerProxy(wrapped);

			assertAll(() -> assertTrue(proxy.isTablePartitioned("orders")), () -> assertFalse(proxy.isTablePartitioned("customers")),
				() -> assertEquals(java.util.Arrays.asList("orders_2025", "orders_2026"), proxy.getPartitionNames("orders")),
				() -> assertTrue(proxy.getPartitionNames("customers").isEmpty()), () -> assertEquals("orders", proxy.getPartitionParentName("orders_2025")),
				() -> assertNull(proxy.getPartitionParentName("orders")));
		}
	}
}
