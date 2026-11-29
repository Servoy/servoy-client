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

import static com.servoy.base.query.IBaseSQLCondition.BETWEEN_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.CASEINSENSITIVE_MODIFIER;
import static com.servoy.base.query.IBaseSQLCondition.EQUALS_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.GTE_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.GT_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.ISNOTNULL_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.ISNULL_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.LIKE_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.LTE_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.LT_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.NOT_BETWEEN_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.NOT_IN_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.NOT_LIKE_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.NOT_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.IN_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.ORNULL_MODIFIER;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Types;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Tests for {@link BaseSetCondition} and {@link BaseCompareCondition}.
 */
@SuppressWarnings("nls")
class BaseSetConditionTest
{
	private final BaseQueryTable table = new BaseQueryTable("orders", "db:/s/orders", null, null, "o");
	private final BaseQueryColumn id = new BaseQueryColumn(table, "id", new BaseColumnType(Types.INTEGER, 0, 0), null, 0, false);
	private final BaseQueryColumn name = new BaseQueryColumn(table, "name", new BaseColumnType(Types.VARCHAR, 50, 0), null, 0, false);

	/** IQueryValues is a tagging interface, any implementation is passed through as placeholder/sub-query. */
	private static final class TestQueryValues implements IQueryValues
	{
	}

	@Test
	void singleOperatorConstructorRepeatsTheOperatorForEveryKey()
	{
		BaseSetCondition<BaseQueryColumn> c = new BaseSetCondition<>(EQUALS_OPERATOR, new BaseQueryColumn[] { id, name },
			new Object[][] { { 1 }, { "a" } }, true);

		assertArrayEquals(new int[] { EQUALS_OPERATOR, EQUALS_OPERATOR }, c.getOperators());
		assertArrayEquals(new BaseQueryColumn[] { id, name }, c.getKeys());
		assertTrue(c.isAndCondition());
	}

	@Test
	void anArrayAsWideAsTheKeysIsConvertedToValueArrays()
	{
		BaseSetCondition<BaseQueryColumn> c = new BaseSetCondition<>(EQUALS_OPERATOR, new BaseQueryColumn[] { id, name }, new Object[] { 1, "a" }, true);

		Object[][] values = (Object[][])c.getValues();
		assertArrayEquals(new Object[] { 1 }, values[0]);
		assertArrayEquals(new Object[] { "a" }, values[1]);
	}

	@Test
	void queryValuesArePassedThrough()
	{
		TestQueryValues placeholder = new TestQueryValues();
		BaseSetCondition<BaseQueryColumn> c = new BaseSetCondition<>(IN_OPERATOR, new BaseQueryColumn[] { id }, placeholder, true);

		assertSame(placeholder, c.getValues());
	}

	@Test
	void invalidKeysAndValuesAreRejected()
	{
		BaseQueryColumn[] keys = { id };
		assertThrows(IllegalArgumentException.class, () -> new BaseSetCondition<>(EQUALS_OPERATOR, new BaseQueryColumn[0], new Object[][] { }, true));
		assertThrows(IllegalArgumentException.class, () -> new BaseSetCondition<>(new int[] { EQUALS_OPERATOR }, null, new Object[][] { { 1 } }, true));
		assertThrows(IllegalArgumentException.class, () -> new BaseSetCondition<>(EQUALS_OPERATOR, keys, null, true));
		assertThrows(IllegalArgumentException.class, () -> new BaseSetCondition<>(EQUALS_OPERATOR, keys, "not an array", true));
		assertThrows(IllegalArgumentException.class, () -> new BaseSetCondition<>(EQUALS_OPERATOR, keys, new Object[][] { { 1 }, { 2 } }, true));
	}

	@Test
	void invalidOperatorsAreRejected()
	{
		BaseQueryColumn[] keys = { id };
		Object[][] values = { { 1 } };
		assertThrows(IllegalArgumentException.class, () -> new BaseSetCondition<>(new int[0], keys, values, true));
		assertThrows(IllegalArgumentException.class, () -> new BaseSetCondition<>((int[])null, keys, values, true));
		assertThrows(IllegalArgumentException.class, () -> new BaseSetCondition<>(new int[] { 99 }, keys, values, true), "unknown operator");
		assertThrows(IllegalArgumentException.class, () -> new BaseSetCondition<>(new int[] { EQUALS_OPERATOR | 0x10000 }, keys, values, true),
			"unknown modifier");
	}

