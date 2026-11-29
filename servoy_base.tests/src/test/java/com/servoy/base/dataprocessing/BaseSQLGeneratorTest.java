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

package com.servoy.base.dataprocessing;

import static com.servoy.base.query.IBaseSQLCondition.BETWEEN_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.CASEINSENSITIVE_MODIFIER;
import static com.servoy.base.query.IBaseSQLCondition.EQUALS_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.GTE_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.GT_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.LIKE_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.LTE_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.LT_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.NOT_OPERATOR;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Types;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.servoy.base.persistence.BaseColumn;
import com.servoy.base.persistence.IBaseColumn;
import com.servoy.base.persistence.constants.IColumnTypeConstants;
import com.servoy.base.query.BaseAndCondition;
import com.servoy.base.query.BaseColumnType;
import com.servoy.base.query.BaseCompareCondition;
import com.servoy.base.query.BaseOrCondition;
import com.servoy.base.query.BaseQueryColumn;
import com.servoy.base.query.BaseQueryFactory;
import com.servoy.base.query.BaseQueryTable;
import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.base.util.ILogger;

/**
 * Tests for the find-mode expression parser {@link BaseSQLGenerator#parseFindExpression}.
 * <p>
 * The parser only needs a few small interfaces; they are implemented here with plain test doubles: a
 * {@link BaseColumn}, an {@link ITypeConverter} that converts the strings it gets, and an {@link ILogger}
 * that records what was logged.
 */
@SuppressWarnings("nls")
class BaseSQLGeneratorTest
{
	private static final String DATE_FORMAT = "yyyy-MM-dd";

	private final BaseQueryTable table = new BaseQueryTable("orders", "db:/s/orders", null, null, "o");
	private final List<String> logged = new ArrayList<>();
	private final List<Throwable> errors = new ArrayList<>();

	private final ILogger logger = new ILogger()
	{
		@Override
		public void log(String message)
		{
			logged.add(message);
		}

		@Override
		public void error(String message, Throwable t)
		{
			logged.add(message);
			errors.add(t);
		}
	};

	/**
	 * Converts like the real converter would for the types used here: numbers and dates are parsed from strings,
	 * values that are already of the right type are passed through, and anything it cannot convert becomes null.
	 */
	private final ITypeConverter typeConverter = new ITypeConverter()
	{
		@Override
		public Object getAsRightType(int type, int flags, Object obj, String format, int l, boolean throwOnFail)
		{
			if (obj == null) return null;
			switch (type)
			{
				case IColumnTypeConstants.INTEGER :
					if (obj instanceof Number n) return Integer.valueOf(n.intValue());
					try
					{
						return Integer.valueOf(obj.toString().trim());
					}
					catch (NumberFormatException e)
					{
						return null;
					}
				case IColumnTypeConstants.NUMBER :
					if (obj instanceof Number n) return Double.valueOf(n.doubleValue());
					try
					{
						return Double.valueOf(obj.toString().trim());
					}
					catch (NumberFormatException e)
					{
						return null;
					}
				case IColumnTypeConstants.DATETIME :
					if (obj instanceof Date) return obj;
					try
					{
						return new SimpleDateFormat(format == null ? DATE_FORMAT : format).parse(obj.toString());
					}
					catch (ParseException e)
					{
						return null;
					}
				default :
					return obj;
			}
		}

		@Override
		public Object getAsRightType(int type, int flags, Object obj, int l, boolean throwOnFail)
		{
			return getAsRightType(type, flags, obj, null, l, throwOnFail);
		}
	};

	private static final class TestColumn extends BaseColumn
	{
		private final String name;
		private final int sqlType;
		private final int dataProviderType;
		private final int flags;

		TestColumn(String name, int sqlType, int dataProviderType, int flags)
		{
			this.name = name;
			this.sqlType = sqlType;
			this.dataProviderType = dataProviderType;
			this.flags = flags;
		}

