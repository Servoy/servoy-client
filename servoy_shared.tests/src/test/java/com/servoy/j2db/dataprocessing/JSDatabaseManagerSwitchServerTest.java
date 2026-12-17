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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ServerSettings;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * databaseManager.switchServer ({@link JSDatabaseManager#js_switchServer}): the
 * client is switched to a valid server and its tables are registered, an
 * invalid server is made valid first or refused, and nothing is switched during
 * a transaction or without a data server.
 */
@SuppressWarnings("nls")
class JSDatabaseManagerSwitchServerTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private IApplication application;
	private IServer test;
	private IDataServer dataServer;
	private JSDatabaseManager databaseManager;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet ds = new BufferedDataSet(new String[] { "pk" }, new int[] { IColumnTypes.INTEGER });
		fsm.insertToDataSource("items", ds, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		test = mock(IServer.class);
		when(test.getName()).thenReturn("crm_test");
		when(test.getSettings()).thenReturn(ServerSettings.DEFAULT);
		when(Boolean.valueOf(test.isValid())).thenReturn(Boolean.TRUE);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		serverProxies.put("crm_test", test);
		solution.setServerProxies(serverProxies);
		application = (IApplication) fsm.getApplication();
		dataServer = application.getDataServer();
		when(application.getDataServerProxy()).thenReturn(new DataServerProxy(dataServer, "testclient"));
		databaseManager = new JSDatabaseManager(application);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void theClientIsSwitchedToAValidServer() throws Exception {
		assertTrue(databaseManager.js_switchServer("crm", "crm_test"));
		assertEquals("crm_test", application.getDataServerProxy().getMappedServerName("crm"));
	}

	@Test
	void anInvalidServerIsMadeValidFirst() throws Exception {
		when(Boolean.valueOf(test.isValid())).thenReturn(Boolean.FALSE, Boolean.TRUE);
		assertTrue(databaseManager.js_switchServer("crm", "crm_test"));
		verify(test).flagValid();
		verify(test).getTableNames(true);
	}

	@Test
	void aServerThatStaysInvalidIsRefused() throws Exception {
		when(Boolean.valueOf(test.isValid())).thenReturn(Boolean.FALSE);
		assertFalse(databaseManager.js_switchServer("crm", "crm_test"));
		assertEquals("crm", application.getDataServerProxy().getMappedServerName("crm"));
	}

	@Test
	void nothingIsSwitchedDuringATransaction() throws Exception {
		fsm.startTransaction();
		assertFalse(databaseManager.js_switchServer("crm", "crm_test"));
		fsm.rollbackTransaction(true, true, true);
	}

	@Test
	void nothingIsSwitchedWithoutADataServer() throws Exception {
		when(application.getDataServerProxy()).thenReturn(null);
		assertFalse(databaseManager.js_switchServer("crm", "crm_test"));
		verify(test, never()).flagValid();
	}
}
