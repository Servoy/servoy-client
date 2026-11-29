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

import static com.servoy.base.query.IQueryConstants.INNER_JOIN;
import static com.servoy.base.query.IQueryConstants.LEFT_OUTER_JOIN;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.util.serialize.ReplacedObject;

/**
 * Tests for {@link QuerySelect}.
 */
@SuppressWarnings("nls")
class QuerySelectTest
{
	private final QueryTable orders = new QueryTable("orders", "db:/s/orders", null, null);
	private final QueryTable customers = new QueryTable("customers", "db:/s/customers", null, null);
	private final QueryColumn orderId = new QueryColumn(orders, "id", Types.INTEGER, 0, 0, null, 0);
	private final QueryColumn amount = new QueryColumn(orders, "amount", Types.NUMERIC, 10, 2, null, 0);
	private final QueryColumn orderCustomerId = new QueryColumn(orders, "customerid");
	private final QueryColumn customerId = new QueryColumn(customers, "id");
	private final QueryColumn customerName = new QueryColumn(customers, "name");

	private final CompareCondition idIs1 = new CompareCondition(IBaseSQLCondition.EQUALS_OPERATOR, orderId, 1);
	private final CompareCondition idIs2 = new CompareCondition(IBaseSQLCondition.EQUALS_OPERATOR, orderId, 2);

	private QueryJoin customerJoin(int joinType, boolean permanent)
	{
		return new QueryJoin("orders_to_customers", orders, customers,
			new CompareCondition(IBaseSQLCondition.EQUALS_OPERATOR, orderCustomerId, customerId), joinType, permanent);
	}

	// ---------------------------------------------------------------- columns

	@Test
	void columnsCanBeAddedFoundAndRemoved()
	{
		QuerySelect select = new QuerySelect(orders);
		assertNull(select.getColumns());

		select.addColumn(orderId);
		select.addColumn(amount.asAlias("total"));
		select.addColumn(null);

		assertEquals(2, select.getColumns().size());
		assertArrayEquals(new String[] { "id", "total" }, select.getColumnNames());
		assertSame(orderId, select.getColumn("id"));
		assertEquals("total", select.getColumn("total").getAlias());
		assertNull(select.getColumn("unknown"));

		select.removeColumn(orderId);
		select.removeColumn(null);
		assertEquals(1, select.getColumns().size());
		select.removeColumn(select.getColumn("total"));
		assertNull(select.getColumns(), "removing the last column clears the list");
	}

	@Test
	void setColumnsValidatesTheElements()
	{
		QuerySelect select = new QuerySelect(orders);

		select.setColumns(new ArrayList<>(List.of(orderId)));
		assertEquals(List.of(orderId), select.getColumns());

		select.setColumns(new ArrayList<>());
		assertNull(select.getColumns(), "an empty list is stored as null");

		@SuppressWarnings({ "rawtypes", "unchecked" })
		ArrayList raw = new ArrayList();
		raw.add("not a column");
		assertThrows(IllegalArgumentException.class, () -> select.setColumns(raw));
	}

	@Test
	void columnsClonesAreDeep()
	{
		QuerySelect select = new QuerySelect(orders);
		select.addColumn(orderId);

		ArrayList<IQuerySelectValue> clone = select.getColumnsClone();

		assertEquals(select.getColumns(), clone);
		assertNotSame(select.getColumns(), clone);
	}

	// ---------------------------------------------------------------- conditions

	@Test
	void namedConditions()
	{
		QuerySelect select = new QuerySelect(orders);

		select.setCondition("filter", idIs1);
		select.addCondition("filter", idIs2);

		assertEquals(List.of(idIs1, idIs2), select.getConditions("filter"));
		assertInstanceOf(AndCondition.class, select.getCondition("filter"));
		assertArrayEquals(new String[] { "filter" }, select.getConditionNames());
		assertEquals(select.getCondition("filter"), select.getConditionClone("filter"));
		assertTrue(select.hasAnyCondition());

		select.clearCondition("filter");
		assertNull(select.getConditions("filter"));
		assertFalse(select.hasAnyCondition());
	}