		@Override
		public int getType()
		{
			return sqlType;
		}

		@Override
		public String getSQLName()
		{
			return name;
		}

		@Override
		public int getScale()
		{
			return 0;
		}

		@Override
		public int getDataProviderType()
		{
			return dataProviderType;
		}

		@Override
		public int getLength()
		{
			return 50;
		}

		@Override
		public int getFlags()
		{
			return flags;
		}
	}

	private final TestColumn textColumn = new TestColumn("name", Types.VARCHAR, IColumnTypeConstants.TEXT, IBaseColumn.NORMAL_COLUMN);
	private final TestColumn charColumn = new TestColumn("code", Types.CHAR, IColumnTypeConstants.TEXT, IBaseColumn.NORMAL_COLUMN);
	private final TestColumn intColumn = new TestColumn("qty", Types.INTEGER, IColumnTypeConstants.INTEGER, IBaseColumn.NORMAL_COLUMN);
	private final TestColumn numberColumn = new TestColumn("price", Types.DOUBLE, IColumnTypeConstants.NUMBER, IBaseColumn.NORMAL_COLUMN);
	private final TestColumn dateColumn = new TestColumn("created", Types.TIMESTAMP, IColumnTypeConstants.DATETIME, IBaseColumn.NORMAL_COLUMN);
	private final TestColumn mediaColumn = new TestColumn("photo", Types.LONGVARBINARY, IColumnTypeConstants.MEDIA, IBaseColumn.NORMAL_COLUMN);
	private final TestColumn pkColumn = new TestColumn("orderid", Types.INTEGER, IColumnTypeConstants.INTEGER, IBaseColumn.PK_COLUMN);

	private BaseQueryColumn queryColumn(TestColumn column)
	{
		return new BaseQueryColumn(table, column.getSQLName(), new BaseColumnType(column.getType(), column.getLength(), 0), null, column.getFlags(),
			false);
	}

	private IBaseSQLCondition parse(Object raw, TestColumn column)
	{
		return parse(raw, column, null, false, null);
	}

	private IBaseSQLCondition parse(Object raw, TestColumn column, String format, boolean addNullPkNotNullCondition, IValueConverter valueConverter)
	{
		return BaseSQLGenerator.parseFindExpression(BaseQueryFactory.INSTANCE, raw, queryColumn(column), table, column.getDataProviderType(), format,
			column, addNullPkNotNullCondition, valueConverter, typeConverter, pkColumn, logger);
	}

	private static BaseCompareCondition compare(IBaseSQLCondition condition)
	{
		return assertInstanceOf(BaseCompareCondition.class, condition);
	}

	private static Date date(int year, int month, int day, int hour, int minute, int second, int millis)
	{
		Calendar cal = Calendar.getInstance();
		cal.clear();
		cal.set(year, month - 1, day, hour, minute, second);
		cal.set(Calendar.MILLISECOND, millis);
		return cal.getTime();
	}

	// ---------------------------------------------------------------- text

	@Test
	void plainTextIsAnEqualsCondition()
	{
		BaseCompareCondition c = compare(parse("abc", textColumn));

		assertEquals(EQUALS_OPERATOR, c.getOperator());
		assertEquals("abc", c.getOperand2());
		assertEquals("name", ((BaseQueryColumn)c.getOperand1()).getName());
	}

	@Test
	void textIsTrimmedButCharIsNot()
	{
		assertEquals("abc", compare(parse("  abc  ", textColumn)).getOperand2());
		assertEquals("  abc  ", compare(parse("  abc  ", charColumn)).getOperand2(), "a CHAR column is padded with spaces, so it is not trimmed");
	}

	@Test
	void aPercentMakesItALikeCondition()
	{
		BaseCompareCondition c = compare(parse("ab%", textColumn));

		assertEquals(LIKE_OPERATOR, c.getOperator());
		assertEquals("ab%", c.getOperand2());
	}

