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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.sql.Types;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.util.UUID;
import com.servoy.j2db.util.serialize.ReplacedObject;

/**
 * The equality of a {@link QueryColumn}: the same name, alias and table
 * instance, and either both without a uuid (of an in memory table, or
 * deserialized) or both with the same uuid.
 */
@SuppressWarnings("nls")
class QueryColumnEqualsTest {
	private static final QueryTable ORDERS = new QueryTable("orders", "db:/crm/orders", null, null);
	private static final ColumnType INTEGER = ColumnType.getInstance(Types.INTEGER, 10, 0);

	private static QueryColumn withUuid(QueryTable table, String name, UUID uuid) {
		return new QueryColumn(table, uuid, name, INTEGER, null, 0, false);
	}

	private static QueryColumn withoutUuid(QueryTable table, String name) {
		return new QueryColumn(table, (UUID) null, name, INTEGER, null, 0, false);
	}

	@Test
	void aColumnWithoutAUuidIsEqualToItself() {
		QueryColumn column = withoutUuid(ORDERS, "id");
		assertNull(column.getUUID());
		assertEquals(column, column);
	}

	@Test
	void columnsWithoutAUuidAreEqualWhenNameAliasAndTableAreTheSame() {
		QueryColumn one = withoutUuid(ORDERS, "id");
		QueryColumn other = withoutUuid(ORDERS, "id");
		assertEquals(one, other);
		assertEquals(one.hashCode(), other.hashCode());
		assertNotEquals(one, withoutUuid(ORDERS, "name"), "another name");
		assertNotEquals(one, withoutUuid(new QueryTable("orders", "db:/crm/orders", null, null), "id"),
				"another table instance");
		assertNotEquals(one, one.asAlias("x"), "another alias");
	}

	@Test
	void columnsWithUuidsAreOnlyEqualWithTheSameUuid() {
		UUID uuid = UUID.randomUUID();
		assertEquals(withUuid(ORDERS, "id", uuid), withUuid(ORDERS, "id", uuid));
		assertNotEquals(withUuid(ORDERS, "id", uuid), withUuid(ORDERS, "id", UUID.randomUUID()),
				"two different columns with the same name");
	}

	@Test
	void aColumnWithoutUuidIsNotEqualToAColumnWithAUuid() {
		QueryColumn known = withUuid(ORDERS, "id", UUID.randomUUID());
		QueryColumn unknown = withoutUuid(ORDERS, "id");
		assertNotEquals(known, unknown);
		assertNotEquals(unknown, known);
	}

	@Test
	void deserializedColumnsWithoutUuidAreEqual() {
		QueryColumn one = deserialized();
		assertNull(one.getUUID(), "the uuid is not serialized");
		assertEquals(one, deserialized());
		assertNotEquals(one, withUuid(ORDERS, "id", UUID.randomUUID()), "the original column knows its uuid");
	}

	private static QueryColumn deserialized() {
		return new QueryColumn(new ReplacedObject(AbstractBaseQuery.QUERY_SERIALIZE_DOMAIN, QueryColumn.class,
				new Object[] { ORDERS, "id", new int[] { Types.INTEGER, 10, 0, 0, 0, 0 }, null, null }));
	}

	@Test
	void aColumnIsNotEqualToSomethingElse() {
		QueryColumn column = withoutUuid(ORDERS, "id");
		assertNotEquals(column, null);
		assertNotEquals(column, "id");
	}
}
