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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.ConcurrentModificationException;
import java.util.HashSet;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link IntHashMap}, a hash map with primitive int keys.
 */
@SuppressWarnings("nls")
class IntHashMapTest
{
	private static IntHashMap<String> mapOf(int count)
	{
		IntHashMap<String> map = new IntHashMap<>();
		for (int i = 0; i < count; i++)
		{
			map.put(i, "v" + i);
		}
		return map;
	}

	@Test
	void putGetAndOverwrite()
	{
		IntHashMap<String> map = new IntHashMap<>();
		assertTrue(map.isEmpty());

		assertNull(map.put(1, "one"));
		assertEquals("one", map.put(1, "uno"), "put returns the previous value");

		assertEquals("uno", map.get(1));
		assertNull(map.get(2));
		assertEquals(1, map.size());
		assertFalse(map.isEmpty());
	}

	@Test
	void negativeAndExtremeKeys()
	{
		IntHashMap<String> map = new IntHashMap<>();
		map.put(-1, "minus one");
		map.put(Integer.MIN_VALUE, "min");
		map.put(Integer.MAX_VALUE, "max");
		map.put(0, "zero");

		assertEquals("minus one", map.get(-1));
		assertEquals("min", map.get(Integer.MIN_VALUE));
		assertEquals("max", map.get(Integer.MAX_VALUE));
		assertEquals("zero", map.get(0));
	}

	@Test
	void containsKeyAndValue()
	{
		IntHashMap<String> map = new IntHashMap<>();
		map.put(1, "one");
		map.put(2, null);

		assertTrue(map.containsKey(1));
		assertTrue(map.containsKey(2), "a key with a null value is still contained");
		assertFalse(map.containsKey(3));
		assertTrue(map.containsValue("one"));
		assertTrue(map.containsValue(null));
		assertFalse(map.containsValue("two"));
		assertFalse(new IntHashMap<String>().containsValue(null));
	}

	@Test
	void growingKeepsAllEntries()
	{
		// well past the default capacity (16) and threshold, so the table is resized several times
		IntHashMap<String> map = mapOf(1000);

		assertEquals(1000, map.size());
		for (int i = 0; i < 1000; i++)
		{
			assertEquals("v" + i, map.get(i));
		}
	}

	@Test
	void collidingKeysInTheSameBucket()
	{
		// keys that are multiples of the table size end up in the same bucket chains
		IntHashMap<String> map = new IntHashMap<>(4);
		for (int i = 0; i < 64; i += 16)
		{
			map.put(i, "k" + i);
		}

		assertEquals(4, map.size());
		assertEquals("k32", map.remove(32), "removing from the middle of a chain");
		assertEquals("k0", map.get(0));
		assertEquals("k48", map.get(48));
		assertEquals(3, map.size());
	}

	@Test
	void remove()
	{
		IntHashMap<String> map = mapOf(3);

		assertEquals("v1", map.remove(1));
		assertNull(map.remove(1), "removing twice returns null");
		assertNull(map.remove(99));
		assertEquals(2, map.size());
		assertFalse(map.containsKey(1));
	}

	@Test
	void clear()
	{
		IntHashMap<String> map = mapOf(5);

		map.clear();

		assertTrue(map.isEmpty());
		assertNull(map.get(1));
	}

	@Test
	void putAllCopiesEveryEntryAndGrowsTheTable()
	{
		IntHashMap<String> target = new IntHashMap<>(2);
		target.put(0, "keep");
		IntHashMap<String> source = mapOf(100);
		source.put(0, "overwritten");

		target.putAll(source);

		assertEquals(100, target.size());
		assertEquals("overwritten", target.get(0));
		assertEquals("v99", target.get(99));

		target.putAll(new IntHashMap<>());
		assertEquals(100, target.size(), "putting an empty map is a no-op");
	}

	@Test
	void constructorsValidateTheArguments()
	{
		assertThrows(IllegalArgumentException.class, () -> new IntHashMap<String>(-1));
		assertThrows(IllegalArgumentException.class, () -> new IntHashMap<String>(10, 0f));
		assertThrows(IllegalArgumentException.class, () -> new IntHashMap<String>(10, Float.NaN));

		IntHashMap<String> map = new IntHashMap<>(10, 0.5f);
		assertEquals(16, map.capacity(), "the capacity is rounded up to a power of two");
		assertEquals(0.5f, map.loadFactor());
		assertEquals(1 << 30, new IntHashMap<String>(Integer.MAX_VALUE, 0.75f).capacity(), "capped at the maximum capacity");
	}

	@Test
	void cloneIsAnIndependentCopy()
	{
		IntHashMap<String> original = mapOf(10);

		@SuppressWarnings("unchecked")
		IntHashMap<String> copy = (IntHashMap<String>)original.clone();
		copy.put(100, "new");
		copy.remove(0);

		assertEquals(10, original.size());
		assertEquals("v0", original.get(0));
		assertNull(original.get(100));
		assertEquals(10, copy.size());
		assertEquals("v5", copy.get(5));
	}

