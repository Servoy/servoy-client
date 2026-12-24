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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.sablo.security.ContentSecurityPolicyConfig;

import com.servoy.j2db.Messages;
import com.servoy.j2db.dataprocessing.IDataServer;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.server.shared.ApplicationServerRegistry;
import com.servoy.j2db.server.shared.IApplicationServer;
import com.servoy.j2db.server.shared.IApplicationServerSingleton;
import com.servoy.j2db.util.Settings;
import com.servoy.j2db.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Behaviour tests of the request helpers of {@link AngularIndexPageWriter}, with mocked servlet request/response.
 */
@SuppressWarnings("nls")
class AngularIndexPageWriterTest
{
	private static final String CHROME = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
	private static final String CSP_HEADER_SETTING = "servoy.ngclient.setContentSecurityPolicyHeader";
	private static final String CSP_FRAME_SRC_SETTING = "servoy.ngclient.contentSecurityPolicy.frame-src";

	private HttpServletRequest request;
	private HttpServletResponse response;
	private StringWriter written;

	@BeforeEach
	void setUp() throws Exception
	{
		request = mock(HttpServletRequest.class);
		response = mock(HttpServletResponse.class);
		written = new StringWriter();
		when(response.getWriter()).thenReturn(new PrintWriter(written));
	}

	@AfterEach
	void restoreSettings()
	{
		Settings.getInstance().remove(CSP_HEADER_SETTING);
		Settings.getInstance().remove(CSP_FRAME_SRC_SETTING);
	}

	@Nested
	class GetClientNr
	{
		@Test
		void readsTheClientnrParameter()
		{
			when(request.getParameter("clientnr")).thenReturn("12");
			assertEquals(Integer.valueOf(12), AngularIndexPageWriter.getClientNr("/solution/s/index.html", request));
		}

		@Test
		void invalidParameterGivesNull()
		{
			when(request.getParameter("clientnr")).thenReturn("abc");
			assertNull(AngularIndexPageWriter.getClientNr("/solution/s/index.html", request));
		}

		@Test
		void readsTheClientnrFromTheSolutionPath()
		{
			assertEquals(Integer.valueOf(4), AngularIndexPageWriter.getClientNr("/ctx/solution/mySol/4/index.html", request));
		}

		@Test
		void nonNumericPathPartIsNoClientnr()
		{
			assertNull(AngularIndexPageWriter.getClientNr("/ctx/solution/mySol/index.html", request));
		}

		@Test
		void noParameterAndNoSolutionPathGivesNull()
		{
			assertNull(AngularIndexPageWriter.getClientNr("/resources/fs/s/a.png", request));
		}
	}

	@Nested
	class ErrorPages
	{
		@Test
		void missingSolutionWrites404Page() throws Exception
		{
			assertTrue(AngularIndexPageWriter.solutionMissing(response, "nosolution", null));

			verify(response).setStatus(HttpServletResponse.SC_NOT_FOUND);
			assertTrue(written.toString().contains("Requested solution was not found."), written.toString());
		}

		@Test
		void presentSolutionWritesNothing() throws Exception
		{
			assertFalse(AngularIndexPageWriter.solutionMissing(response, "s",
				new com.servoy.j2db.persistence.SolutionMetaData(UUID.randomUUID(), "s", IRepository.SOLUTIONS, 1, 1)));

			verify(response, never()).setStatus(anyInt());
			assertEquals("", written.toString());
		}

		@Test
		void missingApplicationServerWrites503Page() throws Exception
		{
			assertTrue(AngularIndexPageWriter.applicationServerUnavailable(response, null));

			verify(response).setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
			assertTrue(written.toString().contains("System is inaccessible"), written.toString());
		}

		@Test
		void availableApplicationServerWritesNothing() throws Exception
		{
			assertFalse(AngularIndexPageWriter.applicationServerUnavailable(response, mock(IApplicationServer.class)));
			verify(response, never()).setStatus(anyInt());
		}
	}

	@Nested
	class ContentSecurityPolicy
	{
		private String cspHeader(boolean allowUnsafeEval)
		{
			ContentSecurityPolicyConfig config = AngularIndexPageWriter.addcontentSecurityPolicyHeader(request, response, allowUnsafeEval);
			assertNotNull(config);
			ArgumentCaptor<String> header = ArgumentCaptor.forClass(String.class);
			verify(response).addHeader(eq("Content-Security-Policy"), header.capture());
			return header.getValue();
		}

		@Test
		void unsafeEvalIsRemovedFromScriptSrcWhenNotAllowed()
		{
			when(request.getHeader("user-agent")).thenReturn(CHROME);

			String header = cspHeader(false);

			assertAll(
				() -> assertTrue(header.contains("script-src "), header),
				() -> assertFalse(header.contains("'unsafe-eval'"), header));
		}

