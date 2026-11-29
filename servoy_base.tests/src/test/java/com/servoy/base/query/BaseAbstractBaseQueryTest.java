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

package com.servoy.base.query;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests for the static helpers in {@link BaseAbstractBaseQuery}.
 */
@SuppressWarnings("nls")
class BaseAbstractBaseQueryTest
{
	@Test
	void generateAliasKeepsOnlyLettersAndDigitsAndAddsACounter()
	{
		String alias = BaseAbstractBaseQuery.generateAlias("my-table_1");
		assertTrue(alias.startsWith("mytable1"), alias);
		assertTrue(alias.length() > "mytable1".length(), "a counter is appended: " + alias);
	}

	@Test
	void generateAliasIsUniquePerCall()
	{
		assertNotEquals(BaseAbstractBaseQuery.generateAlias("t"), BaseAbstractBaseQuery.generateAlias("t"));
	}

	@Test
	void generateAliasForANameWithoutLettersOrDigitsUsesTPrefix()
	{
		assertTrue(BaseAbstractBaseQuery.generateAlias("-_-").startsWith("T_"));
		assertTrue(BaseAbstractBaseQuery.generateAlias(null).startsWith("T_"));
	}

	@Test
	void hashCodeOfObjectArrayHandlesNullsAndContent()
	{
		assertEquals(0, BaseAbstractBaseQuery.hashCode((Object[])null));
		assertEquals(BaseAbstractBaseQuery.hashCode(new Object[] { "a", null }), BaseAbstractBaseQuery.hashCode(new Object[] { "a", null }));
		assertNotEquals(BaseAbstractBaseQuery.hashCode(new Object[] { "a" }), BaseAbstractBaseQuery.hashCode(new Object[] { "b" }));
	}

	@Test
	void hashCodeOfIntArray()
	{
		assertEquals(0, BaseAbstractBaseQuery.hashCode((int[])null));
		assertEquals(BaseAbstractBaseQuery.hashCode(new int[] { 1, 2 }), BaseAbstractBaseQuery.hashCode(new int[] { 1, 2 }));
		assertNotEquals(BaseAbstractBaseQuery.hashCode(new int[] { 1, 2 }), BaseAbstractBaseQuery.hashCode(new int[] { 2, 1 }));
	}

	@Test
	void arrayEqualsComparesNestedArraysByContent()
	{
		Object[][] a = { { 1, "x" }, { new Object[] { 2 } } };
		Object[][] b = { { 1, "x" }, { new Object[] { 2 } } };
		assertTrue(BaseAbstractBaseQuery.arrayEquals(a, b));
		assertTrue(BaseAbstractBaseQuery.arrayEquals(a, a));
		assertTrue(BaseAbstractBaseQuery.arrayEquals(null, null));
	}

	@Test
	void arrayEqualsDetectsDifferences()
	{
		assertFalse(BaseAbstractBaseQuery.arrayEquals(null, new Object[0]));
		assertFalse(BaseAbstractBaseQuery.arrayEquals(new Object[] { 1 }, new Object[] { 1, 2 }));
		assertFalse(BaseAbstractBaseQuery.arrayEquals(new Object[][] { { 1 } }, new Object[][] { { 2 } }));
		assertTrue(BaseAbstractBaseQuery.arrayEquals("x", "x"));
		assertFalse(BaseAbstractBaseQuery.arrayEquals("x", "y"));
	}

	@Test
	void arrayHashcodeIsBasedOnContentForTwoDimensionalArrays()
	{
		// equal Object[][] values must give the same hash, otherwise conditions that are equal()
		// (they keep their values as Object[][]) break the equals/hashCode contract
		Object[][] a = { { 1, "x" }, { 2 } };
		Object[][] b = { { 1, "x" }, { 2 } };
		assertEquals(BaseAbstractBaseQuery.arrayHashcode(a), BaseAbstractBaseQuery.arrayHashcode(b));
		assertNotEquals(BaseAbstractBaseQuery.arrayHashcode(a), BaseAbstractBaseQuery.arrayHashcode(new Object[][] { { 1, "y" }, { 2 } }));
	}

	@Test
	void arrayHashcodeForOneDimensionalArraysAndScalars()
	{
		assertEquals(0, BaseAbstractBaseQuery.arrayHashcode(null));
		assertEquals(BaseAbstractBaseQuery.arrayHashcode(new Object[] { 1, null }), BaseAbstractBaseQuery.arrayHashcode(new Object[] { 1, null }));
		assertEquals("abc".hashCode(), BaseAbstractBaseQuery.arrayHashcode("abc"));
	}

	@Test
	void toStringFormatsNullsArraysAndBytes()
	{
		assertEquals("<null>", BaseAbstractBaseQuery.toString(null));
		assertEquals("[1,<null>,[a,b]]", BaseAbstractBaseQuery.toString(new Object[] { 1, null, new Object[] { "a", "b" } }));
		assertEquals("[3,4]", BaseAbstractBaseQuery.toString(new int[] { 3, 4 }));
		assertEquals("0x00ff10", BaseAbstractBaseQuery.toString(new byte[] { 0, (byte)0xff, 0x10 }));
		assertEquals("text", BaseAbstractBaseQuery.toString("text"));
	}

	@Test
	void encodeHex()
	{
		assertEquals("0a1b", new String(BaseAbstractBaseQuery.encodeHex(new byte[] { 0x0a, 0x1b })));
		assertEquals("", new String(BaseAbstractBaseQuery.encodeHex(new byte[0])));
	}
}
