/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2012 Servoy BV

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


import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import com.servoy.j2db.util.FormatParser.ParsedFormat;

/**
 * @author jcompagner
 *
 */
public class FormatParserTest
{
	@Test
	public void testUpperCaseTextFormat()
	{
		ParsedFormat pf = FormatParser.parseFormatProperty("|U");
		assertTrue(pf.isAllUpperCase());
		assertFalse(pf.isAllLowerCase());
		assertFalse(pf.isMask());
		assertFalse(pf.isNumberValidator());
		assertFalse(pf.isRaw());
		assertFalse(pf.hasEditFormat());
//		assertNull(pf.getAllowedCharacters());
		assertNull(pf.getDateMask());
		assertNull(pf.getPlaceHolderString());
		assertNull(pf.getUIConverterName());
		assertNull(pf.getDisplayFormat());
		assertNull(pf.getEditFormat());
	}

	@Test
	public void testAllNumberTextFormat()
	{
		ParsedFormat pf = FormatParser.parseFormatProperty("|#");
		assertTrue(pf.isNumberValidator());
		assertFalse(pf.isAllLowerCase());
		assertFalse(pf.isAllUpperCase());
		assertFalse(pf.isMask());
		assertFalse(pf.isRaw());
		assertFalse(pf.hasEditFormat());
//		assertNull(pf.getAllowedCharacters());
		assertNull(pf.getDateMask());
		assertNull(pf.getPlaceHolderString());
		assertNull(pf.getUIConverterName());
		assertNull(pf.getDisplayFormat());
		assertNull(pf.getEditFormat());
	}

	@Test
	public void testLowerCaseTextFormat()
	{
		ParsedFormat pf = FormatParser.parseFormatProperty("|L");
		assertTrue(pf.isAllLowerCase());
		assertFalse(pf.isAllUpperCase());
		assertFalse(pf.isMask());
		assertFalse(pf.isNumberValidator());
		assertFalse(pf.isRaw());
		assertFalse(pf.hasEditFormat());
//		assertNull(pf.getAllowedCharacters());
		assertNull(pf.getDateMask());
		assertNull(pf.getPlaceHolderString());
		assertNull(pf.getUIConverterName());
		assertNull(pf.getDisplayFormat());
		assertNull(pf.getEditFormat());
	}

	@Test
	public void testNumberTextFormat()
	{
		ParsedFormat pf = FormatParser.parseFormatProperty("####");
		assertFalse(pf.isAllLowerCase());
		assertFalse(pf.isAllUpperCase());
		assertFalse(pf.isMask());
		assertFalse(pf.isNumberValidator());
		assertFalse(pf.isRaw());
		assertFalse(pf.hasEditFormat());
//		assertNull(pf.getAllowedCharacters());
		assertNull(pf.getDateMask());
		assertNull(pf.getPlaceHolderString());
		assertNull(pf.getUIConverterName());
		assertNull(pf.getEditFormat());
		assertEquals("####", pf.getDisplayFormat());
	}

	@Test
	public void testNumberWithPlaceHolderTextFormat()
	{
		ParsedFormat pf = FormatParser.parseFormatProperty("####|1234");
		assertFalse(pf.isAllLowerCase());
		assertFalse(pf.isAllUpperCase());
		assertFalse(pf.isMask());
		assertFalse(pf.isNumberValidator());
		assertFalse(pf.isRaw());
//		assertNull(pf.getAllowedCharacters());
		assertNull(pf.getDateMask());
		assertNull(pf.getUIConverterName());
		assertTrue(pf.hasEditFormat());
		assertEquals("1234", pf.getEditFormat());
		assertEquals("1234", pf.getPlaceHolderString());
		assertEquals("####", pf.getDisplayFormat());
	}

	@Test
	public void testTextFormatWithRaw()
	{
		ParsedFormat pf = FormatParser.parseFormatProperty("****|raw");
		assertFalse(pf.isAllLowerCase());
		assertFalse(pf.isAllUpperCase());
		assertFalse(pf.isMask());
		assertFalse(pf.isNumberValidator());
		assertTrue(pf.isRaw());
//		assertNull(pf.getAllowedCharacters());
		assertNull(pf.getDateMask());
		assertNull(pf.getUIConverterName());
		assertFalse(pf.hasEditFormat());
		assertNull(pf.getEditFormat());
		assertNull(pf.getPlaceHolderString());
		assertEquals("****", pf.getDisplayFormat());
	}

	@Test
	public void testTextFormatWithPlaceHolderAndRaw()
	{
		ParsedFormat pf = FormatParser.parseFormatProperty("****|1234|raw");
		assertFalse(pf.isAllLowerCase());
		assertFalse(pf.isAllUpperCase());
		assertFalse(pf.isMask());
		assertFalse(pf.isNumberValidator());
		assertTrue(pf.isRaw());
//		assertNull(pf.getAllowedCharacters());
		assertNull(pf.getDateMask());
		assertNull(pf.getUIConverterName());
		assertTrue(pf.hasEditFormat());
		assertEquals("1234", pf.getEditFormat());
		assertEquals("1234", pf.getPlaceHolderString());
		assertEquals("****", pf.getDisplayFormat());
	}

	@Test
	public void testDateFormat()
	{
		ParsedFormat pf = FormatParser.parseFormatProperty("dd-MM-yyyy");
		assertFalse(pf.isAllLowerCase());
		assertFalse(pf.isAllUpperCase());
		assertFalse(pf.isMask());
		assertFalse(pf.isNumberValidator());
		assertFalse(pf.isRaw());
//		assertNull(pf.getAllowedCharacters());
		assertNull(pf.getDateMask());
		assertNull(pf.getUIConverterName());
		assertFalse(pf.hasEditFormat());
		assertNull(pf.getEditFormat());
		assertNull(pf.getPlaceHolderString());
		assertEquals("dd-MM-yyyy", pf.getDisplayFormat());
	}

	@Test
	public void testDateFormatAsMask()
	{
		ParsedFormat pf = FormatParser.parseFormatProperty("dd-MM-yyyy|mask");
		assertFalse(pf.isAllLowerCase());
		assertFalse(pf.isAllUpperCase());
		assertTrue(pf.isMask());
		assertFalse(pf.isNumberValidator());
		assertFalse(pf.isRaw());
//		assertNull(pf.getAllowedCharacters());
		assertEquals("##-##-####", pf.getDateMask());
		assertNull(pf.getUIConverterName());
		assertFalse(pf.hasEditFormat());
		assertNull(pf.getEditFormat());
		assertNull(pf.getPlaceHolderString());
		assertEquals("dd-MM-yyyy", pf.getDisplayFormat());
	}

}
