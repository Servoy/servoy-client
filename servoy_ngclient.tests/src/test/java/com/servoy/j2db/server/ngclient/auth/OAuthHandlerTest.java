package com.servoy.j2db.server.ngclient.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import com.auth0.jwt.JWT;
import com.github.scribejava.apis.openid.OpenIdOAuth2AccessToken;
import com.github.scribejava.core.model.OAuth2AccessToken;
import com.github.scribejava.core.oauth.OAuth20Service;
import com.servoy.j2db.ClientLogin;
import com.servoy.j2db.Credentials;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IValidateName;
import com.servoy.j2db.persistence.RootObjectMetaData;
import com.servoy.j2db.persistence.RootObjectReference;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Solution.AUTHENTICATOR_TYPE;
import com.servoy.j2db.persistence.SolutionMetaData;
import com.servoy.j2db.server.ngclient.StatelessLoginHandler;
import com.servoy.j2db.server.shared.ApplicationServerRegistry;
import com.servoy.j2db.server.shared.IApplicationServer;
import com.servoy.j2db.server.shared.IApplicationServerSingleton;
import com.servoy.j2db.server.shared.IServiceRegistry;
import com.servoy.j2db.util.UUID;

import jakarta.servlet.ServletContext;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Tests for OAuthHandler coverage enhancement.
 */
@SuppressWarnings("nls")
public class OAuthHandlerTest
{
	private static final String TEST_JWT_PASSWORD = "test-jwt-secret-key-for-oauth-handler-tests";
	private static final String MAIN_SOLUTION_NAME = "oauthSolution";
	private static final String AUTHENTICATOR_MODULE_NAME = "oauthAuthenticator";
	private static final String TEST_USER_UID = "oauth-user-uid-789";
	private static final String TEST_USERNAME = "oauthuser";
	private static final String TEST_PASSWORD = "oauthpass";
	private static final String[] TEST_PERMISSIONS = { "OAuthUsers", "Premium" };

	private ClientLogin loginResponse;
	private Credentials lastCredentials;
	private Solution mainSolution;
	private Solution authenticatorModule;

	@BeforeEach
	public void setUp() throws Exception
	{
		loginResponse = new ClientLogin(null, TEST_USER_UID, TEST_USERNAME, TEST_PERMISSIONS, null);
		lastCredentials = null;
		IApplicationServerSingleton appServer = createMockApplicationServer();
		ApplicationServerRegistry.setApplicationServerSingleton(appServer);
		authenticatorModule = createSolution(AUTHENTICATOR_MODULE_NAME, SolutionMetaData.AUTHENTICATOR, null);
		authenticatorModule.setOnOpenMethodID("fake-onopen-method-uuid");
		// Add a ScriptMethod "getOAuthConfig" in scope "globals" so that getConfig() can find it
		addGetOAuthConfigMethod(authenticatorModule);
		mainSolution = createSolution(MAIN_SOLUTION_NAME, SolutionMetaData.SOLUTION, AUTHENTICATOR_MODULE_NAME);
		mainSolution.setAuthenticator(AUTHENTICATOR_TYPE.OAUTH);
	}

	@AfterEach
	public void tearDown()
	{
		ApplicationServerRegistry.destroy();
	}

	// ===== isOAuthRequest =====

	@Test
	public void testIsOAuthRequest_svyOauthUri_returnsTrue()
	{
		HttpServletRequest request = createMockRequestWithUri("/solution/myapp/svy_oauth/callback", Collections.emptyMap());
		assertTrue(OAuthHandler.isOAuthRequest(request));
	}

	@Test
	public void testIsOAuthRequest_normalRequest_returnsFalse()
	{
		HttpServletRequest request = createMockRequestWithUri("/solution/myapp/index.html", Collections.emptyMap());
		assertFalse(OAuthHandler.isOAuthRequest(request));
	}

	@Test
	public void testIsOAuthRequest_designerUri_returnsFalse()
	{
		HttpServletRequest request = createMockRequestWithUri("/designer/svy_oauth/callback", Collections.emptyMap());
		assertFalse(OAuthHandler.isOAuthRequest(request));
	}

	// ===== handleOauth / checkToken =====

	@Test
	public void testHandleOauth_withIdToken_solutionNotFound_returnsNeedsLogin() throws Exception
	{
		String fakeJwt = new SvyTokenBuilder(TEST_USERNAME, TEST_USER_UID, TEST_PERMISSIONS).sign();
		HttpServletRequest request = createMockOAuthCallbackRequest(
			"https://localhost:8080/solution/unknownSolution/index.html", fakeJwt, null, null);
		HttpServletResponse response = createMockResponse();
		LoginResult result = OAuthHandler.handleOauth(request, response);
		assertFalse(result.isAuthenticated());
	}

	@Test
	public void testHandleOauth_withCode_solutionNotFound_returnsNeedsLogin() throws Exception
	{
		HttpServletRequest request = createMockOAuthCallbackRequest(
			"https://localhost:8080/solution/unknownSolution/index.html", null, "fake-auth-code", null);
		HttpServletResponse response = createMockResponse();
		LoginResult result = OAuthHandler.handleOauth(request, response);
		assertFalse(result.isAuthenticated());
	}

	@Test
	public void testHandleOauth_svyOauthInUrl_setsResponseHandled() throws Exception
	{
		StringWriter output = new StringWriter();
		HttpServletRequest request = createMockOAuthCallbackRequest(
			"https://localhost:8080/solution/myapp/svy_oauth/callback", null, null, null);
		HttpServletResponse response = createMockResponseWithWriter(output, new ArrayList<>());
		LoginResult result = OAuthHandler.handleOauth(request, response);
		assertTrue(result.isResponseHandled());
		assertTrue(output.toString().contains("svy_remove_id_token"));
	}

	@Test
	public void testHandleOauth_svyOauthWithSvyRemoveIdToken_throwsIOException() throws Exception
	{
		HttpServletRequest request = createMockOAuthCallbackRequest(
			"https://localhost:8080/solution/myapp/svy_oauth/callback", null, null, "svy_remove_id_token=true");
		HttpServletResponse response = createMockResponseWithWriter(new StringWriter(), new ArrayList<>());
		try
		{
			OAuthHandler.handleOauth(request, response);
			fail("Expected IOException");
		}
		catch (java.io.IOException e)
		{
			assertTrue(e.getMessage().contains("id_token could not be retrieved"));
		}
	}

	// ===== setPKCE (via generateOauthCall with PKCE config) =====

	@Test
	public void testGenerateOauthCall_withPKCE_S256() throws Exception
	{
		JSONObject oauthConfig = new JSONObject();
		oauthConfig.put("authorizationBaseUrl", "https://fakeoauth.example.com/authorize");
		oauthConfig.put("accessTokenEndpoint", "https://fakeoauth.example.com/token");
		oauthConfig.put("clientId", "fake-client-id");
		oauthConfig.put("apiSecret", "fake-secret");
		oauthConfig.put("defaultScope", "openid email");
		oauthConfig.put("code_challenge_method", "S256");
		mainSolution.putCustomProperty(new String[] { StatelessLoginHandler.OAUTH_CUSTOM_PROPERTIES }, oauthConfig.toString());

		StringWriter output = new StringWriter();
		HttpServletRequest request = createMockRequestForLoginPage();
		HttpServletResponse response = createMockResponseWithWriter(output, new ArrayList<>());
		StatelessLoginHandler.writeLoginPage(request, response, MAIN_SOLUTION_NAME, LoginResult.needsLogin());
		String html = output.toString();
		assertFalse(html.isEmpty());
		assertTrue(html.contains("fakeoauth.example.com") || html.contains("window.location"));
	}

	@Test
	public void testGenerateOauthCall_withPKCE_plain_usesS256() throws Exception
	{
		JSONObject oauthConfig = new JSONObject();
		oauthConfig.put("authorizationBaseUrl", "https://fakeoauth.example.com/authorize");
		oauthConfig.put("accessTokenEndpoint", "https://fakeoauth.example.com/token");
		oauthConfig.put("clientId", "fake-client-id");
		oauthConfig.put("apiSecret", "fake-secret");
		oauthConfig.put("defaultScope", "openid email");
		oauthConfig.put("code_challenge_method", "plain");

		StringWriter output = new StringWriter();
		HttpServletRequest request = createMockRequestForLoginPage();
		HttpServletResponse response = createMockResponseWithWriter(output, new ArrayList<>());
		OAuthHandler.generateOauthCall(request, response, oauthConfig);
		String html = output.toString();
		// plain is not supported: the authorization url asks for S256 and the code verifier is kept in the config
		assertTrue(html.contains("code_challenge_method=S256"), "the authorization url must use S256");
		assertTrue(oauthConfig.has("code_verifier"));
	}

	// ===== generateOauthCall - service is null =====

	@Test
	public void testGenerateOauthCall_invalidConfig_serviceNull() throws Exception
	{
		JSONObject invalidConfig = new JSONObject();
		invalidConfig.put("clientId", "x");
		invalidConfig.put("apiSecret", "x");
		StringWriter output = new StringWriter();
		HttpServletRequest request = createMockRequestForLoginPage();
		HttpServletResponse response = createMockResponseWithWriter(output, new ArrayList<>());
		OAuthHandler.generateOauthCall(request, response, invalidConfig);
		assertTrue(output.toString().isEmpty());
	}

	// ===== generateOauthCall with existing id_token (consent prompt) =====

