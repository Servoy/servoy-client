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

import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.abs;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.cardinality;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.cast;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.coalesce;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.concat;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.custom;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.length;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.lower;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.round;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.upper;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.vector_score;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.year;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.sql.Types;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import com.servoy.base.query.IQueryConstants;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.query.QueryFunction.QueryFunctionType;
import com.servoy.j2db.util.serialize.ReplacedObject;

/**
 * Tests for {@link QueryFunction}.
 */
@SuppressWarnings("nls")
class QueryFunctionTest
{
	private final QueryTable orders = new QueryTable("orders", "db:/s/orders", null, null);
	private final QueryColumn name = new QueryColumn(orders, "name", Types.VARCHAR, 50, 0, "nvarchar", 3);
	private final QueryColumn amount = new QueryColumn(orders, "amount", Types.NUMERIC, 10, 2, null, 0);

	@Test
	void constructorsAndAccessors()
	{
		QueryFunction f = new QueryFunction(upper, name, "up");

		assertEquals(upper, f.getFunction());
		assertArrayEquals(new IQuerySelectValue[] { name }, f.getArgs());
		assertEquals("up", f.getName());
		assertEquals("up", f.getAlias(), "without an alias the name is used");
		assertEquals("u", new QueryFunction(upper, new IQuerySelectValue[] { name }, "up", "u").getAlias());
		assertEquals("u", f.asAlias("u").getAlias());
	}

	@ParameterizedTest
	@EnumSource(value = QueryFunctionType.class, names = { "upper", "lower", "trim", "abs", "mod", "substring", "floor", "round", "ceil", "distinct",
		"nullif", "plus", "minus", "multiply", "divide" })
	void functionsThatKeepTheTypeReturnTheColumnOfTheFirstArgument(QueryFunctionType type)
	{
		assertSame(name, new QueryFunction(type, name, "x").getColumn());
	}

	@ParameterizedTest
	@EnumSource(value = QueryFunctionType.class, names = { "concat", "length", "coalesce", "cast", "year", "custom" })
	void functionsThatChangeTheTypeHaveNoColumn(QueryFunctionType type)
	{
		assertNull(new QueryFunction(type, name, "x").getColumn());
	}

	@Test
	void noColumnWithoutArguments()
	{
		assertNull(new QueryFunction(upper, new IQuerySelectValue[0], "x").getColumn());
		assertNull(new QueryFunction(upper, (IQuerySelectValue[])null, "x").getColumn());
	}

	@ParameterizedTest
	@EnumSource(value = QueryFunctionType.class, names = { "second", "minute", "hour", "day", "month", "year", "locate", "length", "bit_length",
		"cardinality" })
	void integerFunctions(QueryFunctionType type)
	{
		QueryFunction f = new QueryFunction(type, name, "x");

		assertEquals(ColumnType.getColumnType(IColumnTypes.INTEGER), f.getColumnType());
		assertEquals(0, f.getFlags());
	}

	@Test
	void roundIsAnIntegerWithOneArgumentAndANumberWithMore()
	{
		assertEquals(ColumnType.getColumnType(IColumnTypes.INTEGER), new QueryFunction(round, amount, "r").getColumnType());
		assertEquals(ColumnType.getColumnType(IColumnTypes.NUMBER),
			new QueryFunction(round, new IQuerySelectValue[] { amount, new QueryColumnValue(Integer.valueOf(2), null) }, "r").getColumnType());
	}

	@Test
	void concatIsTextWithoutFlags()
	{
		QueryFunction f = new QueryFunction(concat, new IQuerySelectValue[] { name, name }, "c");

		assertEquals(ColumnType.getColumnType(IColumnTypes.TEXT), f.getColumnType());
		assertEquals(0, f.getFlags());
	}

	@ParameterizedTest
	@EnumSource(value = QueryFunctionType.class, names = { "vector_score", "vector_distance", "_denormalize_vector_score" })
	void vectorFunctionsAreNumbers(QueryFunctionType type)
	{
		assertEquals(ColumnType.getColumnType(IColumnTypes.NUMBER), new QueryFunction(type, name, "v").getColumnType());
	}

	@Test
	void coalesceTakesTheMostSpecificCompatibleType()
	{
		QueryFunction f = new QueryFunction(coalesce, new IQuerySelectValue[] { name, amount }, "c");

		// text can be converted to the other types, so the numeric type of amount wins
		assertEquals(amount.getColumnType(), f.getColumnType());
	}

