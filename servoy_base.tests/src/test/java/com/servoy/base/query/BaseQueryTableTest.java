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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link BaseQueryTable}.
 */
@SuppressWarnings("nls")
class BaseQueryTableTest
{
	@Test
	void constructorWithoutAliasGeneratesOne()
	{
		BaseQueryTable table = new BaseQueryTable("orders", "db:/example/orders", "cat", "schema");

		assertEquals("orders", table.getName());
		assertEquals("db:/example/orders", table.getDataSource());
		assertEquals("cat", table.getCatalogName());
		assertEquals("schema", table.getSchemaName());
		assertNotNull(table.getAlias());
		assertTrue(table.getAlias().startsWith("orders"), table.getAlias());
		assertTrue(table.isAliasGenerated());
		assertTrue(table.needsQuoting(), "quoting is the default");
		assertTrue(table.isComplete());
	}

	@Test
	void constructorWithAliasKeepsIt()
	{
		BaseQueryTable table = new BaseQueryTable("orders", null, null, null, "o", false);

		assertEquals("o", table.getAlias());
		assertFalse(table.isAliasGenerated());
		assertFalse(table.needsQuoting());
	}

	@Test
	void otherConvenienceConstructors()
	{
		assertFalse(new BaseQueryTable("t", null, null, null, false).needsQuoting());
		BaseQueryTable aliased = new BaseQueryTable("t", null, null, null, "x");
		assertEquals("x", aliased.getAlias());
		assertTrue(aliased.needsQuoting());
	}

	@Test
	void getAliasFrozenStopsTheAliasFromBeingTreatedAsGenerated()
	{
		BaseQueryTable table = new BaseQueryTable("orders", null, null, null);
		String alias = table.getAlias();

		assertEquals(alias, table.getAliasFrozen());
		assertFalse(table.isAliasGenerated());
	}

	@Test
	void tablesWithGeneratedAliasesAreEqualWhenTheRestMatches()
	{
		// two generated aliases differ, but are ignored in equals when both are generated
		BaseQueryTable a = new BaseQueryTable("orders", "db:/s/orders", "c", "s");
		BaseQueryTable b = new BaseQueryTable("orders", "db:/s/orders", "c", "s");

		assertNotEquals(a.getAlias(), b.getAlias());
		assertEquals(a, b);
	}

	@Test
	void anExplicitAliasTakesPartInEquals()
	{
		BaseQueryTable a = new BaseQueryTable("orders", null, null, null, "o1");
		BaseQueryTable b = new BaseQueryTable("orders", null, null, null, "o2");
		BaseQueryTable c = new BaseQueryTable("orders", null, null, null, "o1");

		assertNotEquals(a, b);
		assertEquals(a, c);
		assertEquals(a.hashCode(), c.hashCode());
	}

	@Test
	void equalsComparesEveryField()
	{
		BaseQueryTable base = new BaseQueryTable("t", "ds", "c", "s", "a");

		assertEquals(base, base);
		assertNotEquals(base, null);
		assertNotEquals(base, "t");
		assertNotEquals(base, new BaseQueryTable("other", "ds", "c", "s", "a"));
		assertNotEquals(base, new BaseQueryTable("t", "other", "c", "s", "a"));
		assertNotEquals(base, new BaseQueryTable("t", "ds", "other", "s", "a"));
		assertNotEquals(base, new BaseQueryTable("t", "ds", "c", "other", "a"));
		assertNotEquals(base, new BaseQueryTable("t", null, "c", "s", "a"));
		assertNotEquals(new BaseQueryTable("t", null, "c", "s", "a"), base);
		assertNotEquals(new BaseQueryTable(null, "ds", null, null, "a"), base);
		assertEquals(new BaseQueryTable(null, null, null, null, "a"), new BaseQueryTable(null, null, null, null, "a"));
	}

	@Test
	void toStringPrefersTheDataSource()
	{
		assertEquals("<db:/s/orders>", new BaseQueryTable("orders", "db:/s/orders", null, null).toString());
		assertEquals("orders", new BaseQueryTable("orders", null, null, null).toString());
	}
}
