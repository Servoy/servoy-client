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

package com.servoy.j2db.server.ngclient;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import org.sablo.security.ContentSecurityPolicyConfig;
import org.sablo.websocket.WebsocketSessionManager;

import com.servoy.j2db.server.ngclient.auth.CloudStatelessAccessManager;
import com.servoy.j2db.server.ngclient.auth.LoginResult;
import com.servoy.j2db.server.ngclient.auth.OAuthHandler;
import com.servoy.j2db.server.ngclient.auth.StatelessLoginUtils;

import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Tests of the request routing of {@link AngularIndexPageFilter}. The page writer, the login handlers and the websocket session lookup the
 * filter delegates to are all static utilities; they are replaced with mockStatic, so only the decisions of the filter itself are tested.
 */
@SuppressWarnings("nls")
class AngularIndexPageFilterTest
{
	private static final String INDEX_PAGE = "<html>index</html>";

	private MockedStatic<AngularIndexPageWriter> writer;
	private MockedStatic<StatelessLoginHandler> loginHandler;
	private MockedStatic<OAuthHandler> oauth;
	private MockedStatic<CloudStatelessAccessManager> cloud;
	private MockedStatic<StatelessLoginUtils> loginUtils;
	private MockedStatic<WebsocketSessionManager> sessions;

	private HttpServletRequest request;
	private HttpServletResponse response;
	private HttpSession httpSession;
	private FilterChain chain;
	private final StringWriter written = new StringWriter();
	private final AngularIndexPageFilter filter = new AngularIndexPageFilter();

	@BeforeEach
	void setUp() throws Exception
	{
		writer = mockStatic(AngularIndexPageWriter.class);
		loginHandler = mockStatic(StatelessLoginHandler.class);
		oauth = mockStatic(OAuthHandler.class);
		cloud = mockStatic(CloudStatelessAccessManager.class);
		loginUtils = mockStatic(StatelessLoginUtils.class);
		sessions = mockStatic(WebsocketSessionManager.class);

		request = mock(HttpServletRequest.class);
		response = mock(HttpServletResponse.class);
		httpSession = mock(HttpSession.class);
		chain = mock(FilterChain.class);
		when(request.getMethod()).thenReturn("GET");
		when(request.getSession()).thenReturn(httpSession);
		when(response.getWriter()).thenReturn(new PrintWriter(written, true));
	}

	@AfterEach
	void tearDown()
	{
		writer.close();
		loginHandler.close();
		oauth.close();
		cloud.close();
		loginUtils.close();
		sessions.close();
	}

	private void initWithIndexPage(String page) throws ServletException
	{
		ServletContext context = mock(ServletContext.class);
		InputStream content = page == null ? null : new ByteArrayInputStream(page.getBytes(StandardCharsets.UTF_8));
		when(context.getResourceAsStream("WEB-INF/angular-index.html")).thenReturn(content);
		FilterConfig config = mock(FilterConfig.class);
		when(config.getServletContext()).thenReturn(context);
		filter.init(config);
		loginHandler.verify(() -> StatelessLoginHandler.init(context));
	}

	private void requestFor(String uri)
	{
		when(request.getRequestURI()).thenReturn(uri);
	}

	@Test
	void securityHeadersAreAlwaysSetAndHstsOnlyForSecureRequests() throws Exception
	{
		requestFor("/other/resource.js");
		when(request.isSecure()).thenReturn(true);

		filter.doFilter(request, response, chain);

		assertAll(
			() -> verify(response).setHeader("X-Content-Type-Options", "nosniff"),
			() -> verify(response).setHeader("X-Frame-Options", "SAMEORIGIN"),
			() -> verify(response).setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains"),
			() -> verify(chain).doFilter(request, response));
	}

	@Test
	void insecureRequestGetsNoHsts() throws Exception
	{
		requestFor("/other/resource.js");

		filter.doFilter(request, response, chain);

		verify(response, never()).setHeader(eq("Strict-Transport-Security"), anyString());
	}

	@ParameterizedTest
	@ValueSource(strings = { "/solution/my.sol/index.html", "/other/index.html" })
	void uriWithoutAValidSolutionNameGoesToTheChain(String uri) throws Exception
	{
		requestFor(uri);

		filter.doFilter(request, response, chain);

		assertAll(
			() -> verify(chain).doFilter(request, response),
			() -> loginHandler.verify(() -> StatelessLoginHandler.mustAuthenticate(any(), any(), any()), never()));
	}

	@Test
	void otherHttpMethodGoesToTheChain() throws Exception
	{
		requestFor("/solution/mySol/index.html");
		when(request.getMethod()).thenReturn("PUT");

		filter.doFilter(request, response, chain);

		verify(chain).doFilter(request, response);
	}

	@Nested
	class IndexPageRequests
	{
		@BeforeEach
		void authenticated()
		{
			loginHandler.when(() -> StatelessLoginHandler.mustAuthenticate(any(), any(), anyString())).thenReturn(LoginResult.authenticated(null));
		}