	@Test
	void modifiersAreAllowedOnAnOperator()
	{
		BaseSetCondition<BaseQueryColumn> c = new BaseSetCondition<>(new int[] { LIKE_OPERATOR | CASEINSENSITIVE_MODIFIER | ORNULL_MODIFIER },
			new BaseQueryColumn[] { name }, new Object[][] { { "a%" } }, true);

		assertEquals(LIKE_OPERATOR | CASEINSENSITIVE_MODIFIER | ORNULL_MODIFIER, c.getOperators()[0]);
	}

	@ParameterizedTest
	@CsvSource({ //
		EQUALS_OPERATOR + "," + NOT_OPERATOR, //
		GT_OPERATOR + "," + LTE_OPERATOR, //
		LT_OPERATOR + "," + GTE_OPERATOR, //
		GTE_OPERATOR + "," + LT_OPERATOR, //
		LTE_OPERATOR + "," + GT_OPERATOR, //
		NOT_OPERATOR + "," + EQUALS_OPERATOR, //
		IN_OPERATOR + "," + NOT_IN_OPERATOR, //
		LIKE_OPERATOR + "," + NOT_LIKE_OPERATOR, //
		NOT_IN_OPERATOR + "," + IN_OPERATOR, //
		NOT_LIKE_OPERATOR + "," + LIKE_OPERATOR, //
		BETWEEN_OPERATOR + "," + NOT_BETWEEN_OPERATOR, //
		NOT_BETWEEN_OPERATOR + "," + BETWEEN_OPERATOR, //
		ISNULL_OPERATOR + "," + ISNOTNULL_OPERATOR, //
		ISNOTNULL_OPERATOR + "," + ISNULL_OPERATOR //
	})
	void negateOperator(int operator, int expected)
	{
		assertEquals(expected, BaseSetCondition.negateOperator(operator));
	}

	@Test
	void negateOperatorKeepsTheModifiers()
	{
		assertEquals(NOT_LIKE_OPERATOR | CASEINSENSITIVE_MODIFIER, BaseSetCondition.negateOperator(LIKE_OPERATOR | CASEINSENSITIVE_MODIFIER));
	}

	@Test
	void negateFlipsEveryOperatorAndTheAndOrFlag()
	{
		BaseSetCondition<BaseQueryColumn> c = new BaseSetCondition<>(new int[] { EQUALS_OPERATOR, GT_OPERATOR }, new BaseQueryColumn[] { id, name },
			new Object[][] { { 1 }, { "a" } }, true);

		BaseSetCondition< ? > negated = (BaseSetCondition< ? >)c.negate();

		assertArrayEquals(new int[] { NOT_OPERATOR, LTE_OPERATOR }, negated.getOperators());
		assertFalse(negated.isAndCondition());
		assertTrue(negated.isNegationOf(c));
		assertTrue(c.isNegationOf(negated));
		assertFalse(c.isNegationOf(c));
		assertEquals(c, negated.negate(), "negating twice gives back the original");
	}

	@Test
	void isNegationOfChecksKeysValuesAndOperatorCount()
	{
		BaseSetCondition<BaseQueryColumn> c = new BaseSetCondition<>(EQUALS_OPERATOR, new BaseQueryColumn[] { id }, new Object[][] { { 1 } }, true);

		assertFalse(c.isNegationOf(new BaseSetCondition<>(NOT_OPERATOR, new BaseQueryColumn[] { id }, new Object[][] { { 2 } }, false)), "values differ");
		assertFalse(c.isNegationOf(new BaseSetCondition<>(NOT_OPERATOR, new BaseQueryColumn[] { name }, new Object[][] { { 1 } }, false)), "keys differ");
		assertFalse(c.isNegationOf(new BaseSetCondition<>(GT_OPERATOR, new BaseQueryColumn[] { id }, new Object[][] { { 1 } }, false)),
			"operator is not the negation");
		assertFalse(c.isNegationOf(new BaseSetCondition<>(NOT_OPERATOR, new BaseQueryColumn[] { id, name }, new Object[][] { { 1 }, { 1 } }, false)),
			"different number of operators");
	}

