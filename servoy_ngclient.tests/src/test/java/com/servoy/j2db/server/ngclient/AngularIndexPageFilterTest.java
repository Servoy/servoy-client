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
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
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
 * filter delegates to are static utilities. The filter reaches each one through a package-private method, which the tests stub on a mock of the
 * filter, so only the decisions of the filter itself are tested.
 */
@SuppressWarnings("nls")
class AngularIndexPageFilterTest
{
	private static final String INDEX_PAGE = "<html>index</html>";


	private HttpServletRequest request;
	private HttpServletResponse response;
	private HttpSession httpSession;
	private FilterChain chain;
	private final StringWriter written = new StringWriter();
	private AngularIndexPageFilter filter;

	@BeforeEach
	void setUp() throws Exception
	{
		// the seams of the filter answer with Mockito defaults; only the routing of init and doFilter runs for real
		filter = mock(AngularIndexPageFilter.class);
		doCallRealMethod().when(filter).init(any());
		doCallRealMethod().when(filter).doFilter(any(), any(), any());

		request = mock(HttpServletRequest.class);
		response = mock(HttpServletResponse.class);
		httpSession = mock(HttpSession.class);
		chain = mock(FilterChain.class);
		when(request.getMethod()).thenReturn("GET");
		when(request.getSession()).thenReturn(httpSession);
		when(response.getWriter()).thenReturn(new PrintWriter(written, true));
	}

	private void initWithIndexPage(String page) throws ServletException
	{
		ServletContext context = mock(ServletContext.class);
		InputStream content = page == null ? null : new ByteArrayInputStream(page.getBytes(StandardCharsets.UTF_8));
		when(context.getResourceAsStream("WEB-INF/angular-index.html")).thenReturn(content);
		FilterConfig config = mock(FilterConfig.class);
		when(config.getServletContext()).thenReturn(context);
		filter.init(config);
		verify(filter).initLoginHandler(context);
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
			() -> verify(filter, never()).mustAuthenticate(any(), any(), any()));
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
		void authenticated() throws Exception
		{
			doReturn(LoginResult.authenticated(null)).when(filter).mustAuthenticate(any(), any(), anyString());
		}

		@ParameterizedTest
		@ValueSource(strings = { "/solution/mySol/", "/solution/mySol", "/ctx/solution/mySol/INDEX.HTML" })
		void indexPageIsWrittenForTheSolution(String uri) throws Exception
		{
			initWithIndexPage(INDEX_PAGE);
			requestFor(uri);
			ContentSecurityPolicyConfig csp = mock(ContentSecurityPolicyConfig.class);
			when(csp.getNonce()).thenReturn("nonce1");
			doReturn(csp).when(filter).addContentSecurityPolicyHeader(request, response);

			filter.doFilter(request, response, chain);

			assertAll(
				() -> verify(filter).writeIndexPage(INDEX_PAGE, request, response, "mySol", "nonce1"),
				() -> verify(request).getSession(),
				() -> verify(chain, never()).doFilter(any(), any()));
		}

