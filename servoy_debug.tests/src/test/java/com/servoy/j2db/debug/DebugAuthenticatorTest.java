package com.servoy.j2db.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.persistence.SolutionMetaData;
import com.servoy.j2db.server.shared.IApplicationServer;
import com.servoy.j2db.server.shared.IApplicationServerSingleton;

class DebugAuthenticatorTest {
	@Test
	void authenticatorOnlyLoadsAuthenticatorSolutions() throws Exception {
		ApplicationServerMocks servers = new ApplicationServerMocks(mock(IApplicationServer.class));
		DebugAuthenticator authenticator = new DebugAuthenticator("login", new Object[] { "user" }, null) {
			@Override
			protected IApplicationServerSingleton getApplicationServerSingleton() {
				return servers.singleton;
			}

			@Override
			protected IApplicationServer lookupApplicationServer() {
				return servers.server;
			}
		};

		assertEquals(SolutionMetaData.AUTHENTICATOR, authenticator.getSolutionTypeFilter());
	}
}
