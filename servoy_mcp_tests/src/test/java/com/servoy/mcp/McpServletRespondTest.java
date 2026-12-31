package com.servoy.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.PrintWriter;
import java.io.StringWriter;

import org.junit.jupiter.api.Test;

import jakarta.servlet.http.HttpServletResponse;

/**
 * The error body contains the solution name from the url, so it has to be valid JSON whatever that name holds (CWE-116).
 */
@SuppressWarnings("nls")
public class McpServletRespondTest
{
	private static String body(String message) throws Exception
	{
		HttpServletResponse response = mock(HttpServletResponse.class);
		StringWriter out = new StringWriter();
		when(response.getWriter()).thenReturn(new PrintWriter(out));
		McpServlet.respond(response, HttpServletResponse.SC_NOT_FOUND, message);
		verify(response).setStatus(HttpServletResponse.SC_NOT_FOUND);
		verify(response).setContentType("application/json");
		return out.toString();
	}

	@Test
	public void plainMessage() throws Exception
	{
		assertEquals("{\"error\":\"No solution 'abc'\"}", body("No solution 'abc'"));
	}

	@Test
	public void quotesAndBackslashesAreEscaped() throws Exception
	{
		assertEquals("{\"error\":\"a\\\"b\\\\c\"}", body("a\"b\\c"));
	}

	@Test
	public void controlCharactersAreEscaped() throws Exception
	{
		assertEquals("{\"error\":\"x\\ny\\u0001z\"}", body("x\ny\u0001z"));
	}
}