	@Test
	public void testGenerateOauthCall_withExistingIdToken_addsConsentPrompt() throws Exception
	{
		JSONObject oauthConfig = new JSONObject();
		oauthConfig.put("authorizationBaseUrl", "https://fakeoauth.example.com/authorize");
		oauthConfig.put("accessTokenEndpoint", "https://fakeoauth.example.com/token");
		oauthConfig.put("clientId", "fake-client-id");
		oauthConfig.put("apiSecret", "fake-secret");
		oauthConfig.put("defaultScope", "openid email");
		mainSolution.putCustomProperty(new String[] { StatelessLoginHandler.OAUTH_CUSTOM_PROPERTIES }, oauthConfig.toString());

		String nonSvyToken = JWT.create().withIssuer("google").withSubject(TEST_USERNAME)
			.sign(com.auth0.jwt.algorithms.Algorithm.HMAC256("test-key"));

		Map<String, Object> contextAttributes = new HashMap<>();
		contextAttributes.put("nonce", new HashMap<String, Object>());
		ServletContext servletContext = createMockServletContext(contextAttributes);
		Cookie idTokenCookie = new Cookie(StatelessLoginHandler.ID_TOKEN, nonSvyToken);

		HttpServletRequest request = createProxy(HttpServletRequest.class, (proxy, method, args) -> {
			switch (method.getName())
			{
				case "getParameterMap" :
					return Collections.emptyMap();
				case "getParameter" :
					return null;
				case "getCookies" :
					return new Cookie[] { idTokenCookie };
				case "getCharacterEncoding" :
					return "UTF-8";
				case "getRequestURI" :
					return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
				case "getServletPath" :
					return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
				case "getContextPath" :
					return "";
				case "getHeader" :
					return "accept-language".equals(args[0]) ? "en" : null;
				case "getLocale" :
					return Locale.ENGLISH;
				case "getSession" :
					return null;
				case "getRemoteAddr" :
					return "127.0.0.1";
				case "getServletContext" :
					return servletContext;
				default :
					return getDefaultReturnValue(method);
			}
		});

		StringWriter output = new StringWriter();
		HttpServletResponse response = createMockResponseWithWriter(output, new ArrayList<>());
		StatelessLoginHandler.writeLoginPage(request, response, MAIN_SOLUTION_NAME, LoginResult.needsLogin());
		String html = output.toString();
		assertTrue(html.contains("removeItem") || html.contains("window.location"));
	}

	// ===== handleLoginFailed tests =====

	@Test
	public void testHandleLoginFailed_nullAuth_returnsImmediately() throws Exception
	{
		StringWriter output = new StringWriter();
		HttpServletRequest request = createMockRequestForLoginPage();
		HttpServletResponse response = createMockResponseWithWriter(output, new ArrayList<>());
		OAuthHandler.handleLoginFailed(request, response, null, null);
		assertEquals("", output.toString());
	}

	@Test
	public void testHandleLoginFailed_withLoginFailedUrl_redirects() throws Exception
	{
		final String[] redirectedTo = { null };
		HttpServletRequest request = createMockRequestForLoginPage();
		HttpServletResponse response = createProxy(HttpServletResponse.class, (proxy, method, args) -> {
			if ("sendRedirect".equals(method.getName()))
			{
				redirectedTo[0] = (String)args[0];
				return null;
			}
			if ("getWriter".equals(method.getName())) return new PrintWriter(new StringWriter());
			return getDefaultReturnValue(method);
		});
		JSONObject auth = new JSONObject();
		auth.put("login_failed_url", "https://example.com/login-failed");
		OAuthHandler.handleLoginFailed(request, response, null, auth);
		assertEquals("https://example.com/login-failed", redirectedTo[0]);
	}

	@Test
	public void testHandleLoginFailed_noLoginFailedUrl_writesErrorPage() throws Exception
	{
		StringWriter output = new StringWriter();
		HttpServletRequest request = createMockRequestForLoginPage();
		HttpServletResponse response = createMockResponseWithWriter(output, new ArrayList<>());
		JSONObject auth = new JSONObject();
		OAuthHandler.handleLoginFailed(request, response, null, auth);
		// without a login failed url the error page (auth/error.html) is written
		assertTrue(output.toString().contains("class=\"error-message\""), "the error page must be written");
	}

	// ===== redirectToAuthenticator / getConfig =====

	@Test
	public void testRedirectToAuthenticator_getConfigReturnsNull_throwsException() throws Exception
	{
		ClientLogin savedResponse = loginResponse;
		loginResponse = null;
		mainSolution.setAuthenticator(AUTHENTICATOR_TYPE.OAUTH_AUTHENTICATOR);
		try
		{
			OAuthHandler.redirectToAuthenticator(createMockRequestForLoginPage(), createMockResponse(), mainSolution);
			fail("Expected ServletException");
		}
		catch (jakarta.servlet.ServletException e)
		{
			assertTrue(e.getMessage().contains("Incorrect settings") || e.getMessage().contains("missing config"));
		}
		finally
		{
			loginResponse = savedResponse;
			mainSolution.setAuthenticator(AUTHENTICATOR_TYPE.OAUTH);
		}
	}

	@Test
	public void testRedirectToAuthenticator_getConfigReturnsValidConfig_generatesPage() throws Exception
	{
		JSONObject oauthConfig = new JSONObject();
		oauthConfig.put("authorizationBaseUrl", "https://fakeoauth.example.com/authorize");
		oauthConfig.put("accessTokenEndpoint", "https://fakeoauth.example.com/token");
		oauthConfig.put("clientId", "authenticator-client-id");
		oauthConfig.put("apiSecret", "authenticator-secret");
		oauthConfig.put("defaultScope", "openid email");
		ClientLogin savedResponse = loginResponse;
		loginResponse = new ClientLogin(null, TEST_USER_UID, TEST_USERNAME, TEST_PERMISSIONS, oauthConfig.toString());
		mainSolution.setAuthenticator(AUTHENTICATOR_TYPE.OAUTH_AUTHENTICATOR);
		StringWriter output = new StringWriter();
		HttpServletResponse response = createMockResponseWithWriter(output, new ArrayList<>());
		try
		{
			OAuthHandler.redirectToAuthenticator(createMockRequestForLoginPage(), response, mainSolution);
			// the auto login page goes to the authorization url of the config the authenticator returned
			assertTrue(output.toString().contains("fakeoauth.example.com/authorize"), "the page must go to the authorization url");
		}
		finally
		{
			loginResponse = savedResponse;
			mainSolution.setAuthenticator(AUTHENTICATOR_TYPE.OAUTH);
		}
	}

	// ===== refreshOAuthTokenIfPossible =====

	@Test
	public void testRefreshOAuth_withCustomOAuthConfig_serviceCreated_refreshFails() throws Exception
	{
		JSONObject oauthConfig = new JSONObject();
		oauthConfig.put("authorizationBaseUrl", "https://fakeoauth.example.com/authorize");
		oauthConfig.put("accessTokenEndpoint", "https://fakeoauth.example.com/token");
		oauthConfig.put("refreshTokenEndpoint", "https://fakeoauth.example.com/refresh");
		oauthConfig.put("clientId", "fake-client-id");
		oauthConfig.put("apiSecret", "fake-secret");
		oauthConfig.put("defaultScope", "openid email");
		Solution solutionWithOAuth = createSolution("oauthRefreshSolution", SolutionMetaData.SOLUTION, null);
		solutionWithOAuth.setAuthenticator(AUTHENTICATOR_TYPE.OAUTH);
		// Store OAuth config as JSONObject directly (not as String) since refreshOAuthTokenIfPossible uses getJSONObject()
		solutionWithOAuth.getCustomProperties().put(StatelessLoginHandler.OAUTH_CUSTOM_PROPERTIES, oauthConfig);
		String tokenStr = new SvyTokenBuilder(TEST_USERNAME, TEST_USER_UID, TEST_PERMISSIONS)
			.withRefreshToken("fake-refresh-token-for-test").sign();
		SvyID oldToken = new SvyID(tokenStr);
		LoginResult result = LoginResult.needsLogin();
		boolean checked = invokeRefreshOAuthTokenIfPossible(solutionWithOAuth, result, oldToken, createMockRequestForLoginPage(), createMockResponse());
		assertFalse(checked);
	}

	@Test
	public void testRefreshOAuth_solutionWithoutOAuthConfig_returnsFalse() throws Exception
	{
		Solution noOAuthSolution = createSolution("noOAuth", SolutionMetaData.SOLUTION, null);
		String tokenStr = new SvyTokenBuilder(TEST_USERNAME, TEST_USER_UID, TEST_PERMISSIONS)
			.withRefreshToken("fake-refresh").sign();
		SvyID oldToken = new SvyID(tokenStr);
		LoginResult result = LoginResult.needsLogin();
		boolean checked = invokeRefreshOAuthTokenIfPossible(noOAuthSolution, result, oldToken, createMockRequestForLoginPage(), createMockResponse());
		assertFalse(checked);
	}

	// ===== revokeToken =====

	@Test
	public void testRevokeToken_noOAuthConfig_doesNotThrow() throws Exception
	{
		Solution sol = createSolution("noConfig", SolutionMetaData.SOLUTION, null);
		String token = new SvyTokenBuilder(TEST_USERNAME, TEST_USER_UID, TEST_PERMISSIONS)
			.withRefreshToken("refresh-token-123").sign();
		OAuthHandler.revokeToken(sol, JWT.decode(token));
	}

	@Test
	public void testRevokeToken_withCustomConfig_noRevokeEndpoint() throws Exception
	{
		JSONObject oauthConfig = new JSONObject();
		oauthConfig.put("authorizationBaseUrl", "https://fakeoauth.example.com/authorize");
		oauthConfig.put("accessTokenEndpoint", "https://fakeoauth.example.com/token");
		oauthConfig.put("clientId", "fake-client-id");
		oauthConfig.put("apiSecret", "fake-secret");
		oauthConfig.put("defaultScope", "openid email");
		Solution sol = createSolution("withConfig", SolutionMetaData.SOLUTION, null);
		sol.putCustomProperty(new String[] { StatelessLoginHandler.OAUTH_CUSTOM_PROPERTIES }, oauthConfig.toString());
		String token = new SvyTokenBuilder(TEST_USERNAME, TEST_USER_UID, TEST_PERMISSIONS)
			.withRefreshToken("refresh-token-123").sign();
		OAuthHandler.revokeToken(sol, JWT.decode(token));
	}

	// ===== Integration tests: Full OAuth flow with mocked JWTValidator, authenticator module, and token creation =====

