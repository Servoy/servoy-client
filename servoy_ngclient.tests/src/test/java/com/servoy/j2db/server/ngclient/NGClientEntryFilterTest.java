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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.sablo.specification.WebComponentSpecProvider;
import org.sablo.specification.WebServiceSpecProvider;
import org.sablo.websocket.WebsocketSessionManager;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.server.ngclient.property.TestRepository;
import com.servoy.j2db.server.shared.IApplicationServer;
import com.servoy.j2db.server.shared.IApplicationServerSingleton;
import com.servoy.j2db.server.shared.IServiceRegistry;
import com.servoy.j2db.util.UUID;

import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Behaviour tests of {@link NGClientEntryFilter} with mocked servlet objects. The application server registry (a static
 * singleton) is reached through seams of the filter, which the tests override.
 */
@SuppressWarnings("nls")
class NGClientEntryFilterTest
{
	private IApplicationServer server;
	private IServiceRegistry serviceRegistry;
	private IApplicationServerSingleton applicationServer;
	private HttpServletRequest request;
	private HttpServletResponse response;
	private FilterChain chain;
	private StringWriter written;
	private NGClientEntryFilter filter;
	private INGClientWebsocketSession clientSession;
	private boolean webEntryInitialised;

	@BeforeEach
	void setUp() throws Exception
	{
		applicationServer = mock(IApplicationServerSingleton.class);

		request = mock(HttpServletRequest.class);
		response = mock(HttpServletResponse.class);
		chain = mock(FilterChain.class);
		written = new StringWriter();
		when(response.getWriter()).thenReturn(new PrintWriter(written));
		when(request.getMethod()).thenReturn("GET");
		when(request.getContextPath()).thenReturn("");
		when(request.getDateHeader(anyString())).thenReturn(-1L);
		when(request.getSession()).thenReturn(mock(HttpSession.class));
		filter = new NGClientEntryFilter()
		{
			@Override
			IApplicationServerSingleton getApplicationServerSingleton()
			{
				return applicationServer;
			}

			@Override
			IApplicationServer lookupApplicationServer()
			{
				return server;
			}

			@Override
			INGClientWebsocketSession getWebsocketSession(HttpSession httpSession, int clientnr)
			{
				return clientnr == 3 ? clientSession : null;
			}

			@Override
			void initWebEntry(FilterConfig fc)
			{
				webEntryInitialised = true;
			}

			@Override
			IServiceRegistry getServiceRegistry()
			{
				return serviceRegistry;
			}
		};
	}

	private void requestFor(String uri)
	{
		when(request.getRequestURI()).thenReturn(uri);
		when(request.getRequestURL()).thenReturn(new StringBuffer("http://localhost:8080" + uri));
	}

	private static Solution newSolution() throws Exception
	{
		TestRepository tr = new TestRepository()
		{
		};
		Solution solution = (Solution)tr.createRootObject(tr.createRootObjectMetaData(UUID.randomUUID(), "TestSolution", IRepository.SOLUTIONS, 1, 1));
		solution.setChangeHandler(new ChangeHandler(tr));
		return solution;
	}

	@Test
	void nonGetRequestGoesToTheChain() throws Exception
	{
		when(request.getMethod()).thenReturn("POST");
		requestFor("/solutions/mySol/index.html");

		filter.doFilter(request, response, chain);

		verify(chain).doFilter(request, response);
		verify(response, never()).setContentType(anyString());
	}

	@Test
	void requestWithoutSolutionGoesToTheChain() throws Exception
	{
		requestFor("/spec/mycomponent.spec");
		when(request.getServletPath()).thenReturn("/spec/mycomponent.spec");

		filter.doFilter(request, response, chain);

		verify(chain).doFilter(request, response);
	}

	@Test
	void shortSolutionRequestRedirectsToIndexPage() throws Exception
	{
		requestFor("/solutions/mySol");
		when(request.getQueryString()).thenReturn("a=b");

		filter.doFilter(request, response, chain);

		verify(response).sendRedirect("http://localhost:8080/solutions/mySol/index.html?a=b");
		verify(chain, never()).doFilter(any(), any());
	}

	@Test
	void deeplinkIsRewrittenToQueryParameters() throws Exception
	{
		requestFor("/solutions/mySol/method/doIt/arg/1");

		filter.doFilter(request, response, chain);

		verify(response).sendRedirect("http://localhost:8080/solutions/mySol/index.html?method=doIt&arg=1");
	}

