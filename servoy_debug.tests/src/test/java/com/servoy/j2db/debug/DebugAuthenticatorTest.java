package com.servoy.j2db.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import com.servoy.j2db.persistence.SolutionMetaData;
import com.servoy.j2db.server.shared.ApplicationServerRegistry;
import com.servoy.j2db.server.shared.IApplicationServer;

class DebugAuthenticatorTest {
	@Test
	void authenticatorOnlyLoadsAuthenticatorSolutions() throws Exception {
		try (MockedStatic<ApplicationServerRegistry> registry = ApplicationServerMocks
				.open(mock(IApplicationServer.class))) {
			DebugAuthenticator authenticator = new DebugAuthenticator("login", new Object[] { "user" }, null);

			assertEquals(SolutionMetaData.AUTHENTICATOR, authenticator.getSolutionTypeFilter());
		}
	}
}