	@Test
	void anEscapedPercentStaysAnEqualsWithoutTheBackslash()
	{
		BaseCompareCondition c = compare(parse("100\\%", textColumn));

		assertEquals(EQUALS_OPERATOR, c.getOperator());
		assertEquals("100%", c.getOperand2());
	}

	@Test
	void aLikeWithABackslashPassesTheEscapeCharacter()
	{
		BaseCompareCondition c = compare(parse("a\\_b%", textColumn));

		assertEquals(LIKE_OPERATOR, c.getOperator());
		assertArrayEquals(new Object[] { "a\\_b%", "\\" }, (Object[])c.getOperand2());
	}

	@Test
	void hashMakesATextSearchCaseInsensitive()
	{
		BaseCompareCondition c = compare(parse("#abc", textColumn));

		assertEquals(EQUALS_OPERATOR | CASEINSENSITIVE_MODIFIER, c.getOperator());
		assertEquals("abc", c.getOperand2());
	}

	@ParameterizedTest
	@CsvSource({ //
		"'<abc', " + LT_OPERATOR + ", abc", //
		"'>abc', " + GT_OPERATOR + ", abc", //
		"'<=abc', " + LTE_OPERATOR + ", abc", //
		"'=<abc', " + LTE_OPERATOR + ", abc", //
		"'>=abc', " + GTE_OPERATOR + ", abc", //
		"'=>abc', " + GTE_OPERATOR + ", abc", //
		"'==abc', " + EQUALS_OPERATOR + ", abc", //
		"'=abc', " + EQUALS_OPERATOR + ", abc" //
	})
	void unaryOperators(String raw, int expectedOperator, String expectedValue)
	{
		BaseCompareCondition c = compare(parse(raw, textColumn));

		assertEquals(expectedOperator, c.getOperator());
		assertEquals(expectedValue, c.getOperand2());
	}

	@Test
	void anExclamationMarkNegatesTheCondition()
	{
		BaseCompareCondition c = compare(parse("!abc", textColumn));

		assertEquals(NOT_OPERATOR, c.getOperator());
		assertEquals("abc", c.getOperand2());
	}

	@Test
	void doubledSpecialCharactersAreSearchedLiterally()
	{
		assertEquals("!abc", compare(parse("!!abc", textColumn)).getOperand2());
		assertEquals("#abc", compare(parse("##abc", textColumn)).getOperand2());
		assertEquals(EQUALS_OPERATOR, compare(parse("##abc", textColumn)).getOperator());
	}

	@Test
	void doubleCaretSearchesForALiteralCaret()
	{
		// like '!!' and '##', '^^' escapes the special character: one caret is dropped and the rest is the search value
		BaseCompareCondition c = compare(parse("^^", textColumn));

		assertEquals(EQUALS_OPERATOR, c.getOperator());
		assertEquals("^", c.getOperand2());
	}

	@Test
	void betweenOnText()
	{
		BaseCompareCondition c = compare(parse("a...m", textColumn));

		assertEquals(BETWEEN_OPERATOR, c.getOperator());
		assertArrayEquals(new Object[] { "a", "m" }, (Object[])c.getOperand2());
	}

	@Test
	void pipesMakeAnOrOfTheParts()
	{
		BaseOrCondition or = assertInstanceOf(BaseOrCondition.class, parse("a||b||c", textColumn));

		assertEquals(3, or.getAllConditions().size());
		assertEquals("a", compare(or.getAllConditions().get(0)).getOperand2());
		assertEquals("c", compare(or.getAllConditions().get(2)).getOperand2());
	}

	@Test
	void anArrayOfValuesIsAnOrOfTheElements()
	{
		BaseOrCondition or = assertInstanceOf(BaseOrCondition.class, parse(new Object[] { "a", "b" }, textColumn));

		assertEquals(2, or.getAllConditions().size());
	}

