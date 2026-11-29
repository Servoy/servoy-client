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
import static com.servoy.base.query.IQueryConstants.RIGHT_OUTER_JOIN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.servoy.base.query.BaseQueryTable;
import com.servoy.base.query.IBaseSQLCondition;

/**
 * Tests for {@link QueryCompositeJoin}, in particular {@link QueryCompositeJoin#flatten(List)} which the query
 * generator uses to turn the joins of a query into one flat list.
 */
@SuppressWarnings("nls")
class QueryCompositeJoinTest
{
	private final QueryTable a = new QueryTable("a", "db:/s/a", null, null);
	private final QueryTable b = new QueryTable("b", "db:/s/b", null, null);
	private final QueryTable c = new QueryTable("c", "db:/s/c", null, null);
	private final QueryTable d = new QueryTable("d", "db:/s/d", null, null);
	private final QueryTable e = new QueryTable("e", "db:/s/e", null, null);

	private QueryJoin join(String name, BaseQueryTable from, BaseQueryTable to, int joinType)
	{
		return new QueryJoin(name, from, to,
			new CompareCondition(IBaseSQLCondition.EQUALS_OPERATOR, new QueryColumn(from, "id"), new QueryColumn(to, from.getName() + "id")), joinType,
			false);
	}

	private QueryJoin join(String name, BaseQueryTable from, BaseQueryTable to)
	{
		return join(name, from, to, INNER_JOIN);
	}

	private static List<String> names(List<ISQLJoin> joins)
	{
		return joins.stream().map(ISQLJoin::getName).toList();
	}

	// ---------------------------------------------------------------- flatten

	@Test
	void flattenWithoutCompositeJoinsReturnsTheSameList()
	{
		List<ISQLJoin> joins = new ArrayList<>(List.of(join("j1", a, b), join("j2", b, c)));

		assertSame(joins, QueryCompositeJoin.flatten(joins), "nothing to flatten: the list itself is returned");
	}

	@Test
	void flattenOfNullIsNull()
	{
		assertNull(QueryCompositeJoin.flatten(null));
	}

	@Test
	void flattenOfASingleCompositeJoinReturnsItsJoins()
	{
		QueryCompositeJoin composite = new QueryCompositeJoin("comp", List.of(join("j2", b, c), join("j3", c, d)));

		assertEquals(List.of("j2", "j3"), names(QueryCompositeJoin.flatten(new ArrayList<>(List.of(composite)))));
	}

	@Test
	void flattenKeepsTheJoinBeforeACompositeJoin()
	{
		// regression: the join right before the composite join was dropped (copy loop stopped at i - 1)
		QueryCompositeJoin composite = new QueryCompositeJoin("comp", List.of(join("j2", b, c), join("j3", c, d)));

		List<ISQLJoin> flattened = QueryCompositeJoin.flatten(new ArrayList<>(List.of(join("j1", a, b), composite)));

		assertEquals(List.of("j1", "j2", "j3"), names(flattened));
	}

	@Test
	void flattenKeepsAllJoinsBeforeACompositeJoin()
	{
		QueryCompositeJoin composite = new QueryCompositeJoin("comp", List.of(join("j3", c, d)));

		List<ISQLJoin> flattened = QueryCompositeJoin.flatten(new ArrayList<>(List.of(join("j1", a, b), join("j2", b, c), composite)));

		assertEquals(List.of("j1", "j2", "j3"), names(flattened));
	}

	@Test
	void flattenKeepsTheJoinsAfterACompositeJoin()
	{
		QueryCompositeJoin composite = new QueryCompositeJoin("comp", List.of(join("j1", a, b), join("j2", b, c)));

		List<ISQLJoin> flattened = QueryCompositeJoin.flatten(new ArrayList<>(List.of(composite, join("j3", c, d), join("j4", d, e))));

		assertEquals(List.of("j1", "j2", "j3", "j4"), names(flattened));
	}

	@Test
	void flattenHandlesJoinsAroundSeveralCompositeJoins()
	{
		QueryCompositeJoin first = new QueryCompositeJoin("first", List.of(join("j2", b, c)));
		QueryCompositeJoin second = new QueryCompositeJoin("second", List.of(join("j4", d, e)));

		List<ISQLJoin> flattened = QueryCompositeJoin.flatten(new ArrayList<>(List.of(join("j1", a, b), first, join("j3", c, d), second)));

		assertEquals(List.of("j1", "j2", "j3", "j4"), names(flattened));
	}