	@Test
	void getWhereCombinesAllConditions()
	{
		QuerySelect select = new QuerySelect(orders);
		assertNull(select.getWhere());

		select.setCondition("a", idIs1);
		select.setCondition("b", idIs2);

		AndCondition where = select.getWhere();
		assertEquals(2, where.getAllConditions().size());
		assertEquals(where, select.getWhereClone());

		select.clearCondition();
		assertNull(select.getWhere());
	}

	@Test
	void addConditionOrWithoutAnExistingConditionSetsIt()
	{
		QuerySelect select = new QuerySelect(orders);

		select.addConditionOr("x", idIs1);
		select.addConditionOr("x", null);

		assertEquals(List.of(idIs1), select.getConditions("x"));
	}

	@Test
	void addConditionOrCombinesWithTheExistingCondition()
	{
		QuerySelect select = new QuerySelect(orders);
		select.setCondition("x", idIs1);

		select.addConditionOr("x", idIs2);

		OrCondition or = assertInstanceOf(OrCondition.class, select.getCondition("x"));
		assertEquals(2, or.getAllConditions().size());
	}

	@Test
	void addConditionOrAddsToAnExistingOr()
	{
		QuerySelect select = new QuerySelect(orders);
		select.setCondition("x", idIs1);
		select.addConditionOr("x", idIs2);

		CompareCondition idIs3 = new CompareCondition(IBaseSQLCondition.EQUALS_OPERATOR, orderId, 3);
		select.addConditionOr("x", idIs3);

		OrCondition or = assertInstanceOf(OrCondition.class, select.getCondition("x"));
		assertEquals(3, or.getAllConditions().size());
	}

	@Test
	void addConditionOrReplacesAFalseCondition()
	{
		QuerySelect select = new QuerySelect(orders);
		select.setCondition("x", BooleanCondition.FALSE_CONDITION);

		select.addConditionOr("x", idIs1);

		assertEquals(List.of(idIs1), select.getConditions("x"), "c OR FALSE is c");
	}

	@Test
	void having()
	{
		QuerySelect select = new QuerySelect(orders);
		assertNull(select.getHaving());

		select.addHaving(idIs1);
		assertEquals(List.of(idIs1), select.getHaving().getAllConditions(), "a single condition is wrapped in an AND");
		assertTrue(select.hasAnyCondition());

		select.addHaving(idIs2);
		assertEquals(2, select.getHaving().getAllConditions().size());
		assertEquals(select.getHaving(), select.getHavingClone());

		AndCondition and = new AndCondition();
		and.addCondition(idIs1);
		select.setHaving(and);
		assertSame(and, select.getHaving(), "an AND condition is used as is");

		select.clearHaving();
		assertNull(select.getHaving());
	}

	// ---------------------------------------------------------------- joins

	@Test
	void joinsCanBeAddedFoundAndRemoved()
	{
		QuerySelect select = new QuerySelect(orders);
		QueryJoin join = customerJoin(LEFT_OUTER_JOIN, false);

		select.addJoin(join);
		select.addJoin(null);

		assertEquals(List.of(join), select.getJoins());
		assertTrue(select.hasAnyCondition(), "a join counts as a condition");
		assertSame(join, select.getJoin(orders, "orders_to_customers"));
		assertNull(select.getJoin(customers, "orders_to_customers"), "the primary table must be the same instance");
		assertNull(select.getJoin(orders, "other"));
		assertEquals(select.getJoins(), select.getJoinsClone());

		select.removeJoin(join);
		assertNull(select.getJoins(), "removing the last join clears the list");
	}

	@Test
	void setAndClearJoins()
	{
		QuerySelect select = new QuerySelect(orders);
		QueryJoin join = customerJoin(INNER_JOIN, false);

		select.setJoins(new ArrayList<>(List.of(join)));
		assertEquals(List.of(join), select.getJoins());

		select.setJoins(new ArrayList<>());
		assertNull(select.getJoins());

		select.addJoin(join);
		select.clearJoins();
		assertNull(select.getJoins());

		@SuppressWarnings({ "rawtypes", "unchecked" })
		ArrayList raw = new ArrayList();
		raw.add("not a join");
		assertThrows(IllegalArgumentException.class, () -> select.setJoins(raw));
	}