		@Test
		void solutionNameIsHtmlEscaped() throws Exception
		{
			initWithIndexPage(INDEX_PAGE);
			requestFor("/solution/a<b>/index.html");

			filter.doFilter(request, response, chain);

			verify(filter).writeIndexPage(INDEX_PAGE, request, response, "a&lt;b&gt;", null);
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
				() -> verify(filter, never()).writeIndexPage(any(), any(), any(), any(), any()));
		}

		@Test
		void tokenOfTheLoginIsStoredInTheSession() throws Exception
		{
			initWithIndexPage(INDEX_PAGE);
			requestFor("/solution/mySol/index.html");
			doReturn(LoginResult.authenticated("tok")).when(filter).mustAuthenticate(any(), any(), anyString());

			filter.doFilter(request, response, chain);

			verify(httpSession).setAttribute(StatelessLoginHandler.ID_TOKEN, "tok");
		}

		@Test
		void shortSolutionRequestIsHandledByTheWriter() throws Exception
		{
			requestFor("/solution/mySol/index.html");
			doReturn(Boolean.TRUE).when(filter).handleShortSolutionRequest(request, response);

			filter.doFilter(request, response, chain);

			assertAll(
				() -> verify(filter, never()).mustAuthenticate(any(), any(), any()),
				() -> verify(chain, never()).doFilter(any(), any()));
		}

		@Test
		void maintenanceModeGetsTheWebsocketSessionOfTheClient() throws Exception
		{
			requestFor("/solution/mySol/index.html");
			when(request.getSession(false)).thenReturn(httpSession);
			doReturn(Integer.valueOf(2)).when(filter).getClientNr(anyString(), any());
			INGClientWebsocketSession wsSession = mock(INGClientWebsocketSession.class);
			doReturn(wsSession).when(filter).getWebsocketSession(httpSession, 2);
			doReturn(Boolean.TRUE).when(filter).handleMaintenanceMode(request, response, wsSession);

			filter.doFilter(request, response, chain);

			assertAll(
				() -> verify(filter).handleMaintenanceMode(request, response, wsSession),
				() -> verify(filter, never()).mustAuthenticate(any(), any(), any()));
		}

		@Test
		void notAuthenticatedShowsTheLoginPage() throws Exception
		{
			initWithIndexPage(INDEX_PAGE);
			requestFor("/solution/mySol/index.html");
			LoginResult needsLogin = LoginResult.needsLogin();
			doReturn(needsLogin).when(filter).mustAuthenticate(any(), any(), anyString());

			filter.doFilter(request, response, chain);

			assertAll(
				() -> verify(filter).writeLoginPage(request, response, "mySol", needsLogin),
				() -> verify(filter, never()).writeIndexPage(any(), any(), any(), any(), any()));
		}

		@Test
		void failingLoginCheckStopsTheRequest() throws Exception
		{
			initWithIndexPage(INDEX_PAGE);
			requestFor("/solution/mySol/index.html");
			doThrow(new IllegalStateException("login")).when(filter).mustAuthenticate(any(), any(), anyString());

			filter.doFilter(request, response, chain);

			assertAll(
				() -> verify(filter, never()).writeIndexPage(any(), any(), any(), any(), any()),
				() -> verify(chain, never()).doFilter(any(), any()));
		}
	}

	@Nested
	class OAuthRequests
	{
		@BeforeEach
		void oauthRequest()
		{
			doReturn(Boolean.TRUE).when(filter).isOAuthRequest(request);
		}

		@Test
		void handledOAuthResponseStopsTheRequest() throws Exception
		{
			requestFor("/solution/mySol/svy_oauth/index.html");
			doReturn(LoginResult.handled()).when(filter).handleOauth(request, response);

			filter.doFilter(request, response, chain);

			assertAll(
				() -> verify(response, never()).sendRedirect(anyString()),
				() -> verify(filter, never()).writeLoginPage(any(), any(), any(), any()));
		}

		@Test
		void authenticatedOAuthRedirectsToThePathWithoutOAuthAndTheSavedDeeplink() throws Exception
		{
			requestFor("/solution/mySol/svy_oauth/index.html");
			doReturn(LoginResult.authenticated("tok")).when(filter).handleOauth(request, response);
			doReturn("a=1").when(filter).checkForPossibleSavedDeeplink(request);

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
			doReturn(LoginResult.authenticated("tok")).when(filter).handleOauth(request, response);
			doReturn(query).when(filter).checkForPossibleSavedDeeplink(request);

			filter.doFilter(request, response, chain);

			verify(response).sendRedirect("/solution/mySol/index.html");
		}

		@Test
		void protocolRelativeRedirectPathBecomesTheRoot() throws Exception
		{
			requestFor("//solution/mySol/svy_oauth/");
			doReturn(LoginResult.authenticated("tok")).when(filter).handleOauth(request, response);

			filter.doFilter(request, response, chain);

			verify(response).sendRedirect("/");
		}

		@Test
		void notAuthenticatedOAuthShowsTheLoginPage() throws Exception
		{
			requestFor("/solution/mySol/svy_oauth/index.html");
			LoginResult needsLogin = LoginResult.needsLogin();
			doReturn(needsLogin).when(filter).handleOauth(request, response);

			filter.doFilter(request, response, chain);

			verify(filter).writeLoginPage(request, response, "mySol", needsLogin);
		}
	}

	@Nested
	class OtherSolutionRequests
	{
		@Test
		void cloudRequestIsHandledByTheCloudManager() throws Exception
		{
			requestFor("/solution/mySol/svy_cloud/x");
			doReturn(Boolean.TRUE).when(filter).handlePossibleCloudRequest(request, response, "mySol");

			filter.doFilter(request, response, chain);

			assertAll(
				() -> verify(chain, never()).doFilter(any(), any()),
				() -> verify(filter, never()).handleDeeplink(any(), any()));
		}

		@Test
		void deeplinkIsHandledByTheWriter() throws Exception
		{
			requestFor("/solution/mySol/some/deeplink");
			doReturn(Boolean.TRUE).when(filter).handleDeeplink(request, response);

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
				() -> verify(filter, never()).addContentSecurityPolicyHeader(any(), any()));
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