		@ParameterizedTest
		@ValueSource(strings = { "/solution/mySol/", "/solution/mySol", "/ctx/solution/mySol/INDEX.HTML" })
		void indexPageIsWrittenForTheSolution(String uri) throws Exception
		{
			initWithIndexPage(INDEX_PAGE);
			requestFor(uri);
			ContentSecurityPolicyConfig csp = mock(ContentSecurityPolicyConfig.class);
			when(csp.getNonce()).thenReturn("nonce1");
			writer.when(() -> AngularIndexPageWriter.addcontentSecurityPolicyHeader(request, response, false)).thenReturn(csp);

			filter.doFilter(request, response, chain);

			assertAll(
				() -> writer.verify(() -> AngularIndexPageWriter.writeIndexPage(INDEX_PAGE, request, response, "mySol", "nonce1")),
				() -> verify(request).getSession(),
				() -> verify(chain, never()).doFilter(any(), any()));
		}

		@Test
		void solutionNameIsHtmlEscaped() throws Exception
		{
			initWithIndexPage(INDEX_PAGE);
			requestFor("/solution/a<b>/index.html");

			filter.doFilter(request, response, chain);

			writer.verify(() -> AngularIndexPageWriter.writeIndexPage(INDEX_PAGE, request, response, "a&lt;b&gt;", null));
		}

		@Test
		void withoutExportedIndexPageAnErrorPageIsWritten() throws Exception
		{
			initWithIndexPage(null);
			requestFor("/solution/mySol/index.html");

			filter.doFilter(request, response, chain);

			assertAll(
				() -> assertEquals("<html><body>No NGClient2 resources exported</body></html>", written.toString()),
				() -> verify(response).setContentType("text/html"),
				() -> writer.verify(() -> AngularIndexPageWriter.writeIndexPage(any(), any(), any(), any(), any()), never()));
		}

		@Test
		void tokenOfTheLoginIsStoredInTheSession() throws Exception
		{
			initWithIndexPage(INDEX_PAGE);
			requestFor("/solution/mySol/index.html");
			loginHandler.when(() -> StatelessLoginHandler.mustAuthenticate(any(), any(), anyString())).thenReturn(LoginResult.authenticated("tok"));

			filter.doFilter(request, response, chain);

			verify(httpSession).setAttribute(StatelessLoginHandler.ID_TOKEN, "tok");
		}

		@Test
		void shortSolutionRequestIsHandledByTheWriter() throws Exception
		{
			requestFor("/solution/mySol/index.html");
			writer.when(() -> AngularIndexPageWriter.handleShortSolutionRequest(request, response)).thenReturn(Boolean.TRUE);

			filter.doFilter(request, response, chain);

			assertAll(
				() -> loginHandler.verify(() -> StatelessLoginHandler.mustAuthenticate(any(), any(), any()), never()),
				() -> verify(chain, never()).doFilter(any(), any()));
		}

		@Test
		void maintenanceModeGetsTheWebsocketSessionOfTheClient() throws Exception
		{
			requestFor("/solution/mySol/index.html");
			when(request.getSession(false)).thenReturn(httpSession);
			writer.when(() -> AngularIndexPageWriter.getClientNr(anyString(), any())).thenReturn(Integer.valueOf(2));
			INGClientWebsocketSession wsSession = mock(INGClientWebsocketSession.class);
			sessions.when(() -> WebsocketSessionManager.getSession(AngularIndexPageFilter.CLIENT_ENDPOINT, httpSession, 2)).thenReturn(wsSession);
			writer.when(() -> AngularIndexPageWriter.handleMaintenanceMode(request, response, wsSession)).thenReturn(Boolean.TRUE);

			filter.doFilter(request, response, chain);

			assertAll(
				() -> writer.verify(() -> AngularIndexPageWriter.handleMaintenanceMode(request, response, wsSession)),
				() -> loginHandler.verify(() -> StatelessLoginHandler.mustAuthenticate(any(), any(), any()), never()));
		}

		@Test
		void notAuthenticatedShowsTheLoginPage() throws Exception
		{
			initWithIndexPage(INDEX_PAGE);
			requestFor("/solution/mySol/index.html");
			LoginResult needsLogin = LoginResult.needsLogin();
			loginHandler.when(() -> StatelessLoginHandler.mustAuthenticate(any(), any(), anyString())).thenReturn(needsLogin);

			filter.doFilter(request, response, chain);

			assertAll(
				() -> loginHandler.verify(() -> StatelessLoginHandler.writeLoginPage(request, response, "mySol", needsLogin)),
				() -> writer.verify(() -> AngularIndexPageWriter.writeIndexPage(any(), any(), any(), any(), any()), never()));
		}

		@Test
		void failingLoginCheckStopsTheRequest() throws Exception
		{
			initWithIndexPage(INDEX_PAGE);
			requestFor("/solution/mySol/index.html");
			loginHandler.when(() -> StatelessLoginHandler.mustAuthenticate(any(), any(), anyString())).thenThrow(new IllegalStateException("login"));

			filter.doFilter(request, response, chain);

			assertAll(
				() -> writer.verify(() -> AngularIndexPageWriter.writeIndexPage(any(), any(), any(), any(), any()), never()),
				() -> verify(chain, never()).doFilter(any(), any()));
		}
	}