		@Test
		void unsafeEvalIsKeptWhenAllowed()
		{
			when(request.getHeader("user-agent")).thenReturn(CHROME);

			assertTrue(cspHeader(true).contains("'unsafe-eval'"));
		}

		@Test
		void nonceOfTheRequestIsUsed()
		{
			when(request.getHeader("user-agent")).thenReturn(CHROME);
			when(request.getAttribute(anyString())).thenReturn("myNonce");

			assertTrue(cspHeader(true).contains("'nonce-myNonce'"));
		}

		@Test
		void directiveCanBeOverriddenBySetting()
		{
			when(request.getHeader("user-agent")).thenReturn(CHROME);
			Settings.getInstance().setProperty(CSP_FRAME_SRC_SETTING, "https://example.com");

			assertEquals("https://example.com", AngularIndexPageWriter.getContentSecurityPolicyConfig(request).getDirective("frame-src"));
		}

		@Test
		void overrideWithSemicolonIsIgnored()
		{
			when(request.getHeader("user-agent")).thenReturn(CHROME);
			Settings.getInstance().setProperty(CSP_FRAME_SRC_SETTING, "https://example.com; script-src *");

			assertFalse(AngularIndexPageWriter.getContentSecurityPolicyConfig(request).getDirective("frame-src").contains("example.com"));
		}

		@Test
		void noHeaderForBrowserWithoutLevel3Support()
		{
			when(request.getHeader("user-agent"))
				.thenReturn("Mozilla/5.0 AppleWebKit/603.1.30 (KHTML, like Gecko) Version/10.0 Mobile/14E5239e Safari/602.1 cordova");

			assertNull(AngularIndexPageWriter.addcontentSecurityPolicyHeader(request, response, true));
			verify(response, never()).addHeader(anyString(), anyString());
		}

		@Test
		void noHeaderWhenDisabledBySetting()
		{
			when(request.getHeader("user-agent")).thenReturn(CHROME);
			Settings.getInstance().setProperty(CSP_HEADER_SETTING, "false");

			assertNull(AngularIndexPageWriter.getContentSecurityPolicyConfig(request));
		}
	}

	@Nested
	class Redirects
	{
		@Test
		void deeplinkPathIsRewrittenToQueryParameters() throws Exception
		{
			when(request.getRequestURI()).thenReturn("/ctx/solution/mySol/a/1/b/2");
			when(request.getQueryString()).thenReturn("x=y");

			assertTrue(AngularIndexPageWriter.handleDeeplink(request, response));
			verify(response).sendRedirect("/ctx/solution/mySol/index.html?x=y&a=1&b=2");
		}

		@Test
		void deeplinkWithOddNumberOfPartsKeepsOnlyTheQueryString() throws Exception
		{
			when(request.getRequestURI()).thenReturn("/solution/mySol/a/1/b");

			assertTrue(AngularIndexPageWriter.handleDeeplink(request, response));
			verify(response).sendRedirect("/solution/mySol/index.html?");
		}

		@ParameterizedTest
		@ValueSource(strings = { "/solution/mySol/index.html", "/resources/fs/mySol/a.png" })
		void noDeeplink(String uri) throws Exception
		{
			when(request.getRequestURI()).thenReturn(uri);

			assertFalse(AngularIndexPageWriter.handleDeeplink(request, response));
			verify(response, never()).sendRedirect(anyString());
		}

		@ParameterizedTest
		@ValueSource(strings = { "/ctx/solution/mySol", "/ctx/solution/mySol/" })
		void shortSolutionRequestRedirectsToTheIndexPage(String uri) throws Exception
		{
			when(request.getContextPath()).thenReturn("/ctx");
			when(request.getRequestURI()).thenReturn(uri);
			when(request.getQueryString()).thenReturn("a=b");

			assertTrue(AngularIndexPageWriter.handleShortSolutionRequest(request, response));
			verify(response).sendRedirect("/ctx/solution/mySol/index.html?a=b");
		}

		@ParameterizedTest
		@ValueSource(strings = { "/ctx/solution/", "/ctx/solution/mySol/index.html", "/other/solution/mySol" })
		void notAShortSolutionRequest(String uri) throws Exception
		{
			when(request.getContextPath()).thenReturn("/ctx");
			when(request.getRequestURI()).thenReturn(uri);

			assertFalse(AngularIndexPageWriter.handleShortSolutionRequest(request, response));
			verify(response, never()).sendRedirect(anyString());
		}
	}

	@Nested
	class MaintenanceMode
	{
		private MockedStatic<ApplicationServerRegistry> registry;
		private IDataServer dataServer;

