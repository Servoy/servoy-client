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

package com.servoy.j2db.persistence;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.Date;
import java.util.TimeZone;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.dataprocessing.ValueFactory;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.util.UUID;

/**
 * How {@link Column#getAsRightType} converts a value to the type of a column:
 * numbers, integers, text with and without truncating, dates from numbers and
 * iso strings, media, uuid columns stored as text or bytes, vector columns and
 * arrays, and with a format the parsing of strings for dates and numbers.
 */
@SuppressWarnings("nls")
class ColumnTypeConversionTest {
	private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

	private static Object convert(int sqlType, int length, Object value) {
		return Column.getAsRightType(ColumnType.getInstance(sqlType, length, 0), 0, value, false, true);
	}

	private static Object convertWithFormat(int sqlType, int length, Object value, String format) {
		return Column.getAsRightType(ColumnType.getInstance(sqlType, length, 0), 0, value, format, UTC, false, true);
	}

	@Test
	void nullAndSpecialValuesAreKept() {
		assertNull(convert(Types.INTEGER, 0, null));
		Object nullValue = ValueFactory.createNullValue(Types.INTEGER);
		assertSame(nullValue, convert(Types.VARCHAR, 10, nullValue));
		assertSame(nullValue, convertWithFormat(Types.VARCHAR, 10, nullValue, "#"));
	}

	@Test
	void integersFitInAnIntegerOrElseALong() {
		assertEquals(Integer.valueOf(42), convert(Types.INTEGER, 0, "42"));
		assertEquals(Integer.valueOf(7), convert(Types.INTEGER, 0, Double.valueOf(7.9)), "a double is cut off");
		assertEquals(Long.valueOf(5_000_000_000L), convert(Types.BIGINT, 0, Long.valueOf(5_000_000_000L)));
		assertNull(convert(Types.INTEGER, 0, ""), "an empty string is no value");
		BigDecimal big = new BigDecimal("12");
		assertSame(big, convert(Types.INTEGER, 0, big));
	}

	@Test
	void numbersBecomeDoublesUnlessALongDoesNotFit() {
		assertEquals(Double.valueOf(2.5), convert(Types.DOUBLE, 0, "2.5"));
		assertEquals(Double.valueOf(3), convert(Types.DOUBLE, 0, Integer.valueOf(3)));
		assertEquals(new BigDecimal(9_007_199_254_740_993L),
				convert(Types.DOUBLE, 0, Long.valueOf(9_007_199_254_740_993L)), "a double would lose digits");
		assertNull(convert(Types.DOUBLE, 0, ""));
	}

	@Test
	void textIsTruncatedToTheLengthOnlyWhenAsked() {
		assertEquals("abc", convert(Types.VARCHAR, 3, "abcdef"));
		assertEquals("abcdef",
				Column.getAsRightType(ColumnType.getInstance(Types.VARCHAR, 3, 0), 0, "abcdef", false, false));
		assertEquals("12", convert(Types.VARCHAR, 0, Integer.valueOf(12)));
	}

	@Test
	void datesComeFromDatesNumbersAndIsoStrings() {
		long millis = Instant.parse("2024-03-05T10:15:00Z").toEpochMilli();
		assertEquals(new Timestamp(millis), convert(Types.TIMESTAMP, 0, new Date(millis)));
		assertEquals(new Timestamp(millis), convert(Types.TIMESTAMP, 0, Long.valueOf(millis)));
		assertEquals(new Timestamp(millis), convert(Types.TIMESTAMP, 0, "2024-03-05T10:15Z"));
		assertEquals(new java.sql.Date(millis), convert(Types.DATE, 0, Long.valueOf(millis)));
		assertInstanceOf(java.sql.Time.class, convert(Types.TIME, 0, new Date(millis)));
		assertNull(convert(Types.TIME, 0, "10:15"), "a time only comes from a date");
	}

	@Test
	void isoStringsWithAnOffsetAreAbsoluteTimes() {
		long millis = Instant.parse("2024-03-05T08:15:30Z").toEpochMilli();
		assertEquals(millis, Column.getAsTime("2024-03-05 10:15:30+02:00"));
		assertEquals(millis, Column.getAsTime("2024-03-05T10:15:30+0200"));
		assertEquals(Instant.parse("2024-03-05T00:00:00Z").toEpochMilli(), Column.getAsTime("2024-3-5Z"),
				"month and day without leading zero");
	}

