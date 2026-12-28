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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.sablo.websocket.IWebsocketSession;
import org.sablo.websocket.WebsocketSessionManager;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Tests of {@link ClientFunctionsServlet}. The websocket session comes in through the package-private getWebsocketSession()
 * of the servlet, which the tests override.
 */
@SuppressWarnings("nls")
class ClientFunctionsServletTest
{
	private HttpServletRequest request;
	private HttpServletResponse response;
	private final StringWriter written = new StringWriter();
	/** the session the servlet finds, null when there is none */
	private IWebsocketSession foundSession;
	/** the client numbers the servlet asked a session for */
	private final List<Integer> lookups = new ArrayList<>();
	private HttpSession lookedUpIn;
	private final ClientFunctionsServlet servlet = new ClientFunctionsServlet()
	{
		@Override
		IWebsocketSession getWebsocketSession(HttpSession httpSession, int clientNr)
		{
			lookedUpIn = httpSession;
			lookups.add(Integer.valueOf(clientNr));
			return foundSession;
		}
	};

	@BeforeEach
	void setUp() throws Exception
	{
		request = mock(HttpServletRequest.class);
		response = mock(HttpServletResponse.class);
		when(response.getWriter()).thenReturn(new PrintWriter(written, true));
		when(request.getRequestURI()).thenReturn("/solution/mySol/4/clientfunctions.js");
	}

	@Test
	void clientFunctionsOfTheSessionAreWrittenAsScript() throws Exception
	{
		HttpSession httpSession = mock(HttpSession.class);
		when(request.getSession(false)).thenReturn(httpSession);
		INGApplication client = mock(INGApplication.class);
		Map<String, String> functions = new LinkedHashMap<>();
		functions.put("function(a){return a;}", "fn1");
		when(client.getClientFunctions()).thenReturn(functions);
		INGClientWebsocketSession wsSession = mock(INGClientWebsocketSession.class);
		when(wsSession.getClient()).thenReturn(client);
		foundSession = wsSession;

		servlet.doGet(request, response);

		String js = written.toString();
		assertAll(
			() -> assertTrue(js.startsWith("(function(){\n"), js),
			() -> assertTrue(js.contains("window.svyClientSideFunctions = fns;"), js),
			() -> assertTrue(js.contains("fns['fn1']=function(a){return a;};"), js),
			() -> assertTrue(js.endsWith("})();\n"), js),
			() -> verify(response).setContentType("text/javascript"),
			() -> verify(response).setContentLength(js.length()),
			() -> verify(response, never()).sendError(anyInt()),
			() -> assertEquals(List.of(4), lookups),
			() -> assertSame(httpSession, lookedUpIn));
	}

	@Test
	void missingHttpSessionGivesNotFound() throws Exception
	{
		servlet.doGet(request, response);

		assertAll(
			() -> verify(response).sendError(HttpServletResponse.SC_NOT_FOUND),
			() -> assertEquals("", written.toString()));
	}

	@Test
	void sessionThatIsNotAnNGClientSessionGivesNotFound() throws Exception
	{
		when(request.getSession(false)).thenReturn(mock(HttpSession.class));
		foundSession = mock(IWebsocketSession.class);

		servlet.doGet(request, response);

		verify(response).sendError(HttpServletResponse.SC_NOT_FOUND);
	}

	@Test
	void uriWithoutClientNrGivesNotFound() throws Exception
	{
		when(request.getRequestURI()).thenReturn("/clientfunctions.js");
		when(request.getSession(false)).thenReturn(mock(HttpSession.class));

		servlet.doGet(request, response);

		assertAll(
			() -> verify(response).sendError(HttpServletResponse.SC_NOT_FOUND),
			() -> assertTrue(lookups.isEmpty(), "no session lookup without a client number"));
	}
}
