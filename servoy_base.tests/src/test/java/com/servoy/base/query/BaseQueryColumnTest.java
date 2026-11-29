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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Types;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link BaseQueryColumn}, {@link BaseColumnType} and {@link TypeInfo}.
 */
@SuppressWarnings("nls")
class BaseQueryColumnTest
{
	private final BaseQueryTable table = new BaseQueryTable("orders", "db:/s/orders", null, null, "o");

	@Test
	void gettersReturnTheConstructorValues()
	{
		BaseColumnType type = new BaseColumnType(Types.VARCHAR, 50, 0);
		BaseQueryColumn column = new BaseQueryColumn(table, "name", "n", type, "varchar", 3, true);

		assertTrue(column.isComplete());
		assertEquals("name", column.getName());
		assertEquals("n", column.getAlias());
		assertSame(table, column.getTable());
		assertSame(column, column.getColumn());
		assertSame(type, column.getColumnType());
		assertEquals("varchar", column.getNativeTypename());
		assertEquals(3, column.getFlags());
		assertTrue(column.isIdentity());
		assertEquals(new TypeInfo(type, "varchar"), column.getTypeInfo());
	}

	@Test
	void nullTableOrNameIsRejected()
	{
		BaseColumnType type = new BaseColumnType(Types.INTEGER, 0, 0);
		assertThrows(IllegalArgumentException.class, () -> new BaseQueryColumn(null, "id", type, null, 0, false));
		assertThrows(IllegalArgumentException.class, () -> new BaseQueryColumn(table, null, type, null, 0, false));
	}

	@Test
	void anIncompleteColumnRefusesItsDetails()
	{
		BaseQueryColumn incomplete = new BaseQueryColumn()
		{
		};

		assertFalse(incomplete.isComplete());
		assertThrows(IllegalStateException.class, incomplete::getName);
		assertThrows(IllegalStateException.class, incomplete::getColumnType);
		assertThrows(IllegalStateException.class, incomplete::getNativeTypename);
		assertThrows(IllegalStateException.class, incomplete::isIdentity);
		assertThrows(IllegalStateException.class, incomplete::getFlags);
	}

	@Test
	void equalsUsesNameAliasAndTableIdentity()
	{
		BaseColumnType type = new BaseColumnType(Types.INTEGER, 0, 0);
		BaseQueryColumn a = new BaseQueryColumn(table, "id", type, null, 0, false);
		BaseQueryColumn b = new BaseQueryColumn(table, "id", new BaseColumnType(Types.BIGINT, 0, 0), null, 1, true);

		assertEquals(a, b, "only name, alias and table take part");
		assertEquals(a.hashCode(), b.hashCode());
		assertEquals(a, a);
		assertNotEquals(a, null);
		assertNotEquals(a, "id");
		assertNotEquals(a, new BaseQueryColumn(table, "other", type, null, 0, false));
		assertNotEquals(a, new BaseQueryColumn(table, "id", "x", type, null, 0, false));
		assertNotEquals(new BaseQueryColumn(table, "id", "x", type, null, 0, false), a);

		// an equal but different table instance is a different table for a column
		BaseQueryTable sameButOther = new BaseQueryTable("orders", "db:/s/orders", null, null, "o");
		assertEquals(table, sameButOther);
		assertNotEquals(a, new BaseQueryColumn(sameButOther, "id", type, null, 0, false));
	}

	@Test
	void toStringShowsTableNameAliasTypeAndIdentity()
	{
		BaseColumnType type = new BaseColumnType(Types.INTEGER, 4, 0);
		assertEquals("<db:/s/orders>.id<4,4,0>", new BaseQueryColumn(table, "id", type, null, 0, false).toString());
		assertEquals("<db:/s/orders>.id AS i<4,4,0> IDENTITY", new BaseQueryColumn(table, "id", "i", type, null, 0, true).toString());
	}

	@Test
	void columnTypeIgnoresScaleForFloatingPointTypes()
	{
		assertEquals(0, new BaseColumnType(Types.DOUBLE, 8, 5).getScale());
		assertEquals(0, new BaseColumnType(Types.FLOAT, 8, 5).getScale());
		assertEquals(0, new BaseColumnType(Types.REAL, 8, 5).getScale());
		assertEquals(5, new BaseColumnType(Types.NUMERIC, 8, 5).getScale());
	}

	@Test
	void columnTypeArrayDetection()
	{
		BaseColumnType array = new BaseColumnType(Types.ARRAY, 0, 0, Types.INTEGER);

		assertTrue(array.isArray());
		assertTrue(BaseColumnType.isArray(array));
		assertFalse(BaseColumnType.isArray(null));
		assertFalse(new BaseColumnType(Types.ARRAY, 0, 0).isArray(), "an array needs a sub type");
		assertEquals(Types.INTEGER, array.getSubType());
		assertEquals("<ARRAY " + Types.INTEGER + ",0,0>", array.toString());
	}

	@Test
	void columnTypeEqualsAndHashCode()
	{
		BaseColumnType a = new BaseColumnType(Types.VARCHAR, 10, 0);

		assertEquals(a, new BaseColumnType(Types.VARCHAR, 10, 0));
		assertEquals(a.hashCode(), new BaseColumnType(Types.VARCHAR, 10, 0).hashCode());
		assertEquals(a, a);
		assertNotEquals(a, null);
		assertNotEquals(a, "x");
		assertNotEquals(a, new BaseColumnType(Types.VARCHAR, 11, 0));
		assertNotEquals(a, new BaseColumnType(Types.NUMERIC, 10, 2));
		assertNotEquals(a, new BaseColumnType(Types.CHAR, 10, 0));
		assertNotEquals(a, new BaseColumnType(Types.VARCHAR, 10, 0, 1));
		assertEquals(Types.VARCHAR, a.getSqlType());
		assertEquals(10, a.getLength());
	}

	@Test
	void typeInfo()
	{
		BaseColumnType type = new BaseColumnType(Types.VARCHAR, 10, 0);
		TypeInfo info = new TypeInfo(type, "nvarchar");

		assertSame(type, info.getColumnType());
		assertEquals("nvarchar", info.getNativeTypename());
		assertEquals(type + "(nvarchar)", info.toString());
		assertEquals(type.toString(), new TypeInfo(type, null).toString());

		assertEquals(info, new TypeInfo(new BaseColumnType(Types.VARCHAR, 10, 0), "nvarchar"));
		assertEquals(info.hashCode(), new TypeInfo(new BaseColumnType(Types.VARCHAR, 10, 0), "nvarchar").hashCode());
		assertEquals(info, info);
		assertNotEquals(info, null);
		assertNotEquals(info, "x");
		assertNotEquals(info, new TypeInfo(type, "other"));
		assertNotEquals(info, new TypeInfo(type, null));
		assertNotEquals(new TypeInfo(type, null), info);
		assertNotEquals(info, new TypeInfo(null, "nvarchar"));
		assertNotEquals(new TypeInfo(null, "nvarchar"), info);
		assertEquals(new TypeInfo(null, null), new TypeInfo(null, null));
	}
}