	@Test
	void flattenHandlesNestedCompositeJoins()
	{
		QueryCompositeJoin inner = new QueryCompositeJoin("inner", List.of(join("j2", b, c), join("j3", c, d)));
		QueryCompositeJoin outer = new QueryCompositeJoin("outer", List.of(join("j1", a, b), inner));

		List<ISQLJoin> flattened = QueryCompositeJoin.flatten(new ArrayList<>(List.of(outer, join("j4", d, e))));

		assertEquals(List.of("j1", "j2", "j3", "j4"), names(flattened));
	}

	// ---------------------------------------------------------------- the composite join itself

	@Test
	void anEmptyCompositeJoinHasNoTablesOrCondition()
	{
		QueryCompositeJoin composite = new QueryCompositeJoin("empty");

		assertEquals("empty", composite.getName());
		assertTrue(composite.getJoins().isEmpty());
		assertNull(composite.getPrimaryTable());
		assertNull(composite.getForeignTableReference());
		assertNull(composite.getCondition());
		assertFalse(composite.hasInnerJoin());
		assertFalse(composite.isPermanent());
		assertEquals(INNER_JOIN, composite.getJoinType(), "without table joins the default is an inner join");
		assertTrue(new QueryCompositeJoin("nulls", null).getJoins().isEmpty());
	}

	@Test
	void primaryTableComesFromTheFirstAndForeignTableAndConditionFromTheLastJoin()
	{
		QueryJoin first = join("j1", a, b);
		QueryJoin last = join("j2", b, c);
		QueryCompositeJoin composite = new QueryCompositeJoin("comp", List.of(first, last));

		assertSame(a, composite.getPrimaryTable());
		assertSame(c, composite.getForeignTable());
		assertSame(last.getCondition(), composite.getCondition());
	}

	@Test
	void joinTypeAndInnerJoinFollowTheTableJoins()
	{
		QueryCompositeJoin outer = new QueryCompositeJoin("comp", List.of(join("j1", a, b, LEFT_OUTER_JOIN), join("j2", b, c, LEFT_OUTER_JOIN)));

		assertFalse(outer.hasInnerJoin());
		assertEquals(LEFT_OUTER_JOIN, outer.getJoinType());

		outer.setJoinType(INNER_JOIN);
		assertTrue(outer.hasInnerJoin());
		outer.getJoins().forEach(j -> assertEquals(INNER_JOIN, ((ISQLTableJoin)j).getJoinType()));

		QueryCompositeJoin mixed = new QueryCompositeJoin("mixed", List.of(join("j1", a, b, LEFT_OUTER_JOIN), join("j2", b, c, INNER_JOIN)));
		assertTrue(mixed.hasInnerJoin(), "one inner join makes the composite an inner join");
	}

	@Test
	void permanentWhenAnyJoinIsPermanent()
	{
		QueryJoin permanent = new QueryJoin("p", a, b, new CompareCondition(IBaseSQLCondition.EQUALS_OPERATOR, new QueryColumn(a, "id"),
			new QueryColumn(b, "aid")), INNER_JOIN, true);

		assertTrue(new QueryCompositeJoin("comp", List.of(join("j1", b, c), permanent)).isPermanent());
		assertFalse(new QueryCompositeJoin("comp", List.of(join("j1", a, b))).isPermanent());
	}

	@Test
	void invertReversesTheJoinsAndInvertsEachOfThem()
	{
		QueryCompositeJoin composite = new QueryCompositeJoin("comp", List.of(join("j1", a, b, LEFT_OUTER_JOIN), join("j2", b, c)));

		composite.invert("inverted");

		assertEquals("inverted", composite.getName());
		assertSame(c, composite.getPrimaryTable(), "the last join is now first, from c back to b");
		assertSame(a, composite.getForeignTable());
		assertEquals(RIGHT_OUTER_JOIN, ((ISQLTableJoin)composite.getJoins().get(1)).getJoinType(), "left outer becomes right outer");
	}

	@Test
	void commentIsNotSupportedOnACompositeJoin()
	{
		QueryCompositeJoin composite = new QueryCompositeJoin("comp", List.of(join("j1", a, b)));

		composite.setComment("ignored");

		assertNull(composite.getComment());
	}

	@Test
	void originIsKept()
	{
		QueryCompositeJoin composite = new QueryCompositeJoin("comp");
		Object origin = new Object();

		composite.setOrigin(origin);

		assertSame(origin, composite.getOrigin());
	}

	@Test
	void toStringShowsTheNameAndTheJoins()
	{
		QueryJoin j1 = join("j1", a, b);
		QueryCompositeJoin composite = new QueryCompositeJoin("comp", List.of(j1));

		assertEquals("Joins(comp)[" + j1 + "]", composite.toString());
	}
}