	@Test
	void removeJoinsWithOrigin()
	{
		QuerySelect select = new QuerySelect(orders);
		Object origin = new Object();
		QueryJoin fromOrigin = customerJoin(LEFT_OUTER_JOIN, false);
		fromOrigin.setOrigin(origin);
		QueryJoin other = new QueryJoin("other", orders, customers, new CompareCondition(IBaseSQLCondition.EQUALS_OPERATOR, orderId, customerId),
			LEFT_OUTER_JOIN, false);
		select.addJoin(fromOrigin);
		select.addJoin(other);

		select.removeJoinsWithOrigin(null);
		assertEquals(2, select.getJoins().size(), "a null origin removes nothing");

		select.removeJoinsWithOrigin(origin);
		assertEquals(List.of(other), select.getJoins());

		other.setOrigin(origin);
		select.removeJoinsWithOrigin(origin);
		assertNull(select.getJoins());
	}

	@Test
	void anUnusedOuterJoinIsRemoved()
	{
		QuerySelect select = new QuerySelect(orders);
		select.addColumn(orderId);
		select.addJoin(customerJoin(LEFT_OUTER_JOIN, false));

		select.removeUnusedJoins(true, true);

		assertNull(select.getJoins(), "nothing refers to the customers table outside the join");
	}

	@Test
	void aJoinWhoseTableIsUsedIsKept()
	{
		QuerySelect select = new QuerySelect(orders);
		select.addColumn(customerName);
		QueryJoin join = customerJoin(LEFT_OUTER_JOIN, false);
		select.addJoin(join);

		assertTrue(select.isJoinTableUsed(join));
		select.removeUnusedJoins(false, false);

		assertEquals(List.of(join), select.getJoins());
	}

	@Test
	void innerAndPermanentJoinsAreKeptWhenAsked()
	{
		QuerySelect inner = new QuerySelect(orders);
		inner.addJoin(customerJoin(INNER_JOIN, false));
		inner.removeUnusedJoins(true, false);
		assertEquals(1, inner.getJoins().size(), "an inner join may influence the result");
		inner.removeUnusedJoins(false, false);
		assertNull(inner.getJoins());

		QuerySelect permanent = new QuerySelect(orders);
		permanent.addJoin(customerJoin(LEFT_OUTER_JOIN, true));
		permanent.removeUnusedJoins(false, true);
		assertEquals(1, permanent.getJoins().size());
	}

	@Test
	void onlyTheUnusedOneOfTwoJoinsIsRemoved()
	{
		QueryTable invoices = new QueryTable("invoices", "db:/s/invoices", null, null);
		QueryJoin unused = new QueryJoin("orders_to_invoices", orders, invoices,
			new CompareCondition(IBaseSQLCondition.EQUALS_OPERATOR, orderId, new QueryColumn(invoices, "orderid")), LEFT_OUTER_JOIN, false);
		QueryJoin used = customerJoin(LEFT_OUTER_JOIN, false);
		QuerySelect select = new QuerySelect(orders);
		select.addColumn(customerName);
		select.addJoin(unused);
		select.addJoin(used);

		select.removeUnusedJoins(false, false);

		assertEquals(List.of(used), select.getJoins());
	}

	// ---------------------------------------------------------------- sorts and group by

	@Test
	void sortsAreDeduplicated()
	{
		QuerySelect select = new QuerySelect(orders);
		QuerySort byId = new QuerySort(orderId, true, SortOptions.NONE);

		select.addSort(byId);
		select.addSort(byId);
		select.addSort(null);

		assertEquals(List.of(byId), select.getSorts());
		assertEquals(select.getSorts(), select.getSortsClone());

		select.clearSorts();
		assertNull(select.getSorts());
	}