	@Test
	void emptyPartsAreSkipped()
	{
		assertNull(parse("", textColumn));
		assertNull(parse("   ", textColumn));
		assertEquals("a", compare(parse("a||  ||", textColumn)).getOperand2());
	}

	// ---------------------------------------------------------------- null checks

	@Test
	void caretSearchesForNull()
	{
		BaseCompareCondition c = compare(parse("^", textColumn));

		assertEquals(EQUALS_OPERATOR, c.getOperator());
		assertNull(c.getOperand2());
	}

	@Test
	void caretEqualsSearchesForNullOrEmptyText()
	{
		BaseOrCondition or = assertInstanceOf(BaseOrCondition.class, parse("^=", textColumn));

		List<IBaseSQLCondition> conditions = or.getAllConditions();
		assertEquals("", compare(conditions.get(0)).getOperand2());
		assertNull(compare(conditions.get(1)).getOperand2());
	}

	@Test
	void caretEqualsSearchesForNullOrZeroOnNumbers()
	{
		BaseOrCondition or = assertInstanceOf(BaseOrCondition.class, parse("^=", intColumn));

		assertEquals(Integer.valueOf(0), compare(or.getAllConditions().get(0)).getOperand2());
		assertInstanceOf(BaseOrCondition.class, parse("^=", numberColumn));
	}

	@Test
	void caretEqualsOnADateOnlySearchesForNull()
	{
		BaseCompareCondition c = compare(parse("^=", dateColumn));

		assertNull(c.getOperand2());
	}

	@Test
	void notNull()
	{
		BaseCompareCondition c = compare(parse("!^", textColumn));

		assertEquals(NOT_OPERATOR, c.getOperator());
		assertNull(c.getOperand2());
	}

	@Test
	void aRelatedNullSearchAddsANotNullCheckOnTheRelatedPk()
	{
		BaseAndCondition and = assertInstanceOf(BaseAndCondition.class, parse("^", textColumn, null, true, null));

		List<IBaseSQLCondition> conditions = and.getAllConditions();
		assertEquals(2, conditions.size());
		BaseCompareCondition pkCheck = compare(conditions.get(1));
		assertEquals(NOT_OPERATOR, pkCheck.getOperator());
		assertEquals("orderid", ((BaseQueryColumn)pkCheck.getOperand1()).getName());
		assertNull(pkCheck.getOperand2());
	}

	@Test
	void noPkCheckWhenSearchingOnThePkItself()
	{
		BaseCompareCondition c = compare(parse("^", pkColumn, null, true, null));

		assertNull(c.getOperand2());
	}

	@Test
	void noPkCheckForANegatedNullSearch()
	{
		BaseCompareCondition c = compare(parse("!^", textColumn, null, true, null));

		assertEquals(NOT_OPERATOR, c.getOperator());
	}

	// ---------------------------------------------------------------- numbers

	@Test
	void numbersAreConverted()
	{
		assertEquals(Integer.valueOf(42), compare(parse("42", intColumn)).getOperand2());
		assertEquals(Double.valueOf(4.5), compare(parse(">4.5", numberColumn)).getOperand2());
		assertEquals(GT_OPERATOR, compare(parse(">4.5", numberColumn)).getOperator());
	}

	@Test
	void anAlreadyNumericValueIsNotConvertedThroughAString()
	{
		assertEquals(Integer.valueOf(7), compare(parse(Integer.valueOf(7), intColumn)).getOperand2());
	}

	@Test
	void betweenOnNumbers()
	{
		BaseCompareCondition c = compare(parse("1...10", intColumn));

		assertEquals(BETWEEN_OPERATOR, c.getOperator());
		assertArrayEquals(new Object[] { 1, 10 }, (Object[])c.getOperand2());
	}

	@Test
	void anInvalidNumberIsLoggedAndSkipped()
	{
		assertNull(parse("abc", intColumn));
		assertTrue(logged.stream().anyMatch(m -> m.contains("Cannot convert")), logged.toString());
	}