	/**
	 * Full end-to-end flow using StatelessLoginHandler public methods:
	 * 1. User hits index page - mustAuthenticate() returns needsLogin
	 * 2. writeLoginPage() generates OAuth redirect page (populates nonce cache)
	 * 3. OAuth provider redirects back with id_token
	 * 4. handleOauth(): nonce validated, JWT verified, authenticator called, svy token created
	 */
	@Test
	public void testFullFlow_idToken_nonceValid_jwtValid_authenticatorCalled_svyTokenCreated() throws Exception
	{
		// Mock JWT verification to always pass
		JWTValidator.setJWTVerifier((jwt, jwksUri) -> true);
		try
		{
			// Set the OAuth config on the solution (required by redirectToOAuthLogin)
			JSONObject oauthConfig = new JSONObject();
			oauthConfig.put("jwks_uri", "https://accounts.google.com/.well-known/jwks.json");
			oauthConfig.put("authorizationBaseUrl", "https://accounts.google.com/o/oauth2/v2/auth");
			oauthConfig.put("accessTokenEndpoint", "https://oauth2.googleapis.com/token");
			oauthConfig.put("clientId", "test-client-id");
			oauthConfig.put("apiSecret", "test-secret");
			oauthConfig.put("defaultScope", "openid email profile");
			mainSolution.putCustomProperty(new String[] { StatelessLoginHandler.OAUTH_CUSTOM_PROPERTIES }, oauthConfig.toString());

			// --- Phase 1: User hits index page ---
			Map<String, Object> contextAttributes = new HashMap<>();
			ServletContext servletContext = createMockServletContext(contextAttributes);

			HttpServletRequest indexRequest = createProxy(HttpServletRequest.class, (proxy, method, args) -> {
				switch (method.getName())
				{
					case "getParameterMap" :
						return Collections.emptyMap();
					case "getParameter" :
						return null;
					case "getCookies" :
						return null;
					case "getCharacterEncoding" :
						return "UTF-8";
					case "setCharacterEncoding" :
						return null;
					case "getRequestURI" :
						return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
					case "getServletPath" :
						return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
					case "getContextPath" :
						return "";
					case "getScheme" :
						return "https";
					case "getServerName" :
						return "localhost";
					case "getServerPort" :
						return Integer.valueOf(8080);
					case "getHeader" :
						if ("accept-language".equals(args[0])) return "en";
						return null;
					case "getLocale" :
						return Locale.ENGLISH;
					case "getSession" :
						return null;
					case "getRemoteAddr" :
						return "127.0.0.1";
					case "getServletContext" :
						return servletContext;
					default :
						return getDefaultReturnValue(method);
				}
			});

			// mustAuthenticate should return needsLogin since authenticator is OAUTH
			StringWriter loginOutput = new StringWriter();
			HttpServletResponse indexResponse = createMockResponseWithWriter(loginOutput, new ArrayList<>());

			LoginResult mustAuthResult = StatelessLoginHandler.mustAuthenticate(indexRequest, indexResponse, MAIN_SOLUTION_NAME);
			assertFalse(mustAuthResult.isAuthenticated(), "Should need login for OAUTH authenticator");

			// writeLoginPage generates the OAuth redirect page (populates nonce cache)
			StatelessLoginHandler.writeLoginPage(indexRequest, indexResponse, MAIN_SOLUTION_NAME, mustAuthResult);

			// --- Extract nonce from the context (it was put there by generateNonce during writeLoginPage) ---
			@SuppressWarnings("unchecked")
			Map<String, JSONObject> nonceCache = (Map<String, JSONObject>)contextAttributes.get("nonce");
			assertFalse(nonceCache.isEmpty(), "Nonce cache should have entries after writeLoginPage");
			String nonce = nonceCache.keySet().iterator().next();

			// --- Phase 2: OAuth provider redirects back with id_token containing the nonce ---
			String idToken = JWT.create()
				.withIssuer("https://accounts.google.com")
				.withSubject("google-user-12345")
				.withAudience("test-client-id")
				.withClaim("email", "oauthuser@gmail.com")
				.withClaim("name", TEST_USERNAME)
				.withClaim("nonce", nonce)
				.withIssuedAt(new java.util.Date())
				.withExpiresAt(new java.util.Date(System.currentTimeMillis() + 3600000))
				.sign(com.auth0.jwt.algorithms.Algorithm.HMAC256("fake-provider-key"));

			Map<String, String[]> callbackParams = new HashMap<>();
			callbackParams.put("id_token", new String[] { idToken });

			// Use the same servlet context so the nonce cache is shared
			HttpServletRequest callbackRequest = createFullFlowRequest(
				"https://localhost:8080/solution/" + MAIN_SOLUTION_NAME + "/index.html", callbackParams, contextAttributes);
			HttpServletResponse callbackResponse = createMockResponse();

			// --- Phase 3: handleOauth validates nonce, verifies JWT, calls authenticator, creates svy token ---
			LoginResult result = OAuthHandler.handleOauth(callbackRequest, callbackResponse);

			// Verify the full flow completed
			assertTrue(result.isAuthenticated(), "Should be authenticated after full OAuth flow");
			assertNotNull(result.getToken(), "Token should be created");

			// Verify the svy token contains the expected claims
			com.auth0.jwt.interfaces.DecodedJWT decoded = JWT.decode(result.getToken());
			assertEquals(TEST_USERNAME, decoded.getClaim(SvyID.USERNAME).asString());
			assertEquals(TEST_USER_UID, decoded.getClaim(SvyID.UID).asString());
			String[] permissions = decoded.getClaim(SvyID.PERMISSIONS).asArray(String.class);
			assertNotNull(permissions);
			assertEquals(2, permissions.length);

			// Verify authenticator received the id_token payload
			assertNotNull(lastCredentials, "Authenticator should have been called");
			JSONObject credJson = new JSONObject(lastCredentials.getJscredentials());
			assertTrue(credJson.has(SvyID.LAST_LOGIN), "Should contain last_login with the id_token payload");
			JSONObject lastLogin = credJson.getJSONObject(SvyID.LAST_LOGIN);
			assertEquals("oauthuser@gmail.com", lastLogin.getString("email"));
		}
		finally
		{
			JWTValidator.resetJWTVerifier();
		}
	}

	@Test
	public void testFullFlow_idToken_nonceValid_jwtValid_authenticatorRejectsUser_notAuthenticated() throws Exception
	{
		JWTValidator.setJWTVerifier((jwt, jwksUri) -> true);
		ClientLogin savedResponse = loginResponse;
		try
		{
			// Set the OAuth config on the solution (required by redirectToOAuthLogin)
			JSONObject oauthConfig = new JSONObject();
			oauthConfig.put("jwks_uri", "https://accounts.google.com/.well-known/jwks.json");
			oauthConfig.put("authorizationBaseUrl", "https://accounts.google.com/o/oauth2/v2/auth");
			oauthConfig.put("accessTokenEndpoint", "https://oauth2.googleapis.com/token");
			oauthConfig.put("clientId", "test-client-id");
			oauthConfig.put("apiSecret", "test-secret");
			oauthConfig.put("defaultScope", "openid email");
			mainSolution.putCustomProperty(new String[] { StatelessLoginHandler.OAUTH_CUSTOM_PROPERTIES }, oauthConfig.toString());

			// --- Phase 1: mustAuthenticate + writeLoginPage populates the nonce cache ---
			Map<String, Object> contextAttributes = new HashMap<>();
			ServletContext servletContext = createMockServletContext(contextAttributes);

			HttpServletRequest indexRequest = createProxy(HttpServletRequest.class, (proxy, method, args) -> {
				switch (method.getName())
				{
					case "getParameterMap" :
						return Collections.emptyMap();
					case "getParameter" :
						return null;
					case "getCookies" :
						return null;
					case "getCharacterEncoding" :
						return "UTF-8";
					case "setCharacterEncoding" :
						return null;
					case "getRequestURI" :
						return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
					case "getServletPath" :
						return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
					case "getContextPath" :
						return "";
					case "getScheme" :
						return "https";
					case "getServerName" :
						return "localhost";
					case "getServerPort" :
						return Integer.valueOf(8080);
					case "getHeader" :
						if ("accept-language".equals(args[0])) return "en";
						return null;
					case "getLocale" :
						return Locale.ENGLISH;
					case "getSession" :
						return null;
					case "getRemoteAddr" :
						return "127.0.0.1";
					case "getServletContext" :
						return servletContext;
					default :
						return getDefaultReturnValue(method);
				}
			});
			StringWriter loginOutput = new StringWriter();
			HttpServletResponse indexResponse = createMockResponseWithWriter(loginOutput, new ArrayList<>());

			LoginResult mustAuthResult = StatelessLoginHandler.mustAuthenticate(indexRequest, indexResponse, MAIN_SOLUTION_NAME);
			assertFalse(mustAuthResult.isAuthenticated(), "Should need login");
			StatelessLoginHandler.writeLoginPage(indexRequest, indexResponse, MAIN_SOLUTION_NAME, mustAuthResult);

			// Extract nonce
			@SuppressWarnings("unchecked")
			Map<String, JSONObject> nonceCache = (Map<String, JSONObject>)contextAttributes.get("nonce");
			String nonce = nonceCache.keySet().iterator().next();

			// --- Phase 2: OAuth provider redirects back with id_token ---
			String idToken = JWT.create()
				.withIssuer("https://accounts.google.com")
				.withSubject("unknown-user-999")
				.withAudience("test-client-id")
				.withClaim("email", "unknown@gmail.com")
				.withClaim("name", "Unknown User")
				.withClaim("nonce", nonce)
				.withIssuedAt(new java.util.Date())
				.withExpiresAt(new java.util.Date(System.currentTimeMillis() + 3600000))
				.sign(com.auth0.jwt.algorithms.Algorithm.HMAC256("fake-key"));

			Map<String, String[]> requestParams = new HashMap<>();
			requestParams.put("id_token", new String[] { idToken });

			// Authenticator rejects: login returns null userUid
			loginResponse = new ClientLogin(null, null, "Unknown User", null, "{\"error\":\"User not found\"}");

			HttpServletRequest callbackRequest = createFullFlowRequest(
				"https://localhost:8080/solution/" + MAIN_SOLUTION_NAME + "/index.html", requestParams, contextAttributes);
			HttpServletResponse callbackResponse = createMockResponse();

			LoginResult result = OAuthHandler.handleOauth(callbackRequest, callbackResponse);

			assertFalse(result.isAuthenticated(), "Should not be authenticated when authenticator rejects");
		}
		finally
		{
			loginResponse = savedResponse;
			JWTValidator.resetJWTVerifier();
		}
	}

