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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Comparator;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link SortedList}, a list that keeps its elements sorted on insert.
 */
@SuppressWarnings("nls")
class SortedListTest
{
	@Test
	void elementsAreKeptSorted()
	{
		SortedList<Integer> list = new SortedList<>();
		for (int i : new int[] { 5, 1, 9, 3, 7 })
		{
			list.add(Integer.valueOf(i));
		}

		assertEquals(List.of(1, 3, 5, 7, 9), list);
		assertEquals(5, list.size());
	}

	@Test
	void theListGrowsBeyondItsInitialSize()
	{
		SortedList<Integer> list = new SortedList<>(1);
		for (int i = 60; i > 0; i--)
		{
			list.add(Integer.valueOf(i));
		}

		assertEquals(60, list.size());
		assertEquals(1, list.get(0));
		assertEquals(60, list.get(59));
	}

	@Test
	void growingWhileInsertingInTheMiddle()
	{
		SortedList<Integer> list = new SortedList<>(Comparator.naturalOrder(), 3);
		list.add(Integer.valueOf(10));
		list.add(Integer.valueOf(30));
		list.add(Integer.valueOf(40));

		list.add(Integer.valueOf(20));

		assertEquals(List.of(10, 20, 30, 40), list);
		assertEquals(1, list.getInsertIndex());
	}

	@Test
	void aCustomComparator()
	{
		SortedList<String> list = new SortedList<>(Comparator.reverseOrder());
		list.add("a");
		list.add("c");
		list.add("b");

		assertEquals(List.of("c", "b", "a"), list);
	}

	@Test
	void constructWithACollection()
	{
		SortedList<String> list = new SortedList<>(List.of("pear", "apple", "fig"));

		assertEquals(List.of("apple", "fig", "pear"), list);

		SortedList<String> reversed = new SortedList<>(Comparator.reverseOrder(), List.of("a", "b"));
		assertEquals(List.of("b", "a"), reversed);
	}

	@Test
	void insertIndexIsThePositionOfTheLastAdd()
	{
		SortedList<Integer> list = new SortedList<>();
		list.add(Integer.valueOf(10));
		list.add(Integer.valueOf(30));

		list.add(Integer.valueOf(20));
		assertEquals(1, list.getInsertIndex());

		list.add(Integer.valueOf(5));
		assertEquals(0, list.getInsertIndex());
	}

	@Test
	void indexOfAndContainsUseTheComparator()
	{
		SortedList<String> list = new SortedList<>(String.CASE_INSENSITIVE_ORDER);
		list.addAll(List.of("Banana", "apple", "Cherry"));

		assertEquals(0, list.indexOf("APPLE"));
		assertEquals(2, list.indexOf("cherry"));
		assertEquals(-1, list.indexOf("date"));
		assertTrue(list.contains("BANANA"));
		assertFalse(list.contains("date"));
	}

	@Test
	void addAllReportsWhetherAnythingWasAdded()
	{
		SortedList<Integer> list = new SortedList<>();

		assertFalse(list.addAll(List.of()));
		assertTrue(list.addAll(List.of(2, 1)));
		list.addAll(List.of(3, 0).iterator());

		assertEquals(List.of(0, 1, 2, 3), list);
	}

	@Test
	void removeByIndexAndByValue()
	{
		SortedList<Integer> list = new SortedList<>(List.of(1, 2, 3, 4));

		assertEquals(2, list.remove(1));
		assertTrue(list.remove(Integer.valueOf(4)));
		assertFalse(list.remove(Integer.valueOf(99)));
		assertEquals(List.of(1, 3), list);

		assertThrows(ArrayIndexOutOfBoundsException.class, () -> list.remove(5));
		assertThrows(ArrayIndexOutOfBoundsException.class, () -> list.remove(-1));
	}

	@Test
	void clear()
	{
		SortedList<Integer> list = new SortedList<>(List.of(1, 2, 3));

		list.clear();
		list.add(Integer.valueOf(7));

		assertEquals(List.of(7), list);
	}

	@Test
	void retainAllUsesTheComparator()
	{
		SortedList<String> list = new SortedList<>(String.CASE_INSENSITIVE_ORDER);
		list.addAll(List.of("a", "B", "c"));

		assertTrue(list.retainAll(List.of("A", "c")));
		assertEquals(List.of("a", "c"), list);
		assertFalse(list.retainAll(List.of("a", "C")), "nothing left to remove");
	}

	@Test
	void comparableComparator()
	{
		assertTrue(SortedList.COMPARABLE_COMPARATOR.compare((Comparable)"a", (Comparable)"b") < 0);
	}
}
