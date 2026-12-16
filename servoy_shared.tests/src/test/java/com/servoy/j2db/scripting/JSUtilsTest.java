/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2024 Servoy BV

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

package com.servoy.j2db.scripting;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.IApplication;

/**
 * The string, number, date, hash and encoding functions of the scripting object
 * {@link JSUtils} (the "utils" of a solution), with a mocked application that
 * has a locale and a time zone.
 */
@SuppressWarnings("nls")
class JSUtilsTest {
	private JSUtils utils;
	private Context cx;

	@BeforeEach
	void setUp() {
		cx = Context.enter();
		IApplication application = mock(IApplication.class);
		when(application.getLocale()).thenReturn(Locale.US);
		when(application.getTimeZone()).thenReturn(TimeZone.getTimeZone("UTC"));
		utils = new JSUtils(application);
	}

	@AfterEach
	void tearDown() {
		utils.destroy();
		Context.exit();
	}

	@Test
	void wordsAreTakenFromTheLeftMiddleAndRight() throws Exception {
		assertEquals("one two", utils.js_stringLeftWords("one two three", Integer.valueOf(2)));
		assertEquals("two three",
				utils.js_stringMiddleWords("one two three four", Integer.valueOf(2), Integer.valueOf(2)));
		assertEquals("two three", utils.js_stringRightWords("one two three", Integer.valueOf(2)));
		assertEquals("", utils.js_stringLeftWords(null, Integer.valueOf(2)));
		assertEquals("", utils.js_stringMiddleWords("a b", null, Integer.valueOf(1)));
		assertEquals("", utils.js_stringRightWords("a b", null));
		assertEquals(3, utils.js_stringWordCount("one two\nthree\tfour".replace("\tfour", "")));
		assertEquals(-1, utils.js_stringWordCount(null));
	}

	@Test
	void patternsAndPositionsAreCountedFromOne() throws Exception {
		assertEquals(2, utils.js_stringPatternCount("abababa", "aba"));
		assertEquals(-1, utils.js_stringPatternCount("abc", ""));
		assertEquals(-1, utils.js_stringPatternCount(null, "a"));
		assertEquals(2, utils.js_stringPatternCount("a1a1", (Object) "1"));
		assertEquals(2, utils.js_stringPatternCount("a1a1", (Object) Double.valueOf(1)));
		assertEquals(-1, utils.js_stringPatternCount("a1a1", (Object) Boolean.TRUE));

		assertEquals(5, utils.js_stringPosition("abcabc", "bc", Integer.valueOf(1), Integer.valueOf(2)));
		assertEquals(2, utils.js_stringPosition("abcabc", "bc", Integer.valueOf(1), Integer.valueOf(1)));
		assertEquals(-1, utils.js_stringPosition("abcabc", "bc", Integer.valueOf(20), Integer.valueOf(1)));
		assertEquals(-1, utils.js_stringPosition("abcabc", "bc", Integer.valueOf(1), Integer.valueOf(3)));
		assertEquals(5, utils.js_stringPosition("abcabc", "bc", Integer.valueOf(6), Integer.valueOf(-1)));
		assertEquals(-1, utils.js_stringPosition(null, "bc", Integer.valueOf(1), Integer.valueOf(1)));
		assertEquals(2, utils.js_stringPosition("abcabc", (Object) "bc", Integer.valueOf(1), Integer.valueOf(1)));
		assertEquals(-1,
				utils.js_stringPosition("abcabc", (Object) Boolean.TRUE, Integer.valueOf(1), Integer.valueOf(1)));
	}

