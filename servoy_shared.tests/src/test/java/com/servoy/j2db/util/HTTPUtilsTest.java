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

package com.servoy.j2db.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * The cache headers of the http responses of the servlets: no caching, and a
 * not modified answer when the client has the resource of the same moment
 * already.
 */
@SuppressWarnings("nls")
class HTTPUtilsTest {
	private final HttpServletRequest request = mock(HttpServletRequest.class);
	private final HttpServletResponse response = mock(HttpServletResponse.class);

	@Test
	void aResponseThatMayNotBeCachedHasToBeRevalidatedAndExpiresAtOnce() {
		HTTPUtils.setNoCacheHeaders(response);

		verify(response).setHeader("Cache-Control", "max-age=0, must-revalidate, proxy-revalidate");
		verify(response).setHeader("Expires", "0");
	}

	@Test
	void extraCacheControlIsAdded() {
		HTTPUtils.setNoCacheHeaders(response, "private");

		verify(response).setHeader("Cache-Control", "max-age=0, must-revalidate, proxy-revalidate,private");
	}

	@Test
	void aResourceTheClientHasOfTheSameSecondIsNotModified() {
		when(Long.valueOf(request.getDateHeader(HTTPUtils.IF_MODIFIED_SINCE)))
				.thenReturn(Long.valueOf(1_700_000_000_000L));

		assertTrue(HTTPUtils.checkAndSetUnmodified(request, response, 1_700_000_000_999L),
				"milliseconds are not compared");

		verify(response).setDateHeader(HTTPUtils.LAST_MODIFIED, 1_700_000_000_000L);
		verify(response).setStatus(HttpServletResponse.SC_NOT_MODIFIED);
	}

	@Test
	void aChangedOrUnknownResourceIsSentAgain() {
		when(Long.valueOf(request.getDateHeader(HTTPUtils.IF_MODIFIED_SINCE)))
				.thenReturn(Long.valueOf(1_600_000_000_000L));
		assertFalse(HTTPUtils.checkAndSetUnmodified(request, response, 1_700_000_000_000L));

		when(Long.valueOf(request.getDateHeader(HTTPUtils.IF_MODIFIED_SINCE))).thenReturn(Long.valueOf(-1));
		assertFalse(HTTPUtils.checkAndSetUnmodified(request, response, 1_700_000_000_000L),
				"the client has nothing yet");

		verify(response, never()).setStatus(HttpServletResponse.SC_NOT_MODIFIED);
		verify(response, org.mockito.Mockito.times(2)).setHeader("Cache-Control",
				"max-age=0, must-revalidate, proxy-revalidate");
		assertEquals("Last-Modified", HTTPUtils.LAST_MODIFIED);
	}
}