	@ParameterizedTest
	@CsvSource({ //
		IQueryConstants.TYPE_DATE + ", " + IColumnTypes.DATETIME, //
		IQueryConstants.TYPE_TIMESTAMP + ", " + IColumnTypes.DATETIME, //
		IQueryConstants.TYPE_STRING + ", " + IColumnTypes.TEXT, //
		IQueryConstants.TYPE_TEXT + ", " + IColumnTypes.TEXT, //
		IQueryConstants.TYPE_INTEGER + ", " + IColumnTypes.INTEGER, //
		IQueryConstants.TYPE_SHORT + ", " + IColumnTypes.INTEGER, //
		IQueryConstants.TYPE_FLOAT + ", " + IColumnTypes.NUMBER, //
		IQueryConstants.TYPE_DOUBLE + ", " + IColumnTypes.NUMBER //
	})
	void castTakesTheTypeItCastsTo(String castTo, int expectedType)
	{
		QueryFunction f = new QueryFunction(cast, new IQuerySelectValue[] { name, new QueryColumnValue(castTo.toUpperCase(), null, true) }, "c");

		assertEquals(ColumnType.getColumnType(expectedType), f.getColumnType());
	}

	@Test
	void castToAnUnknownTypeHasNoColumnType()
	{
		assertNull(new QueryFunction(cast, new IQuerySelectValue[] { name, new QueryColumnValue("blob", null, true) }, "c").getColumnType());
		assertNull(new QueryFunction(cast, name, "c").getColumnType(), "a cast without target type");
	}

	@Test
	void typeKeepingFunctionsUseTheTypeAndFlagsOfTheColumn()
	{
		QueryFunction f = new QueryFunction(lower, name, "l");

		assertEquals(name.getColumnType(), f.getColumnType());
		assertEquals(3, f.getFlags());
		assertEquals(amount.getColumnType(), new QueryFunction(abs, amount, "a").getColumnType());
	}

	@Test
	void aCustomFunctionHasNoTypeOrFlags()
	{
		QueryFunction f = new QueryFunction(custom, name, "c");

		assertNull(f.getColumnType());
		assertEquals(0, f.getFlags());
	}

	@Test
	void equalsAndHashCode()
	{
		QueryFunction a = new QueryFunction(upper, new IQuerySelectValue[] { name }, "u", "al");
		QueryFunction b = new QueryFunction(upper, new IQuerySelectValue[] { name }, "u", "al");

		assertEquals(a, b);
		assertEquals(a.hashCode(), b.hashCode());
		assertEquals(a, a);
		assertNotEquals(a, null);
		assertNotEquals(a, "u");
		assertNotEquals(a, new QueryFunction(lower, new IQuerySelectValue[] { name }, "u", "al"));
		assertNotEquals(a, new QueryFunction(upper, new IQuerySelectValue[] { amount }, "u", "al"));
		assertNotEquals(a, new QueryFunction(upper, new IQuerySelectValue[] { name }, "other", "al"));
		assertNotEquals(a, new QueryFunction(upper, new IQuerySelectValue[] { name }, null, "al"));
		assertNotEquals(new QueryFunction(upper, new IQuerySelectValue[] { name }, null, "al"), a);
		assertNotEquals(a, new QueryFunction(upper, new IQuerySelectValue[] { name }, "u", "other"));
		assertNotEquals(a, new QueryFunction(upper, new IQuerySelectValue[] { name }, "u", null));
		assertNotEquals(new QueryFunction(upper, new IQuerySelectValue[] { name }, "u", null), a);
	}

	@Test
	void toStringShowsTheFunctionArgumentsNameAndAlias()
	{
		assertEquals("UPPER[" + name + "] up", new QueryFunction(upper, name, "up").toString());
		assertEquals("YEAR[" + name + "] y AS yr", new QueryFunction(year, new IQuerySelectValue[] { name }, "y", "yr").toString());
	}

	@Test
	void serializationRoundTrip()
	{
		QueryFunction original = new QueryFunction(length, new IQuerySelectValue[] { name }, "len", "l");

		QueryFunction copy = new QueryFunction((ReplacedObject)original.writeReplace());

		assertEquals(original, copy);
		assertEquals(length, copy.getFunction());
	}

	@Test
	void cardinalityAndVectorScoreAreValidFunctionTypes()
	{
		// sanity check that the enum names stay usable as Hibernate function names
		assertEquals("cardinality", cardinality.name());
		assertEquals("vector_score", vector_score.name());
	}
}