	@Test
	void partsOfAStringAreReplacedLeftMiddleAndRight() throws Exception {
		assertEquals("aXef", utils.js_stringIndexReplace("abcdef", Integer.valueOf(2), Integer.valueOf(3), "X"));
		assertEquals("abcdef", utils.js_stringIndexReplace("abcdef", Integer.valueOf(20), Integer.valueOf(3), "X"),
				"out of range: unchanged");
		assertEquals("", utils.js_stringIndexReplace(null, Integer.valueOf(1), Integer.valueOf(1), "X"));
		assertEquals("a1ef", utils.js_stringIndexReplace("abcdef", Integer.valueOf(2), Integer.valueOf(3),
				(Object) Double.valueOf(1)));
		assertEquals("abcdef",
				utils.js_stringIndexReplace("abcdef", Integer.valueOf(2), Integer.valueOf(3), (Object) Boolean.TRUE));

		assertEquals("a+b+c", utils.js_stringReplace("a-b-c", "-", "+"));
		assertEquals("a1b1c", utils.js_stringReplace("a-b-c", "-", (Object) Double.valueOf(1)));
		assertEquals("a-b-c", utils.js_stringReplace("a-b-c", "-", (Object) Boolean.TRUE));
		assertEquals("", utils.js_stringReplace(null, "-", "+"));

		assertEquals("abc", utils.js_stringLeft("abcdef", Integer.valueOf(3)));
		assertEquals("abcdef", utils.js_stringLeft("abcdef", Integer.valueOf(30)));
		assertEquals("", utils.js_stringLeft(null, Integer.valueOf(3)));
		assertEquals("bcd", utils.js_stringMiddle("abcdef", Integer.valueOf(2), Integer.valueOf(3)));
		assertEquals("ef", utils.js_stringMiddle("abcdef", Integer.valueOf(5), Integer.valueOf(10)));
		assertEquals("", utils.js_stringMiddle(null, Integer.valueOf(1), Integer.valueOf(1)));
		assertEquals("ef", utils.js_stringRight("abcdef", Integer.valueOf(2)));
		assertEquals("abcdef", utils.js_stringRight("abcdef", Integer.valueOf(30)));
		assertEquals("", utils.js_stringRight(null, Integer.valueOf(2)));
	}

	@Test
	void textIsTrimmedEscapedAndCapitalised() throws Exception {
		assertEquals("a b", utils.js_stringTrim("  a b "));
		assertEquals("", utils.js_stringTrim((String) null));
		assertEquals("1", utils.js_stringTrim((Object) Double.valueOf(1)));
		assertEquals("x", utils.js_stringTrim((Object) " x "));
		assertEquals("", utils.js_stringTrim((Object) null));

		assertEquals("&lt;a&gt; &amp; b", utils.js_stringEscapeMarkup("<a> & b"));
		assertEquals("a&nbsp;b", utils.js_stringEscapeMarkup("a b", Boolean.TRUE));
		assertNull(utils.js_stringEscapeMarkup(null));
		assertEquals("Hello World", utils.js_stringInitCap("hello world"));
		assertEquals("A", utils.js_getUnicodeCharacter(65));
	}

	@Test
	void textIsConvertedToANumber() throws Exception {
		assertEquals(1234.56, utils.js_stringToNumber("1,234.56"), 0.0001, "the grouping separator is dropped");
		assertEquals(1234.56, utils.js_stringToNumber("1.234,56", ","), 0.0001);
		assertEquals(0, utils.js_stringToNumber((String) null), 0.0001);
		assertEquals(0, utils.js_stringToNumber("none"), 0.0001);
		assertEquals(7.5, utils.js_stringToNumber((Object) Double.valueOf(7.5)), 0.0001);
		assertEquals(42, utils.js_stringToNumber((Object) "42"), 0.0001);
		assertEquals(0, utils.js_stringToNumber((Object) null), 0.0001);
	}

	@Test
	void numbersAreFormattedWithDigitsOrAPattern() throws Exception {
		assertEquals("3.14", utils.numberFormat(Double.valueOf(3.14159), "0.00"));
		assertEquals("3.1", utils.numberFormat(Double.valueOf(3.14159), "0.0", "en", "US"));
		assertEquals("3,14", utils.numberFormat(Double.valueOf(3.14159), "0.00", "nl", null));
		assertEquals("2.5", utils.numberFormat(Double.valueOf(2.5), (String) null));
		assertEquals("", utils.numberFormat(null, "0.00"));
		assertEquals("2.5", utils.numberFormat(Double.valueOf(2.5), (Number) null));
		assertEquals("", utils.numberFormat(null, Integer.valueOf(2)));
		assertEquals("2.5", utils.numberFormat(Double.valueOf(2.5), (Number) null, "en", "US"));
		assertEquals("2.50", utils.numberFormat(Double.valueOf(2.5), Integer.valueOf(2)));
		assertEquals("2,50", utils.numberFormat(Double.valueOf(2.5), Integer.valueOf(2), "nl", "NL"));

		assertEquals("1.50", utils.js_numberFormat(Double.valueOf(1.5), Integer.valueOf(2)));
		assertEquals("2", utils.js_numberFormat("1.5", "0"));
		assertEquals("1.5", utils.js_numberFormat(Double.valueOf(1.5), Boolean.TRUE));
		assertEquals("", utils.js_numberFormat(null, "0"));
		assertEquals(new BigDecimal("12345678901234567890.5"), utils.createLargeNumber("12345678901234567890.5"));
	}

