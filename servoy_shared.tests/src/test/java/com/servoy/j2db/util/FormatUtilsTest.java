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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.text.ParsePosition;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.TimeZone;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Tests for {@link RoundHalfUpDecimalFormat}, {@link StateFullSimpleDateFormat} and {@link StringInCodeSerializer}.
 */
@SuppressWarnings("nls")
class FormatUtilsTest
{
	// ---------------------------------------------------------------- RoundHalfUpDecimalFormat

	@ParameterizedTest
	@CsvSource({ "0.005, 0.01", "1.005, 1.01", "-1.005, -1.01", "2.675, 2.68", "1.004, 1.00", "12, 12.00" })
	void roundsHalfUpWhereDoubleArithmeticWouldRoundDown(double value, String expected)
	{
		assertEquals(expected, new RoundHalfUpDecimalFormat("0.00", Locale.US).format(value));
	}

	@Test
	void theDefaultPatternGroupsThousands()
	{
		assertEquals("1,234.568", new RoundHalfUpDecimalFormat(Locale.US).format(1234.5678));
	}

	@Test
	void aTrailingMinusPutsTheSignAtTheBack()
	{
		RoundHalfUpDecimalFormat format = new RoundHalfUpDecimalFormat("#,##0.00-", Locale.US);

		assertEquals("1,234.50-", format.format(-1234.5));
		assertEquals("12.00-", format.format(-12L));
		assertEquals("12.00", format.format(12L));
		assertEquals("0.13", format.format(0.125));
		assertEquals(new BigDecimal("-12.50"), format.parse("12.50-", new ParsePosition(0)));
		assertEquals(new BigDecimal("12.50"), format.parse("12.50", new ParsePosition(0)));
	}

	@Test
	void parseReturnsBigDecimalAndNullForEmpty()
	{
		RoundHalfUpDecimalFormat format = new RoundHalfUpDecimalFormat("0.00", Locale.US);

		assertEquals(new BigDecimal("3.25"), format.parse("3.25", new ParsePosition(0)));
		assertNull(format.parse("", new ParsePosition(0)));
	}

	@Test
	void anInvalidPatternFallsBackToTheDefault()
	{
		assertEquals("#,##0.###", new RoundHalfUpDecimalFormat("#.#.#", Locale.US).toPattern());
	}

	@Test
	void formatSymbolsForALocaleWithoutCountryUseACurrency()
	{
		assertEquals("$", RoundHalfUpDecimalFormat.getDecimalFormatSymbols(Locale.ENGLISH).getCurrencySymbol());
		assertEquals(',', RoundHalfUpDecimalFormat.getDecimalFormatSymbols(Locale.GERMAN).getDecimalSeparator());
		assertTrue(RoundHalfUpDecimalFormat.getDecimalFormatSymbols(Locale.GERMAN) == RoundHalfUpDecimalFormat.getDecimalFormatSymbols(Locale.GERMAN),
			"the symbols are cached per locale");
	}

	// ---------------------------------------------------------------- StateFullSimpleDateFormat

	@Test
	void parsingKeepsTheFieldsThatAreNotInThePattern() throws Exception
	{
		// a pattern with a date part, so the given time zone is used (see timeOnlyPatternsUseTheDefaultTimeZone)
		TimeZone utc = TimeZone.getTimeZone("UTC");
		StateFullSimpleDateFormat format = new StateFullSimpleDateFormat("dd HH:mm", utc, Locale.US, true);
		Calendar original = new GregorianCalendar(utc, Locale.US);
		original.clear();
		original.set(2024, Calendar.MARCH, 15, 8, 30);

		format.parse("20 14:45", original.getTime());

		Calendar merged = new GregorianCalendar(utc, Locale.US);
		merged.setTime(format.getMergedDate());
		assertEquals(2024, merged.get(Calendar.YEAR), "the year and month of the original are kept");
		assertEquals(Calendar.MARCH, merged.get(Calendar.MONTH));
		assertEquals(20, merged.get(Calendar.DAY_OF_MONTH));
		assertEquals(14, merged.get(Calendar.HOUR_OF_DAY));
		assertEquals(45, merged.get(Calendar.MINUTE));
	}

