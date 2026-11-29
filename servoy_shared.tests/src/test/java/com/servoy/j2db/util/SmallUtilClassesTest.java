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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Tests for the small utility classes {@link WeakHashSet}, {@link IntArrayKey}, {@link ObjectKey}, {@link ObjectWrapper},
 * {@link SortedProperties} and {@link StaticSingletonMap}.
 */
@SuppressWarnings("nls")
class SmallUtilClassesTest
{
	@AfterEach
	void clearSingletonMap()
	{
		StaticSingletonMap.instance().clear();
	}

	// ---------------------------------------------------------------- WeakHashSet

	@Test
	void weakHashSetBehavesLikeASet()
	{
		WeakHashSet<String> set = new WeakHashSet<>();

		assertTrue(set.isEmpty());
		assertTrue(set.add("a"));
		assertFalse(set.add("a"), "adding twice reports no change");
		assertTrue(set.contains("a"));
		assertEquals(1, set.size());
		assertEquals(List.of("a"), List.copyOf(set));
		assertTrue(set.remove("a"));
		assertFalse(set.remove("a"));

		set.add("b");
		set.clear();
		assertTrue(set.isEmpty());
	}

	@Test
	void weakHashSetConstructors()
	{
		assertEquals(2, new WeakHashSet<>(List.of("a", "b")).size());
		assertTrue(new WeakHashSet<String>(4).isEmpty());
		assertTrue(new WeakHashSet<String>(4, 0.5f).isEmpty());
	}

	// ---------------------------------------------------------------- IntArrayKey

	@Test
	void intArrayKeyComparesTheArrayContent()
	{
		IntArrayKey a = new IntArrayKey(new int[] { 1, 2, 3, 4, 5, 6, 7 });
		IntArrayKey b = new IntArrayKey(new int[] { 1, 2, 3, 4, 5, 6, 7 });

		assertEquals(a, b);
		assertEquals(a.hashCode(), b.hashCode());
		assertEquals(a.hashCode(), a.hashCode(), "the cached hash is the same");
		assertNotEquals(a, new IntArrayKey(new int[] { 1, 2, 3 }));
		assertNotEquals(a, "not a key");
	}

	@Test
	void intArrayKeyRecomputesTheHashWhenTheArrayChanges()
	{
		IntArrayKey key = new IntArrayKey(new int[] { 1 });
		int before = key.hashCode();

		key.setIntArray(new int[] { 2 });

		assertNotEquals(before, key.hashCode());
		assertArrayEquals(new int[] { 2 }, key.getIntArray());
	}

	@Test
	void intArrayKeyWithoutArray()
	{
		IntArrayKey empty = new IntArrayKey();

		assertNull(empty.getIntArray());
		assertEquals(0x31337157, empty.hashCode());
		assertEquals(empty, new IntArrayKey(null));
	}

	// ---------------------------------------------------------------- ObjectKey

	@Test
	void objectKeyUsesReferenceEquality()
	{
		// documented: a key based on the object reference equality of the values
		Object value = new Object();
		String text = new String("text");

		assertEquals(new ObjectKey(value, text), new ObjectKey(value, text));
		assertEquals(new ObjectKey(value, text).hashCode(), new ObjectKey(value, text).hashCode());
		assertNotEquals(new ObjectKey(text), new ObjectKey(new String("text")), "an equal but other instance is a different key");
		assertNotEquals(new ObjectKey(value), new ObjectKey(value, text));
		assertEquals(new ObjectKey((Object)null), new ObjectKey((Object)null));
		assertEquals(new ObjectKey((Object)null).hashCode(), new ObjectKey((Object)null).hashCode());
	}

	@Test
	void objectKeyEqualsBasics()
	{
		ObjectKey key = new ObjectKey("a");

		assertEquals(key, key);
		assertNotEquals(key, null);
		assertNotEquals(key, "a");
	}

	// ---------------------------------------------------------------- ObjectWrapper

	@Test
	void objectWrapperIsEqualByType()
	{
		ObjectWrapper wrapper = new ObjectWrapper("Display", Integer.valueOf(1));

		assertEquals("Display", wrapper.toString());
		assertEquals(1, wrapper.getType());
		assertEquals(wrapper, new ObjectWrapper("Other name", Integer.valueOf(1)), "only the type counts");
		assertEquals(wrapper.hashCode(), new ObjectWrapper("x", Integer.valueOf(1)).hashCode());
		assertNotEquals(wrapper, new ObjectWrapper("Display", Integer.valueOf(2)));
		assertEquals(wrapper, wrapper);
		assertNotEquals(wrapper, null);
		assertNotEquals(wrapper, "Display");
		assertEquals(new ObjectWrapper("a", null), new ObjectWrapper("b", null));
		assertNotEquals(new ObjectWrapper("a", null), wrapper);
	}

	// ---------------------------------------------------------------- SortedProperties

	@Test
	void sortedPropertiesAreStoredInKeyOrder() throws IOException
	{
		SortedProperties properties = new SortedProperties();
		properties.setProperty("zeta", "1");
		properties.setProperty("alpha", "2");
		properties.setProperty("mid", "3");

		StringWriter writer = new StringWriter();
		properties.store(writer, null);
		String text = writer.toString();

		assertTrue(text.indexOf("alpha") < text.indexOf("mid") && text.indexOf("mid") < text.indexOf("zeta"), text);

		String fileString = properties.toFileString();
		assertTrue(fileString.indexOf("alpha") < fileString.indexOf("zeta"), fileString);
	}

	// ---------------------------------------------------------------- StaticSingletonMap

	@Test
	void staticSingletonMapDelegatesToTheSharedInstance()
	{
		StaticSingletonMap map = new StaticSingletonMap();

		assertTrue(map.isEmpty());
		map.put("a", "1");
		map.putAll(Map.of("b", "2"));

		assertSame(StaticSingletonMap.instance().get("a"), map.get("a"), "all instances share one map");
		assertEquals(2, map.size());
		assertTrue(map.containsKey("b"));
		assertTrue(map.containsValue("2"));
		assertEquals(2, map.keySet().size());
		assertEquals(2, map.values().size());
		assertEquals(2, map.entrySet().size());

		map.clear();
		assertTrue(StaticSingletonMap.instance().isEmpty());
	}

	@Test
	void staticSingletonMapRemove()
	{
		// regression: remove called itself and ended in a StackOverflowError
		StaticSingletonMap map = new StaticSingletonMap();
		map.put("a", "1");

		assertEquals("1", map.remove("a"));
		assertNull(map.remove("a"));
		assertFalse(map.containsKey("a"));
	}
}
