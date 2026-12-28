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

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import com.servoy.j2db.IDebugClientHandler;
import com.servoy.j2db.ISessionClient;
import com.servoy.j2db.dataprocessing.IClientHost;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.plugins.IPluginManagerInternal;
import com.servoy.j2db.server.shared.ApplicationServerRegistry;
import com.servoy.j2db.server.shared.IApplicationServer;
import com.servoy.j2db.server.shared.IApplicationServerSingleton;
import com.servoy.j2db.server.shared.IClientManager;
import com.servoy.j2db.server.shared.IUserManager;
import com.servoy.j2db.util.xmlxport.IXMLImportUserChannel;

/**
 * {@link HeadlessClientFactoryInternal} with a mocked application server. There
 * is no JavaScript context on the test thread, so the
 * client is created on the calling thread.
 */
class HeadlessClientFactoryInternalTest {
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

	private ISessionClient create(String solution, String user, String password, Object[] args) throws Exception {
		return HeadlessClientFactoryInternal.createSessionBean(null, solution, user, password, args, singleton, this::newClient);
	}

	/** a real headless client whose application server lookups answer with the mocks of this test */
	private ISessionClient newClient(jakarta.servlet.ServletRequest req, String user, String password, Object[] args, String solution)
			throws Exception {
		return new HeadlessClient(req, user, password, null, args, solution) {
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
	void developerStartupCreatesADebugClientThroughTheDebugHandler() throws Exception {
		IDebugClientHandler handler = mock(IDebugClientHandler.class);
		ISessionClient debugClient = mock(ISessionClient.class);
		when(singleton.isDeveloperStartup()).thenReturn(true);
		when(singleton.getDebugClientHandler()).thenReturn(handler);
		when(handler.createDebugHeadlessClient(any(), eq("u"), eq("p"), any(), any(), eq("sol")))
				.thenReturn(debugClient);

		ISessionClient created = create("sol", "u", "p", null);

		assertSame(debugClient, created);
		verify(debugClient).setUseLoginSolution(false);
		verify(debugClient).loadSolution("sol");
	}

	@Test
	void nodebugArgumentCreatesARealHeadlessClientEvenInDeveloper() throws Exception {
		when(singleton.isDeveloperStartup()).thenReturn(true);

		// the solution does not exist on the (mocked) server: loading fails, the client
		// must be shut down and the failure thrown
		IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
				() -> create("sol", "u", "p", new Object[] { "arg", "nodebug" }));

		assertTrue(e.getMessage().contains("sol"));
		verify(singleton, never()).getDebugClientHandler();
	}

	@Test
	void nonDeveloperStartupCreatesAHeadlessClientAndRethrowsLoadFailures() throws Exception {
		when(singleton.isDeveloperStartup()).thenReturn(false);

		assertThrows(IllegalArgumentException.class,
				() -> create("unknown", null, null, null));

		verify(server).getSolutionDefinition(eq("unknown"), anyInt());
		verify(singleton, never()).getDebugClientHandler();
	}

	@Test
	void loadFailureOfADebugClientShutsItDown() throws Exception {
		IDebugClientHandler handler = mock(IDebugClientHandler.class);
		ISessionClient debugClient = mock(ISessionClient.class);
		when(singleton.isDeveloperStartup()).thenReturn(true);
		when(singleton.getDebugClientHandler()).thenReturn(handler);
		when(handler.createDebugHeadlessClient(any(), any(), any(), any(), any(), any())).thenReturn(debugClient);
		org.mockito.Mockito.doThrow(new IllegalStateException("load failed")).when(debugClient).loadSolution("sol");

		assertThrows(IllegalStateException.class,
				() -> create("sol", null, null, null));

		verify(debugClient).shutDown(true);
	}

	@Test
	void importHookClientFailsWhenTheHookSolutionIsNotKnownToTheServer() throws Exception {
		Solution hook = mock(Solution.class);
		when(hook.getName()).thenReturn("hook");
		IXMLImportUserChannel channel = mock(IXMLImportUserChannel.class);

		assertThrows(IllegalArgumentException.class,
				() -> HeadlessClientFactoryInternal.createImportHookClient(hook, channel, singleton, server));

		verify(server).getSolutionDefinition(eq("hook"), anyInt());
	}

	@Test
	void importHookClientRunsWithTheCredentialsOfTheImportingUser() throws Exception {
		Solution hook = mock(Solution.class);
		when(hook.getName()).thenReturn("hook");
		IXMLImportUserChannel channel = mock(IXMLImportUserChannel.class);
		when(channel.getImporterUsername()).thenReturn("admin");
		IUserManager userManager = mock(IUserManager.class);
		when(singleton.getUserManager()).thenReturn(userManager);
		when(userManager.getUserUID("client-1", "admin")).thenReturn("uid-admin");

		assertThrows(IllegalArgumentException.class,
				() -> HeadlessClientFactoryInternal.createImportHookClient(hook, channel, singleton, server));

		verify(userManager).getUserUID("client-1", "admin");
	}
}
