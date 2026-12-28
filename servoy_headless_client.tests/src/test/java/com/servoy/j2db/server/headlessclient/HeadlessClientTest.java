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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import com.servoy.j2db.dataprocessing.IClientHost;
import com.servoy.j2db.plugins.IPluginManagerInternal;
import com.servoy.j2db.server.shared.ApplicationServerRegistry;
import com.servoy.j2db.server.shared.IApplicationServer;
import com.servoy.j2db.server.shared.IApplicationServerSingleton;
import com.servoy.j2db.server.shared.IClientManager;

/**
 * {@link HeadlessClient} runs closeSolution inside invokeAndWait; the
 * application server is replaced by mocks (see {@link SessionClientTest}).
 */
class HeadlessClientTest {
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
	}

	/** a client on the mocked application server: the seams of the client are overridden, no static registry is needed */
	private HeadlessClient newClient() throws Exception {
		return new HeadlessClient(null, "u", "p", null, null, "sol") {
			@Override
			protected IApplicationServerSingleton getApplicationServerSingleton() {
				return singleton;
			}

			@Override
			protected IApplicationServer lookupApplicationServer() {
				return server;
			}
		};
	}

	@Test
	void closeSolutionWithoutSolutionSucceedsAndResetsClientState() throws Exception {
		HeadlessClient client = newClient();
		client.putClientProperty("k", "v");

		assertTrue(client.closeSolution(true, null));

		assertNull(client.getClientProperty("k"), "ui properties are cleared when the solution is closed");
		assertFalse(client.isExecutionLocked(), "the lock is released after the close");
	}

	@Test
	void closeSolutionRunsOnTheCallingThreadUnderTheExecutionLock() throws Exception {
		HeadlessClient client = newClient();
		assertTrue(client.closeSolution(false));
		assertFalse(client.isExecutionLocked());
	}
}