	@Test
	void textIsFormattedWithParametersOrAMask() throws Exception {
		assertEquals("3 items", utils.js_stringFormat("%d items", new Object[] { Integer.valueOf(3) }));
		assertEquals("2", utils.js_stringFormat("%.0f", new Object[] { Integer.valueOf(2) }),
				"an integer is converted for a float conversion");
		assertEquals("x and 2", utils.js_stringFormat("%s and %d", new Object[] { "x", Integer.valueOf(2) }));
		assertEquals("plain", utils.js_stringFormat("plain", (Object[]) null));
		assertNull(utils.js_stringFormat(null, new Object[0]));
		assertEquals("(123) 456-7890", utils.js_stringFormat("1234567890", "(###) ###-####"));
	}

	@Test
	void datesAreParsedAndFormattedInATimeZone() throws Exception {
		Date parsed = utils.js_parseDate("2026-03-04 10:15", "yyyy-MM-dd HH:mm");
		assertEquals("2026-03-04 10:15", utils.dateFormat(parsed, "yyyy-MM-dd HH:mm", "UTC"));
		assertEquals("2026-03-04 11:15", utils.dateFormat(parsed, "yyyy-MM-dd HH:mm", "GMT+1"));
		assertEquals("2026-03-04 10:15", utils.dateFormat(parsed, "yyyy-MM-dd HH:mm", null),
				"the time zone of the client");
		assertEquals("2026-03-04 10:15", utils.dateFormat(parsed, "yyyy-MM-dd HH:mm", "UTC", "en", "US"));
		assertEquals("Wednesday", utils.dateFormat(parsed, "EEEE", "UTC", "en", "US"));
		assertEquals("woensdag", utils.dateFormat(parsed, "EEEE", "UTC", "nl", ""));
		assertEquals("", utils.dateFormat(null, "yyyy", "UTC"));
		assertEquals("", utils.dateFormat(parsed, null, "UTC"));
		assertEquals("", utils.dateFormat(null, "yyyy", "UTC", "en", "US"));

		assertEquals(parsed, utils.js_parseDate("2026-03-04 10:15", "yyyy-MM-dd HH:mm", "UTC"));
		assertEquals(parsed.getTime() - 3600000L,
				utils.js_parseDate("2026-03-04 10:15", "yyyy-MM-dd HH:mm", "GMT+1").getTime());
		assertEquals(parsed, utils.js_parseDate("2026-03-04 10:15", "yyyy-MM-dd HH:mm", "UTC", "en", "US"));
		assertEquals(parsed, utils.js_parseDate("2026-03-04 10:15", "yyyy-MM-dd HH:mm", "en", "US"));
		assertNotEquals(null, utils.js_parseDate("4 maart 2026", "d MMMM yyyy", "UTC", "nl", "NL"));
		assertNull(utils.js_parseDate("not a date", "yyyy-MM-dd"));
		assertNull(utils.js_parseDate(null, "yyyy-MM-dd"));
		assertNull(utils.js_parseDate("2026-03-04", null));
	}

	@Test
	void parsingCanBeStrict() throws Exception {
		assertNotEquals(null, utils.js_parseDate("20/15/2026", "MM/dd/yyyy", true), "lenient rolls the month over");
		assertNull(utils.js_parseDate("20/15/2026", "MM/dd/yyyy", false));
		assertEquals(utils.js_parseDate("03/04/2026", "MM/dd/yyyy"),
				utils.js_parseDate("03/04/2026", "MM/dd/yyyy", false));
	}

