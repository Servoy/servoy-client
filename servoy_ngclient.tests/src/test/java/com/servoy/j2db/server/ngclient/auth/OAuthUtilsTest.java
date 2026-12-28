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

package com.servoy.j2db.server.ngclient.auth;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import com.servoy.j2db.plugins.IServerAccess;
import com.servoy.j2db.server.shared.ApplicationServerRegistry;
import com.servoy.j2db.server.shared.IApplicationServerSingleton;

/**
 * Tests of {@link OAuthUtils} for SVY-21995: the issuer key of an OAuth config and the resolution of single config values.
 * The server settings come from a mocked {@link ApplicationServerRegistry}.
 */
@SuppressWarnings("nls")
class OAuthUtilsTest
{
	private final Properties settings = new Properties();
	private MockedStatic<ApplicationServerRegistry> registry;

	@BeforeEach
	void setUp()
	{
		IServerAccess serverAccess = mock(IServerAccess.class);
		when(serverAccess.getSettings()).thenReturn(settings);
		IApplicationServerSingleton applicationServer = mock(IApplicationServerSingleton.class);
		when(applicationServer.getServerAccess()).thenReturn(serverAccess);
		registry = mockStatic(ApplicationServerRegistry.class);
		registry.when(ApplicationServerRegistry::get).thenReturn(applicationServer);
	}

	@AfterEach
	void tearDown()
	{
		registry.close();
	}

	@Test
	void issuerIsNotSentAsAuthorizationParameter()
	{
		JSONObject auth = new JSONObject();
		auth.put("clientId", "client-1");
		auth.put("apiSecret", "secret");
		auth.put("authorizationBaseUrl", "https://idp.example/authorize");
		auth.put("accessTokenEndpoint", "https://idp.example/token");
		auth.put("issuer", "https://idp.example");
		auth.put("prompt", "select_account");
		Map<String, String> additionalParameters = new HashMap<>();

		assertNotNull(OAuthUtils.createOauthService(auth, additionalParameters, "https://localhost:8080/solution/s/"));

		assertAll(
			() -> assertFalse(additionalParameters.containsKey("issuer"), "issuer is a known OAuth config key, not a request parameter"),
			() -> assertEquals("select_account", additionalParameters.get("prompt"), "an unknown key still goes to the provider"));
	}

	@Test
	void resolveClientIdFillsInThePlaceholderWithoutChangingTheConfig()
	{
		settings.setProperty("google.clientId", "1234.apps.googleusercontent.com");
		JSONObject auth = new JSONObject().put("clientId", "%%google.clientId%%");

		assertAll(
			() -> assertEquals("1234.apps.googleusercontent.com", OAuthUtils.resolveClientId(auth)),
			() -> assertEquals("%%google.clientId%%", auth.getString("clientId")));
	}

	@Test
	void resolveKeepsAnUnknownPlaceholder()
	{
		assertEquals("%%unknown%%", OAuthUtils.resolveClientId(new JSONObject().put("clientId", "%%unknown%%")));
	}

	@Test
	void resolveOfAMissingKeyIsEmpty()
	{
		assertAll(
			() -> assertEquals("", OAuthUtils.resolveClientId(new JSONObject())),
			() -> assertEquals("", OAuthUtils.resolveIssuer(new JSONObject())));
	}

	@Test
	void resolveIssuerFillsInThePlaceholder()
	{
		settings.setProperty("ms.tenant", "tenant-42");

		assertEquals("https://login.microsoftonline.com/tenant-42/v2.0",
			OAuthUtils.resolveIssuer(new JSONObject().put("issuer", "https://login.microsoftonline.com/%%ms.tenant%%/v2.0")));
	}
}
