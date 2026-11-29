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

package com.servoy.j2db.query;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Types;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.util.serialize.ReplacedObject;

/**
 * Tests for {@link QueryAggregate}.
 */
@SuppressWarnings("nls")
class QueryAggregateTest
{
	private final QueryTable orders = new QueryTable("orders", "db:/s/orders", null, null);
	private final QueryColumn amount = new QueryColumn(orders, "amount", Types.NUMERIC, 10, 2, null, 5);

	@ParameterizedTest
	@CsvSource({ QueryAggregate.COUNT + ", count", QueryAggregate.MAX + ", max", QueryAggregate.MIN + ", min", QueryAggregate.AVG + ", avg",
		QueryAggregate.SUM + ", sum" })
	void aggregateName(int type, String expected)
	{
		assertEquals(expected, new QueryAggregate(type, amount, "x").getAggregateName());
	}

	@Test
	void theShortConstructorUsesAllAndNoAlias()
	{
		QueryAggregate sum = new QueryAggregate(QueryAggregate.SUM, amount, "total");

		assertEquals(QueryAggregate.SUM, sum.getType());
		assertEquals(QueryAggregate.ALL, sum.getQuantifier());
		assertFalse(sum.isDistinct());
		assertFalse(sum.skip());
		assertSame(amount, sum.getAggregee());
		assertEquals("total", sum.getName());
		assertEquals("total", sum.getAlias(), "without an alias the name is used");
	}

	@Test
	void distinctAndSkipAndAlias()
	{
		QueryAggregate count = new QueryAggregate(QueryAggregate.COUNT, QueryAggregate.DISTINCT, amount, "n", "cnt", true);

		assertTrue(count.isDistinct());
		assertTrue(count.skip());
		assertEquals("cnt", count.getAlias());
	}

	@Test
	void asAliasKeepsTheAggregateButDropsTheSkip()
	{
		QueryAggregate original = new QueryAggregate(QueryAggregate.MAX, QueryAggregate.DISTINCT, amount, "m", null, true);

		QueryAggregate aliased = (QueryAggregate)original.asAlias("highest");

		assertEquals("highest", aliased.getAlias());
		assertEquals(QueryAggregate.MAX, aliased.getType());
		assertTrue(aliased.isDistinct());
		assertFalse(aliased.skip());
	}

	@Test
	void aNonCountAggregateTakesTheColumnTypeAndFlagsOfTheAggregee()
	{
		QueryAggregate sum = new QueryAggregate(QueryAggregate.SUM, amount, "total");

		assertSame(amount, sum.getColumn());
		assertEquals(amount.getColumnType(), sum.getColumnType());
		assertEquals(5, sum.getFlags());
	}

	@Test
	void countIsAnIntegerWithoutColumnOrFlags()
	{
		QueryAggregate count = new QueryAggregate(QueryAggregate.COUNT, amount, "n");

		assertNull(count.getColumn());
		assertEquals(ColumnType.getColumnType(IColumnTypes.INTEGER), count.getColumnType());
		assertEquals(0, count.getFlags());
	}

	@Test
	void countOfAColumnValueTakesTheTypeOfTheValue()
	{
		QueryColumnValue asterix = new QueryColumnValue("*", null, true);
		QueryAggregate count = new QueryAggregate(QueryAggregate.COUNT, asterix, "n");

		assertEquals(asterix.getColumnType(), count.getColumnType());
	}

	@Test
	void anAggregateWithoutAggregeeHasNoTypeColumnOrFlags()
	{
		QueryAggregate max = new QueryAggregate(QueryAggregate.MAX, null, "m");

		assertNull(max.getColumn());
		assertNull(max.getColumnType());
		assertEquals(0, max.getFlags());
	}

	@Test
	void equalsAndHashCode()
	{
		QueryAggregate a = new QueryAggregate(QueryAggregate.SUM, QueryAggregate.ALL, amount, "t", "a", false);
		QueryAggregate b = new QueryAggregate(QueryAggregate.SUM, QueryAggregate.ALL, amount, "t", "a", false);

		assertEquals(a, b);
		assertEquals(a.hashCode(), b.hashCode());
		assertEquals(a, a);
		assertNotEquals(a, null);
		assertNotEquals(a, "t");
		assertNotEquals(a, new QueryAggregate(QueryAggregate.MAX, QueryAggregate.ALL, amount, "t", "a", false));
		assertNotEquals(a, new QueryAggregate(QueryAggregate.SUM, QueryAggregate.DISTINCT, amount, "t", "a", false));
		assertNotEquals(a, new QueryAggregate(QueryAggregate.SUM, QueryAggregate.ALL, null, "t", "a", false));
		assertNotEquals(new QueryAggregate(QueryAggregate.SUM, QueryAggregate.ALL, null, "t", "a", false), a);
		assertNotEquals(a, new QueryAggregate(QueryAggregate.SUM, QueryAggregate.ALL, amount, "other", "a", false));
		assertNotEquals(a, new QueryAggregate(QueryAggregate.SUM, QueryAggregate.ALL, amount, null, "a", false));
		assertNotEquals(new QueryAggregate(QueryAggregate.SUM, QueryAggregate.ALL, amount, null, "a", false), a);
		assertNotEquals(a, new QueryAggregate(QueryAggregate.SUM, QueryAggregate.ALL, amount, "t", "other", false));
		assertNotEquals(a, new QueryAggregate(QueryAggregate.SUM, QueryAggregate.ALL, amount, "t", null, false));
		assertNotEquals(new QueryAggregate(QueryAggregate.SUM, QueryAggregate.ALL, amount, "t", null, false), a);
		assertNotEquals(a, new QueryAggregate(QueryAggregate.SUM, QueryAggregate.ALL, amount, "t", "a", true));
	}

	@Test
	void toStringDescribesTheAggregate()
	{
		assertEquals("SUM(" + amount + ") total", new QueryAggregate(QueryAggregate.SUM, amount, "total").toString());
		assertEquals("COUNT(DISTINCT " + amount + ") n AS cnt",
			new QueryAggregate(QueryAggregate.COUNT, QueryAggregate.DISTINCT, amount, "n", "cnt", false).toString());
	}

	@Test
	void serializationRoundTripKeepsTypeQuantifierAndSkip()
	{
		QueryAggregate original = new QueryAggregate(QueryAggregate.AVG, QueryAggregate.DISTINCT, amount, "avg", "average", true);

		QueryAggregate copy = new QueryAggregate((ReplacedObject)original.writeReplace());

		assertEquals(original, copy);
		assertEquals(QueryAggregate.AVG, copy.getType());
		assertTrue(copy.isDistinct());
		assertTrue(copy.skip());
	}

	@Test
	void serializationRoundTripOfAPlainAggregate()
	{
		QueryAggregate original = new QueryAggregate(QueryAggregate.MIN, amount, "lowest");

		QueryAggregate copy = new QueryAggregate((ReplacedObject)original.writeReplace());

		assertEquals(original, copy);
		assertFalse(copy.isDistinct());
		assertFalse(copy.skip());
	}
}