	@Test
	void anInvalidUpperBoundIsLogged()
	{
		BaseCompareCondition c = compare(parse("1...x", intColumn));

		assertEquals(BETWEEN_OPERATOR, c.getOperator());
		assertTrue(logged.stream().anyMatch(m -> m.contains("Cannot convert")), logged.toString());
	}

	@Test
	void theValueConverterIsAppliedToTheValue()
	{
		IValueConverter plusOne = value -> Integer.valueOf(((Integer)value).intValue() + 1);

		assertEquals(Integer.valueOf(43), compare(parse("42", intColumn, null, false, plusOne)).getOperand2());
		assertArrayEquals(new Object[] { 2, 11 }, (Object[])compare(parse("1...10", intColumn, null, false, plusOne)).getOperand2());
	}

	// ---------------------------------------------------------------- dates

	@Test
	void aDateIsAnEqualsOnTheParsedDate()
	{
		BaseCompareCondition c = compare(parse("2024-03-15", dateColumn, DATE_FORMAT, false, null));

		assertEquals(EQUALS_OPERATOR, c.getOperator());
		assertEquals(date(2024, 3, 15, 0, 0, 0, 0), c.getOperand2());
	}

	@Test
	void aHashDateSearchCoversTheWholeDay()
	{
		BaseCompareCondition c = compare(parse("#2024-03-15", dateColumn, DATE_FORMAT, false, null));

		assertEquals(BETWEEN_OPERATOR, c.getOperator());
		Object[] range = (Object[])c.getOperand2();
		assertEquals(date(2024, 3, 15, 0, 0, 0, 0), range[0]);
		assertEquals(date(2024, 3, 15, 23, 59, 59, 999), range[1]);
	}

	@Test
	void aHashDateWithLessThanUsesTheStartOfTheDay()
	{
		BaseCompareCondition c = compare(parse("#<2024-03-15", dateColumn, DATE_FORMAT, false, null));

		assertEquals(LT_OPERATOR, c.getOperator());
		assertEquals(date(2024, 3, 15, 0, 0, 0, 0), c.getOperand2());
	}

	@Test
	void aHashDateWithGreaterThanUsesTheEndOfTheDay()
	{
		BaseCompareCondition c = compare(parse("#>2024-03-15", dateColumn, DATE_FORMAT, false, null));

		assertEquals(GT_OPERATOR, c.getOperator());
		assertEquals(date(2024, 3, 15, 23, 59, 59, 999), c.getOperand2());
	}

	@Test
	void aDateBetween()
	{
		BaseCompareCondition c = compare(parse("2024-03-01...2024-03-31", dateColumn, DATE_FORMAT, false, null));

		assertEquals(BETWEEN_OPERATOR, c.getOperator());
		assertArrayEquals(new Object[] { date(2024, 3, 1, 0, 0, 0, 0), date(2024, 3, 31, 0, 0, 0, 0) }, (Object[])c.getOperand2());
	}

	@Test
	void aHashDateBetweenRunsFromTheStartOfTheFirstToTheEndOfTheLastDay()
	{
		BaseCompareCondition c = compare(parse("#2024-03-01...2024-03-31", dateColumn, DATE_FORMAT, false, null));

		assertArrayEquals(new Object[] { date(2024, 3, 1, 0, 0, 0, 0), date(2024, 3, 31, 23, 59, 59, 999) }, (Object[])c.getOperand2());
	}

	@Test
	void theFormatCanBeGivenInTheExpression()
	{
		BaseCompareCondition c = compare(parse("15-03-2024|dd-MM-yyyy", dateColumn, DATE_FORMAT, false, null));

		assertEquals(date(2024, 3, 15, 0, 0, 0, 0), c.getOperand2());
	}