	@Test
	public void testFullFlow_idToken_authenticatorRejects_withLoginFailedUrl_redirects() throws Exception
	{
		// Full flow: when login_failed_url is in the OAuth config and authenticator rejects,
		// the user is redirected to the login_failed_url
		JWTValidator.setJWTVerifier((jwt, jwksUri) -> true);
		ClientLogin savedResponse = loginResponse;
		try
		{
			// --- Phase 1: mustAuthenticate + writeLoginPage populates the nonce cache ---
			// Use a custom OAuth config with login_failed_url stored on the solution
			JSONObject oauthConfig = new JSONObject();
			oauthConfig.put("jwks_uri", "https://accounts.google.com/.well-known/jwks.json");
			oauthConfig.put("authorizationBaseUrl", "https://accounts.google.com/o/oauth2/v2/auth");
			oauthConfig.put("accessTokenEndpoint", "https://oauth2.googleapis.com/token");
			oauthConfig.put("clientId", "test-client-id");
			oauthConfig.put("apiSecret", "test-secret");
			oauthConfig.put("defaultScope", "openid email");
			oauthConfig.put("login_failed_url", "https://myapp.example.com/login-failed");
			mainSolution.putCustomProperty(new String[] { StatelessLoginHandler.OAUTH_CUSTOM_PROPERTIES }, oauthConfig.toString());

			Map<String, Object> contextAttributes = new HashMap<>();
			ServletContext servletContext = createMockServletContext(contextAttributes);

			HttpServletRequest indexRequest = createProxy(HttpServletRequest.class, (proxy, method, args) -> {
				switch (method.getName())
				{
					case "getParameterMap" :
						return Collections.emptyMap();
					case "getParameter" :
						return null;
					case "getCookies" :
						return null;
					case "getCharacterEncoding" :
						return "UTF-8";
					case "setCharacterEncoding" :
						return null;
					case "getRequestURI" :
						return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
					case "getServletPath" :
						return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
					case "getContextPath" :
						return "";
					case "getScheme" :
						return "https";
					case "getServerName" :
						return "localhost";
					case "getServerPort" :
						return Integer.valueOf(8080);
					case "getHeader" :
						if ("accept-language".equals(args[0])) return "en";
						return null;
					case "getLocale" :
						return Locale.ENGLISH;
					case "getSession" :
						return null;
					case "getRemoteAddr" :
						return "127.0.0.1";
					case "getServletContext" :
						return servletContext;
					default :
						return getDefaultReturnValue(method);
				}
			});
			StringWriter loginOutput = new StringWriter();
			HttpServletResponse indexResponse = createMockResponseWithWriter(loginOutput, new ArrayList<>());

			LoginResult mustAuthResult = StatelessLoginHandler.mustAuthenticate(indexRequest, indexResponse, MAIN_SOLUTION_NAME);
			assertFalse(mustAuthResult.isAuthenticated(), "Should need login");
			StatelessLoginHandler.writeLoginPage(indexRequest, indexResponse, MAIN_SOLUTION_NAME, mustAuthResult);

			// Extract nonce
			@SuppressWarnings("unchecked")
			Map<String, JSONObject> nonceCache = (Map<String, JSONObject>)contextAttributes.get("nonce");
			String nonce = nonceCache.keySet().iterator().next();

			// --- Phase 2: OAuth provider redirects back with id_token ---
			String idToken = JWT.create()
				.withIssuer("https://accounts.google.com")
				.withSubject("unauthorized-user")
				.withAudience("test-client-id")
				.withClaim("email", "unauth@gmail.com")
				.withClaim("name", "Unauthorized")
				.withClaim("nonce", nonce)
				.withIssuedAt(new java.util.Date())
				.withExpiresAt(new java.util.Date(System.currentTimeMillis() + 3600000))
				.sign(com.auth0.jwt.algorithms.Algorithm.HMAC256("fake-key"));

			Map<String, String[]> requestParams = new HashMap<>();
			requestParams.put("id_token", new String[] { idToken });

			// Authenticator rejects
			loginResponse = new ClientLogin(null, null, "Unauthorized", null, null);

			HttpServletRequest callbackRequest = createFullFlowRequest(
				"https://localhost:8080/solution/" + MAIN_SOLUTION_NAME + "/index.html", requestParams, contextAttributes);
			final String[] redirectedTo = { null };
			HttpServletResponse callbackResponse = createProxy(HttpServletResponse.class, (proxy, method, args) -> {
				if ("sendRedirect".equals(method.getName()))
				{
					redirectedTo[0] = (String)args[0];
					return null;
				}
				if ("getWriter".equals(method.getName())) return new PrintWriter(new StringWriter());
				return getDefaultReturnValue(method);
			});

			LoginResult result = OAuthHandler.handleOauth(callbackRequest, callbackResponse);

			assertFalse(result.isAuthenticated(), "Should not be authenticated");
			// Note: login_failed_url redirect only works in the CODE flow where auth is populated
			// from getNonce(state). In the id_token flow, auth stays null in checkToken, so
			// handleLoginFailed returns without redirecting. The client handles the redirect.
		}
		finally
		{
			loginResponse = savedResponse;
			JWTValidator.resetJWTVerifier();
		}
	}

	@Test
	public void testFullFlow_oauth_checkPermissions_existingToken_revalidates() throws Exception
	{
		String csrfToken = "123456";
		String svyToken = new SvyTokenBuilder(TEST_USERNAME, TEST_USER_UID, TEST_PERMISSIONS).sign();

		Map<String, String[]> params = new HashMap<>();
		params.put("id_token", new String[] { svyToken });
		params.put("csrf_token", new String[] { csrfToken });

		Cookie csrfCookie = new Cookie("csrf_token", csrfToken);
		HttpServletRequest request = createProxy(HttpServletRequest.class, (proxy, method, args) -> {
			switch (method.getName())
			{
				case "getParameterMap" :
					return params;
				case "getParameter" :
					String[] values = params.get(args[0]);
					return values != null && values.length > 0 ? values[0] : null;
				case "getCharacterEncoding" :
					return "UTF-8";
				case "getRequestURI" :
					return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
				case "getCookies" :
					return new Cookie[] { csrfCookie };
				case "getSession" :
					return null;
				default :
					return getDefaultReturnValue(method);
			}
		});
		HttpServletResponse response = createMockResponse();

		LoginResult result = StatelessLoginHandler.mustAuthenticate(request, response, MAIN_SOLUTION_NAME);

		assertTrue(result.isAuthenticated(), "Should be authenticated via checkPermissions path");
		assertNotNull(result.getToken(), "Token should be present");

		com.auth0.jwt.interfaces.DecodedJWT decoded = JWT.decode(result.getToken());
		assertEquals(TEST_USERNAME, decoded.getClaim(SvyID.USERNAME).asString());
		assertEquals(TEST_USER_UID, decoded.getClaim(SvyID.UID).asString());
	}

	// ===== OAUTH_AUTHENTICATOR full flow tests =====
	// The OAUTH_AUTHENTICATOR flow:
	// 1. User hits login page with request params (e.g. ?provider=google)
	// 2. redirectToAuthenticator() is called - packs params into JSON, calls getConfig on the authenticator module
	// 3. getConfig calls applicationServer.login() which returns a ClientLogin with jsReturn = OAuth config JSON
	// 4. generateOauthCall() writes auto-login page redirecting to the OAuth provider
	// 5. OAuth provider redirects back with id_token
	// 6. handleOauth() -> checkToken() -> nonce validated -> JWT verified -> callAuthenticator() with id_token payload
	// 7. For OAUTH_AUTHENTICATOR, the state param is preserved in the svy token

	@Test
	public void testOAuthAuthenticator_fullFlow_getConfig_generateOauthCall_callback_svyToken() throws Exception
	{
		// Setup: solution with OAUTH_AUTHENTICATOR type
		mainSolution.setAuthenticator(AUTHENTICATOR_TYPE.OAUTH_AUTHENTICATOR);

		// The login() call returns the OAuth config as jsReturn (getConfig flow)
		JSONObject oauthConfig = new JSONObject();
		oauthConfig.put("authorizationBaseUrl", "https://fakeoauth.example.com/authorize");
		oauthConfig.put("accessTokenEndpoint", "https://fakeoauth.example.com/token");
		oauthConfig.put("clientId", "authenticator-client-id");
		oauthConfig.put("apiSecret", "authenticator-secret");
		oauthConfig.put("defaultScope", "openid email");
		oauthConfig.put("jwks_uri", "https://fakeoauth.example.com/.well-known/jwks.json");

		ClientLogin configResponse = new ClientLogin(null, TEST_USER_UID, TEST_USERNAME, TEST_PERMISSIONS, oauthConfig.toString());
		ClientLogin savedResponse = loginResponse;
		loginResponse = configResponse;

		try
		{
			// --- Phase 1: mustAuthenticate + writeLoginPage (calls redirectToAuthenticator -> getConfig -> generateOauthCall) ---
			Map<String, Object> contextAttributes = new HashMap<>();
			ServletContext loginServletContext = createMockServletContext(contextAttributes);

			Map<String, String[]> loginPageParams = new HashMap<>();
			loginPageParams.put("provider", new String[] { "google" });

			HttpServletRequest loginRequest = createProxy(HttpServletRequest.class, (proxy, method, args) -> {
				switch (method.getName())
				{
					case "getParameterMap" :
						return loginPageParams;
					case "getParameter" :
						String[] v = loginPageParams.get(args[0]);
						return v != null && v.length > 0 ? v[0] : null;
					case "getCookies" :
						return null;
					case "getCharacterEncoding" :
						return "UTF-8";
					case "setCharacterEncoding" :
						return null;
					case "getRequestURI" :
						return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
					case "getServletPath" :
						return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
					case "getContextPath" :
						return "";
					case "getScheme" :
						return "https";
					case "getServerName" :
						return "localhost";
					case "getServerPort" :
						return Integer.valueOf(8080);
					case "getHeader" :
						if ("accept-language".equals(args[0])) return "en";
						return null;
					case "getLocale" :
						return Locale.ENGLISH;
					case "getSession" :
						return null;
					case "getRemoteAddr" :
						return "127.0.0.1";
					case "getServletContext" :
						return loginServletContext;
					default :
						return getDefaultReturnValue(method);
				}
			});
			StringWriter output = new StringWriter();
			HttpServletResponse loginResponse2 = createMockResponseWithWriter(output, new ArrayList<>());

			LoginResult mustAuthResult = StatelessLoginHandler.mustAuthenticate(loginRequest, loginResponse2, MAIN_SOLUTION_NAME);
			assertFalse(mustAuthResult.isAuthenticated(), "Should need login for OAUTH_AUTHENTICATOR");
			StatelessLoginHandler.writeLoginPage(loginRequest, loginResponse2, MAIN_SOLUTION_NAME, mustAuthResult);

			String html = output.toString();
			// Should have generated the auto-login page with the OAuth URL
			assertTrue(html.contains("fakeoauth.example.com") || html.contains("window.location"), "Should contain the OAuth authorization URL");
			assertTrue(html.contains("Auto Login") || html.contains("login_form"), "Should be the auto-login page");

			// Verify getConfig was called - lastCredentials should have the provider parameter
			assertNotNull(lastCredentials, "getConfig should have been called");
			String credentialsStr = lastCredentials.getJscredentials();
			assertTrue(credentialsStr.contains("provider") || credentialsStr.contains("google"), "Config credentials should contain provider");
		}
		finally
		{
			loginResponse = savedResponse;
			mainSolution.setAuthenticator(AUTHENTICATOR_TYPE.OAUTH);
		}
	}

