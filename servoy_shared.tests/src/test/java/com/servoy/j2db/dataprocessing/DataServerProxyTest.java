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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.query.QuerySelect;

/**
 * The {@link DataServerProxy} of a client: every call goes to the data server
 * with the id of the client, and with the server name that
 * databaseManager.switchServer mapped it to; the broadcast filters move along
 * with a switch, and switching back removes the mapping.
 */
@SuppressWarnings("nls")
class DataServerProxyTest {
	private IDataServer dataServer;
	private DataServerProxy proxy;

	@BeforeEach
	void setUp() {
		dataServer = mock(IDataServer.class);
		proxy = new DataServerProxy(dataServer, "client1");
	}

	@Test
	void aSwitchedServerIsMappedAndCanBeSwitchedBack() {
		assertEquals("crm", proxy.getMappedServerName("crm"));
		proxy.switchServer("crm", "crm_test");
		assertEquals("crm_test", proxy.getMappedServerName("crm"));
		assertEquals(List.of("crm"), List.copyOf(proxy.getReverseMappedServerNames("crm_test")));
		assertEquals(Set.of("other"), Set.copyOf(proxy.getReverseMappedServerNames("other")), "not mapped: itself");
		proxy.switchServer("crm_test", "crm");
		assertEquals("crm", proxy.getMappedServerName("crm"), "switched back");
		assertEquals(List.of("crm_test"), List.copyOf(proxy.getReverseMappedServerNames("crm_test")));
	}

	@Test
	void theBroadcastFiltersMoveWithTheSwitch() {
		BroadcastFilter[] filters = new BroadcastFilter[0];
		when(dataServer.getBroadcastFilters("client1", "crm")).thenReturn(filters);
		proxy.switchServer("crm", "crm_test");
		verify(dataServer).setBroadcastFilters("client1", "crm", null);
		verify(dataServer).setBroadcastFilters("client1", "crm_test", filters);
	}

	@Test
	void aQueryGoesToTheMappedServerWithTheClientId() throws Exception {
		proxy.switchServer("crm", "crm_test");
		IDataSet result = new BufferedDataSet();
		QuerySelect select = new QuerySelect(
				new com.servoy.j2db.query.QueryTable("orders", "db:/crm/orders", null, null));
		when(dataServer.performQuery(eq("client1"), eq("crm_test"), isNull(), eq(select), isNull(), isNull(),
				anyBoolean(), anyInt(), anyInt())).thenReturn(result);
		assertSame(result, proxy.performQuery("ignored", "crm", null, select, null, null, false, 0, 10));
		when(dataServer.startTransaction("client1", "crm_test")).thenReturn("tid");
		assertEquals("tid", proxy.startTransaction("ignored", "crm"));
		proxy.addClientAsTableUser("ignored", "crm", "orders");
		verify(dataServer).addClientAsTableUser("client1", "crm_test", "orders");
		proxy.endTransactions("ignored", new String[] { "tid" }, true);
		verify(dataServer).endTransactions(eq("client1"), any(String[].class), eq(true));
		assertSame(dataServer, proxy.getEnclosingDataServer());
	}

	@Test
	void updatesGoToTheMappedServerAndTheStatementKeepsItsName() throws Exception {
		proxy.switchServer("crm", "crm_test");
		SQLStatement statement = new SQLStatement(ISQLActionTypes.DELETE_ACTION, "crm", "orders", null,
				new com.servoy.j2db.query.QueryDelete(
						new com.servoy.j2db.query.QueryTable("orders", "db:/crm/orders", null, null)));
		AtomicReference<String> sent = new AtomicReference<>();
		when(dataServer.performUpdates(eq("client1"), any())).thenAnswer(invocation -> {
			sent.set(((ISQLStatement[]) invocation.getArgument(1))[0].getServerName());
			return new Object[] { "ok" };
		});
		proxy.performUpdates("ignored", new ISQLStatement[] { statement });
		assertEquals("crm_test", sent.get(), "sent to the mapped server");
		assertEquals("crm", statement.getServerName(), "the statement has its own name again");
	}

	@Test
	void locksAndSequencesUseTheMappedServer() throws Exception {
		proxy.switchServer("crm", "crm_test");
		proxy.releaseLocks("ignored", "crm", "orders", Set.of());
		verify(dataServer).releaseLocks("client1", "crm_test", "orders", Set.of());
		proxy.getNextSequence("crm", "orders", "id", null, null);
		verify(dataServer).getNextSequence("crm_test", "orders", "id", null, null);
		proxy.setBroadcastFilters("ignored", "crm", null);
		verify(dataServer).setBroadcastFilters("client1", "crm_test", null);
		proxy.clearBroadcastFilters("ignored");
		verify(dataServer).clearBroadcastFilters("client1");
		proxy.logMessage("hi");
		verify(dataServer).logMessage("hi");
	}
}
