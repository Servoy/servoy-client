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
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Tests of {@link Rfc5987Util}.
 */
@SuppressWarnings("nls")
class Rfc5987UtilTest
{
	@Test
	void attributeCharactersAreKeptAndOthersArePercentEncoded() throws Exception
	{
		assertAll(
			() -> assertEquals("abcXYZ019!#$&+-.^_`|~", Rfc5987Util.encode("abcXYZ019!#$&+-.^_`|~")),
			() -> assertEquals("my%20file%28%29%2c%3b.txt", Rfc5987Util.encode("my file(),;.txt")),
			() -> assertEquals("%e2%82%ac", Rfc5987Util.encode("\u20ac")));
	}

	@Test
	void encodeUsesTheGivenEncoding() throws Exception
	{
		assertEquals("%e9", Rfc5987Util.encode("\u00e9", StandardCharsets.ISO_8859_1.name()));
	}

	@Test
	void unknownEncodingIsReported()
	{
		assertAll(
			() -> assertThrows(UnsupportedEncodingException.class, () -> Rfc5987Util.encode("a", "no-such-charset")),
			() -> assertThrows(UnsupportedEncodingException.class, () -> Rfc5987Util.decode("a", "no-such-charset")));
	}

	@Test
	void decodeAcceptsUpperAndLowerCaseHexAndSkipsWhitespace() throws Exception
	{
		assertAll(
			() -> assertEquals("\u20ac x", Rfc5987Util.decode("%E2%82%AC%20x", "UTF-8")),
			() -> assertEquals("ab", Rfc5987Util.decode("a b", "UTF-8")));
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "plain", "with space", "\u00fcml\u00e4ut \u20ac 100%", "quote'\"<>" })
	void decodeIsTheInverseOfEncode(String value) throws Exception
	{
		assertEquals(value, Rfc5987Util.decode(Rfc5987Util.encode(value), "UTF-8"));
	}
}
