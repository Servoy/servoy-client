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

package com.servoy.j2db.query;

import static org.hamcrest.CoreMatchers.sameInstance;
import static org.hamcrest.MatcherAssert.assertThat;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import com.servoy.base.query.BaseAbstractBaseQuery;
import com.servoy.base.query.BaseQueryTable;

/**
 * @author rgansevles
 */
public class AbstractBaseQueryTest
{
	private final BaseQueryTable table = new BaseQueryTable("tbl", "ds", null, null);
	private final BaseQueryTable tableEqual = new BaseQueryTable("tbl", "ds", null, null);
	private final BaseQueryTable anotherTable = new BaseQueryTable("anothertbl", "ds", null, null);

	@Test
	public void testRelinkTableStatic()
	{
		// replace table1 with anotherTable on table
		assertThat(AbstractBaseQuery.relinkTable(table, anotherTable, table), sameInstance(anotherTable));
		// same table (equals) but another instance, do not replace
		assertThat(AbstractBaseQuery.relinkTable(tableEqual, anotherTable, table), sameInstance(table));
	}

	@Test
	public void testRelinkTableQuerySameInstance()
	{
		QuerySelect query = new QuerySelect(table);
		query.relinkTable(table, anotherTable);

		// replace table1 with anotherTable on table1
		assertThat(query.getTable(), sameInstance(anotherTable));
	}

	@Test
	public void testRelinkTableQueryAnotherInstanceEqualTable()
	{
		QuerySelect query = new QuerySelect(table);
		query.relinkTable(tableEqual, anotherTable);

		// same table (equals) but another instance, do not replace
		assertThat(query.getTable(), sameInstance(table));
	}

	@Test
	public void testArrayEquals()
	{
		assertTrue(BaseAbstractBaseQuery.arrayEquals(null, null));
		assertFalse(BaseAbstractBaseQuery.arrayEquals("Hello world", null));
		assertFalse(BaseAbstractBaseQuery.arrayEquals(null, "Hello world"));
		assertFalse(BaseAbstractBaseQuery.arrayEquals("Hello world", "Goodbye world"));
		assertTrue(BaseAbstractBaseQuery.arrayEquals("Hello world", "Hello world"));
		assertTrue(BaseAbstractBaseQuery.arrayEquals("   Hello world   ".trim(), "Hello world")); // not same object

		assertTrue(BaseAbstractBaseQuery.arrayEquals(array(), array()));
		assertFalse(BaseAbstractBaseQuery.arrayEquals(null, array()));
		assertFalse(BaseAbstractBaseQuery.arrayEquals(array(), null));
		assertTrue(BaseAbstractBaseQuery.arrayEquals(array("one"), array("one")));
		assertTrue(BaseAbstractBaseQuery.arrayEquals(array("one"), array("one   ".trim())));
		assertFalse(BaseAbstractBaseQuery.arrayEquals(array("one"), array("one", "two")));
		assertFalse(BaseAbstractBaseQuery.arrayEquals(array("one", "two"), array("one")));

		assertTrue(BaseAbstractBaseQuery.arrayEquals(new Object[] { new Object[] { } }, new Object[] { new Object[] { } }));
		assertFalse(BaseAbstractBaseQuery.arrayEquals(new Object[] { new Object[] { } }, new Object[] { }));
		assertFalse(BaseAbstractBaseQuery.arrayEquals(new Object[] { }, new Object[] { new Object[] { } }));

		assertTrue(BaseAbstractBaseQuery.arrayEquals(array("one", array("two", "three")), array("one", array("two", "three"))));
		assertFalse(BaseAbstractBaseQuery.arrayEquals(array("one", array("two", "three")), array("one")));
		assertFalse(BaseAbstractBaseQuery.arrayEquals(array("one", array("two", "three")), array("one")));

		assertTrue(BaseAbstractBaseQuery.arrayEquals(array("one", array("two", array("three"))), array("one", array("two", array("three")))));
		assertFalse(BaseAbstractBaseQuery.arrayEquals(array("one", array("two", array("three", "four"))), array("one", array("two", array("three")))));
		assertFalse(BaseAbstractBaseQuery.arrayEquals(array("one", array("two", array("three"))), array("one", array("two", array("three", "four")))));
	}

	private static Object[] array(Object... array)
	{
		return array;
	}

}
