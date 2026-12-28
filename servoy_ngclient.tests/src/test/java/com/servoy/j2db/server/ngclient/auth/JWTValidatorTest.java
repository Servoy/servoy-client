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
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTCreator;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.servoy.j2db.persistence.Solution.AUTHENTICATOR_TYPE;
import com.servoy.j2db.plugins.IServerAccess;
import com.servoy.j2db.server.shared.ApplicationServerRegistry;
import com.servoy.j2db.server.shared.IApplicationServerSingleton;

import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Tests of the verification of an identity provider id_token by {@link JWTValidator}: the audience and issuer check against the OAuth
 * config, the order of that check and the signature check, and the config that the login (nonce) and the refresh path use.
 * The signature check itself is replaced by the {@link JWTValidator#setJWTVerifier} test hook; the server settings that resolve
 * %%key%% placeholders are given to the methods under test as a supplier of a real Properties object.
 */
@SuppressWarnings("nls")
class JWTValidatorTest
{
	private static final String JWKS_URI = "https://accounts.google.com/.well-known/jwks.json";
	private static final String CLIENT_ID = "1234.apps.googleusercontent.com";
	private static final String ISSUER = "https://accounts.google.com";

	private final Properties settings = new Properties();

	@AfterEach
	void tearDown()
	{
		JWTValidator.resetJWTVerifier();
	}

	private static JSONObject config(String clientId)
	{
		JSONObject auth = new JSONObject();
		auth.put("jwks_uri", JWKS_URI);
		if (clientId != null) auth.put("clientId", clientId);
		return auth;
	}

	private static JWTCreator.Builder providerToken()
	{
		return JWT.create().withIssuer(ISSUER).withSubject("google-user-1");
	}

	private static DecodedJWT decode(JWTCreator.Builder builder)
	{
		return JWT.decode(builder.sign(Algorithm.HMAC256("fake-provider-key")));
	}

	private static HttpServletRequest requestWithNonceCache(Map<String, JSONObject> nonceCache)
	{
		ServletContext context = mock(ServletContext.class);
		when(context.getAttribute("nonce")).thenReturn(nonceCache);
		HttpServletRequest request = mock(HttpServletRequest.class);
		when(request.getServletContext()).thenReturn(context);
		return request;
	}

	@Nested
	@DisplayName("checkAudienceAndIssuer")
	class CheckAudienceAndIssuer
	{
		@Test
		void tokenWithoutAudienceIsRejected()
		{
			assertFalse(JWTValidator.checkAudienceAndIssuer(decode(providerToken()), config(CLIENT_ID), () -> settings));
		}

		@Test
		void tokenForAnotherClientIsRejected()
		{
			DecodedJWT token = decode(providerToken().withAudience("attacker-app.apps.googleusercontent.com"));

			assertFalse(JWTValidator.checkAudienceAndIssuer(token, config(CLIENT_ID), () -> settings),
				"a token the multi-tenant provider issued for another client must not log in here");
		}

		@Test
		void tokenForThisClientIsAccepted()
		{
			assertTrue(JWTValidator.checkAudienceAndIssuer(decode(providerToken().withAudience(CLIENT_ID)), config(CLIENT_ID), () -> settings));
		}

		@Test
		void audienceArrayContainingTheClientIsAccepted()
		{
			DecodedJWT token = decode(providerToken().withAudience("other-client", CLIENT_ID));

			assertTrue(JWTValidator.checkAudienceAndIssuer(token, config(CLIENT_ID), () -> settings));
		}

		@Test
		void audienceIsComparedExactly()
		{
			DecodedJWT token = decode(providerToken().withAudience(CLIENT_ID.toUpperCase()));

			assertFalse(JWTValidator.checkAudienceAndIssuer(token, config(CLIENT_ID), () -> settings));
		}

		@Test
		void placeholderClientIdIsResolvedFromTheSettings()
		{
			settings.setProperty("google.clientId", CLIENT_ID);
			JSONObject auth = config("%%google.clientId%%");

			assertAll(
				() -> assertTrue(JWTValidator.checkAudienceAndIssuer(decode(providerToken().withAudience(CLIENT_ID)), auth, () -> settings),
					"the token carries the real client id of the server property"),
				() -> assertFalse(JWTValidator.checkAudienceAndIssuer(decode(providerToken().withAudience("%%google.clientId%%")), auth, () -> settings),
					"the placeholder text itself is not the client id"),
				() -> assertEquals("%%google.clientId%%", auth.getString("clientId"), "the config itself keeps its placeholder"));
		}

		@Test
		void placeholderWithinTheClientIdIsResolved()
		{
			settings.setProperty("google.project", "1234");

			assertTrue(JWTValidator.checkAudienceAndIssuer(decode(providerToken().withAudience(CLIENT_ID)),
				config("%%google.project%%.apps.googleusercontent.com"), () -> settings));
		}

		@Test
		void unresolvedPlaceholderClientIdIsRejected()
		{
			// the token aud is the literal placeholder, so only the unresolved-placeholder check can reject it
			DecodedJWT token = decode(providerToken().withAudience("%%google.clientId%%"));

			assertFalse(JWTValidator.checkAudienceAndIssuer(token, config("%%google.clientId%%"), () -> settings));
		}

		@ParameterizedTest
		@ValueSource(strings = { "missing", "" })
		void configWithoutClientIdIsRejected(String clientId)
		{
			JSONObject auth = config("missing".equals(clientId) ? null : clientId);
			DecodedJWT token = decode(providerToken().withAudience(""));

			assertFalse(JWTValidator.checkAudienceAndIssuer(token, auth, () -> settings));
		}

		@Test
		void unreadableSettingsFallBackToTheRawClientId()
		{
			Supplier<Properties> unreadable = () -> {
				throw new IllegalStateException("server not started");
			};

			assertAll(
				() -> assertTrue(JWTValidator.checkAudienceAndIssuer(decode(providerToken().withAudience(CLIENT_ID)), config(CLIENT_ID), unreadable)),
				() -> assertFalse(JWTValidator.checkAudienceAndIssuer(decode(providerToken().withAudience(CLIENT_ID)),
					config("%%google.clientId%%"), unreadable), "a placeholder that cannot be resolved still rejects"));
		}

		@Test
		void withoutIssuerInTheConfigAnyIssuerIsAccepted()
		{
			DecodedJWT token = decode(JWT.create().withIssuer("https://login.microsoftonline.com/tenant-42/v2.0").withAudience(CLIENT_ID));

			assertTrue(JWTValidator.checkAudienceAndIssuer(token, config(CLIENT_ID), () -> settings));
		}

		@Test
		void emptyIssuerInTheConfigIsNotChecked()
		{
			JSONObject auth = config(CLIENT_ID).put("issuer", "");

			assertTrue(JWTValidator.checkAudienceAndIssuer(decode(JWT.create().withIssuer("anyone").withAudience(CLIENT_ID)), auth, () -> settings));
		}

		@Test
		void configuredIssuerMustMatchExactly()
		{
			JSONObject auth = config(CLIENT_ID).put("issuer", ISSUER);

			assertAll(
				() -> assertTrue(JWTValidator.checkAudienceAndIssuer(decode(providerToken().withAudience(CLIENT_ID)), auth, () -> settings)),
				() -> assertFalse(JWTValidator.checkAudienceAndIssuer(decode(JWT.create().withIssuer("https://evil.example").withAudience(CLIENT_ID)),
					auth, () -> settings)),
				() -> assertFalse(JWTValidator.checkAudienceAndIssuer(decode(JWT.create().withIssuer(ISSUER + "/").withAudience(CLIENT_ID)), auth, () -> settings)),
				() -> assertFalse(JWTValidator.checkAudienceAndIssuer(decode(JWT.create().withAudience(CLIENT_ID)), auth, () -> settings),
					"a token without iss does not match a configured issuer"));
		}

		@Test
		void configuredIssuerDoesNotReplaceTheAudienceCheck()
		{
			JSONObject auth = config(CLIENT_ID).put("issuer", ISSUER);

			assertFalse(JWTValidator.checkAudienceAndIssuer(decode(providerToken().withAudience("other-client")), auth, () -> settings));
		}

		@Test
		void placeholderIssuerIsResolved()
		{
			settings.setProperty("ms.tenant", "tenant-42");
			JSONObject auth = config(CLIENT_ID).put("issuer", "https://login.microsoftonline.com/%%ms.tenant%%/v2.0");

			assertAll(
				() -> assertTrue(JWTValidator.checkAudienceAndIssuer(
					decode(JWT.create().withIssuer("https://login.microsoftonline.com/tenant-42/v2.0").withAudience(CLIENT_ID)), auth, () -> settings)),
				() -> assertFalse(JWTValidator.checkAudienceAndIssuer(
					decode(JWT.create().withIssuer("https://login.microsoftonline.com/other/v2.0").withAudience(CLIENT_ID)), auth, () -> settings)));
		}

		@Test
		void unresolvedPlaceholderIssuerIsRejected()
		{
			String issuer = "https://login.microsoftonline.com/%%ms.tenant%%/v2.0";
			JSONObject auth = config(CLIENT_ID).put("issuer", issuer);

			assertFalse(JWTValidator.checkAudienceAndIssuer(decode(JWT.create().withIssuer(issuer).withAudience(CLIENT_ID)), auth, () -> settings));
		}
	}

	@Nested
	@DisplayName("verifyJWT")
	class VerifyJWT
	{
		private final AtomicReference<String> verifiedWith = new AtomicReference<>();

		private void verifierReturns(boolean valid)
		{
			JWTValidator.setJWTVerifier((jwt, jwksUri) -> {
				verifiedWith.set(jwksUri);
				return valid;
			});
		}

		@Test
		void validClaimsReachTheSignatureCheckWithTheJwksUriOfTheConfig() throws Exception
		{
			verifierReturns(true);

			assertAll(
				() -> assertTrue(JWTValidator.verifyJWT(decode(providerToken().withAudience(CLIENT_ID)), config(CLIENT_ID), () -> settings)),
				() -> assertEquals(JWKS_URI, verifiedWith.get()));
		}

		@Test
		void failingSignatureCheckRejects() throws Exception
		{
			verifierReturns(false);

			assertFalse(JWTValidator.verifyJWT(decode(providerToken().withAudience(CLIENT_ID)), config(CLIENT_ID), () -> settings));
			assertEquals(JWKS_URI, verifiedWith.get());
		}

		@Test
		void audienceCheckIsNotBypassedByTheVerifierHook() throws Exception
		{
			verifierReturns(true);

			assertFalse(JWTValidator.verifyJWT(decode(providerToken().withAudience("other-client")), config(CLIENT_ID), () -> settings));
			assertNull(verifiedWith.get(), "the claims are checked before (and without) the signature check");
		}

		@Test
		void issuerCheckIsNotBypassedByTheVerifierHook() throws Exception
		{
			verifierReturns(true);
			JSONObject auth = config(CLIENT_ID).put("issuer", ISSUER);

			assertFalse(JWTValidator.verifyJWT(decode(JWT.create().withIssuer("https://evil.example").withAudience(CLIENT_ID)), auth, () -> settings));
			assertNull(verifiedWith.get());
		}

		@ParameterizedTest
		@ValueSource(strings = { "missing", "" })
		void configWithoutJwksUriIsRejected(String jwksUri) throws Exception
		{
			verifierReturns(true);
			JSONObject auth = new JSONObject().put("clientId", CLIENT_ID);
			if (!"missing".equals(jwksUri)) auth.put("jwks_uri", jwksUri);

			assertFalse(JWTValidator.verifyJWT(decode(providerToken().withAudience(CLIENT_ID)), auth, () -> settings));
			assertNull(verifiedWith.get());
		}
	}

	@Nested
	@DisplayName("checkOauthIdToken")
	class CheckOauthIdToken
	{
		private final AtomicBoolean verifierCalled = new AtomicBoolean(false);
		private final AtomicReference<String> verifiedWith = new AtomicReference<>();

		@BeforeEach
		void installVerifier()
		{
			JWTValidator.setJWTVerifier((jwt, jwksUri) -> {
				verifierCalled.set(true);
				verifiedWith.set(jwksUri);
				return false;
			});
		}

		@Test
		@DisplayName("SVY-21995 regression: a refreshed id_token (checkNonce=false) is verified without a NullPointerException")
		void refreshedIdTokenIsVerifiedWithTheGivenConfig()
		{
			DecodedJWT refreshedToken = decode(providerToken().withAudience(CLIENT_ID));
			HttpServletRequest request = requestWithNonceCache(new ConcurrentHashMap<>());

			boolean ok = assertDoesNotThrow(() -> JWTValidator.checkOauthIdToken(LoginResult.needsLogin(), null, AUTHENTICATOR_TYPE.OAUTH,
				refreshedToken, request, mock(HttpServletResponse.class), "refresh-token", false, config(CLIENT_ID), () -> settings));

			assertAll(
				() -> assertFalse(ok, "the stubbed signature check fails"),
				() -> assertTrue(verifierCalled.get(), "the refreshed id_token should be verified against the jwks_uri"),
				() -> assertEquals(JWKS_URI, verifiedWith.get()));
		}

		@Test
		@DisplayName("SVY-21995 regression: a login id_token (checkNonce=true) is verified with the jwks_uri of the nonce-mapped config")
		void loginIdTokenIsVerifiedWithTheNonceMappedConfig()
		{
			Map<String, JSONObject> nonceCache = new ConcurrentHashMap<>();
			nonceCache.put("nonce-123", config(CLIENT_ID));
			HttpServletRequest request = requestWithNonceCache(nonceCache);

			boolean ok = JWTValidator.checkOauthIdToken(LoginResult.needsLogin(), null, AUTHENTICATOR_TYPE.OAUTH,
				decode(providerToken().withAudience(CLIENT_ID).withClaim("nonce", "nonce-123")), request, mock(HttpServletResponse.class), null,
				true, null, () -> settings);

			assertAll(
				() -> assertFalse(ok),
				() -> assertTrue(verifierCalled.get(), "the login path should verify the id_token"),
				() -> assertEquals(JWKS_URI, verifiedWith.get()),
				() -> assertFalse(nonceCache.containsKey("nonce-123"), "the nonce is used up, so the token cannot be replayed"));
		}

		@Test
		void loginPathIgnoresThePassedConfig()
		{
			Map<String, JSONObject> nonceCache = new ConcurrentHashMap<>();
			nonceCache.put("nonce-123", config(CLIENT_ID));
			JSONObject other = config(CLIENT_ID).put("jwks_uri", "https://other.example/jwks.json");

			JWTValidator.checkOauthIdToken(LoginResult.needsLogin(), null, AUTHENTICATOR_TYPE.OAUTH,
				decode(providerToken().withAudience(CLIENT_ID).withClaim("nonce", "nonce-123")), requestWithNonceCache(nonceCache),
				mock(HttpServletResponse.class), null, true, other, () -> settings);

			assertEquals(JWKS_URI, verifiedWith.get(), "with checkNonce the config comes from the nonce cache only");
		}

		@Test
		void loginIdTokenWithUnknownNonceIsRejectedBeforeVerification()
		{
			HttpServletRequest request = requestWithNonceCache(new ConcurrentHashMap<>());

			boolean ok = JWTValidator.checkOauthIdToken(LoginResult.needsLogin(), null, AUTHENTICATOR_TYPE.OAUTH,
				decode(providerToken().withAudience(CLIENT_ID).withClaim("nonce", "unknown")), request, mock(HttpServletResponse.class), null,
				true, config(CLIENT_ID), () -> settings);

			assertFalse(ok);
			assertFalse(verifierCalled.get());
		}

		@Test
		void refreshWithoutConfigIsRejectedWithoutException()
		{
			HttpServletRequest request = requestWithNonceCache(new ConcurrentHashMap<>());

			boolean ok = assertDoesNotThrow(() -> JWTValidator.checkOauthIdToken(LoginResult.needsLogin(), null, AUTHENTICATOR_TYPE.OAUTH,
				decode(providerToken().withAudience(CLIENT_ID)), request, mock(HttpServletResponse.class), "refresh-token", false, null, () -> settings));

			assertFalse(ok);
			assertFalse(verifierCalled.get());
		}

		@Test
		void refreshedIdTokenForAnotherClientIsRejectedBeforeVerification()
		{
			boolean ok = JWTValidator.checkOauthIdToken(LoginResult.needsLogin(), null, AUTHENTICATOR_TYPE.OAUTH,
				decode(providerToken().withAudience("other-client")), requestWithNonceCache(new ConcurrentHashMap<>()),
				mock(HttpServletResponse.class), "refresh-token", false, config(CLIENT_ID), () -> settings);

			assertFalse(ok);
			assertFalse(verifierCalled.get());
		}

		@Test
		void servoyTokenIsNotAProviderToken()
		{
			boolean ok = JWTValidator.checkOauthIdToken(LoginResult.needsLogin(), null, AUTHENTICATOR_TYPE.OAUTH,
				decode(JWT.create().withIssuer("svy").withAudience(CLIENT_ID)), requestWithNonceCache(new ConcurrentHashMap<>()),
				mock(HttpServletResponse.class), null, false, config(CLIENT_ID), () -> settings);

			assertFalse(ok);
			assertFalse(verifierCalled.get());
		}
	}
}