	@Test
	void theDeprecatedDateFormatParsesTextAndFormatsDates() throws Exception {
		Date parsed = utils.js_parseDate("2026-03-04", "yyyy-MM-dd");
		assertEquals(parsed, utils.js_dateFormat("2026-03-04", "yyyy-MM-dd"));
		assertEquals("", utils.js_dateFormat(Integer.valueOf(3), "yyyy"));
	}

	@Test
	void aTimestampLosesItsTime() throws Exception {
		Date date = utils.js_parseDate("2026-03-04 10:15", "yyyy-MM-dd HH:mm");
		Date day = utils.js_timestampToDate(date);
		java.util.Calendar calendar = java.util.Calendar.getInstance();
		calendar.setTime(day);
		assertEquals(0, calendar.get(java.util.Calendar.HOUR_OF_DAY));
		assertEquals(0, calendar.get(java.util.Calendar.MINUTE));
		assertEquals(0, calendar.get(java.util.Calendar.SECOND));
		assertNull(utils.js_timestampToDate(null));
	}

	@Test
	void hashesAreCalculatedAndValidated() throws Exception {
		assertEquals("900150983cd24fb0d6963f7d28e17f72", utils.js_stringMD5HashBase16("abc"));
		assertEquals("kAFQmDzST7DWlj99KOF/cg==", utils.js_stringMD5HashBase64("abc"));
		assertNull(utils.js_stringMD5HashBase16(null));
		assertNull(utils.js_stringMD5HashBase64(null));

		String hash = utils.js_stringPBKDF2Hash("secret", 1000);
		assertTrue(utils.js_validatePBKDF2Hash("secret", hash));
		assertFalse(utils.js_validatePBKDF2Hash("other", hash));
		assertFalse(utils.js_validatePBKDF2Hash("", hash));
		assertFalse(utils.js_validatePBKDF2Hash("secret", null));
		assertNull(utils.js_stringPBKDF2Hash("", 1000));
		assertNull(utils.js_stringPBKDF2Hash(null, 1000));
		assertNull(utils.js_stringPBKDF2Hash(""));
	}

	@Test
	void textIsEncodedAsBytesBase64AndHex() throws Exception {
		assertArrayEquals(new byte[] { 97, 98 }, utils.stringToBytes("ab"));
		assertEquals("ab", utils.bytesToString(new byte[] { 97, 98 }));
		assertNull(utils.stringToBytes(null));
		assertNull(utils.bytesToString(null));

		assertEquals("YWI=", utils.stringToBase64("ab"));
		assertEquals("ab", utils.base64ToString("YWI="));
		assertEquals("YWI=", utils.bytesToBase64(new byte[] { 97, 98 }));
		assertArrayEquals(new byte[] { 97, 98 }, utils.base64ToBytes("YWI="));
		assertNull(utils.stringToBase64(null));
		assertNull(utils.base64ToString(null));
		assertNull(utils.bytesToBase64(null));
		assertNull(utils.base64ToBytes(null));

		assertEquals("6162", utils.stringToHex("ab"));
		assertEquals("ab", utils.hexToString("6162"));
		assertArrayEquals(new byte[] { 97, 98 }, utils.hexToBytes("6162"));
		assertEquals("6162", utils.bytesToHex(new byte[] { 97, 98 }));
		assertThrows(IllegalArgumentException.class, () -> utils.hexToString("zz"));
		assertThrows(IllegalArgumentException.class, () -> utils.hexToBytes("zz"));
	}

	@Test
	void tagsInATextAreReplacedByTheValuesOfAScriptObject() throws Exception {
		Scriptable scope = cx.initStandardObjects();
		Scriptable object = cx.newObject(scope);
		object.put("name", object, "World");
		assertEquals("Hello World!", utils.js_stringReplaceTags("Hello %%name%%!", object));
		assertEquals("", utils.js_stringReplaceTags(null, object));
		assertEquals("", utils.js_stringReplaceTags("Hello %%name%%", "not scriptable"));
		assertEquals("JavaScript Utils", utils.toString());
	}
}