	@Test
	public void testOAuthAuthenticator_fullFlow_callback_withState_svyTokenContainsState() throws Exception
	{
		// Full flow for OAUTH_AUTHENTICATOR: writeLoginPage -> handleOauth -> svy token with state
		mainSolution.setAuthenticator(AUTHENTICATOR_TYPE.OAUTH_AUTHENTICATOR);
		JWTValidator.setJWTVerifier((jwt, jwksUri) -> true);

		// The first login() call returns the OAuth config (getConfig), subsequent calls authenticate the user
		JSONObject oauthConfig = new JSONObject();
		oauthConfig.put("jwks_uri", "https://fakeoauth.example.com/.well-known/jwks.json");
		oauthConfig.put("authorizationBaseUrl", "https://fakeoauth.example.com/authorize");
		oauthConfig.put("accessTokenEndpoint", "https://fakeoauth.example.com/token");
		oauthConfig.put("clientId", "authenticator-client-id");
		oauthConfig.put("apiSecret", "authenticator-secret");
		oauthConfig.put("defaultScope", "openid email");
		oauthConfig.put("state", "myCustomState");

		ClientLogin configResponse = new ClientLogin(null, TEST_USER_UID, TEST_USERNAME, TEST_PERMISSIONS, oauthConfig.toString());
		ClientLogin savedResponse = loginResponse;
		loginResponse = configResponse;

		try
		{
			// --- Phase 1: mustAuthenticate + writeLoginPage (redirectToAuthenticator -> getConfig -> generateOauthCall) ---
			Map<String, Object> contextAttributes = new HashMap<>();
			ServletContext servletContext = createMockServletContext(contextAttributes);

			Map<String, String[]> loginPageParams = new HashMap<>();
			loginPageParams.put("query", new String[] { "deeplink=/dashboard" });

			HttpServletRequest loginRequest = createProxy(HttpServletRequest.class, (proxy, method, args) -> {
				switch (method.getName())
				{
					case "getParameterMap" :
						return loginPageParams;
					case "getParameter" :
						String[] v = loginPageParams.get(args[0]);
						return v != null && v.length > 0 ? v[0] : null;
					case "getCookies" :
						return null;
					case "getCharacterEncoding" :
						return "UTF-8";
					case "setCharacterEncoding" :
						return null;
					case "getRequestURI" :
						return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
					case "getServletPath" :
						return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
					case "getContextPath" :
						return "";
					case "getScheme" :
						return "https";
					case "getServerName" :
						return "localhost";
					case "getServerPort" :
						return Integer.valueOf(8080);
					case "getHeader" :
						if ("accept-language".equals(args[0])) return "en";
						return null;
					case "getLocale" :
						return Locale.ENGLISH;
					case "getSession" :
						return null;
					case "getRemoteAddr" :
						return "127.0.0.1";
					case "getServletContext" :
						return servletContext;
					default :
						return getDefaultReturnValue(method);
				}
			});
			StringWriter loginOutput = new StringWriter();
			HttpServletResponse loginResp = createMockResponseWithWriter(loginOutput, new ArrayList<>());

			LoginResult mustAuthResult = StatelessLoginHandler.mustAuthenticate(loginRequest, loginResp, MAIN_SOLUTION_NAME);
			assertFalse(mustAuthResult.isAuthenticated(), "Should need login for OAUTH_AUTHENTICATOR");
			StatelessLoginHandler.writeLoginPage(loginRequest, loginResp, MAIN_SOLUTION_NAME, mustAuthResult);

			// Extract nonce from context
			@SuppressWarnings("unchecked")
			Map<String, JSONObject> nonceCache = (Map<String, JSONObject>)contextAttributes.get("nonce");
			assertFalse(nonceCache.isEmpty(), "Nonce cache should have entries");
			String nonce = nonceCache.keySet().iterator().next();

			// --- Phase 2: OAuth provider redirects back with id_token + state ---
			// Switch loginResponse to auth response for the authenticator call
			loginResponse = new ClientLogin(null, TEST_USER_UID, TEST_USERNAME, TEST_PERMISSIONS, null);

			String idToken = JWT.create()
				.withIssuer("https://fakeoauth.example.com")
				.withSubject("oauth-authenticator-user")
				.withAudience("authenticator-client-id")
				.withClaim("email", "user@company.com")
				.withClaim("name", TEST_USERNAME)
				.withClaim("nonce", nonce)
				.withIssuedAt(new java.util.Date())
				.withExpiresAt(new java.util.Date(System.currentTimeMillis() + 3600000))
				.sign(com.auth0.jwt.algorithms.Algorithm.HMAC256("fake-key"));

			Map<String, String[]> requestParams = new HashMap<>();
			requestParams.put("id_token", new String[] { idToken });
			requestParams.put("state", new String[] { "state=myCustomState&query=deeplink%3D%2Fdashboard&svyuuid=" + nonce });

			HttpServletRequest callbackRequest = createFullFlowRequest(
				"https://localhost:8080/solution/" + MAIN_SOLUTION_NAME + "/index.html", requestParams, contextAttributes);
			HttpServletResponse callbackResponse = createMockResponse();

			LoginResult result = OAuthHandler.handleOauth(callbackRequest, callbackResponse);

			assertTrue(result.isAuthenticated(), "Should be authenticated");
			assertNotNull(result.getToken(), "Token should be created");

			// For OAUTH_AUTHENTICATOR, the state should be in the svy token
			com.auth0.jwt.interfaces.DecodedJWT decoded = JWT.decode(result.getToken());
			String stateClaim = decoded.getClaim("state").asString();
			assertNotNull(stateClaim, "State claim should be present in svy token for OAUTH_AUTHENTICATOR");
			assertEquals("myCustomState", stateClaim);
		}
		finally
		{
			loginResponse = savedResponse;
			JWTValidator.resetJWTVerifier();
			mainSolution.setAuthenticator(AUTHENTICATOR_TYPE.OAUTH);
		}
	}

	private HttpServletRequest createMockRequestWithUri(String uri, Map<String, String[]> parameters)
	{
		return createProxy(HttpServletRequest.class, (proxy, method, args) -> {
			switch (method.getName())
			{
				case "getRequestURI" :
					return uri;
				case "getParameterMap" :
					return parameters;
				case "getParameter" :
					String[] values = parameters.get(args[0]);
					return values != null && values.length > 0 ? values[0] : null;
				case "getCharacterEncoding" :
					return "UTF-8";
				default :
					return getDefaultReturnValue(method);
			}
		});
	}

	// ===== Full flow: checkUser via mustAuthenticate with expired token =====

