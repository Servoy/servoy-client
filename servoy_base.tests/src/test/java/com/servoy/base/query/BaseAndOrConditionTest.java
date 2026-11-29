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

import static com.servoy.base.query.IBaseSQLCondition.EQUALS_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.GT_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.LTE_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.NOT_OPERATOR;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Types;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link BaseAndOrCondition}, {@link BaseAndCondition} and {@link BaseOrCondition}.
 */
@SuppressWarnings("nls")
class BaseAndOrConditionTest
{
	private final BaseQueryTable table = new BaseQueryTable("orders", "db:/s/orders", null, null, "o");
	private final BaseQueryColumn id = new BaseQueryColumn(table, "id", new BaseColumnType(Types.INTEGER, 0, 0), null, 0, false);
	private final BaseCompareCondition idIs1 = new BaseCompareCondition(EQUALS_OPERATOR, id, 1);
	private final BaseCompareCondition idGt5 = new BaseCompareCondition(GT_OPERATOR, id, 5);

	@Test
	void andWithANullReturnsTheOther()
	{
		assertSame(idIs1, BaseAndCondition.and(null, idIs1));
		assertSame(idIs1, BaseAndCondition.and(idIs1, null));
		assertNull(BaseAndCondition.and(null, null));
	}

	@Test
	void orWithANullReturnsTheOther()
	{
		assertSame(idIs1, BaseOrCondition.or(null, idIs1));
		assertSame(idIs1, BaseOrCondition.or(idIs1, null));
		assertNull(BaseOrCondition.or(null, null));
	}

	@Test
	void andOfTwoConditionsHoldsBoth()
	{
		BaseAndCondition and = assertInstanceOf(BaseAndCondition.class, BaseAndCondition.and(idIs1, idGt5));

		assertEquals(Arrays.asList(idIs1, idGt5), and.getAllConditions());
		assertEquals("and", and.getInfix());
		assertFalse(and.isEmpty());
	}

	@Test
	void nestedAnonymousAndConditionsAreFlattened()
	{
		BaseCompareCondition idNot3 = new BaseCompareCondition(NOT_OPERATOR, id, 3);
		IBaseSQLCondition nested = BaseAndCondition.and(BaseAndCondition.and(idIs1, idGt5), idNot3);

		BaseAndCondition and = assertInstanceOf(BaseAndCondition.class, nested);
		assertEquals(Arrays.asList(idIs1, idGt5, idNot3), and.getAllConditions());
		assertArrayEquals(new String[] { null }, and.getConditionNames());
	}

	@Test
	void aNamedConditionIsNotFlattened()
	{
		BaseAndCondition named = new BaseAndCondition();
		named.addCondition("filter", idIs1);

		BaseAndCondition outer = new BaseAndCondition();
		outer.addCondition(named);

		assertEquals(List.of(named), outer.getAllConditions());
	}

	@Test
	void anOrAddedToAnAndIsNotFlattened()
	{
		IBaseSQLCondition or = BaseOrCondition.or(idIs1, idGt5);
		BaseAndCondition and = new BaseAndCondition();
		and.addCondition(or);
		and.addCondition(null);

		assertEquals(List.of(or), and.getAllConditions());
	}

	@Test
	void emptyConditionHasNoConditions()
	{
		BaseAndCondition and = new BaseAndCondition();

		assertTrue(and.isEmpty());
		assertNull(and.getConditions());
		assertNull(and.getConditions(null));
		assertEquals(0, and.getConditionNames().length);
		assertTrue(and.getAllConditions().isEmpty());
		assertEquals("()", and.toString());
	}

	@Test
	void listConstructorCopiesTheList()
	{
		List<IBaseSQLCondition> list = new ArrayList<>(List.of(idIs1));
		BaseAndCondition and = new BaseAndCondition(list);
		list.add(idGt5);

		assertEquals(List.of(idIs1), and.getAllConditions(), "later changes to the list do not leak in");
		assertTrue(new BaseAndCondition(new ArrayList<>()).isEmpty());
		assertTrue(new BaseAndCondition((List<IBaseSQLCondition>)null).isEmpty());
	}

	@Test
	void mapConstructorValidatesTheMap()
	{
		HashMap<String, List<IBaseSQLCondition>> nullList = new HashMap<>();
		nullList.put("a", null);
		assertThrows(IllegalArgumentException.class, () -> new BaseAndCondition(nullList));

		HashMap<String, List<IBaseSQLCondition>> emptyList = new HashMap<>();
		emptyList.put("a", new ArrayList<>());
		assertThrows(IllegalArgumentException.class, () -> new BaseOrCondition(emptyList));

		HashMap<String, List<IBaseSQLCondition>> nullElement = new HashMap<>();
		List<IBaseSQLCondition> withNull = new ArrayList<>();
		withNull.add(null);
		nullElement.put("a", withNull);
		assertThrows(IllegalArgumentException.class, () -> new BaseAndCondition(nullElement));

		assertTrue(new BaseAndCondition(new HashMap<String, List<IBaseSQLCondition>>()).isEmpty(), "an empty map means no conditions");

		HashMap<String, List<IBaseSQLCondition>> ok = new HashMap<>();
		ok.put("a", List.of(idIs1));
		assertEquals(List.of(idIs1), new BaseOrCondition(ok).getConditions("a"));
	}

