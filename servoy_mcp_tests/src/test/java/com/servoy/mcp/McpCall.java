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
package com.servoy.mcp;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * One JSON-RPC call, put through a solution's MCP server the way an agent would send it.
 *
 * <p>No socket is involved, and no server is deployed: the call is handed to an
 * {@link McpSolutionServer} directly. What is on trial is the protocol - that a real
 * <code>tools/list</code> comes back listing real tools, that a <code>tools/call</code> reaches the
 * function and returns what it returned - and none of that becomes more true for having travelled
 * over TCP.</p>
 *
 * <p>The request and response are Mockito mocks rather than hand-written stubs. The servlet API is
 * wide and the SDK's transport touches a small part of it; a mock answers what it was told to answer
 * and returns nothing for the rest, which is both shorter and less likely to lie than several hundred
 * lines of generated overrides.</p>
 *
 * @author Servoy
 */
final class McpCall
{
	private final String body;
	private final int status;
	private final Map<String, String> headers;

	private McpCall(String body, int status, Map<String, String> headers)
	{
		this.body = body;
		this.status = status;
		this.headers = headers;
	}

	/** The response body, as the agent would receive it. */
	String body()
	{
		return body;
	}

	/** The HTTP status the server set. */
	int status()
	{
		return status;
	}

	/** A response header the server set, or <code>null</code> when it set none by that name. */
	String header(String name)
	{
		return headers.get(name.toLowerCase());
	}

	/** Whether the body mentions the given text - enough for what these tests assert. */
	boolean contains(String text)
	{
		return body != null && body.contains(text);
	}

	/**
	 * Asks the solution for its catalogue of tools.
	 */
	static McpCall toolsList(McpSolutionServer server) throws Exception
	{
		return post(server, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}", null); //$NON-NLS-1$
	}

	/**
	 * Calls one tool, on behalf of whoever the token belongs to.
	 *
	 * @param token the bearer token, or <code>null</code> to send none at all
	 */
	static McpCall callTool(McpSolutionServer server, String toolName, String argumentsJson, String token) throws Exception
	{
		String payload = "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":\"" + //$NON-NLS-1$
			toolName + "\",\"arguments\":" + (argumentsJson == null ? "{}" : argumentsJson) + "}}"; //$NON-NLS-1$ //$NON-NLS-2$ //$NON-NLS-3$

		return post(server, payload, token);
	}

	/**
	 * Sends a raw JSON-RPC payload to one solution's server.
	 */
	@SuppressWarnings("nls")
	static McpCall post(McpSolutionServer server, String payload, String token) throws Exception
	{
		Map<String, String> headers = new HashMap<String, String>();
		// SDK 2.0.1 refuses anything that does not ask for both; 1.1.2 did not
		headers.put("accept", "application/json, text/event-stream");
		headers.put("content-type", "application/json");
		if (token != null) headers.put("authorization", "Bearer " + token);

		StringWriter written = new StringWriter();
		int[] status = new int[] { HttpServletResponse.SC_OK };
		Map<String, String> responseHeaders = new HashMap<String, String>();

		// the transport matches on the URI ending with the solution's endpoint, so a call meant for
		// one solution cannot be answered by another
		String uri = "/servoy-service/" + McpRuntime.WEBSERVICE_NAME + "/" + server.getSolutionName();

		HttpServletRequest request = request(uri, payload, headers);
		HttpServletResponse response = response(written, status, responseHeaders);

		server.service(request, response);

		return new McpCall(written.toString(), status[0], responseHeaders);
	}

	@SuppressWarnings("nls")
	private static HttpServletRequest request(final String uri, final String payload, final Map<String, String> headers) throws Exception
	{
		final BufferedReader reader = new BufferedReader(new StringReader(payload));

		// the SDK's transport reads the body as a stream, not as a reader; offering only getReader()
		// leaves it with a null stream, and every call dies before it is even parsed
		final ByteArrayInputStream body = new ByteArrayInputStream(payload.getBytes(StandardCharsets.UTF_8));
		final ServletInputStream stream = new ServletInputStream()
		{
			@Override
			public int read()
			{
				return body.read();
			}

			@Override
			public boolean isFinished()
			{
				return body.available() == 0;
			}

			@Override
			public boolean isReady()
			{
				return true;
			}

			@Override
			public void setReadListener(ReadListener listener)
			{
				// read synchronously; there is nothing to notify
			}
		};

		// what is not stubbed answers null, 0 or false
		HttpServletRequest request = mock(HttpServletRequest.class, withSettings().name("McpCall request " + uri));
		when(request.getMethod()).thenReturn("POST");
		when(request.getPathInfo()).thenReturn(uri);
		when(request.getRequestURI()).thenReturn(uri);
		when(request.getServletPath()).thenReturn(uri);
		when(request.getHeader(anyString())).thenAnswer(invocation -> headers.get(invocation.<String> getArgument(0).toLowerCase()));
		when(request.getHeaders(anyString())).thenAnswer(invocation -> {
			String value = headers.get(invocation.<String> getArgument(0).toLowerCase());
			return value == null ? Collections.emptyEnumeration() : Collections.enumeration(Collections.singletonList(value));
		});
		when(request.getHeaderNames()).thenAnswer(invocation -> Collections.enumeration(headers.keySet()));
		when(request.getContentType()).thenReturn(headers.get("content-type"));
		when(request.getCharacterEncoding()).thenReturn("UTF-8");
		when(request.getReader()).thenReturn(reader);
		when(request.getInputStream()).thenReturn(stream);
		when(request.getProtocol()).thenReturn("HTTP/1.1");
		when(request.isAsyncSupported()).thenReturn(Boolean.FALSE);
		when(request.getContentLength()).thenReturn(Integer.valueOf(payload.length()));
		when(request.getContentLengthLong()).thenReturn(Long.valueOf(payload.length()));
		when(request.getAttributeNames()).thenAnswer(invocation -> Collections.<String> emptyEnumeration());
		return request;
	}

	@SuppressWarnings("nls")
	private static HttpServletResponse response(final StringWriter written, final int[] status, final Map<String, String> responseHeaders)
		throws Exception
	{
		final PrintWriter writer = new PrintWriter(written);

		HttpServletResponse response = mock(HttpServletResponse.class, withSettings().name("McpCall response"));
		when(response.getWriter()).thenReturn(writer);
		doAnswer(invocation -> {
			status[0] = invocation.<Integer> getArgument(0).intValue();
			writer.flush();
			return null;
		}).when(response).setStatus(anyInt());
		doAnswer(invocation -> {
			status[0] = invocation.<Integer> getArgument(0).intValue();
			writer.flush();
			return null;
		}).when(response).sendError(anyInt());
		doAnswer(invocation -> {
			status[0] = invocation.<Integer> getArgument(0).intValue();
			if (invocation.getArgument(1) != null) writer.write(String.valueOf(invocation.getArgument(1)));
			writer.flush();
			return null;
		}).when(response).sendError(anyInt(), anyString());
		doAnswer(invocation -> responseHeaders.put(invocation.<String> getArgument(0).toLowerCase(), invocation.<String> getArgument(1)))
			.when(response).setHeader(anyString(), anyString());
		doAnswer(invocation -> responseHeaders.put(invocation.<String> getArgument(0).toLowerCase(), invocation.<String> getArgument(1)))
			.when(response).addHeader(anyString(), anyString());
		when(response.getStatus()).thenAnswer(invocation -> Integer.valueOf(status[0]));
		doAnswer(invocation -> {
			writer.flush();
			return null;
		}).when(response).flushBuffer();
		return response;
	}
}