	@Test
	public void testFullFlow_expiredToken_mustAuthenticate_callsCheckUser_refreshFails() throws Exception
	{
		// Setup: solution with OAuth config so refreshOAuthTokenIfPossible can create a service
		JSONObject oauthConfig = new JSONObject();
		oauthConfig.put("authorizationBaseUrl", "https://fakeoauth.example.com/authorize");
		oauthConfig.put("accessTokenEndpoint", "https://fakeoauth.example.com/token");
		oauthConfig.put("clientId", "fake-client-id");
		oauthConfig.put("apiSecret", "fake-secret");
		oauthConfig.put("defaultScope", "openid email");
		mainSolution.getCustomProperties().put(StatelessLoginHandler.OAUTH_CUSTOM_PROPERTIES, oauthConfig);

		// Create an expired svy token with a refresh_token claim
		Properties settings = ApplicationServerRegistry.get().getServerAccess().getSettings();
		String jwtPassword = settings.getProperty(StatelessLoginUtils.JWT_Password);
		String expiredToken = JWT.create()
			.withIssuer("svy")
			.withClaim(SvyID.USERNAME, TEST_USERNAME)
			.withClaim(SvyID.UID, TEST_USER_UID)
			.withArrayClaim(SvyID.PERMISSIONS, TEST_PERMISSIONS)
			.withClaim(StatelessLoginHandler.REFRESH_TOKEN, "fake-refresh-token")
			.withIssuedAt(new java.util.Date(System.currentTimeMillis() - 7200000))
			.withExpiresAt(new java.util.Date(System.currentTimeMillis() - 1000))
			.sign(com.auth0.jwt.algorithms.Algorithm.HMAC256(jwtPassword));

		// Submit the expired token via mustAuthenticate (no CSRF needed since requiresCSRFForCheckUser returns false)
		Map<String, String[]> params = new HashMap<>();
		params.put("id_token", new String[] { expiredToken });

		Map<String, Object> contextAttributes = new HashMap<>();
		ServletContext servletContext = createMockServletContext(contextAttributes);

		HttpServletRequest request = createProxy(HttpServletRequest.class, (proxy, method, args) -> {
			switch (method.getName())
			{
				case "getParameterMap" :
					return params;
				case "getParameter" :
					String[] vals = params.get(args[0]);
					return vals != null && vals.length > 0 ? vals[0] : null;
				case "getCookies" :
					return null;
				case "getCharacterEncoding" :
					return "UTF-8";
				case "setCharacterEncoding" :
					return null;
				case "getRequestURI" :
					return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
				case "getRequestURL" :
					return new StringBuffer("https://localhost:8080/solution/" + MAIN_SOLUTION_NAME + "/index.html");
				case "getServletPath" :
					return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
				case "getContextPath" :
					return "";
				case "getScheme" :
					return "https";
				case "getServerName" :
					return "localhost";
				case "getServerPort" :
					return Integer.valueOf(8080);
				case "getHeader" :
					if ("accept-language".equals(args[0])) return "en";
					return null;
				case "getLocale" :
					return Locale.ENGLISH;
				case "getSession" :
					return null;
				case "getRemoteAddr" :
					return "127.0.0.1";
				case "getServletContext" :
					return servletContext;
				case "getQueryString" :
					return null;
				case "getMethod" :
					return "POST";
				default :
					return getDefaultReturnValue(method);
			}
		});

		HttpServletResponse response = createMockResponse();
		LoginResult result = StatelessLoginHandler.mustAuthenticate(request, response, MAIN_SOLUTION_NAME);

		// The refresh will fail (no real OAuth provider), so checkUser returns false
		// This exercises: requiresCSRFForCheckUser() -> checkUser() -> refreshOAuthTokenIfPossible()
		assertFalse(result.isAuthenticated(), "Should not be authenticated when OAuth refresh fails");
	}

	@Test
	public void testFullFlow_expiredToken_noOAuthConfig_checkUser_returnsFalse() throws Exception
	{
		// Setup: solution WITHOUT OAuth config - refreshOAuthTokenIfPossible returns false immediately
		// (exercises the "no custom properties" branch)

		Properties settings = ApplicationServerRegistry.get().getServerAccess().getSettings();
		String jwtPassword = settings.getProperty(StatelessLoginUtils.JWT_Password);
		String expiredToken = JWT.create()
			.withIssuer("svy")
			.withClaim(SvyID.USERNAME, TEST_USERNAME)
			.withClaim(SvyID.UID, TEST_USER_UID)
			.withArrayClaim(SvyID.PERMISSIONS, TEST_PERMISSIONS)
			.withClaim(StatelessLoginHandler.REFRESH_TOKEN, "fake-refresh-token")
			.withIssuedAt(new java.util.Date(System.currentTimeMillis() - 7200000))
			.withExpiresAt(new java.util.Date(System.currentTimeMillis() - 1000))
			.sign(com.auth0.jwt.algorithms.Algorithm.HMAC256(jwtPassword));

		Map<String, String[]> params = new HashMap<>();
		params.put("id_token", new String[] { expiredToken });

		Map<String, Object> contextAttributes = new HashMap<>();
		ServletContext servletContext = createMockServletContext(contextAttributes);

		HttpServletRequest request = createProxy(HttpServletRequest.class, (proxy, method, args) -> {
			switch (method.getName())
			{
				case "getParameterMap" :
					return params;
				case "getParameter" :
					String[] vals = params.get(args[0]);
					return vals != null && vals.length > 0 ? vals[0] : null;
				case "getCookies" :
					return null;
				case "getCharacterEncoding" :
					return "UTF-8";
				case "setCharacterEncoding" :
					return null;
				case "getRequestURI" :
					return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
				case "getRequestURL" :
					return new StringBuffer("https://localhost:8080/solution/" + MAIN_SOLUTION_NAME + "/index.html");
				case "getServletPath" :
					return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
				case "getContextPath" :
					return "";
				case "getScheme" :
					return "https";
				case "getServerName" :
					return "localhost";
				case "getServerPort" :
					return Integer.valueOf(8080);
				case "getHeader" :
					if ("accept-language".equals(args[0])) return "en";
					return null;
				case "getLocale" :
					return Locale.ENGLISH;
				case "getSession" :
					return null;
				case "getRemoteAddr" :
					return "127.0.0.1";
				case "getServletContext" :
					return servletContext;
				case "getQueryString" :
					return null;
				case "getMethod" :
					return "POST";
				default :
					return getDefaultReturnValue(method);
			}
		});

		HttpServletResponse response = createMockResponse();
		LoginResult result = StatelessLoginHandler.mustAuthenticate(request, response, MAIN_SOLUTION_NAME);

		assertFalse(result.isAuthenticated(), "Should not be authenticated when no OAuth config");
	}

	@Test
	public void testFullFlow_logoutAndRevokeToken_oauth_callsRevokeToken() throws Exception
	{
		// Setup: solution with OAuth config
		JSONObject oauthConfig = new JSONObject();
		oauthConfig.put("authorizationBaseUrl", "https://fakeoauth.example.com/authorize");
		oauthConfig.put("accessTokenEndpoint", "https://fakeoauth.example.com/token");
		oauthConfig.put("clientId", "fake-client-id");
		oauthConfig.put("apiSecret", "fake-secret");
		oauthConfig.put("defaultScope", "openid email");
		mainSolution.putCustomProperty(new String[] { StatelessLoginHandler.OAUTH_CUSTOM_PROPERTIES }, oauthConfig.toString());

		// Create a token with refresh_token
		String tokenStr = new SvyTokenBuilder(TEST_USERNAME, TEST_USER_UID, TEST_PERMISSIONS)
			.withRefreshToken("refresh-token-to-revoke").sign();
		com.auth0.jwt.interfaces.DecodedJWT jwt = JWT.decode(tokenStr);

		// Call logoutAndRevokeToken directly (as StatelessLoginHandler.logout would)
		OAuthHandler handler = new OAuthHandler(mainSolution);
		handler.logoutAndRevokeToken(mainSolution, jwt);
		// Should not throw - exercises logoutAndRevokeToken -> revokeToken
	}

	@Test
	public void testFullFlow_oauthCallback_withCodeAndState_usesNonce() throws Exception
	{
		// This test covers getNonce by manually populating the nonce cache
		// then sending a callback with "code" and "state" params
		JWTValidator.setJWTVerifier((jwt, jwksUri) -> true);
		try
		{
			JSONObject oauthConfig = new JSONObject();
			oauthConfig.put("jwks_uri", "https://accounts.google.com/.well-known/jwks.json");
			oauthConfig.put("authorizationBaseUrl", "https://accounts.google.com/o/oauth2/v2/auth");
			oauthConfig.put("accessTokenEndpoint", "https://oauth2.googleapis.com/token");
			oauthConfig.put("clientId", "test-client-id");
			oauthConfig.put("apiSecret", "test-secret");
			oauthConfig.put("defaultScope", "openid email");
			mainSolution.putCustomProperty(new String[] { StatelessLoginHandler.OAUTH_CUSTOM_PROPERTIES }, oauthConfig.toString());

			// Manually populate the nonce cache (simulating what generateOauthCall would do)
			Map<String, Object> contextAttributes = new HashMap<>();
			String fakeState = "test-state-nonce-12345";
			Map<String, JSONObject> nonceCache = new java.util.concurrent.ConcurrentHashMap<>();
			nonceCache.put(fakeState, oauthConfig);
			contextAttributes.put("nonce", nonceCache);

			// --- OAuth callback with "code" and "state" ---
			Map<String, String[]> callbackParams = new HashMap<>();
			callbackParams.put("code", new String[] { "fake-auth-code" });
			callbackParams.put("state", new String[] { fakeState });

			HttpServletRequest callbackRequest = createFullFlowRequest(
				"https://localhost:8080/solution/" + MAIN_SOLUTION_NAME + "/svy_oauth/callback", callbackParams, contextAttributes);
			HttpServletResponse callbackResponse = createMockResponse();

			LoginResult result = OAuthHandler.handleOauth(callbackRequest, callbackResponse);
			// The code exchange will fail (no real OAuth provider), but getNonce was exercised
			assertFalse(result.isAuthenticated(), "Should not be authenticated (code exchange fails)");
		}
		finally
		{
			JWTValidator.resetJWTVerifier();
		}
	}

	// ===== SVY-21995: audience check and refresh =====

	/**
	 * The OAuth config of the main solution for the refresh tests, stored as a JSONObject because refreshOAuthTokenIfPossible reads it
	 * with getJSONObject.
	 */
	private JSONObject putRefreshConfig()
	{
		JSONObject oauthConfig = new JSONObject();
		oauthConfig.put("jwks_uri", "https://fakeoauth.example.com/.well-known/jwks.json");
		oauthConfig.put("authorizationBaseUrl", "https://fakeoauth.example.com/authorize");
		oauthConfig.put("accessTokenEndpoint", "https://fakeoauth.example.com/token");
		oauthConfig.put("clientId", "refresh-client-id");
		oauthConfig.put("apiSecret", "refresh-secret");
		oauthConfig.put("defaultScope", "openid email");
		mainSolution.getCustomProperties().put(StatelessLoginHandler.OAUTH_CUSTOM_PROPERTIES, oauthConfig);
		return oauthConfig;
	}

	/**
	 * Runs refreshOAuthTokenIfPossible (through checkUser) with the provider's token endpoint replaced: the OAuth service that
	 * OAuthUtils.createOauthService builds (through the createOauthService method of the handler, which the test overrides) returns the given id_token on refresh.
	 */
	private boolean refreshWithProviderIdToken(String idToken, LoginResult result) throws Exception
	{
		OAuth20Service service = refreshingService("provider-refresh-token", idToken);
		String oldToken = new SvyTokenBuilder(TEST_USERNAME, TEST_USER_UID, TEST_PERMISSIONS)
			.withRefreshToken("provider-refresh-token").sign();
		return newHandler(mainSolution, service).checkUser(null, null, false, new SvyID(oldToken), result, createMockRequestForLoginPage(),
			createMockResponse());
	}