	@Test
	void timeOnlyPatternsUseTheDefaultTimeZone()
	{
		// a pattern without any date field is not converted between time zones, the given zone is ignored
		TimeZone other = TimeZone.getTimeZone(TimeZone.getDefault().getRawOffset() == 0 ? "Asia/Tokyo" : "UTC");

		assertEquals(TimeZone.getDefault(), new StateFullSimpleDateFormat("HH:mm", other, Locale.US, true).getTimeZone());
		assertEquals(other, new StateFullSimpleDateFormat("yyyy-MM-dd HH:mm", other, Locale.US, true).getTimeZone());
	}

	@Test
	void setOriginalAndClear()
	{
		StateFullSimpleDateFormat format = new StateFullSimpleDateFormat("yyyy-MM-dd", false);
		Date date = new Date(0);

		format.setOriginal(date);
		assertEquals(date, format.getMergedDate());

		format.setOriginal(null);
		Calendar cleared = Calendar.getInstance();
		cleared.setTime(format.getMergedDate());
		assertEquals(1970, cleared.get(Calendar.YEAR), "a cleared calendar is the epoch");
	}

	@Test
	void anInvalidDatePatternFallsBackToTheDefault()
	{
		StateFullSimpleDateFormat format = new StateFullSimpleDateFormat("invalid pattern qqq", true);

		assertEquals(new java.text.SimpleDateFormat().toPattern(), format.toPattern());
	}

	@Test
	void rollInsteadOfAdd()
	{
		StateFullSimpleDateFormat format = new StateFullSimpleDateFormat("dd-MM-yyyy", TimeZone.getTimeZone("UTC"), Locale.US, true);
		Calendar calendar = format.getCalendar();
		calendar.clear();
		calendar.set(2024, Calendar.DECEMBER, 31);

		format.setRollInsteadOfAdd(true);
		calendar.add(Calendar.DAY_OF_MONTH, 1);
		assertEquals(2024, calendar.get(Calendar.YEAR), "roll stays within the month and year");
		assertEquals(1, calendar.get(Calendar.DAY_OF_MONTH));

		format.setRollInsteadOfAdd(false);
		calendar.set(2024, Calendar.DECEMBER, 31);
		calendar.add(Calendar.DAY_OF_MONTH, 1);
		assertEquals(2025, calendar.get(Calendar.YEAR), "add moves to the next year");
	}

	@Test
	void settingYearZeroIsIgnored()
	{
		StateFullSimpleDateFormat format = new StateFullSimpleDateFormat("yyyy", TimeZone.getTimeZone("UTC"), Locale.US, true);
		Calendar calendar = format.getCalendar();
		calendar.clear();
		calendar.set(Calendar.YEAR, 2020);

		calendar.set(Calendar.YEAR, 0);

		assertEquals(2020, calendar.get(Calendar.YEAR));
	}

	// ---------------------------------------------------------------- StringInCodeSerializer

	@Test
	void sourceCodeStringEscapesTheSpecialCharacters()
	{
		assertEquals("'a\\\\b\\n\\'c\\td\\r'", StringInCodeSerializer.getSourceCodeString("a\\b\n'c\td\r", "'"));
		assertEquals("\"plain\"", StringInCodeSerializer.getSourceCodeString("plain", "\""));
		assertEquals("''", StringInCodeSerializer.getSourceCodeString("", "'"));
	}

	@Test
	void memoryStringIsTheReverse()
	{
		String memory = "a\\b\n'c\td\r";

		assertEquals(memory, StringInCodeSerializer.getMemoryString(StringInCodeSerializer.getSourceCodeString(memory, "'")));
		assertEquals("plain", StringInCodeSerializer.getMemoryString("\"plain\""));
		assertEquals("", StringInCodeSerializer.getMemoryString("''"));
	}
}