	@Test
	void setSortsValidatesTheElements()
	{
		QuerySelect select = new QuerySelect(orders);
		QuerySort byId = new QuerySort(orderId, false, SortOptions.NONE);

		select.setSorts(new ArrayList<>(List.of(byId)));
		assertEquals(List.of(byId), select.getSorts());

		select.setSorts(null);
		assertNull(select.getSorts());

		@SuppressWarnings({ "rawtypes", "unchecked" })
		ArrayList raw = new ArrayList();
		raw.add("not a sort");
		assertThrows(IllegalArgumentException.class, () -> select.setSorts(raw));
		assertNull(select.getSorts(), "a failed set leaves no sorts");
	}

	@Test
	void groupBy()
	{
		QuerySelect select = new QuerySelect(orders);

		select.addGroupBy(orderId);
		select.addGroupBy(null);
		assertEquals(List.of(orderId), select.getGroupBy());
		assertEquals(select.getGroupBy(), select.getGroupByClone());

		select.setGroupBy(new ArrayList<>(List.of(amount)));
		assertEquals(List.of(amount), select.getGroupBy());

		select.setGroupBy(new ArrayList<>());
		assertNull(select.getGroupBy());

		assertThrows(IllegalArgumentException.class,
			() -> select.setGroupBy(new ArrayList<>(List.of(new QueryColumnValue(Integer.valueOf(1), null)))), "only columns can be grouped on");

		select.addGroupBy(orderId);
		select.clearGroupBy();
		assertNull(select.getGroupBy());
	}

	// ---------------------------------------------------------------- flags

	@Test
	void distinctPlainPkAndUnique()
	{
		QuerySelect select = new QuerySelect(orders);
		assertFalse(select.isUnique());
		assertTrue(select.supportsLimit());

		select.setPlainPKSelect(true);
		assertTrue(select.isUnique(), "a plain pk select without joins is unique");

		select.addJoin(customerJoin(LEFT_OUTER_JOIN, false));
		assertFalse(select.isUnique(), "joins can duplicate rows");

		select.setDistinct(true);
		assertTrue(select.isDistinct());
		assertTrue(select.isUnique());
	}

	@Test
	void lockMode()
	{
		QuerySelect select = new QuerySelect(orders);
		assertEquals(ISQLSelect.LOCK_MODE_NONE, select.getLockMode());
		assertEquals("NONE", select.getLockModeString());

		select.setLockMode(ISQLSelect.LOCK_MODE_LOCK_BLOCK);
		assertEquals("BLOCK", select.getLockModeString());

		select.setLockMode(ISQLSelect.LOCK_MODE_LOCK_NOWAIT);
		assertEquals("NOWAIT", select.getLockModeString());

		select.setLockMode(99);
		assertEquals("!UKNOWN!", select.getLockModeString());
	}

	@Test
	void setTable()
	{
		QuerySelect select = new QuerySelect(orders);

		select.setTable(customers);

		assertSame(customers, select.getTable());
	}

	// ---------------------------------------------------------------- derived queries

	@Test
	void selectCountDropsTheSortsAndUnusedJoins()
	{
		QuerySelect select = new QuerySelect(orders);
		select.addColumn(orderId);
		select.addSort(new QuerySort(orderId, true, SortOptions.NONE));
		select.addJoin(customerJoin(LEFT_OUTER_JOIN, false));

		QuerySelectCountFrom count = assertInstanceOf(QuerySelectCountFrom.class, select.getSelectCount("cnt", true));

		QuerySelect counted = assertInstanceOf(QuerySelect.class, count.getSelect());
		assertNull(counted.getSorts());
		assertNull(counted.getJoins());
		assertFalse(count.isDistinctCount(), "without joins a distinct count is not needed");
		assertEquals("cnt", count.getName());
		assertEquals(1, select.getSorts().size(), "the original query is not changed");
		assertEquals(1, select.getJoins().size());
	}