	@Test
	void namedConditionsCanBeSetAddedAndRemoved()
	{
		BaseAndCondition and = new BaseAndCondition();

		and.setCondition("x", idIs1);
		assertEquals(List.of(idIs1), and.getConditions("x"));

		and.addCondition("x", idGt5);
		assertEquals(List.of(idIs1, idGt5), and.getConditions("x"));

		and.setCondition("x", idGt5);
		assertEquals(List.of(idGt5), and.getConditions("x"), "set replaces all conditions of the name");

		and.addCondition("y", null);
		assertNull(and.getConditions("y"), "adding null is a no-op");

		and.setCondition("x", null);
		assertTrue(and.isEmpty(), "removing the last name clears the map");

		and.setCondition("gone", null);
		assertTrue(and.isEmpty());

		and.setCondition("a", idIs1);
		and.setCondition("b", idGt5);
		and.setCondition("a", null);
		assertArrayEquals(new String[] { "b" }, and.getConditionNames());

		and.clear();
		assertTrue(and.isEmpty());
	}

	@Test
	void negatingAnAndAppliesDeMorgan()
	{
		HashMap<String, List<IBaseSQLCondition>> map = new HashMap<>();
		map.put("x", List.of(idIs1, idGt5));
		BaseAndCondition and = new BaseAndCondition(map);

		BaseOrCondition negated = assertInstanceOf(BaseOrCondition.class, and.negate());

		List<IBaseSQLCondition> conditions = negated.getConditions("x");
		assertEquals(NOT_OPERATOR, ((BaseCompareCondition)conditions.get(0)).getOperator());
		assertEquals(LTE_OPERATOR, ((BaseCompareCondition)conditions.get(1)).getOperator());
		assertEquals(and, negated.negate(), "negating twice gives back the original");
	}

	@Test
	void negatingAnOrAppliesDeMorgan()
	{
		BaseOrCondition or = assertInstanceOf(BaseOrCondition.class, BaseOrCondition.or(idIs1, idGt5));

		BaseAndCondition negated = assertInstanceOf(BaseAndCondition.class, or.negate());

		assertEquals(2, negated.getAllConditions().size());
		assertEquals("or", or.getInfix());
	}

	@Test
	void negatingAnEmptyConditionGivesTheEmptyOpposite()
	{
		assertInstanceOf(BaseOrCondition.class, new BaseAndCondition().negate());
		assertInstanceOf(BaseAndCondition.class, new BaseOrCondition().negate());
	}

	@Test
	void equalsAndHashCode()
	{
		IBaseSQLCondition a = BaseAndCondition.and(idIs1, idGt5);
		IBaseSQLCondition b = BaseAndCondition.and(new BaseCompareCondition(EQUALS_OPERATOR, id, 1), new BaseCompareCondition(GT_OPERATOR, id, 5));

		assertEquals(a, b);
		assertEquals(a.hashCode(), b.hashCode());
		assertEquals(a, a);
		assertNotEquals(a, null);
		assertNotEquals(a, "x");
		assertNotEquals(a, BaseOrCondition.or(idIs1, idGt5), "AND and OR are never equal");
		assertNotEquals(a, BaseAndCondition.and(idIs1, idIs1));
		assertNotEquals(a, new BaseAndCondition());
		assertNotEquals(new BaseAndCondition(), a);
		assertEquals(new BaseAndCondition(), new BaseAndCondition());
		assertEquals(new BaseAndCondition().hashCode(), new BaseAndCondition().hashCode());
	}

	@Test
	void toStringSeparatesTheConditions()
	{
		IBaseSQLCondition and = BaseAndCondition.and(idIs1, idGt5);

		assertEquals("([" + idIs1 + ", " + idGt5 + "])", and.toString());
	}

	@Test
	void toStringOfASingleNamedCondition()
	{
		BaseOrCondition or = new BaseOrCondition();
		or.addCondition("filter", idIs1);

		assertEquals("(filter: " + idIs1 + ")", or.toString());
	}

	@Test
	void toStringSeparatesTheNames()
	{
		BaseAndCondition and = new BaseAndCondition();
		and.addCondition("a", idIs1);
		and.addCondition("b", idGt5);

		String text = and.toString();
		assertTrue(text.equals("(a: " + idIs1 + ", b: " + idGt5 + ")") || text.equals("(b: " + idGt5 + ", a: " + idIs1 + ")"), text);
	}

	@Test
	void queryFactoryBuildsTheBaseQueryObjects()
	{
		BaseQueryFactory factory = BaseQueryFactory.INSTANCE;

		BaseQueryColumn column = factory.createQueryColumn(table, "amount", Types.NUMERIC, 10, 2, 0);
		assertEquals("amount", column.getName());
		assertEquals(new BaseColumnType(Types.NUMERIC, 10, 2), column.getColumnType());
		assertSame(table, column.getTable());

		BaseCompareCondition compare = factory.createCompareCondition(GT_OPERATOR, column, 7);
		assertEquals(GT_OPERATOR, compare.getOperator());

		assertInstanceOf(BaseAndCondition.class, factory.and(idIs1, compare));
		assertInstanceOf(BaseOrCondition.class, factory.or(idIs1, compare));
		assertSame(compare, factory.or(null, compare));
		assertSame(compare, factory.and(compare, null));
	}
}