		@BeforeEach
		void mockRegistry()
		{
			dataServer = mock(IDataServer.class);
			IApplicationServerSingleton as = mock(IApplicationServerSingleton.class);
			when(as.getDataServer()).thenReturn(dataServer);
			registry = mockStatic(ApplicationServerRegistry.class);
			registry.when(ApplicationServerRegistry::get).thenReturn(as);
		}

		@AfterEach
		void closeRegistry()
		{
			registry.close();
		}

		@Test
		void newClientWithoutHttpSessionGets503() throws Exception
		{
			when(dataServer.isInServerMaintenanceMode()).thenReturn(true);

			assertTrue(AngularIndexPageWriter.handleMaintenanceMode(request, response, null));
			verify(response).setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
			assertTrue(written.toString().contains("maintenance mode"));
		}

		@Test
		void existingHttpSessionIsLetThrough() throws Exception
		{
			when(dataServer.isInServerMaintenanceMode()).thenReturn(true);
			when(request.getSession(false)).thenReturn(mock(HttpSession.class));

			assertFalse(AngularIndexPageWriter.handleMaintenanceMode(request, response, null));
		}

		@Test
		void notInMaintenanceMode() throws Exception
		{
			assertFalse(AngularIndexPageWriter.handleMaintenanceMode(request, response, null));
			verify(response, never()).setStatus(anyInt());
		}

		@Test
		void existingClientIsLetThrough() throws Exception
		{
			assertFalse(AngularIndexPageWriter.handleMaintenanceMode(request, response, mock(INGClientWebsocketSession.class)));
			verify(dataServer, never()).isInServerMaintenanceMode();
		}

		@Test
		void indexPageWithoutApplicationServerWrites503() throws Exception
		{
			// ApplicationServerRegistry.getService is mocked to return null: no application server
			when(request.getRequestURI()).thenReturn("/solution/mySol/index.html");
			AngularIndexPageWriter.writeIndexPage("<html></html>", request, response, "mySol", null);

			verify(response).setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
			verify(response, never()).setContentType("text/html");
		}
	}

	@Nested
	class SessionIdToken
	{
		private final HttpSession session = mock(HttpSession.class);

		private Map<String, String[]> parameters(String... idTokens)
		{
			return Map.of(StatelessLoginHandler.ID_TOKEN, idTokens);
		}

		@Test
		void requestTokenEqualToTheSessionTokenIsTheSessionToken()
		{
			when(session.getAttribute(StatelessLoginHandler.ID_TOKEN)).thenReturn("tok");

			assertTrue(AngularIndexPageWriter.isSessionIdToken(session, parameters("tok")));
		}

		@Test
		void differentRequestTokenIsNotTheSessionToken()
		{
			when(session.getAttribute(StatelessLoginHandler.ID_TOKEN)).thenReturn("tok");

			assertFalse(AngularIndexPageWriter.isSessionIdToken(session, parameters("other")));
		}

		@Test
		void noSessionIsNotTheSessionToken()
		{
			assertFalse(AngularIndexPageWriter.isSessionIdToken(null, parameters("tok")));
		}

		@Test
		void sessionWithoutTokenIsNotTheSessionToken()
		{
			assertFalse(AngularIndexPageWriter.isSessionIdToken(session, parameters("tok")));
		}

		@Test
		void sessionTokenThatIsNoStringDoesNotThrow()
		{
			when(session.getAttribute(StatelessLoginHandler.ID_TOKEN)).thenReturn(Integer.valueOf(1));

			assertFalse(AngularIndexPageWriter.isSessionIdToken(session, parameters("1")));
		}

		@Test
		void missingTokenParameterIsNotTheSessionToken()
		{
			when(session.getAttribute(StatelessLoginHandler.ID_TOKEN)).thenReturn("tok");

			assertFalse(AngularIndexPageWriter.isSessionIdToken(session, Map.of()));
		}

		@Test
		void emptyTokenParameterIsNotTheSessionToken()
		{
			when(session.getAttribute(StatelessLoginHandler.ID_TOKEN)).thenReturn("tok");

			assertFalse(AngularIndexPageWriter.isSessionIdToken(session, parameters()));
		}
	}

	@Test
	void defaultMessageComesFromTheServoyBundle()
	{
		// the jar bundle falls back to the default locale of the JVM, so compare with what that bundle gives
		String expected = ResourceBundle.getBundle(Messages.BUNDLE_NAME, Locale.ENGLISH).getString("servoy.ngclient.reconnecting");

		assertEquals(expected,
			AngularIndexPageWriter.getSolutionDefaultMessageNotCached(UUID.randomUUID(), Locale.ENGLISH, "servoy.ngclient.reconnecting"));
	}

	@Test
	void unknownDefaultMessageIsMarked()
	{
		assertEquals("!no.such.key!", AngularIndexPageWriter.getSolutionDefaultMessageNotCached(UUID.randomUUID(), null, "no.such.key"));
	}
}