	@Test
	void recordingIsWrittenAsText() throws Exception
	{
		MessageRecorder recorder = new MessageRecorder();
		recorder.addMessage("client1", "first");
		when(applicationServer.getService(IMessagesRecorder.class)).thenReturn(recorder);
		requestFor("/solutions/mySol/client1.recording");

		filter.doFilter(request, response, chain);

		assertAll(
			() -> verify(response).setContentType("text/plain"),
			() -> assertEquals("first\n", written.toString()),
			() -> verify(chain, never()).doFilter(any(), any()));
	}

	@Test
	void unknownRecordingGoesToTheChain() throws Exception
	{
		when(applicationServer.getService(IMessagesRecorder.class)).thenReturn(new MessageRecorder());
		requestFor("/solutions/mySol/nobody.recording");

		filter.doFilter(request, response, chain);

		verify(chain).doFilter(request, response);
	}

	@Test
	void missingApplicationServerGives503() throws Exception
	{
		requestFor("/solutions/mySol/index.html");

		filter.doFilter(request, response, chain);

		verify(response).setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
		verify(chain, never()).doFilter(any(), any());
	}

	@Test
	void missingSolutionGives404() throws Exception
	{
		server = mock(IApplicationServer.class);
		when(applicationServer.getLocalRepository()).thenReturn(mock(IRepository.class));
		requestFor("/solutions/mySol/index.html");

		filter.doFilter(request, response, chain);

		verify(response).setStatus(HttpServletResponse.SC_NOT_FOUND);
		assertTrue(written.toString().contains("Requested solution was not found."));
	}

	@Nested
	class WithClientSession
	{
		private FlattenedSolution fs;

		@BeforeEach
		void mockSession() throws Exception
		{
			Solution solution = newSolution();
			fs = mock(FlattenedSolution.class);
			when(fs.getSolution()).thenReturn(solution);
			when(fs.getName()).thenReturn("mySol");
			INGApplication client = mock(INGApplication.class);
			when(client.getFlattenedSolution()).thenReturn(fs);
			INGClientWebsocketSession wsSession = mock(INGClientWebsocketSession.class);
			when(wsSession.getClient()).thenReturn(client);
			when(request.getSession(false)).thenReturn(mock(HttpSession.class));
			when(request.getParameter("clientnr")).thenReturn("3");
			clientSession = wsSession;
		}

		@Test
		void startupJsIsGeneratedWithTheSolutionSubstitutions() throws Exception
		{
			requestFor("/solutions/mySol/3/main/startup.js");
			when(request.getHeader("X-Forwarded-For")).thenReturn("10.0.0.1");

			filter.doFilter(request, response, chain);

			String js = written.toString();
			assertAll(
				() -> verify(response).setContentType("text/javascript"),
				() -> verify(response).setHeader("Expires", "0"),
				() -> assertTrue(js.contains("window.servoy_remoteaddr = \"10.0.0.1\""), js),
				() -> assertTrue(js.contains("servoy.ngclient.reconnecting"), js),
				() -> assertTrue(js.contains("setPathname(\"/solutions/mySol/index.html\")"), js),
				() -> verify(chain, never()).doFilter(any(), any()));
		}

		@Test
		void unmodifiedStartupJsGives304() throws Exception
		{
			requestFor("/solutions/mySol/3/main/startup.js");
			when(request.getDateHeader("If-Modified-Since")).thenReturn(0L);

			filter.doFilter(request, response, chain);

			verify(response).setStatus(HttpServletResponse.SC_NOT_MODIFIED);
			assertEquals("", written.toString());
		}

		@Test
		void indexPageContainsTheServoyContributionsAndTitle() throws Exception
		{
			requestFor("/solutions/mySol/index.html");
			when(applicationServer.isDeveloperStartup()).thenReturn(true);

			filter.doFilter(request, response, chain);

			String html = written.toString();
			assertAll(
				() -> verify(response).setContentType("text/html"),
				() -> assertTrue(html.contains(">TestSolution</title>"), "the solution name is the fallback title: " + html),
				() -> assertTrue(html.contains("solutions/TestSolution/3/main/setmodule.js"), html),
				() -> assertTrue(html.contains("href=\"css/servoy.css\""), html),
				() -> assertTrue(html.contains("src=\"js/servoy.js\""), html),
				() -> assertTrue(html.contains("src=\"js/debug.js\""), "developer startup adds the debug script: " + html),
				() -> verify(chain, never()).doFilter(any(), any()));
		}
	}

	@Nested
	class Init
	{
		private ServletContext servletContext;
		private FilterConfig filterConfig;

		@BeforeEach
		void mockConfig()
		{
			serviceRegistry = mock(IServiceRegistry.class);
			servletContext = mock(ServletContext.class);
			filterConfig = mock(FilterConfig.class);
			when(filterConfig.getServletContext()).thenReturn(servletContext);
			when(servletContext.getResourceAsStream("/WEB-INF/components.properties"))
				.thenReturn(new ByteArrayInputStream("locations=comp1;comp2".getBytes(StandardCharsets.UTF_8)));
			when(servletContext.getResourceAsStream("/WEB-INF/services.properties"))
				.thenReturn(new ByteArrayInputStream("locations=".getBytes(StandardCharsets.UTF_8)));
		}

