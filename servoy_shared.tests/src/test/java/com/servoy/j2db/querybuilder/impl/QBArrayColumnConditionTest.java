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
package com.servoy.j2db.querybuilder.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Types;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.query.AbstractBaseQuery;
import com.servoy.j2db.query.ArrayContainsCondition;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.query.ISQLCondition;
import com.servoy.j2db.query.QueryColumn;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.query.QueryTable;

/**
 * Unit tests for the array-column conditions {@link QBColumnImpl#contains(Object)} and
 * {@link QBColumnImpl#containsAll(Object[])} (SVY-21478). These are model-level tests that do not touch a database:
 * they verify that the produced {@link QBCondition} wraps the expected {@link ArrayContainsCondition}. The actual
 * sql rendering (dialect-specific, see {@code com.servoy.j2db.dialect.extensions.DialectExtensionArrayContains}) is
 * covered by {@code HibernateIT} against real Postgres/HSQLDB databases, since it requires a live Hibernate
 * SessionFactory/dialect.
 *
 * @author gboros
 */
public class QBArrayColumnConditionTest
{
	private static final String DATASOURCE = "db:/example_data/orders";

	/**
	 * Build a QBSelect whose single query column is an integer-array column named 'tags'.
	 */
	private static QBColumnImpl createArrayColumn()
	{
		QueryTable queryTable = new QueryTable("orders", DATASOURCE, null, null);
		// an array column: sql type ARRAY with a non-zero subtype (the element type, here INTEGER)
		ColumnType arrayType = ColumnType.getInstance(Types.ARRAY, 0, 0, Types.INTEGER);
		QueryColumn arrayColumn = new QueryColumn(queryTable, "tags", arrayType, null, 0);

		QuerySelect querySelect = new QuerySelect(queryTable);
		querySelect.addColumn(arrayColumn);

		QBSelect root = new QBSelect(null, null, null, null, DATASOURCE, null, querySelect);
		return new QBColumnImpl(root, root, arrayColumn);
	}

	private static ArrayContainsCondition asArrayContainsCondition(QBCondition condition)
	{
		return assertInstanceOf(ArrayContainsCondition.class, condition.getQueryCondition());
	}

	@Test
	public void containsBuildsArrayContainsCondition()
	{
		QBColumnImpl column = createArrayColumn();

		ArrayContainsCondition condition = asArrayContainsCondition(column.contains(Integer.valueOf(42)));

		assertFalse(condition.isAll(), "contains() is a single-element condition");
		assertFalse(condition.isNegate());
		assertSame(column.getQuerySelectValue(), condition.getArrayColumn());
		Object argument = condition.getArgument();
		Object argumentValue = argument instanceof com.servoy.j2db.query.QueryColumnValue queryColumnValue ? queryColumnValue.getValue() : argument;
		assertEquals(Integer.valueOf(42), argumentValue);
	}

	@Test
	public void containsAllBuildsArrayContainsAllCondition()
	{
		QBColumnImpl column = createArrayColumn();

		ArrayContainsCondition condition = asArrayContainsCondition(column.containsAll(new Object[] { Integer.valueOf(1), Integer.valueOf(2) }));

		assertTrue(condition.isAll(), "containsAll() is an all-elements condition");
		assertFalse(condition.isNegate());
		assertSame(column.getQuerySelectValue(), condition.getArrayColumn());
	}

	@Test
	public void notContainsNegates()
	{
		QBColumnImpl column = createArrayColumn();

		// query.columns.tags.not.contains(42)
		ArrayContainsCondition condition = asArrayContainsCondition(((QBColumnImpl)column.not()).contains(Integer.valueOf(42)));

		assertTrue(condition.isNegate());
		assertFalse(condition.isAll());
	}

	@Test
	public void containsAndContainsAllAreDistinguishable()
	{
		QBColumnImpl column = createArrayColumn();

		ArrayContainsCondition containsCondition = asArrayContainsCondition(column.contains(Integer.valueOf(1)));
		ArrayContainsCondition containsAllCondition = asArrayContainsCondition(column.containsAll(new Object[] { Integer.valueOf(1) }));

		assertFalse(containsCondition.isAll());
		assertTrue(containsAllCondition.isAll());
	}

	@Test
	public void conditionsAreEqualByValueAndDifferentWhenNegatedOrAll()
	{
		QBColumnImpl column = createArrayColumn();

		ArrayContainsCondition contains = asArrayContainsCondition(column.contains(Integer.valueOf(1)));
		ArrayContainsCondition containsAgain = asArrayContainsCondition(column.contains(Integer.valueOf(1)));
		ArrayContainsCondition containsOther = asArrayContainsCondition(column.contains(Integer.valueOf(2)));
		ArrayContainsCondition containsAll = asArrayContainsCondition(column.containsAll(new Object[] { Integer.valueOf(1) }));

		assertEquals(contains, containsAgain);
		assertEquals(contains.hashCode(), containsAgain.hashCode());
		assertFalse(contains.equals(containsOther));
		assertFalse(contains.equals(containsAll));
		assertFalse(contains.equals(contains.negate()));
		assertEquals(contains, contains.negate().negate());
	}

	/**
	 * query.clone / createCopy: a query with array conditions must survive a deep clone, as a new object tree with
	 * the same content (the array column is a shared reference inside the query that has to stay shared).
	 */
	@Test
	public void queryWithArrayConditionsSurvivesDeepClone()
	{
		QueryTable queryTable = new QueryTable("orders", DATASOURCE, null, null);
		QueryColumn arrayColumn = new QueryColumn(queryTable, "tags", ColumnType.getInstance(Types.ARRAY, 0, 0, Types.INTEGER), null, 0);

		// one condition per query: the order of several named conditions in a cloned query is not guaranteed
		ISQLCondition[] conditions = { new ArrayContainsCondition(arrayColumn, Integer.valueOf(42), false), new ArrayContainsCondition(arrayColumn,
			Integer.valueOf(43), false).negate(), new ArrayContainsCondition(arrayColumn, new Object[] { Integer.valueOf(1), Integer.valueOf(2) }, true) };
		String[] expectedInSql = { "ARRAY_CONTAINS", "!ARRAY_CONTAINS", "ARRAY_INCLUDES" };
		for (int i = 0; i < conditions.length; i++)
		{
			QuerySelect query = new QuerySelect(queryTable);
			query.addColumn(arrayColumn);
			query.addCondition("c", conditions[i]);

			QuerySelect clone = AbstractBaseQuery.deepClone(query);

			assertNotSame(query, clone);
			assertEquals(query.toString(), clone.toString());
			assertTrue(clone.toString().contains(expectedInSql[i]), clone.toString());
			if (i == 2)
			{
				// the elements of containsAll are in the text (not an object identity), so the clone compares equal by content
				assertTrue(clone.toString().contains("[1, 2]") || clone.toString().contains("[1,2]"), clone.toString());
			}
		}

		ArrayContainsCondition condition = new ArrayContainsCondition(arrayColumn, Integer.valueOf(42), false);
		ArrayContainsCondition conditionClone = AbstractBaseQuery.deepClone(condition);
		assertNotSame(condition, conditionClone);
		assertEquals(condition, conditionClone);
	}
}
