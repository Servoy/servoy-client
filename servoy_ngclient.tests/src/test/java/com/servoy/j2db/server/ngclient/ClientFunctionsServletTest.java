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
import java.util.LinkedHashMap;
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
 * Tests of {@link ClientFunctionsServlet}. The websocket session lookup is a static call, replaced with mockStatic.
 */
@SuppressWarnings("nls")
class ClientFunctionsServletTest
{
	private MockedStatic<WebsocketSessionManager> sessions;
	private HttpServletRequest request;
	private HttpServletResponse response;
	private final StringWriter written = new StringWriter();
	private final ClientFunctionsServlet servlet = new ClientFunctionsServlet();

	@BeforeEach
	void setUp() throws Exception
	{
		sessions = mockStatic(WebsocketSessionManager.class);
		request = mock(HttpServletRequest.class);
		response = mock(HttpServletResponse.class);
		when(response.getWriter()).thenReturn(new PrintWriter(written, true));
		when(request.getRequestURI()).thenReturn("/solution/mySol/4/clientfunctions.js");
	}

	@AfterEach
	void tearDown()
	{
		sessions.close();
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
		sessions.when(() -> WebsocketSessionManager.getSession(WebsocketSessionFactory.CLIENT_ENDPOINT, httpSession, 4)).thenReturn(wsSession);

		servlet.doGet(request, response);

		String js = written.toString();
		assertAll(
			() -> assertTrue(js.startsWith("(function(){\n"), js),
			() -> assertTrue(js.contains("window.svyClientSideFunctions = fns;"), js),
			() -> assertTrue(js.contains("fns['fn1']=function(a){return a;};"), js),
			() -> assertTrue(js.endsWith("})();\n"), js),
			() -> verify(response).setContentType("text/javascript"),
			() -> verify(response).setContentLength(js.length()),
			() -> verify(response, never()).sendError(anyInt()));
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
		sessions.when(() -> WebsocketSessionManager.getSession(eq(WebsocketSessionFactory.CLIENT_ENDPOINT), any(), eq(4)))
			.thenReturn(mock(IWebsocketSession.class));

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
			() -> sessions.verify(() -> WebsocketSessionManager.getSession(any(), any(HttpSession.class), anyInt()), never()));
	}
}