		@Test
		void readsTheComponentAndServiceLocations() throws Exception
		{
			filter.init(filterConfig);

			assertAll(
				() -> assertTrue(webEntryInitialised, "the sablo base init runs after the locations are read"),
				() -> assertEquals(List.of("comp1", "comp2"), List.of(filter.getWebComponentBundleNames())),
				() -> assertEquals(0, filter.getServiceBundleNames().length));
		}

		@Test
		void developerStartupSkipsTheInit() throws Exception
		{
			when(applicationServer.isDeveloperStartup()).thenReturn(true);

			filter.init(filterConfig);

			assertEquals(null, filter.getWebComponentBundleNames());
		}

		@Test
		void withoutNg1ResourcesHtmlIsRedirectedToTheNg2Client() throws Exception
		{
			filter.init(filterConfig);
			requestFor("/solutions/mySol/index.html");
			when(request.getQueryString()).thenReturn("a=b");

			filter.doFilter(request, response, chain);

			verify(response).sendRedirect("/solution/mySol/index.html?a=b");
		}

		@Test
		void groupIdIsAppendedToTheContributionUrls(@TempDir Path dir) throws Exception
		{
			File groupId = dir.resolve("groupid.properties").toFile();
			Files.writeString(groupId.toPath(), "groupid=G1");
			when(servletContext.getResource("/js/servoy.js")).thenReturn(dir.toUri().toURL());
			when(servletContext.getResource("/WEB-INF/groupid.properties")).thenReturn(groupId.toURI().toURL());

			filter.init(filterConfig);

			List<String> css = filter.filterCSSContributions(List.of("my.css"));
			List<String> js = filter.filterJSContributions(List.of("my.js"));

			assertAll(
				() -> verify(servletContext).setAttribute(NGClientEntryFilter.SVYGRP, "G1"),
				() -> assertEquals("wro/" + NGClientEntryFilter.SERVOY_CSS_THIRDPARTY_SVYGRP + "G1.css", css.get(0)),
				() -> assertEquals("wro/" + NGClientEntryFilter.SERVOY_CSS_CONTRIBUTIONS_SVYGRP + "G1.css", css.get(css.size() - 1)),
				() -> assertEquals("wro/" + NGClientEntryFilter.SERVOY_THIRDPARTY_SVYGRP + "G1.js", js.get(0)),
				() -> assertTrue(js.contains("sablo/js/websocket.js?svy_gid=G1"), js.toString()),
				() -> assertEquals("wro/" + NGClientEntryFilter.SERVOY_CONTRIBUTIONS_SVYGRP + "G1.js", js.get(js.size() - 1)),
				() -> assertFalse(css.contains("my.css"), "the grouped contributions replace the given ones"));
		}
	}

	@Test
	void contributionsWithoutGroupIdAreThePlainLists()
	{
		List<String> css = filter.filterCSSContributions(List.of("my.css"));
		List<String> js = filter.filterJSContributions(List.of("my.js"));

		assertAll(
			() -> assertEquals(List.of(NGClientEntryFilter.INDEX_3RD_PARTY_CSS[0], "my.css"), css),
			() -> assertEquals(NGClientEntryFilter.INDEX_3RD_PARTY_JS[0], js.get(0)),
			() -> assertTrue(js.contains("js/servoy_app.js")),
			() -> assertEquals("my.js", js.get(js.size() - 1)),
			() -> assertFalse(js.contains("js/debug.js")));
	}

	@Test
	void angularModuleContributionIsReplacedByTheServoyVersion()
	{
		JSONObject entry = new JSONObject().put("name", "angular-animate.min").put("url", "other/angular-animate.js");
		JSONObject other = new JSONObject().put("name", "mylib").put("url", "my/lib.js");

		assertAll(
			() -> assertEquals("js/angular-modules/1.9.3/angular-animate.js", filter.filterContributionEntry(entry).getString("url")),
			() -> assertEquals("my/lib.js", filter.filterContributionEntry(other).getString("url")));
	}

	@Test
	void indexPageResourceIsTheNg1IndexPage() throws Exception
	{
		when(request.getRequestURI()).thenReturn("/solutions/mySol/index.html");
		assertTrue(filter.getIndexPageResource(request).toString().endsWith("com/servoy/j2db/server/ngclient/index.html"));
		verify(request, never()).getServletPath();
		verify(response, never()).setStatus(anyInt());
	}
}
