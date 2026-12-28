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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import jakarta.servlet.ServletContext;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Mockito mocks of the servlet request, response, session and context for the authentication tests. The session and the context keep
 * their attributes in the map the test passes in, so the test can read what the code under test stored.
 */
@SuppressWarnings("nls")
final class ServletMocks
{
	private ServletMocks()
	{
	}

	/** a session that keeps its attributes in the given map */
	static HttpSession session(Map<String, Object> attributes)
	{
		HttpSession session = mock(HttpSession.class);
		when(session.getAttribute(any())).thenAnswer(invocation -> attributes.get(invocation.getArgument(0)));
		doAnswer(invocation -> attributes.put(invocation.getArgument(0), invocation.getArgument(1))).when(session).setAttribute(any(), any());
		doAnswer(invocation -> attributes.remove(invocation.getArgument(0))).when(session).removeAttribute(any());
		return session;
	}

	/** a servlet context that keeps its attributes in the given map */
	static ServletContext context(Map<String, Object> attributes)
	{
		ServletContext context = mock(ServletContext.class);
		when(context.getAttribute(any())).thenAnswer(invocation -> attributes.get(invocation.getArgument(0)));
		doAnswer(invocation -> attributes.put(invocation.getArgument(0), invocation.getArgument(1))).when(context).setAttribute(any(), any());
		return context;
	}

	/** A request to https://localhost:8080 with the given session and context attributes, no parameters, no cookies and no headers. */
	static final class Request
	{
		private final HttpServletRequest request = mock(HttpServletRequest.class);

		Request(Map<String, Object> sessionAttributes, Map<String, Object> contextAttributes)
		{
			// the session and the context are created first: a mock cannot be stubbed inside the argument of another when(...)
			HttpSession session = ServletMocks.session(sessionAttributes);
			ServletContext context = ServletMocks.context(contextAttributes);
			when(request.getCharacterEncoding()).thenReturn("UTF-8");
			when(request.getContextPath()).thenReturn("");
			when(request.getScheme()).thenReturn("https");
			when(request.getServerName()).thenReturn("localhost");
			when(request.getServerPort()).thenReturn(Integer.valueOf(8080));
			when(request.getLocale()).thenReturn(Locale.ENGLISH);
			when(request.getRemoteAddr()).thenReturn("127.0.0.1");
			when(request.getSession()).thenReturn(session);
			when(request.getSession(anyBoolean())).thenReturn(session);
			when(request.getServletContext()).thenReturn(context);
			when(request.getParameterMap()).thenReturn(Collections.emptyMap());
		}

		/** a servlet context the test created itself, instead of the one built from the attribute map of the constructor */
		Request context(ServletContext context)
		{
			when(request.getServletContext()).thenReturn(context);
			return this;
		}

		Request params(Map<String, String[]> params)
		{
			when(request.getParameterMap()).thenReturn(params);
			when(request.getParameter(any())).thenAnswer(invocation -> {
				String[] values = params.get(invocation.getArgument(0));
				return values != null && values.length > 0 ? values[0] : null;
			});
			return this;
		}

		Request cookies(Cookie... cookies)
		{
			when(request.getCookies()).thenReturn(cookies);
			return this;
		}

		/** the request uri, the request url and the servlet path */
		Request path(String path)
		{
			when(request.getRequestURI()).thenReturn(path);
			when(request.getRequestURL()).thenAnswer(invocation -> new StringBuffer("https://localhost:8080" + path));
			when(request.getServletPath()).thenReturn(path);
			return this;
		}

		Request header(String name, String value)
		{
			when(request.getHeader(name)).thenReturn(value);
			return this;
		}

		Request method(String method)
		{
			when(request.getMethod()).thenReturn(method);
			return this;
		}

		Request queryString(String queryString)
		{
			when(request.getQueryString()).thenReturn(queryString);
			return this;
		}

		Request secure(boolean secure)
		{
			when(request.isSecure()).thenReturn(Boolean.valueOf(secure));
			when(request.getScheme()).thenReturn(secure ? "https" : "http");
			return this;
		}

		/** the session exists only when the code asks for one to be created: getSession(false) gives null */
		Request withoutExistingSession()
		{
			when(request.getSession(false)).thenReturn(null);
			return this;
		}

		/** a request without any session */
		Request withoutSession()
		{
			when(request.getSession()).thenReturn(null);
			when(request.getSession(anyBoolean())).thenReturn(null);
			return this;
		}

		HttpServletRequest build()
		{
			return request;
		}
	}

	/** A response that writes to a writer nobody reads, until the test gives its own writer, cookie list, redirect list or header map. */
	static final class Response
	{
		private final HttpServletResponse response = mock(HttpServletResponse.class);

		Response()
		{
			writer(new PrintWriter(new StringWriter()));
			when(response.getCharacterEncoding()).thenReturn("UTF-8");
		}

		Response writer(PrintWriter writer)
		{
			try
			{
				when(response.getWriter()).thenReturn(writer);
			}
			catch (IOException e)
			{
				throw new UncheckedIOException(e);
			}
			return this;
		}

		Response cookies(List<Cookie> cookies)
		{
			doAnswer(invocation -> cookies.add(invocation.getArgument(0))).when(response).addCookie(any());
			return this;
		}

		Response redirects(List<String> redirects)
		{
			try
			{
				doAnswer(invocation -> redirects.add(invocation.getArgument(0))).when(response).sendRedirect(any());
			}
			catch (IOException e)
			{
				throw new UncheckedIOException(e);
			}
			return this;
		}

		/** the target of every sendRedirect goes to the given consumer */
		Response onRedirect(java.util.function.Consumer<String> redirected)
		{
			try
			{
				doAnswer(invocation -> {
					redirected.accept(invocation.getArgument(0));
					return null;
				}).when(response).sendRedirect(any());
			}
			catch (IOException e)
			{
				throw new UncheckedIOException(e);
			}
			return this;
		}

		/** addHeader and setHeader both add the value to the list of that header */
		Response headers(Map<String, List<String>> headers)
		{
			doAnswer(invocation -> headers.computeIfAbsent(invocation.getArgument(0), name -> new ArrayList<>()).add(invocation.getArgument(1)))
				.when(response).addHeader(any(), any());
			doAnswer(invocation -> headers.computeIfAbsent(invocation.getArgument(0), name -> new ArrayList<>()).add(invocation.getArgument(1)))
				.when(response).setHeader(any(), any());
			return this;
		}

		HttpServletResponse build()
		{
			return response;
		}
	}
}