	@Nested
	class OAuthRequests
	{
		@BeforeEach
		void oauthRequest()
		{
			oauth.when(() -> OAuthHandler.isOAuthRequest(request)).thenReturn(Boolean.TRUE);
		}

		@Test
		void handledOAuthResponseStopsTheRequest() throws Exception
		{
			requestFor("/solution/mySol/svy_oauth/index.html");
			oauth.when(() -> OAuthHandler.handleOauth(request, response)).thenReturn(LoginResult.handled());

			filter.doFilter(request, response, chain);

			assertAll(
				() -> verify(response, never()).sendRedirect(anyString()),
				() -> loginHandler.verify(() -> StatelessLoginHandler.writeLoginPage(any(), any(), any(), any()), never()));
		}

		@Test
		void authenticatedOAuthRedirectsToThePathWithoutOAuthAndTheSavedDeeplink() throws Exception
		{
			requestFor("/solution/mySol/svy_oauth/index.html");
			oauth.when(() -> OAuthHandler.handleOauth(request, response)).thenReturn(LoginResult.authenticated("tok"));
			loginUtils.when(() -> StatelessLoginUtils.checkForPossibleSavedDeeplink(request)).thenReturn("a=1");

			filter.doFilter(request, response, chain);

			assertAll(
				() -> verify(httpSession).setAttribute(StatelessLoginHandler.ID_TOKEN, "tok"),
				() -> verify(response).sendRedirect("/solution/mySol/index.html?a=1"));
		}

		@ParameterizedTest
		@ValueSource(strings = { "//evil.com", "x=1\r\nSet-Cookie: a", "http://evil.com" })
		void unsafeDeeplinkIsDropped(String query) throws Exception
		{
			requestFor("/solution/mySol/svy_oauth/index.html");
			oauth.when(() -> OAuthHandler.handleOauth(request, response)).thenReturn(LoginResult.authenticated("tok"));
			loginUtils.when(() -> StatelessLoginUtils.checkForPossibleSavedDeeplink(request)).thenReturn(query);

			filter.doFilter(request, response, chain);

			verify(response).sendRedirect("/solution/mySol/index.html");
		}

		@Test
		void protocolRelativeRedirectPathBecomesTheRoot() throws Exception
		{
			requestFor("//solution/mySol/svy_oauth/");
			oauth.when(() -> OAuthHandler.handleOauth(request, response)).thenReturn(LoginResult.authenticated("tok"));

			filter.doFilter(request, response, chain);

			verify(response).sendRedirect("/");
		}

		@Test
		void notAuthenticatedOAuthShowsTheLoginPage() throws Exception
		{
			requestFor("/solution/mySol/svy_oauth/index.html");
			LoginResult needsLogin = LoginResult.needsLogin();
			oauth.when(() -> OAuthHandler.handleOauth(request, response)).thenReturn(needsLogin);

			filter.doFilter(request, response, chain);

			loginHandler.verify(() -> StatelessLoginHandler.writeLoginPage(request, response, "mySol", needsLogin));
		}
	}

	@Nested
	class OtherSolutionRequests
	{
		@Test
		void cloudRequestIsHandledByTheCloudManager() throws Exception
		{
			requestFor("/solution/mySol/svy_cloud/x");
			cloud.when(() -> CloudStatelessAccessManager.handlePossibleCloudRequest(request, response, "mySol")).thenReturn(Boolean.TRUE);

			filter.doFilter(request, response, chain);

			assertAll(
				() -> verify(chain, never()).doFilter(any(), any()),
				() -> writer.verify(() -> AngularIndexPageWriter.handleDeeplink(any(), any()), never()));
		}

		@Test
		void deeplinkIsHandledByTheWriter() throws Exception
		{
			requestFor("/solution/mySol/some/deeplink");
			writer.when(() -> AngularIndexPageWriter.handleDeeplink(request, response)).thenReturn(Boolean.TRUE);

			filter.doFilter(request, response, chain);

			verify(chain, never()).doFilter(any(), any());
		}

		@Test
		void unhandledResourceGoesToTheChain() throws Exception
		{
			requestFor("/solution/mySol/some/resource");

			filter.doFilter(request, response, chain);

			assertAll(
				() -> verify(chain).doFilter(request, response),
				() -> writer.verify(() -> AngularIndexPageWriter.addcontentSecurityPolicyHeader(any(), any(), anyBoolean()), never()));
		}
	}

	@Test
	void unreadableIndexPageFailsTheInit() throws Exception
	{
		ServletContext context = mock(ServletContext.class);
		when(context.getResourceAsStream("WEB-INF/angular-index.html")).thenReturn(new InputStream()
		{
			@Override
			public int read() throws IOException
			{
				throw new IOException("broken");
			}
		});
		FilterConfig config = mock(FilterConfig.class);
		when(config.getServletContext()).thenReturn(context);

		ServletException e = assertThrows(ServletException.class, () -> filter.init(config));

		assertEquals("broken", e.getCause().getMessage());
	}
}