	@Test
	void keySetIteratesAndRemoves()
	{
		IntHashMap<String> map = mapOf(5);
		Set<Integer> keys = map.keySet();

		assertSame(keys, map.keySet(), "the view is cached");
		assertEquals(5, keys.size());
		assertEquals(Set.of(0, 1, 2, 3, 4), new HashSet<>(keys));
		assertTrue(keys.contains(Integer.valueOf(3)));
		assertTrue(keys.contains(Long.valueOf(3)), "any number is matched by its int value");
		assertFalse(keys.contains("3"));

		assertTrue(keys.remove(Integer.valueOf(3)));
		assertFalse(keys.remove(Integer.valueOf(3)));
		assertFalse(keys.remove("3"));
		assertFalse(map.containsKey(3));

		keys.clear();
		assertTrue(map.isEmpty());
	}

	@Test
	void valuesView()
	{
		IntHashMap<String> map = mapOf(3);

		assertSame(map.values(), map.values());
		assertEquals(3, map.values().size());
		assertEquals(Set.of("v0", "v1", "v2"), new HashSet<>(map.values()));
		assertTrue(map.values().contains("v1"));
		assertFalse(map.values().contains("x"));

		map.values().clear();
		assertTrue(map.isEmpty());
	}

	@Test
	void entrySetView()
	{
		IntHashMap<String> map = mapOf(3);
		Set<IntHashMap.Entry<String>> entries = map.entrySet();

		assertSame(entries, map.entrySet());
		assertEquals(3, entries.size());

		IntHashMap.Entry<String> one = null;
		for (IntHashMap.Entry<String> e : entries)
		{
			if (e.getKey() == 1) one = e;
		}
		assertTrue(entries.contains(one));
		assertFalse(entries.contains("not an entry"));

		IntHashMap<String> other = new IntHashMap<>();
		other.put(1, "different value");
		IntHashMap.Entry<String> sameKeyOtherValue = other.entrySet().iterator().next();
		assertFalse(entries.contains(sameKeyOtherValue), "an entry must match key and value");
		assertFalse(entries.remove(sameKeyOtherValue));
		assertFalse(entries.remove("not an entry"));

		assertTrue(entries.remove(one));
		assertFalse(map.containsKey(1));

		entries.clear();
		assertTrue(map.isEmpty());
	}

	@Test
	void entryBehavesLikeAMapEntry()
	{
		IntHashMap<String> map = new IntHashMap<>();
		map.put(7, "seven");
		IntHashMap.Entry<String> entry = map.entrySet().iterator().next();

		assertEquals(7, entry.getKey());
		assertEquals("seven", entry.getValue());
		assertEquals("7=seven", entry.toString());
		assertEquals(7 ^ "seven".hashCode(), entry.hashCode());

		assertEquals("seven", entry.setValue("SEVEN"));
		assertEquals("SEVEN", map.get(7), "setValue writes through to the map");

		IntHashMap<String> other = new IntHashMap<>();
		other.put(7, "SEVEN");
		IntHashMap.Entry<String> equal = other.entrySet().iterator().next();
		assertEquals(entry, equal);
		assertNotEquals(entry, "7=SEVEN");

		other.put(8, null);
		map.put(8, null);
		IntHashMap.Entry<String> nullEntry = null;
		for (IntHashMap.Entry<String> e : map.entrySet())
		{
			if (e.getKey() == 8) nullEntry = e;
		}
		assertEquals(8, nullEntry.hashCode(), "a null value hashes as 0");
		assertTrue(other.entrySet().contains(nullEntry));
	}

	@Test
	void iteratorRemoveAndFailFast()
	{
		IntHashMap<String> map = mapOf(5);
		Iterator<Integer> it = map.keySet().iterator();

		assertThrows(IllegalStateException.class, it::remove, "remove before next");
		int first = it.next().intValue();
		it.remove();
		assertFalse(map.containsKey(first));
		assertThrows(IllegalStateException.class, it::remove, "remove twice");

		map.put(100, "concurrent");
		assertThrows(ConcurrentModificationException.class, it::next);
	}

	@Test
	void iteratingAnEmptyMap()
	{
		Iterator<String> it = new IntHashMap<String>().values().iterator();

		assertFalse(it.hasNext());
		assertThrows(NoSuchElementException.class, it::next);
	}

	@Test
	void iteratorRemovesEveryEntry()
	{
		IntHashMap<String> map = mapOf(50);

		for (Iterator<String> it = map.values().iterator(); it.hasNext();)
		{
			it.next();
			it.remove();
		}

		assertTrue(map.isEmpty());
	}

	@Test
	@SuppressWarnings("unchecked")
	void javaSerializationRoundTrip() throws Exception
	{
		IntHashMap<String> original = mapOf(20);
		original.put(-5, null);

		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ObjectOutputStream out = new ObjectOutputStream(bytes))
		{
			out.writeObject(original);
		}
		IntHashMap<String> copy;
		try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray())))
		{
			copy = (IntHashMap<String>)in.readObject();
		}

		assertNotSame(original, copy);
		assertEquals(21, copy.size());
		assertEquals("v19", copy.get(19));
		assertTrue(copy.containsKey(-5));
		assertNull(copy.get(-5));
	}
}