	@Test
	void mediaIsOnlyBytes() {
		byte[] bytes = { 1, 2 };
		assertSame(bytes, convert(Types.BLOB, 0, bytes));
		assertNull(convert(Types.BLOB, 0, "text"));
		assertThrows(RuntimeException.class,
				() -> Column.getAsRightType(ColumnType.getInstance(Types.BLOB, 0, 0), 0, "text", true, true));
	}

	@Test
	void aUuidIsStoredAsTextOrBytes() {
		UUID uuid = UUID.randomUUID();
		assertEquals(uuid.toString(), Column.getAsRightType(ColumnType.getInstance(Types.VARCHAR, 36, 0),
				Column.UUID_COLUMN, uuid, false, true));
		assertArrayEquals(uuid.toBytes(), (byte[]) Column.getAsRightType(ColumnType.getInstance(Types.BINARY, 16, 0),
				Column.UUID_COLUMN, uuid.toString(), false, true));
		assertNull(Column.getAsRightType(ColumnType.getInstance(Types.VARCHAR, 36, 0), Column.UUID_COLUMN, "no uuid",
				false, true));
	}

	@Test
	void vectorColumnsAreNotConvertedAndArraysPerElement() {
		float[] vector = { 1f, 2f };
		assertSame(vector, Column.getAsRightType(ColumnType.getInstance(Types.VARCHAR, 10, 0), Column.VECTOR_COLUMN,
				vector, false, true));
		assertArrayEquals(new Object[] { Integer.valueOf(1), Integer.valueOf(2) },
				(Object[]) convert(Types.INTEGER, 0, new Object[] { "1", Double.valueOf(2) }));
	}

	@Test
	void aFormatParsesADateString() {
		Object value = convertWithFormat(Types.TIMESTAMP, 0, " 2024-03-05 ", "yyyy-MM-dd");
		assertEquals(new Timestamp(Instant.parse("2024-03-05T00:00:00Z").toEpochMilli()), value,
				"in the given time zone");
		assertNull(convertWithFormat(Types.TIMESTAMP, 0, "no date", "yyyy-MM-dd"));
	}

	@Test
	void aFormatParsesNumbersWithOrWithoutItsPrefixAndSuffix() {
		assertEquals(Integer.valueOf(42), convertWithFormat(Types.INTEGER, 0, "#42", "'#'0"));
		assertEquals(Integer.valueOf(42), convertWithFormat(Types.INTEGER, 0, "42", "'#'0"),
				"the prefix may be left out");
		assertEquals(Integer.valueOf(42), convertWithFormat(Types.INTEGER, 0, "42 pcs", "0' pcs'"));
		assertEquals(Integer.valueOf(42), convertWithFormat(Types.INTEGER, 0, "42", "0' pcs'"),
				"the suffix may be left out");
		assertEquals(Double.valueOf(-7), convertWithFormat(Types.DOUBLE, 0, "-7", "'#'0"));
	}

	@Test
	void aFormatKeepsNumbersAndConvertsOtherValues() {
		assertEquals(Double.valueOf(1.5), convertWithFormat(Types.DOUBLE, 0, Double.valueOf(1.5), "0"));
		assertEquals(Long.valueOf(3), convertWithFormat(Types.INTEGER, 0, Short.valueOf((short) 3), "0"));
		assertEquals(Integer.valueOf(3), convertWithFormat(Types.INTEGER, 0, Integer.valueOf(3), "0"));
		long millis = Instant.parse("2024-03-05T10:15:00Z").toEpochMilli();
		assertEquals(new Timestamp(millis), convertWithFormat(Types.TIMESTAMP, 0, Long.valueOf(millis), "yyyy"));
		assertEquals("abc", convertWithFormat(Types.VARCHAR, 3, "abcdef", "x"));
		assertEquals("12", convertWithFormat(Types.VARCHAR, 2, Integer.valueOf(123), "x"));
		assertNull(convertWithFormat(Types.BLOB, 0, Integer.valueOf(1), "x"));
		assertNull(convertWithFormat(Types.BLOB, 0, "text", "x"));
	}
}