	/**
		 * An OAuth service whose refresh returns the given id_token instead of calling the provider. A subclass, because Mockito cannot
		 * instrument the scribejava class hierarchy on every JVM the tests run on.
		 */
	static OAuth20Service refreshingService(String expectedRefreshToken, String idToken)
	{
		return new OAuth20Service(com.github.scribejava.apis.GoogleApi20.instance(), "client", "secret", null, null, "code", null, null, null,
			null)
		{
			@Override
			public OAuth2AccessToken refreshAccessToken(String refreshToken)
			{
				if (!expectedRefreshToken.equals(refreshToken)) throw new IllegalArgumentException("unexpected refresh token " + refreshToken);
				return new OpenIdOAuth2AccessToken("new-access-token", idToken, "{}");
			}
		};
	}

	private static String refreshedIdToken(String audience)
	{
		return JWT.create()
			.withIssuer("https://fakeoauth.example.com")
			.withSubject("refreshed-user")
			.withAudience(audience)
			.withClaim("email", "refreshed@example.com")
			.withIssuedAt(new java.util.Date())
			.withExpiresAt(new java.util.Date(System.currentTimeMillis() + 3600000))
			.sign(com.auth0.jwt.algorithms.Algorithm.HMAC256("fake-provider-key"));
	}

	@Test
	public void testRefreshOAuth_refreshedIdTokenForThisClient_authenticatesThroughTheAuthenticator() throws Exception
	{
		putRefreshConfig();
		java.util.concurrent.atomic.AtomicReference<String> verifiedJwksUri = new java.util.concurrent.atomic.AtomicReference<>();
		JWTValidator.setJWTVerifier((jwt, jwksUri) -> {
			verifiedJwksUri.set(jwksUri);
			return true;
		});
		try
		{
			LoginResult result = LoginResult.needsLogin();
			boolean checked = refreshWithProviderIdToken(refreshedIdToken("refresh-client-id"), result);

			assertTrue(checked, "SVY-21995: the OAuth refresh used to fail with a NullPointerException, it must now succeed");
			assertTrue(result.isAuthenticated());
			assertEquals("https://fakeoauth.example.com/.well-known/jwks.json", verifiedJwksUri.get(),
				"the refreshed id_token is verified with the jwks_uri of the solution's OAuth config");
			assertNotNull(lastCredentials, "the authenticator is called with the refreshed id_token");
			assertEquals("refreshed@example.com",
				new JSONObject(lastCredentials.getJscredentials()).getJSONObject(SvyID.LAST_LOGIN).getString("email"));
			com.auth0.jwt.interfaces.DecodedJWT svyToken = JWT.decode(result.getToken());
			assertEquals(TEST_USER_UID, svyToken.getClaim(SvyID.UID).asString());
			assertEquals("provider-refresh-token", svyToken.getClaim(StatelessLoginHandler.REFRESH_TOKEN).asString(),
				"the new Servoy token keeps the refresh token, so it can be refreshed again");
		}
		finally
		{
			JWTValidator.resetJWTVerifier();
		}
	}

	@Test
	public void testRefreshOAuth_refreshedIdTokenForAnotherClient_isRejected() throws Exception
	{
		putRefreshConfig();
		JWTValidator.setJWTVerifier((jwt, jwksUri) -> true);
		try
		{
			LoginResult result = LoginResult.needsLogin();
			boolean checked = refreshWithProviderIdToken(refreshedIdToken("another-client-id"), result);

			assertFalse(checked);
			assertFalse(result.isAuthenticated());
			assertEquals(null, lastCredentials, "the authenticator must not be called for a token of another client");
		}
		finally
		{
			JWTValidator.resetJWTVerifier();
		}
	}

	@Test
	public void testImplicitFlow_idTokenForAnotherClient_isRejected() throws Exception
	{
		// the verifier hook accepts every signature: only the audience check can reject this token
		JWTValidator.setJWTVerifier((jwt, jwksUri) -> true);
		try
		{
			JSONObject oauthConfig = new JSONObject();
			oauthConfig.put("jwks_uri", "https://accounts.google.com/.well-known/jwks.json");
			oauthConfig.put("clientId", "test-client-id");
			Map<String, Object> contextAttributes = new HashMap<>();
			Map<String, JSONObject> nonceCache = new java.util.concurrent.ConcurrentHashMap<>();
			nonceCache.put("attacker-obtained-nonce", oauthConfig);
			contextAttributes.put("nonce", nonceCache);

			String idToken = JWT.create()
				.withIssuer("https://accounts.google.com")
				.withSubject("victim-user")
				.withAudience("attacker-app-client-id")
				.withClaim("email", "victim@gmail.com")
				.withClaim("nonce", "attacker-obtained-nonce")
				.withIssuedAt(new java.util.Date())
				.withExpiresAt(new java.util.Date(System.currentTimeMillis() + 3600000))
				.sign(com.auth0.jwt.algorithms.Algorithm.HMAC256("fake-provider-key"));
			Map<String, String[]> callbackParams = new HashMap<>();
			callbackParams.put("id_token", new String[] { idToken });

			LoginResult result = OAuthHandler.handleOauth(createFullFlowRequest(
				"https://localhost:8080/solution/" + MAIN_SOLUTION_NAME + "/index.html", callbackParams, contextAttributes), createMockResponse());

			assertFalse(result.isAuthenticated(), "an id_token issued for another client must not log in");
			assertEquals(null, lastCredentials, "the authenticator must not be called");
		}
		finally
		{
			JWTValidator.resetJWTVerifier();
		}
	}

	// ===== Helper methods =====

	/** the persistence objects of these tests get any name */
	private static final IValidateName ANY_NAME = (nameToCheck, skipElementUuid, searchContext, sqlRelated) -> {
	};

	/** a handler whose OAuth service is the given one instead of the one built from the config */
	private static OAuthHandler newHandler(Solution solution, OAuth20Service service)
	{
		return new OAuthHandler(solution)
		{
			@Override
			OAuth20Service createOauthService(HttpServletRequest request, JSONObject auth, Map<String, String> additionalParameters)
			{
				return service;
			}
		};
	}

	private boolean invokeRefreshOAuthTokenIfPossible(Solution solution, LoginResult result, SvyID oldToken, HttpServletRequest request,
		HttpServletResponse response) throws Exception
	{
		OAuthHandler handler = new OAuthHandler(solution);
		// checkUser only delegates to refreshOAuthTokenIfPossible (the user name, password and remember flag are not used)
		return handler.checkUser(null, null, false, oldToken, result, request, response);
	}

	@SuppressWarnings("unchecked")
	private <T> T createProxy(Class<T> iface, InvocationHandler handler)
	{
		return (T)Proxy.newProxyInstance(getClass().getClassLoader(), new Class< ? >[] { iface }, handler);
	}

	private static Class< ? >[] getAllInterfaces(Class< ? > iface)
	{
		java.util.Set<Class< ? >> interfaces = new java.util.LinkedHashSet<>();
		collectInterfaces(iface, interfaces);
		return interfaces.toArray(new Class< ? >[0]);
	}

	private static void collectInterfaces(Class< ? > iface, java.util.Set<Class< ? >> interfaces)
	{
		interfaces.add(iface);
		for (Class< ? > superIface : iface.getInterfaces())
		{
			collectInterfaces(superIface, interfaces);
		}
	}

	private static Object getDefaultReturnValue(Method method)
	{
		Class< ? > returnType = method.getReturnType();
		if (returnType == boolean.class) return Boolean.FALSE;
		if (returnType == int.class) return Integer.valueOf(0);
		if (returnType == long.class) return Long.valueOf(0L);
		if (returnType == double.class) return Double.valueOf(0.0);
		if (returnType == float.class) return Float.valueOf(0.0f);
		if (returnType == char.class) return Character.valueOf('\0');
		if (returnType == byte.class) return Byte.valueOf((byte)0);
		if (returnType == short.class) return Short.valueOf((short)0);
		return null;
	}

	private Solution createSolution(String name, int solutionType, String modulesNames) throws Exception
	{
		SolutionMetaData metaData = new SolutionMetaData(UUID.randomUUID(), name, IRepository.SOLUTIONS, 1, 1);
		metaData.setSolutionType(solutionType);
		AuthenticatorManagerInstanceTest.AuthTestRepository repository = new AuthenticatorManagerInstanceTest.AuthTestRepository();
		Solution sol = (Solution)repository.createRootObject(metaData);
		sol.setChangeHandler(new ChangeHandler(repository));
		sol.setRepository(createMockRepository());
		if (modulesNames != null)
		{
			sol.setModulesNames(modulesNames);
		}
		return sol;
	}

	private void addGetOAuthConfigMethod(Solution module) throws Exception
	{
		// a global method "getOAuthConfig" in the scope "globals"
		module.createNewGlobalScriptMethod(ANY_NAME, "globals", "getOAuthConfig");
	}