	@Test
	void todayIsAWholeDaySearch()
	{
		Date before = new Date();
		BaseCompareCondition c = compare(parse("today", dateColumn, DATE_FORMAT, false, null));

		assertEquals(BETWEEN_OPERATOR, c.getOperator());
		Object[] range = (Object[])c.getOperand2();
		Calendar start = Calendar.getInstance();
		start.setTime((Date)range[0]);
		assertEquals(0, start.get(Calendar.HOUR_OF_DAY));
		assertTrue(((Date)range[1]).after(before) || ((Date)range[1]).equals(before));

		assertEquals(BETWEEN_OPERATOR, compare(parse("//", dateColumn, DATE_FORMAT, false, null)).getOperator(), "// is the same as today");
	}

	@Test
	void nowIsTheCurrentMoment()
	{
		long before = System.currentTimeMillis();
		BaseCompareCondition c = compare(parse(">now", dateColumn, DATE_FORMAT, false, null));
		long after = System.currentTimeMillis();

		assertEquals(GT_OPERATOR, c.getOperator());
		long value = ((Date)c.getOperand2()).getTime();
		assertTrue(value >= before && value <= after, "now is the time of the search");
	}

	@Test
	void aBetweenWithNowAndTodayAsTheUpperBound()
	{
		BaseCompareCondition c = compare(parse("2024-01-01...now", dateColumn, DATE_FORMAT, false, null));
		assertEquals(BETWEEN_OPERATOR, c.getOperator());

		BaseCompareCondition untilToday = compare(parse("2024-01-01...today", dateColumn, DATE_FORMAT, false, null));
		Calendar end = Calendar.getInstance();
		end.setTime((Date)((Object[])untilToday.getOperand2())[1]);
		assertEquals(23, end.get(Calendar.HOUR_OF_DAY), "today as upper bound runs to the end of today");
	}

	@Test
	void anAlreadyParsedDateIsUsedAsIs()
	{
		Date value = date(2024, 3, 15, 10, 30, 0, 0);

		assertSame(value, compare(parse(value, dateColumn, DATE_FORMAT, false, null)).getOperand2());
	}

	@Test
	void anUnparsableDateIsLoggedAndSkipped()
	{
		assertNull(parse("not a date", dateColumn, DATE_FORMAT, false, null));
		assertTrue(logged.stream().anyMatch(m -> m.startsWith("Cannot parse")), logged.toString());
	}

	@Test
	void anUnparsableUpperBoundIsLogged()
	{
		parse("2024-03-01...garbage", dateColumn, DATE_FORMAT, false, null);

		assertTrue(logged.stream().anyMatch(m -> m.contains("garbage")), logged.toString());
	}

	// ---------------------------------------------------------------- other types and errors

	@Test
	void otherTypesAreALikeSearch()
	{
		BaseCompareCondition c = compare(parse("abc", mediaColumn));

		assertEquals(LIKE_OPERATOR, c.getOperator());
		assertEquals("abc", c.getOperand2());
	}

	@Test
	void anExceptionInOnePartIsLoggedAndTheOtherPartsStillCount()
	{
		ITypeConverter failingOnX = new ITypeConverter()
		{
			@Override
			public Object getAsRightType(int type, int flags, Object obj, String format, int l, boolean throwOnFail)
			{
				if ("x".equals(obj)) throw new IllegalStateException("cannot convert x");
				return obj;
			}

			@Override
			public Object getAsRightType(int type, int flags, Object obj, int l, boolean throwOnFail)
			{
				return getAsRightType(type, flags, obj, null, l, throwOnFail);
			}
		};

		IBaseSQLCondition result = BaseSQLGenerator.parseFindExpression(BaseQueryFactory.INSTANCE, "x||y", queryColumn(textColumn), table,
			IColumnTypeConstants.TEXT, null, textColumn, false, null, failingOnX, pkColumn, logger);

		assertEquals("y", compare(result).getOperand2());
		assertEquals(1, errors.size());
		assertTrue(logged.get(0).contains("'x'"), logged.toString());
	}
}
