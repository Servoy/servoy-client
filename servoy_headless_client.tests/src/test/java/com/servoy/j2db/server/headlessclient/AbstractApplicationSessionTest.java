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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Locale;
import java.util.TimeZone;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import com.servoy.j2db.ApplicationException;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.IClientHost;
import com.servoy.j2db.plugins.IPluginManagerInternal;
import com.servoy.j2db.server.shared.ApplicationServerRegistry;
import com.servoy.j2db.server.shared.IApplicationServer;
import com.servoy.j2db.server.shared.IApplicationServerAccess;
import com.servoy.j2db.server.shared.IApplicationServerSingleton;
import com.servoy.j2db.server.shared.IClientManager;
import com.servoy.j2db.util.ServoyException;

/**
 * The parts of {@link AbstractApplication} that need a registered client,
 * tested through a {@link SessionClient} on a mocked application server.
 */
class AbstractApplicationSessionTest {
	/** an inner class: the seams below are called by the constructor of SessionClient, when only the fields of the test exist yet */
	class TestClient extends SessionClient {
		TestClient() throws Exception {
			super(null, "user", "pass", null, null, "sol");
		}

		@Override
		protected IApplicationServerSingleton getApplicationServerSingleton() {
			return singleton;
		}

		@Override
		protected IApplicationServer lookupApplicationServer() {
			if (lookupFailure != null) throw lookupFailure;
			return server;
		}

		@Override
		protected void createFoundSetManager() {
			foundSetManager = mock(FoundSetManager.class);
		}

		@Override
		protected com.servoy.j2db.IFormManagerInternal createFormManager() {
			return mock(HeadlessFormManager.class);
		}
	}

	/** when set, the lookup of the application server fails with it */
	private RuntimeException lookupFailure;
	private IApplicationServerSingleton singleton;
	private IApplicationServer server;
	private IClientHost host;

	@BeforeEach
	void setUp() throws Exception {
		singleton = mock(IApplicationServerSingleton.class);
		server = mock(IApplicationServer.class);
		host = mock(IClientHost.class);
		when(server.getClientHost()).thenReturn(host);
		when(host.register(any(), any()))
				.thenReturn(new Object[] { "client-1", Integer.valueOf(IClientManager.REGISTER_OK) });
		IPluginManagerInternal pm = mock(IPluginManagerInternal.class);
		when(pm.createEfficientCopy(any())).thenReturn(pm);
		when(singleton.getPluginManager()).thenReturn(pm);
	}

	@Test
	void serverUrlUsesTheWebServerPortWhenKnown() throws Exception {
		TestClient client = new TestClient();
		when(Integer.valueOf(singleton.getWebServerPort())).thenReturn(Integer.valueOf(8080));
		assertEquals("http://localhost:8080", client.getServerURL().toString());

		when(Integer.valueOf(singleton.getWebServerPort())).thenReturn(Integer.valueOf(0));
		assertEquals("http://localhost", client.getServerURL().toString());
	}

	@Test
	void setTimeZonePushesTheClientInfoToTheServerOnlyOnChange() throws Exception {
		TestClient client = new TestClient();
		TimeZone zone = TimeZone.getTimeZone("Pacific/Auckland");

		client.setTimeZone(zone);

		assertEquals(zone, client.getTimeZone());
		assertEquals(zone, client.getClientInfo().getTimeZone());
		verify(host).pushClientInfo("client-1", client.getClientInfo());

		client.setTimeZone(zone); // unchanged: nothing is pushed again
		verify(host, org.mockito.Mockito.times(1)).pushClientInfo(any(), any());
	}

	@Test
	void i18nMessageOfUnknownKeyIsMarkedWithExclamationMarks() throws Exception {
		TestClient client = new TestClient();
		client.setLocale(Locale.ENGLISH);

		assertEquals("!this.key.does.not.exist!", client.getI18NMessage("this.key.does.not.exist"));
		assertEquals("", client.getI18NMessage(""));
		assertEquals("!i.do.not.exist!", client.getI18NMessage("i18n:i.do.not.exist"));
	}

	@Test
	void setLocaleFiresALocaleChangeEventOnlyForARealChange() throws Exception {
		TestClient client = new TestClient();
		java.util.List<java.beans.PropertyChangeEvent> events = new java.util.ArrayList<>();
		com.servoy.j2db.J2DBGlobals.addPropertyChangeListener(client, "locale", events::add);

		client.setLocale(Locale.FRANCE);
		client.setLocale(Locale.FRANCE); // same locale again: no event

		assertEquals(Locale.FRANCE, client.getLocale());
		assertEquals(1, events.size(), "only the first setLocale is a change");
		assertEquals(Locale.FRANCE, events.get(0).getNewValue());
	}

	@Test
	void defaultLoginWithoutCredentialsShutsTheClientDownAndFails() throws Exception {
		TestClient client = new TestClient();
		client.credentials.clear();

		ApplicationException e = assertThrows(ApplicationException.class, client::showDefaultLogin);

		assertEquals(ServoyException.INCORRECT_LOGIN, e.getErrorCode());
		assertTrue(client.isShutDown());
	}

	@Test
	void logoutOfAnAnonymousClientDoesNothing() throws Exception {
		TestClient client = new TestClient();
		assertNull(client.getClientInfo().getUserUid());

		client.logout(null);

		assertTrue(!client.isShutDown());
	}

	@Test
	void logoutClearsCredentialsAndTellsTheServer() throws Exception {
		TestClient client = new TestClient();
		IApplicationServerAccess access = mock(IApplicationServerAccess.class);
		when(server.getApplicationServerAccess("client-1")).thenReturn(access);
		client.getClientInfo().setUserUid("uid-1");

		client.logout(null);

		assertNull(client.getClientInfo().getUserUid());
		verify(access).logout("client-1");
	}

	@Test
	void checkForActiveTransactionsRollsBackThroughTheFoundSetManager() throws Exception {
		TestClient client = new TestClient();
		FoundSetManager fsm = (FoundSetManager) client.getFoundSetManager();

		client.checkForActiveTransactions(true);

		verify(fsm).rollbackTransaction(true, false, true);
	}
}