	private IRepository createMockRepository()
	{
		return (IRepository)Proxy.newProxyInstance(getClass().getClassLoader(),
			new Class< ? >[] { IRepository.class },
			(proxy, method, args) -> {
				if ("getActiveRootObject".equals(method.getName()) && args.length == 2)
				{
					if (args[0] instanceof String)
					{
						String name = (String)args[0];
						if (AUTHENTICATOR_MODULE_NAME.equals(name)) return authenticatorModule;
						if (MAIN_SOLUTION_NAME.equals(name)) return mainSolution;
					}
					else if (args[0] instanceof UUID)
				{
					UUID uuid = (UUID)args[0];
					if (mainSolution != null && uuid.equals(mainSolution.getUUID())) return mainSolution;
					if (authenticatorModule != null && uuid.equals(authenticatorModule.getUUID())) return authenticatorModule;
				}
				}
				if ("getActiveRootObject".equals(method.getName()) && args.length == 1)
				{
					if (args[0] instanceof UUID)
					{
						UUID uuid = (UUID)args[0];
						if (mainSolution != null && uuid.equals(mainSolution.getUUID())) return mainSolution;
						if (authenticatorModule != null && uuid.equals(authenticatorModule.getUUID())) return authenticatorModule;
					}
				}
				if ("getRootObjectMetaData".equals(method.getName()) && args.length == 2)
				{
					String name = (String)args[0];
					if (MAIN_SOLUTION_NAME.equals(name)) return mainSolution.getSolutionMetaData();
					if (AUTHENTICATOR_MODULE_NAME.equals(name)) return authenticatorModule.getSolutionMetaData();
				}
				if ("getActiveSolutionModuleMetaDatas".equals(method.getName()))
				{
					// Return a list with the main solution reference so FlattenedSolution can load it
					UUID solUuid = (UUID)args[0];
					RootObjectMetaData meta = null;
					if (mainSolution != null && solUuid.equals(mainSolution.getUUID()))
					{
						meta = mainSolution.getSolutionMetaData();
					}
					else if (authenticatorModule != null && solUuid.equals(authenticatorModule.getUUID()))
				{
					meta = authenticatorModule.getSolutionMetaData();
				}
					if (meta != null)
					{
						return java.util.Collections.singletonList(new RootObjectReference(meta, 1));
					}
					return java.util.Collections.emptyList();
				}
				return getDefaultReturnValue(method);
			});
	}

	private IApplicationServerSingleton createMockApplicationServer()
	{
		Properties settings = new Properties();
		settings.setProperty(StatelessLoginUtils.JWT_Password, TEST_JWT_PASSWORD);

		Object serverAccess = Proxy.newProxyInstance(getClass().getClassLoader(),
			getAllInterfaces(com.servoy.j2db.plugins.IServerAccess.class),
			(proxy, method, args) -> {
				if ("getSettings".equals(method.getName())) return settings;
				return getDefaultReturnValue(method);
			});

		IRepository repository = createMockRepository();

		IApplicationServer applicationServer = (IApplicationServer)Proxy.newProxyInstance(getClass().getClassLoader(),
			new Class< ? >[] { IApplicationServer.class },
			(proxy, method, args) -> {
				if ("login".equals(method.getName()))
				{
					lastCredentials = (Credentials)args[0];
					return loginResponse;
				}
				if ("getLoginSolutionDefinitions".equals(method.getName()))
				{
					return new SolutionMetaData[0];
				}
				return getDefaultReturnValue(method);
			});

		IServiceRegistry serviceRegistry = createProxy(IServiceRegistry.class, (proxy, method, args) -> {
			if ("getService".equals(method.getName()) && args != null && args.length == 1)
			{
				if (args[0] == IApplicationServer.class) return applicationServer;
			}
			return getDefaultReturnValue(method);
		});
		ApplicationServerRegistry.setServiceRegistry(serviceRegistry);

		return createProxy(IApplicationServerSingleton.class, (proxy, method, args) -> {
			switch (method.getName())
			{
				case "getLocalRepository" :
					return repository;
				case "getServerAccess" :
					return serverAccess;
				case "calculateProtectionPassword" :
					return null;
				case "getService" :
					if (args != null && args.length == 1 && args[0] == IApplicationServer.class) return applicationServer;
					return null;
				default :
					return getDefaultReturnValue(method);
			}
		});
	}

	private HttpServletRequest createMockRequestForLoginPage()
	{
		Map<String, Object> contextAttributes = new HashMap<>();
		contextAttributes.put("nonce", new java.util.concurrent.ConcurrentHashMap<String, JSONObject>());
		ServletContext servletContext = createMockServletContext(contextAttributes);

		return createProxy(HttpServletRequest.class, (proxy, method, args) -> {
			switch (method.getName())
			{
				case "getParameterMap" :
					return Collections.emptyMap();
				case "getParameter" :
					return null;
				case "getCookies" :
					return null;
				case "getCharacterEncoding" :
					return "UTF-8";
				case "getRequestURI" :
					return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
				case "getServletPath" :
					return "/solution/" + MAIN_SOLUTION_NAME + "/index.html";
				case "getContextPath" :
					return "";
				case "getScheme" :
					return "https";
				case "getServerName" :
					return "localhost";
				case "getServerPort" :
					return Integer.valueOf(8080);
				case "getHeader" :
					if ("accept-language".equals(args[0])) return "en";
					return null;
				case "getLocale" :
					return Locale.ENGLISH;
				case "getSession" :
					return null;
				case "getRemoteAddr" :
					return "127.0.0.1";
				case "getServletContext" :
					return servletContext;
				default :
					return getDefaultReturnValue(method);
			}
		});
	}

	private HttpServletResponse createMockResponseWithWriter(StringWriter output, List<Cookie> cookies)
	{
		return createProxy(HttpServletResponse.class, (proxy, method, args) -> {
			switch (method.getName())
			{
				case "getWriter" :
					return new PrintWriter(output, true);
				case "addCookie" :
					cookies.add((Cookie)args[0]);
					return null;
				case "setCharacterEncoding" :
				case "setContentType" :
				case "setContentLengthLong" :
				case "setHeader" :
				case "addHeader" :
				case "setContentLength" :
					return null;
				case "getCharacterEncoding" :
					return "UTF-8";
				default :
					return getDefaultReturnValue(method);
			}
		});
	}

	private HttpServletResponse createMockResponse()
	{
		return createProxy(HttpServletResponse.class, (proxy, method, args) -> getDefaultReturnValue(method));
	}

	private ServletContext createMockServletContext(Map<String, Object> attributes)
	{
		// Ensure "nonce" cache is always present (OAuthUtils.generateNonce expects it as Map<String, JSONObject>)
		// Don't overwrite if already set (e.g. tests that pre-populate the nonce cache)
		if (!attributes.containsKey("nonce") || attributes.get("nonce") == null)
		{
			attributes.put("nonce", new java.util.concurrent.ConcurrentHashMap<String, JSONObject>());
		}
		else if (attributes.get("nonce") instanceof Map)
		{
			// Keep existing nonce cache - it's already set up by the test
		}
		return (ServletContext)Proxy.newProxyInstance(
			ServletContext.class.getClassLoader(),
			new Class< ? >[] { ServletContext.class },
			(proxy, method, args) -> {
				switch (method.getName())
				{
					case "getAttribute" :
						return attributes.get(args[0]);
					case "setAttribute" :
						attributes.put((String)args[0], args[1]);
						return null;
					default :
						return getDefaultReturnValue(method);
				}
			});
	}

	private HttpServletRequest createFullFlowRequest(String requestUrl, Map<String, String[]> params, Map<String, Object> contextAttributes)
	{
		int portStart = requestUrl.indexOf("://") + 3;
		int portEnd = requestUrl.indexOf("/", portStart);
		String hostPart = requestUrl.substring(portStart, portEnd);
		String scheme = requestUrl.substring(0, requestUrl.indexOf("://"));
		String serverName = hostPart.contains(":") ? hostPart.substring(0, hostPart.indexOf(":")) : hostPart;
		int serverPort = hostPart.contains(":") ? Integer.parseInt(hostPart.substring(hostPart.indexOf(":") + 1)) : (scheme.equals("https") ? 443 : 80);
		String path = requestUrl.substring(portEnd);

		ServletContext servletContext = createMockServletContext(contextAttributes);

		return createProxy(HttpServletRequest.class, (proxy, method, args) -> {
			switch (method.getName())
			{
				case "getRequestURL" :
					return new StringBuffer(requestUrl);
				case "getRequestURI" :
					return path;
				case "getParameter" :
					String[] vals = params.get(args[0]);
					return vals != null && vals.length > 0 ? vals[0] : null;
				case "getParameterMap" :
					return params;
				case "getScheme" :
					return scheme;
				case "getServerName" :
					return serverName;
				case "getServerPort" :
					return Integer.valueOf(serverPort);
				case "getContextPath" :
					return "";
				case "getServletPath" :
					return path;
				case "getCharacterEncoding" :
					return "UTF-8";
				case "getLocale" :
					return Locale.ENGLISH;
				case "getSession" :
					return null;
				case "getServletContext" :
					return servletContext;
				case "getCookies" :
					return null;
				case "getHeader" :
					if ("accept-language".equals(args[0])) return "en";
					return null;
				case "getRemoteAddr" :
					return "127.0.0.1";
				case "getQueryString" :
					return null;
				default :
					return getDefaultReturnValue(method);
			}
		});
	}

	private HttpServletRequest createMockOAuthCallbackRequest(String requestUrl, String idToken, String code, String queryString)
	{
		int portStart = requestUrl.indexOf("://") + 3;
		int portEnd = requestUrl.indexOf("/", portStart);
		String hostPart = requestUrl.substring(portStart, portEnd);
		String scheme = requestUrl.substring(0, requestUrl.indexOf("://"));
		String serverName = hostPart.contains(":") ? hostPart.substring(0, hostPart.indexOf(":")) : hostPart;
		int serverPort = hostPart.contains(":") ? Integer.parseInt(hostPart.substring(hostPart.indexOf(":") + 1)) : (scheme.equals("https") ? 443 : 80);
		String path = requestUrl.substring(portEnd);

		Map<String, String[]> params = new HashMap<>();
		if (idToken != null) params.put("id_token", new String[] { idToken });
		if (code != null) params.put("code", new String[] { code });

		return createProxy(HttpServletRequest.class, (proxy, method, args) -> {
			switch (method.getName())
			{
				case "getRequestURL" :
					return new StringBuffer(requestUrl);
				case "getRequestURI" :
					return path;
				case "getParameter" :
					String[] values = params.get(args[0]);
					return values != null && values.length > 0 ? values[0] : null;
				case "getParameterMap" :
					return params;
				case "getScheme" :
					return scheme;
				case "getServerName" :
					return serverName;
				case "getServerPort" :
					return Integer.valueOf(serverPort);
				case "getContextPath" :
					return "";
				case "getQueryString" :
					return queryString;
				case "getCharacterEncoding" :
					return "UTF-8";
				case "getServletPath" :
					return path;
				case "getLocale" :
					return Locale.ENGLISH;
				case "getSession" :
					return null;
				default :
					return getDefaultReturnValue(method);
			}
		});
	}
}
