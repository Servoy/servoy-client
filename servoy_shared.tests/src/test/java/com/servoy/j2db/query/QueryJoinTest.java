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

import static com.servoy.base.query.IQueryConstants.FULL_JOIN;
import static com.servoy.base.query.IQueryConstants.INNER_JOIN;
import static com.servoy.base.query.IQueryConstants.LEFT_OUTER_JOIN;
import static com.servoy.base.query.IQueryConstants.RIGHT_OUTER_JOIN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.servoy.base.query.IBaseSQLCondition;

/**
 * Tests for {@link QueryJoin}.
 */
@SuppressWarnings("nls")
class QueryJoinTest
{
	private final QueryTable orders = new QueryTable("orders", "db:/s/orders", null, null);
	private final QueryTable customers = new QueryTable("customers", "db:/s/customers", null, null);
	private final QueryColumn orderCustomerId = new QueryColumn(orders, "customerid");
	private final QueryColumn customerId = new QueryColumn(customers, "id");

	private CompareCondition onCustomer()
	{
		return new CompareCondition(IBaseSQLCondition.EQUALS_OPERATOR, orderCustomerId, customerId);
	}

	@Test
	void aCompareConditionIsWrappedInAnAndCondition()
	{
		CompareCondition condition = onCustomer();
		QueryJoin join = new QueryJoin("orders_to_customers", orders, customers, condition, LEFT_OUTER_JOIN, false);

		assertEquals(List.of(condition), join.getCondition().getAllConditions());
		assertEquals("orders_to_customers", join.getName());
		assertEquals("orders_to_customers", join.getRelationName());
		assertEquals("orders_to_customers", join.getAlias(), "the alias defaults to the relation name");
		assertSame(orders, join.getPrimaryTable());
		assertSame(customers, join.getForeignTable());
		assertEquals(LEFT_OUTER_JOIN, join.getJoinType());
		assertFalse(join.hasInnerJoin());
		assertFalse(join.isPermanent());
	}

	@Test
	void anAndConditionOfCompareConditionsIsUsedAsIs()
	{
		AndCondition and = new AndCondition();
		and.addCondition(onCustomer());

		QueryJoin join = new QueryJoin("j", orders, customers, and, INNER_JOIN, true, "alias");

		assertSame(and, join.getCondition());
		assertEquals("alias", join.getName(), "the alias wins over the relation name");
		assertEquals("j", join.getRelationName());
		assertTrue(join.hasInnerJoin());
		assertTrue(join.isPermanent());
	}

	@Test
	void otherConditionsAreRejected()
	{
		OrCondition or = new OrCondition();
		or.addCondition(onCustomer());
		assertThrows(IllegalArgumentException.class, () -> new QueryJoin("j", orders, customers, or, INNER_JOIN, false));

		AndCondition andWithOr = new AndCondition();
		andWithOr.addCondition(or);
		assertThrows(IllegalArgumentException.class, () -> new QueryJoin("j", orders, customers, andWithOr, INNER_JOIN, false));
	}

	@Test
	void joinTypeCommentAndOriginCanBeChanged()
	{
		QueryJoin join = new QueryJoin("j", orders, customers, onCustomer(), INNER_JOIN, false);
		Object origin = new Object();

		join.setJoinType(FULL_JOIN);
		join.setComment("my comment");
		join.setOrigin(origin);

		assertEquals(FULL_JOIN, join.getJoinType());
		assertEquals("my comment", join.getComment());
		assertSame(origin, join.getOrigin());
	}

	@Test
	void invertSwapsTheTablesTheColumnsAndTheOuterJoinDirection()
	{
		QueryJoin join = new QueryJoin("orders_to_customers", orders, customers, onCustomer(), LEFT_OUTER_JOIN, false);

		join.invert("customers_to_orders");

		assertSame(customers, join.getPrimaryTable());
		assertSame(orders, join.getForeignTable());
		assertEquals(RIGHT_OUTER_JOIN, join.getJoinType());
		assertEquals("customers_to_orders", join.getName());
		assertNull(join.getRelationName(), "an inverted join is no longer the relation");

		CompareCondition swapped = assertInstanceOf(CompareCondition.class, join.getCondition().getAllConditions().get(0));
		assertSame(customerId, swapped.getOperand1());
		assertSame(orderCustomerId, swapped.getOperand2());
	}

	@Test
	void invertTurnsARightOuterJoinIntoALeftOuterJoinAndKeepsOtherTypes()
	{
		QueryJoin right = new QueryJoin("j", orders, customers, onCustomer(), RIGHT_OUTER_JOIN, false);
		right.invert("x");
		assertEquals(LEFT_OUTER_JOIN, right.getJoinType());

		QueryJoin inner = new QueryJoin("j", orders, customers, onCustomer(), INNER_JOIN, false);
		inner.invert("x");
		assertEquals(INNER_JOIN, inner.getJoinType());
	}

	@Test
	void equalsAndHashCode()
	{
		QueryJoin a = new QueryJoin("j", orders, customers, onCustomer(), INNER_JOIN, false);
		QueryJoin b = new QueryJoin("j", orders, customers, onCustomer(), INNER_JOIN, false);

		assertEquals(a, b);
		assertEquals(a.hashCode(), b.hashCode());
		assertEquals(a, a);
		assertNotEquals(a, null);
		assertNotEquals(a, "j");
		assertNotEquals(a, new QueryJoin("other", orders, customers, onCustomer(), INNER_JOIN, false));
		assertNotEquals(a, new QueryJoin("j", orders, customers, onCustomer(), LEFT_OUTER_JOIN, false));
		assertNotEquals(a, new QueryJoin("j", orders, customers, onCustomer(), INNER_JOIN, true));
		assertNotEquals(a, new QueryJoin("j", orders, customers, onCustomer(), INNER_JOIN, false, "alias"));

		QueryJoin commented = new QueryJoin("j", orders, customers, onCustomer(), INNER_JOIN, false);
		commented.setComment("c");
		assertNotEquals(a, commented);
		assertNotEquals(commented, a);
	}

	@Test
	void toStringDescribesTheJoin()
	{
		QueryJoin join = new QueryJoin("rel", orders, customers, onCustomer(), LEFT_OUTER_JOIN, true, "alias");
		join.setComment("note");

		String text = join.toString();

		assertTrue(text.startsWith("LEFT OUTER JOIN alias (rel)! /* note */ FROM "), text);
		assertTrue(text.contains(" TO "), text);
		assertTrue(text.contains(" ON "), text);

		assertTrue(new QueryJoin("rel", orders, customers, onCustomer(), INNER_JOIN, false).toString().startsWith("INNER JOIN rel FROM "));
	}

	@Test
	void serializationRoundTrip()
	{
		QueryJoin join = new QueryJoin("rel", orders, customers, onCustomer(), LEFT_OUTER_JOIN, true, "alias");
		join.setComment("note");

		QueryJoin copy = new QueryJoin((com.servoy.j2db.util.serialize.ReplacedObject)join.writeReplace());

		assertEquals(join, copy);
		assertTrue(copy.isPermanent(), "the permanent flag travels in the join type");
		assertEquals(LEFT_OUTER_JOIN, copy.getJoinType());
		assertEquals("note", copy.getComment());
		assertEquals("alias", copy.getAlias());
	}
}