	@Test
	void selectCountIsDistinctWhenJoinsRemain()
	{
		QuerySelect select = new QuerySelect(orders);
		select.addJoin(customerJoin(INNER_JOIN, false));

		QuerySelectCountFrom count = (QuerySelectCountFrom)select.getSelectCount("cnt", true);
		assertTrue(count.isDistinctCount());

		QuerySelectCountFrom notAsked = (QuerySelectCountFrom)select.getSelectCount("cnt", false);
		assertFalse(notAsked.isDistinctCount());
	}

	@Test
	void realColumnOfARegularColumnIsTheColumnItself()
	{
		QuerySelect select = new QuerySelect(orders);

		assertEquals(Optional.of(orderId), select.getRealColumn(orderId));
		assertEquals(Optional.empty(), select.getRealColumn(null));
		assertEquals(Optional.empty(), select.getRealColumn(new QueryColumnValue(Integer.valueOf(1), "one")));
	}

	@Test
	void realColumnIsFoundThroughADerivedTable()
	{
		QuerySelect subSelect = new QuerySelect(orders);
		subSelect.addColumn(amount.asAlias("amt"));
		DerivedTable derived = new DerivedTable(subSelect, "sub");
		QueryColumn derivedAmount = new QueryColumn(derived.getTable(), "amt");

		QuerySelect select = new QuerySelect(orders);
		select.addJoin(new QueryJoin(null, orders, derived, new CompareCondition(IBaseSQLCondition.EQUALS_OPERATOR, orderId, derivedAmount),
			INNER_JOIN, true, "myjoin"));

		Optional<QueryColumn> real = select.getRealColumn(derivedAmount);

		assertTrue(real.isPresent());
		assertEquals("amount", real.get().getName());
		assertSame(orders, real.get().getTable());

		assertEquals(Optional.empty(), select.getRealColumn(new QueryColumn(derived.getTable(), "unknown")));
	}

	// ---------------------------------------------------------------- equals, toString, serialization

	private QuerySelect fullSelect()
	{
		QuerySelect select = new QuerySelect(orders);
		select.addColumn(orderId);
		select.setCondition("filter", idIs1);
		select.addHaving(idIs2);
		select.addJoin(customerJoin(LEFT_OUTER_JOIN, false));
		select.addSort(new QuerySort(orderId, true, SortOptions.NONE));
		select.addGroupBy(orderId);
		return select;
	}

	@Test
	void equalsAndHashCode()
	{
		QuerySelect a = fullSelect();
		QuerySelect b = fullSelect();

		assertEquals(a, b);
		assertEquals(a.hashCode(), b.hashCode());
		assertEquals(a, a);
		assertNotEquals(a, null);
		assertNotEquals(a, "x");

		QuerySelect other = fullSelect();
		other.setDistinct(true);
		assertNotEquals(a, other);

		other = fullSelect();
		other.setPlainPKSelect(true);
		assertNotEquals(a, other);

		other = fullSelect();
		other.setLockMode(ISQLSelect.LOCK_MODE_LOCK_BLOCK);
		assertNotEquals(a, other);

		other = fullSelect();
		other.addColumn(amount);
		assertNotEquals(a, other);

		other = fullSelect();
		other.clearCondition();
		assertNotEquals(a, other);

		other = fullSelect();
		other.clearHaving();
		assertNotEquals(a, other);
		assertNotEquals(other, a);

		other = fullSelect();
		other.clearJoins();
		assertNotEquals(a, other);
		assertNotEquals(other, a);

		other = fullSelect();
		other.clearSorts();
		assertNotEquals(a, other);
		assertNotEquals(other, a);

		other = fullSelect();
		other.clearGroupBy();
		assertNotEquals(a, other);
		assertNotEquals(other, a);

		other = fullSelect();
		other.setColumns(null);
		assertNotEquals(other, a);

		other = fullSelect();
		other.setTable(customers);
		assertNotEquals(a, other);

		other = fullSelect();
		other.setTable(null);
		assertNotEquals(other, a);
	}

