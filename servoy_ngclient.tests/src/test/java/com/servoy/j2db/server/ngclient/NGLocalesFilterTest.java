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
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Tests of {@link NGLocalesFilter} with mocked servlet objects.
 */
@SuppressWarnings("nls")
class NGLocalesFilterTest
{
	@Nested
	class GenerateLocaleIds
	{
		@Test
		void languageOnlyAddsTheCountryVariantsAndEnglish()
		{
			assertArrayEquals(new String[] { "nl_NL", "nl-NL", "nl", "en" }, NGLocalesFilter.generateLocaleIds("nl"));
		}

		@Test
		void dashSeparatedLocaleGivesBothSeparatorsAndTheLanguage()
		{
			assertArrayEquals(new String[] { "en_US", "en-US", "en", "en" }, NGLocalesFilter.generateLocaleIds("en-US"));
		}

		@Test
		void underscoreSeparatedLocaleGivesBothSeparatorsAndTheLanguage()
		{
			assertArrayEquals(new String[] { "pt_BR", "pt-BR", "pt", "en" }, NGLocalesFilter.generateLocaleIds("pt_BR"));
		}
	}

	@Nested
	class DoFilter
	{
		private HttpServletRequest request;
		private HttpServletResponse response;
		private FilterChain chain;
		private ServletContext context;
		private final ByteArrayOutputStream written = new ByteArrayOutputStream();
		private final NGLocalesFilter filter = new NGLocalesFilter();

		@BeforeEach
		void setUp() throws Exception
		{
			request = mock(HttpServletRequest.class);
			response = mock(HttpServletResponse.class);
			chain = mock(FilterChain.class);
			context = mock(ServletContext.class);
			when(request.getServletContext()).thenReturn(context);
			when(response.getOutputStream()).thenReturn(new ServletOutputStream()
			{
				@Override
				public void write(int b)
				{
					written.write(b);
				}

				@Override
				public boolean isReady()
				{
					return true;
				}

				@Override
				public void setWriteListener(WriteListener writeListener)
				{
				}
			});
		}

		private static ByteArrayInputStream content(String s)
		{
			return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
		}

		@Test
		void requestWithoutLocaleIdGoesToTheChain() throws Exception
		{
			when(request.getServletPath()).thenReturn("/locales/angular/nl.js");

			filter.doFilter(request, response, chain);

			assertAll(
				() -> verify(chain).doFilter(request, response),
				() -> verify(context, never()).getResourceAsStream(any()));
		}

		@Test
		void existingResourceIsServedDirectly() throws Exception
		{
			when(request.getParameter("localeid")).thenReturn("nl");
			when(request.getServletPath()).thenReturn("/locales/angular/nl.js");
			when(context.getResourceAsStream("/locales/angular/nl.js")).thenReturn(content("nl-content"));

			filter.doFilter(request, response, chain);

			assertAll(
				() -> assertEquals("nl-content", written.toString(StandardCharsets.UTF_8)),
				() -> verify(response).setContentType(any()),
				() -> verify(chain, never()).doFilter(any(), any()));
		}

		@Test
		void missingResourceFallsBackToTheFirstExistingLocaleVariant() throws Exception
		{
			when(request.getParameter("localeid")).thenReturn("nl");
			when(request.getServletPath()).thenReturn("/locales/angular/nl.js");
			when(context.getResourceAsStream("/locales/angular/nl-NL.js")).thenReturn(content("nl-NL-content"));
			when(context.getResourceAsStream("/locales/angular/nl.js")).thenReturn(null, content("never-reached"));

			filter.doFilter(request, response, chain);

			assertAll(
				() -> assertEquals("nl-NL-content", written.toString(StandardCharsets.UTF_8)),
				() -> verify(context).getResourceAsStream("/locales/angular/nl_NL.js"),
				() -> verify(context, never()).getResourceAsStream("/locales/angular/en.js"),
				() -> verify(chain, never()).doFilter(any(), any()));
		}

		@Test
		void noVariantFoundGoesToTheChain() throws Exception
		{
			when(request.getParameter("localeid")).thenReturn("xx");
			when(request.getServletPath()).thenReturn("/locales/angular/xx.js");

			filter.doFilter(request, response, chain);

			assertAll(
				() -> verify(context).getResourceAsStream("/locales/angular/en.js"),
				() -> verify(chain).doFilter(request, response),
				() -> assertEquals(0, written.size()));
		}

		@Test
		void pathOutsideTheLocalesFolderIsNotServed() throws Exception
		{
			when(request.getParameter("localeid")).thenReturn("nl");
			when(request.getServletPath()).thenReturn("/locales/../WEB-INF/web.xml");

			filter.doFilter(request, response, chain);

			assertAll(
				() -> verify(context, never()).getResourceAsStream(any()),
				() -> verify(chain).doFilter(request, response));
		}
	}
}
