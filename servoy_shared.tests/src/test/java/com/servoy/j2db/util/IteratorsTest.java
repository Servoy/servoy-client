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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link IteratorChain} and {@link FilteredIterator}.
 */
@SuppressWarnings("nls")
class IteratorsTest
{
	private static <T> List<T> drain(Iterator<T> it)
	{
		List<T> result = new ArrayList<>();
		while (it.hasNext())
		{
			result.add(it.next());
		}
		return result;
	}

	// ---------------------------------------------------------------- IteratorChain

	@Test
	void chainIteratesAllIteratorsInOrderAndSkipsEmptyOnes()
	{
		IteratorChain<String> chain = new IteratorChain<>(List.of("a", "b").iterator(), Collections.<String> emptyIterator(), List.of("c").iterator());

		assertEquals(List.of("a", "b", "c"), drain(chain));
		assertFalse(chain.hasNext());
		assertThrows(NoSuchElementException.class, chain::next);
	}

	@Test
	void chainConstructors()
	{
		assertEquals(List.of(), drain(new IteratorChain<String>()));
		assertEquals(List.of("a"), drain(new IteratorChain<>(List.of("a").iterator())));
		assertEquals(List.of("a", "b"), drain(new IteratorChain<>(List.of("a").iterator(), List.of("b").iterator())));
		assertEquals(List.of("a", "b"), drain(new IteratorChain<String>(List.of(List.of("a").iterator(), List.of("b").iterator()))));
	}

	@Test
	void chainIsLockedAfterTheFirstUse()
	{
		IteratorChain<String> chain = new IteratorChain<>();
		chain.addIterator(List.of("a").iterator());
		assertEquals(1, chain.size());
		assertFalse(chain.isLocked());

		chain.hasNext();

		assertTrue(chain.isLocked());
		assertThrows(UnsupportedOperationException.class, () -> chain.addIterator(List.of("b").iterator()));
		assertThrows(NullPointerException.class, () -> new IteratorChain<String>().addIterator(null));
	}

	@Test
	void chainRemoveRemovesFromTheUnderlyingIterator()
	{
		List<String> first = new ArrayList<>(List.of("a", "b"));
		List<String> second = new ArrayList<>(List.of("c"));
		IteratorChain<String> chain = new IteratorChain<>(first.iterator(), second.iterator());

		assertEquals("a", chain.next());
		chain.remove();
		chain.next();
		assertEquals("c", chain.next());
		chain.remove();

		assertEquals(List.of("b"), first);
		assertEquals(List.of(), second);
	}

	@Test
	void chainRemoveBeforeNextIsRejectedByTheUnderlyingIterator()
	{
		IteratorChain<String> chain = new IteratorChain<>(new ArrayList<>(List.of("a")).iterator());

		assertThrows(IllegalStateException.class, chain::remove);
	}

	// ---------------------------------------------------------------- FilteredIterator

	@Test
	void filteredIteratorOnlyReturnsMatchingElements()
	{
		FilteredIterator<Integer> it = new FilteredIterator<>(List.of(1, 2, 3, 4, 5, 6).iterator(), o -> ((Integer)o).intValue() % 2 == 0);

		assertEquals(List.of(2, 4, 6), drain(it));
		assertNull(it.next(), "next after the end returns null");
	}

	@Test
	void filteredIteratorNextWithoutHasNext()
	{
		FilteredIterator<String> it = new FilteredIterator<>(List.of(1, "a", 2, "b").iterator(), String.class::isInstance);

		assertEquals("a", it.next());
		assertEquals("b", it.next());
		assertNull(it.next());
	}

	@Test
	void filteredIteratorRemoveOnlyRemovesAPendingMatch()
	{
		List<Integer> values = new ArrayList<>(List.of(1, 2, 3));
		FilteredIterator<Integer> it = new FilteredIterator<>(values.iterator(), o -> ((Integer)o).intValue() == 2);

		it.remove();
		assertEquals(List.of(1, 2, 3), values, "nothing pending, nothing removed");

		assertTrue(it.hasNext());
		it.remove();
		assertEquals(List.of(1, 3), values);
		assertFalse(it.hasNext());
	}
}
