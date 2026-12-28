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
package com.servoy.j2db.server.headlessclient;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import com.servoy.j2db.IDebugClientHandler;
import com.servoy.j2db.ISessionClient;
import com.servoy.j2db.dataprocessing.IClientHost;
import com.servoy.j2db.plugins.IPluginManagerInternal;
import com.servoy.j2db.server.shared.ApplicationServerRegistry;
import com.servoy.j2db.server.shared.IApplicationServer;
import com.servoy.j2db.server.shared.IApplicationServerSingleton;
import com.servoy.j2db.server.shared.IClientManager;

/**
 * {@link HeadlessClientFactory} wraps the created client in a proxy that
 * delegates every call to the client.
 */
// mockStatic stays here on purpose: HeadlessClientFactory has only public static methods, which are the API under test (the overloads and the
// proxy they return). Any parameter or seam for the application server would be reachable only from a package-private method, not from these.
class HeadlessClientFactoryTest {
	private MockedStatic<ApplicationServerRegistry> registry;
	private IApplicationServerSingleton singleton;
	private IApplicationServer server;

	@BeforeEach
	void setUp() throws Exception {
		singleton = mock(IApplicationServerSingleton.class);
		server = mock(IApplicationServer.class);
		IClientHost host = mock(IClientHost.class);
		when(server.getClientHost()).thenReturn(host);
		when(host.register(any(), any()))
				.thenReturn(new Object[] { "client-1", Integer.valueOf(IClientManager.REGISTER_OK) });
		IPluginManagerInternal pm = mock(IPluginManagerInternal.class);
		when(pm.createEfficientCopy(any())).thenReturn(pm);
		when(singleton.getPluginManager()).thenReturn(pm);
		registry = mockStatic(ApplicationServerRegistry.class);
		registry.when(ApplicationServerRegistry::get).thenReturn(singleton);
		registry.when(() -> ApplicationServerRegistry.getService(IApplicationServer.class)).thenReturn(server);
	}

	@AfterEach
	void tearDown() {
		registry.close();
	}

	private ISessionClient debugClient;

	private void developerStartupReturning(ISessionClient client) throws Exception {
		IDebugClientHandler handler = mock(IDebugClientHandler.class);
		when(singleton.isDeveloperStartup()).thenReturn(true);
		when(singleton.getDebugClientHandler()).thenReturn(handler);
		when(handler.createDebugHeadlessClient(any(), any(), any(), any(), any(), any())).thenReturn(client);
	}

	@Test
	void createHeadlessClientDelegatesToTheClient() throws Exception {
		debugClient = mock(ISessionClient.class);
		developerStartupReturning(debugClient);
		when(debugClient.isValid()).thenReturn(true);

		IHeadlessClient proxy = HeadlessClientFactory.createHeadlessClient("sol");

		assertTrue(proxy.isValid());
		verify(debugClient).loadSolution("sol");
	}

	@Test
	void allHeadlessClientOverloadsLoadTheGivenSolution() throws Exception {
		debugClient = mock(ISessionClient.class);
		developerStartupReturning(debugClient);

		assertNotNull(HeadlessClientFactory.createHeadlessClient("a", "u", "p"));
		assertNotNull(HeadlessClientFactory.createHeadlessClient("b", new Object[] { "x" }));
		assertNotNull(HeadlessClientFactory.createHeadlessClient("c", "u", "p", new Object[] { "x" }));

		verify(debugClient).loadSolution("a");
		verify(debugClient).loadSolution("b");
		verify(debugClient).loadSolution("c");
	}

	@Test
	void createSessionBeanDelegatesToTheClient() throws Exception {
		debugClient = mock(ISessionClient.class);
		developerStartupReturning(debugClient);
		when(debugClient.isValid()).thenReturn(true);

		ISessionBean bean = HeadlessClientFactory.createSessionBean(null, "sol");

		assertTrue(bean.isValid());
		assertNotNull(HeadlessClientFactory.createSessionBean(null, "sol2", "u", "p"));
		assertNotNull(HeadlessClientFactory.createSessionBean(null, "sol3", new Object[] { "x" }));
		verify(debugClient).loadSolution("sol");
		verify(debugClient).loadSolution("sol2");
		verify(debugClient).loadSolution("sol3");
	}

	@Test
	void creationFailureIsThrownToTheCaller() throws Exception {
		when(singleton.isDeveloperStartup()).thenReturn(false);

		assertThrows(IllegalArgumentException.class, () -> HeadlessClientFactory.createHeadlessClient("unknown"));
	}
}
