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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.util.serialize.ReplacedObject;

/**
 * Tests for {@link QueryInsert}.
 */
@SuppressWarnings("nls")
class QueryInsertTest
{
	private final QueryTable orders = new QueryTable("orders", "db:/s/orders", null, null);
	private final QueryColumn id = new QueryColumn(orders, "id");
	private final QueryColumn name = new QueryColumn(orders, "name");
	private final QueryColumn amount = new QueryColumn(orders, "amount");

	@Test
	void anArrayAsWideAsTheColumnsIsConvertedToValueArrays()
	{
		QueryInsert insert = new QueryInsert(orders, new QueryColumn[] { id, name }, new Object[] { 1, "a" });

		Object[][] values = (Object[][])insert.getValues();
		assertArrayEquals(new Object[] { 1 }, values[0]);
		assertArrayEquals(new Object[] { "a" }, values[1]);
		assertSame(orders, insert.getTable());
		assertArrayEquals(new QueryColumn[] { id, name }, insert.getColumns());
	}

	@Test
	void valueArraysArePassedThrough()
	{
		Object[][] values = { { 1, 2 }, { "a", "b" } };

		assertSame(values, new QueryInsert(orders, new QueryColumn[] { id, name }, values).getValues());
	}

	@Test
	void aPlaceholderIsPassedThrough()
	{
		Placeholder placeholder = new Placeholder(new TablePlaceholderKey(orders, "values"));

		assertSame(placeholder, new QueryInsert(orders, new QueryColumn[] { id }, placeholder).getValues());
	}

	@Test
	void aSubQueryIsPassedThrough()
	{
		QuerySelect select = new QuerySelect(orders);

		assertSame(select, new QueryInsert(orders, new QueryColumn[] { id }, select).getValues());
	}

	@Test
	void invalidColumnsOrValuesAreRejected()
	{
		assertThrows(IllegalArgumentException.class, () -> new QueryInsert(orders, null, new Object[] { 1 }));
		assertThrows(IllegalArgumentException.class, () -> new QueryInsert(orders, new QueryColumn[0], new Object[0]));
		assertThrows(IllegalArgumentException.class, () -> new QueryInsert(orders, new QueryColumn[] { id }, null));
		assertThrows(IllegalArgumentException.class, () -> new QueryInsert(orders, new QueryColumn[] { id, name }, new Object[] { 1 }));
		assertThrows(IllegalArgumentException.class, () -> new QueryInsert(orders, new QueryColumn[] { id }, "not an array"));
	}

	@Test
	void anInsertWithoutColumnsCanGetThemLater()
	{
		QueryInsert insert = new QueryInsert(orders);

		insert.setColumnValues(new QueryColumn[] { id }, new Object[] { 7 });

		assertArrayEquals(new QueryColumn[] { id }, insert.getColumns());
	}

	@Test
	void removeColumnRemovesTheColumnAndItsValues()
	{
		QueryInsert insert = new QueryInsert(orders, new QueryColumn[] { id, name, amount }, new Object[] { 1, "a", 5 });

		assertTrue(insert.removeColumn(new QueryColumn(orders, "name")), "matched by name");

		assertArrayEquals(new QueryColumn[] { id, amount }, insert.getColumns());
		Object[][] values = (Object[][])insert.getValues();
		assertEquals(2, values.length);
		assertArrayEquals(new Object[] { 1 }, values[0]);
		assertArrayEquals(new Object[] { 5 }, values[1]);
	}

	@Test
	void removeTheFirstAndTheLastColumn()
	{
		QueryInsert insert = new QueryInsert(orders, new QueryColumn[] { id, name, amount }, new Object[] { 1, "a", 5 });

		assertTrue(insert.removeColumn(id));
		assertTrue(insert.removeColumn(amount));

		assertArrayEquals(new QueryColumn[] { name }, insert.getColumns());
		assertArrayEquals(new Object[] { "a" }, ((Object[][])insert.getValues())[0]);
	}

	@Test
	void removeAnUnknownColumn()
	{
		QueryInsert insert = new QueryInsert(orders, new QueryColumn[] { id }, new Object[] { 1 });

		assertFalse(insert.removeColumn(name));
		assertArrayEquals(new QueryColumn[] { id }, insert.getColumns());
	}

	@Test
	void removeColumnAlsoUpdatesTheValuesOfASetPlaceholder()
	{
		Placeholder placeholder = new Placeholder(new TablePlaceholderKey(orders, "values"));
		placeholder.setValue(new Object[][] { { 1 }, { "a" } });
		QueryInsert insert = new QueryInsert(orders, new QueryColumn[] { id, name }, placeholder);

		assertTrue(insert.removeColumn(id));

		Object[] remaining = (Object[])placeholder.getValue();
		assertEquals(1, remaining.length);
		assertArrayEquals(new Object[] { "a" }, (Object[])remaining[0]);
	}

	@Test
	void aPlaceholderSetterValidatesTheNewValues()
	{
		TablePlaceholderKey key = new TablePlaceholderKey(orders, "values");
		QueryInsert insert = new QueryInsert(orders, new QueryColumn[] { id, name }, new Placeholder(key));

		insert.acceptVisitor(new AbstractBaseQuery.PlaceHolderSetter(key, new Object[] { 1, "a" }));

		Object[][] values = (Object[][])((Placeholder)insert.getValues()).getValue();
		assertArrayEquals(new Object[] { 1 }, values[0], "the flat array is converted to value arrays");
	}

	@Test
	void equalsAndHashCode()
	{
		QueryInsert a = new QueryInsert(orders, new QueryColumn[] { id }, new Object[] { 1 });
		QueryInsert b = new QueryInsert(orders, new QueryColumn[] { id }, new Object[] { 1 });

		assertEquals(a, b);
		assertEquals(a.hashCode(), b.hashCode(), "equal inserts have equal hash codes (values are Object[][])");
		assertEquals(a, a);
		assertNotEquals(a, null);
		assertNotEquals(a, "x");
		assertNotEquals(a, new QueryInsert(orders, new QueryColumn[] { id }, new Object[] { 2 }));
		assertNotEquals(a, new QueryInsert(orders, new QueryColumn[] { name }, new Object[] { 1 }));
		assertNotEquals(a, new QueryInsert(new QueryTable("other", null, null, null), new QueryColumn[] { id }, new Object[] { 1 }));
	}

	@Test
	void toStringShowsTheTableColumnsAndValues()
	{
		QueryInsert insert = new QueryInsert(orders, new QueryColumn[] { id, name }, new Object[] { 1, "a" });

		assertEquals("INSERT INTO " + orders + "(" + id + "|" + name + ") VALUES ([1]|[a])", insert.toString());

		insert.setComment("note");
		assertTrue(insert.toString().startsWith("/* note */ INSERT INTO "), insert.toString());
	}

	@Test
	void serializationRoundTrip()
	{
		QueryInsert original = new QueryInsert(orders, new QueryColumn[] { id, name }, new Object[] { 1, "a" });
		original.setComment("note");

		QueryInsert copy = new QueryInsert((ReplacedObject)original.writeReplace());

		assertEquals(original, copy);
		assertEquals("note", copy.getComment());
	}
}