	@Test
	void toStringDescribesTheQuery()
	{
		QuerySelect select = fullSelect();
		select.setDistinct(true);
		select.setLockMode(ISQLSelect.LOCK_MODE_LOCK_NOWAIT);
		select.setComment("note");
		select.addSort(new QuerySort(amount, false, SortOptions.NONE));
		select.addGroupBy(amount);

		String text = select.toString();

		assertTrue(text.startsWith("/* note */ SELECT DISTINCT id FROM " + orders), text);
		assertTrue(text.contains(" WHERE "), text);
		assertTrue(text.contains(" HAVING "), text);
		assertTrue(text.contains(" LEFT OUTER JOIN "), text);
		assertTrue(text.contains(" ORDER BY id ASC,amount DESC"), text);
		assertTrue(text.contains(" GROUP BY "), text);
		assertTrue(text.endsWith(" * LOCK NOWAIT *"), text);

		assertEquals("SELECT FROM " + orders, new QuerySelect(orders).toString());
	}

	@Test
	void serializationRoundTrip()
	{
		QuerySelect original = fullSelect();
		original.setComment("note");

		QuerySelect copy = new QuerySelect((ReplacedObject)original.writeReplace());

		assertEquals(original, copy);
		assertEquals("note", copy.getComment());
	}

	@Test
	void serializationKeepsTheFlagsOfADistinctQuery()
	{
		// regression: operator precedence made a distinct query serialize as just 1, dropping plain pk and lock mode
		QuerySelect original = new QuerySelect(orders);
		original.setDistinct(true);
		original.setPlainPKSelect(true);
		original.setLockMode(ISQLSelect.LOCK_MODE_LOCK_NOWAIT);

		QuerySelect copy = new QuerySelect((ReplacedObject)original.writeReplace());

		assertTrue(copy.isDistinct());
		assertEquals(ISQLSelect.LOCK_MODE_LOCK_NOWAIT, copy.getLockMode());
		assertEquals(original, copy, "plain pk select is kept too");
	}

	@Test
	void serializationKeepsTheFlagsOfANonDistinctQuery()
	{
		QuerySelect original = new QuerySelect(orders);
		original.setPlainPKSelect(true);
		original.setLockMode(ISQLSelect.LOCK_MODE_LOCK_BLOCK);

		QuerySelect copy = new QuerySelect((ReplacedObject)original.writeReplace());

		assertFalse(copy.isDistinct());
		assertEquals(ISQLSelect.LOCK_MODE_LOCK_BLOCK, copy.getLockMode());
		assertEquals(original, copy);
	}

	@Test
	void theOldMapFormatForConditionAndHavingCanStillBeRead()
	{
		AndCondition filter = new AndCondition();
		filter.addCondition(idIs1);
		Map<String, AndCondition> conditions = new HashMap<>();
		conditions.put("filter", filter);
		AndCondition havingCondition = new AndCondition();
		havingCondition.addCondition(idIs2);
		Map<String, AndCondition> having = new HashMap<>();
		having.put(null, havingCondition);

		QuerySelect select = new QuerySelect(new ReplacedObject(AbstractBaseQuery.QUERY_SERIALIZE_DOMAIN, QuerySelect.class,
			new Object[] { orders, null, Byte.valueOf((byte)(1 + 2 + 4 * ISQLSelect.LOCK_MODE_LOCK_NOWAIT)), conditions, having, null, null, null }));

		assertEquals(List.of(filter), select.getConditions("filter"));
		assertSame(havingCondition, select.getHaving());
		assertTrue(select.isDistinct());
		assertEquals(ISQLSelect.LOCK_MODE_LOCK_NOWAIT, select.getLockMode());
		assertNull(select.getComment(), "the comment is optional in the old format");
	}

	@Test
	void aNullConditionInTheSerializedFormBecomesAnEmptyCondition()
	{
		QuerySelect select = new QuerySelect(new ReplacedObject(AbstractBaseQuery.QUERY_SERIALIZE_DOMAIN, QuerySelect.class,
			new Object[] { orders, null, Byte.valueOf((byte)0), null, null, null, null, null }));

		assertTrue(select.getCondition().isEmpty());
		assertNull(select.getHaving());
	}
}
