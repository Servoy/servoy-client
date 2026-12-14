package com.servoy.j2db.server.ngclient.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import org.junit.jupiter.api.Test;

@SuppressWarnings("nls")
class MiniMapTest
{
	@Test
	void newMapIsEmptyAndNotFull()
	{
		MiniMap<String, String> map = new MiniMap<>(2);
		assertTrue(map.isEmpty());
		assertFalse(map.isFull());
		assertEquals(0, map.size());
		assertNull(map.get("a"));
		assertFalse(map.containsKey("a"));
	}

	@Test
	void putGetAndReplace()
	{
		MiniMap<String, String> map = new MiniMap<>(3);
		assertNull(map.put("a", "1"));
		assertNull(map.put("b", "2"));
		assertEquals("1", map.put("a", "11"));
		assertEquals(2, map.size());
		assertEquals("11", map.get("a"));
		assertEquals("2", map.get("b"));
		assertNull(map.get("missing"));
	}

	@Test
	void putBeyondCapacityThrows()
	{
		MiniMap<String, String> map = new MiniMap<>(1);
		map.put("a", "1");
		assertTrue(map.isFull());
		assertThrows(IllegalStateException.class, () -> map.put("b", "2"));
		// replacing an existing key is still allowed when full
		assertEquals("1", map.put("a", "x"));
	}

	@Test
	void removeFreesSlot()
	{
		MiniMap<String, String> map = new MiniMap<>(2);
		map.put("a", "1");
		map.put("b", "2");
		assertEquals("1", map.remove("a"));
		assertNull(map.remove("a"));
		assertEquals(1, map.size());
		assertFalse(map.containsKey("a"));
		map.put("c", "3");
		assertEquals("3", map.get("c"));
		assertEquals("2", map.get("b"));
	}

	@Test
	void containsKeyAndValue()
	{
		MiniMap<String, String> map = new MiniMap<>(2);
		map.put("a", "1");
		assertTrue(map.containsKey("a"));
		assertTrue(map.containsValue("1"));
		assertFalse(map.containsValue("2"));
	}

	@Test
	void clearEmptiesMap()
	{
		MiniMap<String, String> map = new MiniMap<>(2);
		map.put("a", "1");
		map.put("b", "2");
		map.clear();
		assertTrue(map.isEmpty());
		assertNull(map.get("a"));
		map.put("c", "3");
		assertEquals("3", map.get("c"));
	}

	@Test
	void copyConstructorCopiesEntries()
	{
		Map<String, String> source = new HashMap<>();
		source.put("a", "1");
		source.put("b", "2");
		MiniMap<String, String> map = new MiniMap<>(source, 4);
		assertEquals(2, map.size());
		assertEquals("1", map.get("a"));
		assertEquals("2", map.get("b"));
		assertFalse(map.isFull());
	}

	@Test
	void keySetIteratesAllKeys()
	{
		MiniMap<String, String> map = new MiniMap<>(4);
		map.put("a", "1");
		map.put("b", "2");
		map.put("c", "3");
		assertEquals(3, map.keySet().size());
		assertEquals(new HashSet<>(List.of("a", "b", "c")), new HashSet<>(map.keySet()));
	}

	@Test
	void keySetIteratorNextPastEndThrows()
	{
		MiniMap<String, String> map = new MiniMap<>(2);
		map.put("a", "1");
		Iterator<String> it = map.keySet().iterator();
		assertEquals("a", it.next());
		assertFalse(it.hasNext());
		assertThrows(NoSuchElementException.class, it::next);
	}

	@Test
	void keySetIteratorRemoveRemovesCurrentKey()
	{
		MiniMap<String, String> map = new MiniMap<>(3);
		map.put("a", "1");
		map.put("b", "2");
		Iterator<String> it = map.keySet().iterator();
		String first = it.next();
		it.remove();
		assertEquals(1, map.size());
		assertFalse(map.containsKey(first));
	}

	@Test
	void valuesReturnsValuesByIndex()
	{
		MiniMap<String, String> map = new MiniMap<>(3);
		map.put("a", "1");
		map.put("b", "2");
		assertEquals(2, map.values().size());
		assertEquals(new HashSet<>(List.of("1", "2")), new HashSet<>(map.values()));
		assertThrows(IndexOutOfBoundsException.class, () -> ((List<String>)map.values()).get(2));
	}

	@Test
	void entrySetIteratesEntriesAndSetValueWritesThrough()
	{
		MiniMap<String, String> map = new MiniMap<>(3);
		map.put("a", "1");
		map.put("b", "2");
		assertEquals(2, map.entrySet().size());
		Map<String, String> seen = new HashMap<>();
		for (Map.Entry<String, String> e : map.entrySet())
		{
			seen.put(e.getKey(), e.getValue());
			if ("a".equals(e.getKey())) assertEquals("1", e.setValue("changed"));
		}
		assertEquals(Map.of("a", "1", "b", "2"), seen);
		assertEquals("changed", map.get("a"));
	}

	@Test
	void entrySetIteratorNextPastEndThrows()
	{
		MiniMap<String, String> map = new MiniMap<>(2);
		Iterator<Map.Entry<String, String>> it = map.entrySet().iterator();
		assertFalse(it.hasNext());
		assertThrows(NoSuchElementException.class, it::next);
	}

	@Test
	void entrySetIteratorRemoveRemovesEntryAndUpdatesSize()
	{
		MiniMap<String, String> map = new MiniMap<>(3);
		map.put("a", "1");
		map.put("b", "2");
		Iterator<Map.Entry<String, String>> it = map.entrySet().iterator();
		String removedKey = it.next().getKey();
		it.remove();
		assertFalse(map.containsKey(removedKey));
		assertEquals(1, map.size());
		List<String> remaining = new ArrayList<>();
		while (it.hasNext())
			remaining.add(it.next().getKey());
		assertEquals(1, remaining.size());
	}

	@Test
	void toStringListsEntries()
	{
		MiniMap<String, String> map = new MiniMap<>(2);
		map.put("a", "1");
		map.put("b", "2");
		assertEquals("MiniMap[size:2,values:{a:1,b:2}]", map.toString());
	}
}
