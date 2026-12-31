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

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The client number comes from the path of the upload request, so a short or non-numeric path must not throw (CWE-20).
 */
@SuppressWarnings("nls")
class TusServletClientNumberTest
{
	@Test
	void numberIsTheSecondPathSegment()
	{
		assertEquals(12, TusServlet.getClientNumber(new String[] { "files", "12", "abc" }));
	}

	@Test
	void emptySecondSegmentMeansNoClient()
	{
		assertEquals(-1, TusServlet.getClientNumber(new String[] { "files", "", "abc" }));
	}

	@Test
	void shortPathIsInvalid()
	{
		assertEquals(TusServlet.INVALID_CLIENT_NUMBER, TusServlet.getClientNumber(new String[] { "files" }));
		assertEquals(TusServlet.INVALID_CLIENT_NUMBER, TusServlet.getClientNumber(new String[0]));
		assertEquals(TusServlet.INVALID_CLIENT_NUMBER, TusServlet.getClientNumber(null));
	}

	@Test
	void nonNumericSegmentIsInvalid()
	{
		assertEquals(TusServlet.INVALID_CLIENT_NUMBER, TusServlet.getClientNumber(new String[] { "files", "abc", "x" }));
		assertEquals(TusServlet.INVALID_CLIENT_NUMBER, TusServlet.getClientNumber(new String[] { "files", "99999999999", "x" }));
	}
}
