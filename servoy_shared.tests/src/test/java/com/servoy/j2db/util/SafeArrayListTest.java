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

package com.servoy.j2db.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.ListIterator;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link SafeArrayList}, a list that returns null for out of range indexes and grows when set beyond its size.
 */
@SuppressWarnings("nls")
class SafeArrayListTest
{
	@Test
	void getAndRemoveOutOfRangeReturnNull()
	{
		SafeArrayList<String> list = new SafeArrayList<>(List.of("a"));

		assertEquals("a", list.get(0));
		assertNull(list.get(1));
		assertNull(list.get(-1));
		assertNull(list.remove(5));
		assertNull(list.remove(-1));
		assertEquals("a", list.remove(0));
		assertTrue(list.isEmpty());
	}

	@Test
	void addBeyondTheSizeFillsWithNulls()
	{
		SafeArrayList<String> list = new SafeArrayList<>();

		list.add(3, "d");

		assertEquals(Arrays.asList(null, null, null, "d"), list.subList(0, 4));
		list.add(4, "e");
		list.add(0, "start");
		assertEquals(6, list.size());
		assertEquals("start", list.get(0));
	}

	@Test
	void setBeyondTheSizeFillsWithNulls()
	{
		SafeArrayList<String> list = new SafeArrayList<>();

		assertNull(list.set(0, "a"), "setting at the size appends");
		assertNull(list.set(3, "d"));

		assertEquals(4, list.size());
		assertNull(list.get(2));
		assertEquals("d", list.get(3));
		assertEquals("a", list.set(0, "A"));
	}

	@Test
	void settingTheLastElementToNullBeyondTheInitialCapacityRemovesIt()
	{
		SafeArrayList<String> list = new SafeArrayList<>(1);
		list.add("a");
		list.add("b");

		assertEquals("b", list.set(1, null));
		assertEquals(1, list.size(), "the trailing null is not kept");

		SafeArrayList<String> withinCapacity = new SafeArrayList<>(5);
		withinCapacity.add("a");
		withinCapacity.add("b");
		withinCapacity.set(1, null);
		assertEquals(2, withinCapacity.size(), "within the initial capacity the null is kept");
	}

	@Test
	void indexOfAndLastIndexOf()
	{
		SafeArrayList<Object> list = new SafeArrayList<>(Arrays.asList("a", null, Integer.valueOf(1), "a", null));

		assertEquals(0, list.indexOf("a"));
		assertEquals(3, list.lastIndexOf("a"));
		assertEquals(1, list.indexOf(null));
		assertEquals(4, list.lastIndexOf(null));
		assertEquals(2, list.indexOf(Long.valueOf(1)), "numbers are compared by value through Utils.equalObjects");
		assertEquals(-1, list.indexOf("missing"));
		assertEquals(-1, list.lastIndexOf("missing"));
		assertEquals(-1, new SafeArrayList<>().indexOf(null));
		assertEquals(-1, new SafeArrayList<>().lastIndexOf(null));
	}

	@Test
	void theCollectionMethodsDelegateToTheList()
	{
		SafeArrayList<String> list = new SafeArrayList<>();

		assertTrue(list.add("a"));
		assertTrue(list.addAll(List.of("b", "c", "d")));
		assertTrue(list.addAll(1, List.of("x")));
		assertTrue(list.contains("x"));
		assertTrue(list.containsAll(List.of("a", "d")));
		assertTrue(list.remove("x"));
		assertTrue(list.removeAll(List.of("d")));
		assertTrue(list.retainAll(List.of("a", "b")));
		assertEquals(2, list.size());
		assertArrayEquals(new Object[] { "a", "b" }, list.toArray());
		assertArrayEquals(new String[] { "a", "b" }, list.toArray(new String[0]));
		assertEquals("[a, b]", list.toString());

		List<String> seen = new ArrayList<>();
		list.iterator().forEachRemaining(seen::add);
		assertEquals(List.of("a", "b"), seen);
		ListIterator<String> it = list.listIterator(1);
		assertEquals("b", it.next());
		assertTrue(list.listIterator().hasNext());

		list.clear();
		assertTrue(list.isEmpty());
		assertFalse(list.contains("a"));
	}

	@Test
	void cloneIsAnIndependentCopy()
	{
		SafeArrayList<String> list = new SafeArrayList<>(List.of("a", "b"));

		SafeArrayList<String> copy = list.clone();
		copy.add("c");

		assertNotSame(list, copy);
		assertEquals(2, list.size());
		assertEquals(3, copy.size());
	}
}