	@Test
	void equalConditionsHaveEqualHashCodes()
	{
		BaseSetCondition<BaseQueryColumn> a = new BaseSetCondition<>(EQUALS_OPERATOR, new BaseQueryColumn[] { id }, new Object[][] { { 1 } }, true);
		BaseSetCondition<BaseQueryColumn> b = new BaseSetCondition<>(EQUALS_OPERATOR, new BaseQueryColumn[] { id }, new Object[][] { { 1 } }, true);

		assertEquals(a, b);
		assertEquals(a.hashCode(), b.hashCode(), "equal conditions must have equal hash codes");
	}

	@Test
	void equalsComparesEveryPart()
	{
		BaseSetCondition<BaseQueryColumn> a = new BaseSetCondition<>(EQUALS_OPERATOR, new BaseQueryColumn[] { id }, new Object[][] { { 1 } }, true);

		assertEquals(a, a);
		assertNotEquals(a, null);
		assertNotEquals(a, "x");
		assertNotEquals(a, new BaseSetCondition<>(EQUALS_OPERATOR, new BaseQueryColumn[] { id }, new Object[][] { { 1 } }, false));
		assertNotEquals(a, new BaseSetCondition<>(EQUALS_OPERATOR, new BaseQueryColumn[] { name }, new Object[][] { { 1 } }, true));
		assertNotEquals(a, new BaseSetCondition<>(GT_OPERATOR, new BaseQueryColumn[] { id }, new Object[][] { { 1 } }, true));
		assertNotEquals(a, new BaseSetCondition<>(EQUALS_OPERATOR, new BaseQueryColumn[] { id }, new Object[][] { { 2 } }, true));
		assertNotEquals(a, new BaseCompareCondition(EQUALS_OPERATOR, id, 1), "a different class is never equal");
	}

	@Test
	void toStringShowsKeysOperatorsModifiersAndValues()
	{
		BaseSetCondition<BaseQueryColumn> single = new BaseSetCondition<>(EQUALS_OPERATOR, new BaseQueryColumn[] { id }, new Object[][] { { 1 } }, true);
		assertEquals("(" + id + ")=([1])", single.toString());

		BaseSetCondition<BaseQueryColumn> two = new BaseSetCondition<>(new int[] { LIKE_OPERATOR | CASEINSENSITIVE_MODIFIER, GT_OPERATOR },
			new BaseQueryColumn[] { name, id }, new Object[][] { { "a%" }, { 2 } }, false);
		String text = two.toString();
		assertTrue(text.startsWith("(" + name + "|" + id + ")OR"), text);
		assertTrue(text.contains("LIKE(#)"), text);
		assertTrue(text.endsWith("([a%]|[2])"), text);

		BaseSetCondition<BaseQueryColumn> placeholder = new BaseSetCondition<>(IN_OPERATOR, new BaseQueryColumn[] { id }, new TestQueryValues(), true);
		assertTrue(placeholder.toString().startsWith("(" + id + ")IN("), placeholder.toString());
	}

	@Test
	void compareConditionExposesItsOperands()
	{
		BaseCompareCondition c = new BaseCompareCondition(GT_OPERATOR, id, 5);

		assertEquals(GT_OPERATOR, c.getOperator());
		assertSame(id, c.getOperand1());
		assertEquals(5, c.getOperand2());
		assertTrue(c.isAndCondition());
	}

	@Test
	void negatingACompareConditionKeepsItACompareCondition()
	{
		BaseCompareCondition c = new BaseCompareCondition(GT_OPERATOR, id, 5);

		BaseCompareCondition negated = assertInstanceOf(BaseCompareCondition.class, c.negate());
		assertEquals(LTE_OPERATOR, negated.getOperator());
		assertEquals(5, negated.getOperand2());
		assertTrue(negated.isNegationOf(c));
	}

	@Test
	void equalCompareConditionsHaveEqualHashCodes()
	{
		BaseCompareCondition a = new BaseCompareCondition(EQUALS_OPERATOR, id, 5);
		BaseCompareCondition b = new BaseCompareCondition(EQUALS_OPERATOR, id, 5);

		assertEquals(a, b);
		assertEquals(a.hashCode(), b.hashCode());
	}
}
