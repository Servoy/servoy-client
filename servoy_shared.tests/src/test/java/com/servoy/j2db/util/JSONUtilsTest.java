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
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.Comparator;
import java.util.List;

import org.json.JSONArray;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link ServoyJSONArray} and {@link SortedJSONObject}.
 */
@SuppressWarnings("nls")
class JSONUtilsTest
{
	// ---------------------------------------------------------------- ServoyJSONArray

	@Test
	void toStringPutsEveryElementOnItsOwnLine()
	{
		assertEquals("[]", new ServoyJSONArray().toString());
		assertEquals("[\n1,\n\"a\"\n]", new ServoyJSONArray(List.of(1, "a")).toString());
	}

	@Test
	void constructors()
	{
		assertEquals(2, new ServoyJSONArray("[1,2]").length());
		assertEquals(3, new ServoyJSONArray(new int[] { 1, 2, 3 }).length());
		assertEquals(1, new ServoyJSONArray(new org.json.JSONTokener("[true]")).length());
	}

	@Test
	void insertAtIndex()
	{
		JSONArray original = new JSONArray("[\"a\",\"c\"]");

		ServoyJSONArray inserted = ServoyJSONArray.insertAtIndexInJSONArray(original, 1, "b");

		assertEquals("\"a\",\"b\",\"c\"", inserted.join(","));
		assertEquals("\"x\",\"a\",\"c\"", ServoyJSONArray.insertAtIndexInJSONArray(original, 0, "x").join(","));
		assertEquals("\"a\",\"c\",\"z\"", ServoyJSONArray.insertAtIndexInJSONArray(original, 2, "z").join(","));
		assertEquals(2, original.length(), "the original is not changed");
	}

	@Test
	void removeIndex()
	{
		JSONArray original = new JSONArray("[\"a\",\"b\",\"c\"]");

		assertEquals("\"a\",\"c\"", ServoyJSONArray.removeIndexFromJSONArray(original, 1).join(","));
		assertEquals("\"b\",\"c\"", ServoyJSONArray.removeIndexFromJSONArray(original, 0).join(","));
		assertEquals("\"a\",\"b\"", ServoyJSONArray.removeIndexFromJSONArray(original, 2).join(","));
	}

	@Test
	void javaSerializationRoundTrip() throws Exception
	{
		ServoyJSONArray original = new ServoyJSONArray(List.of(1, "two", true));

		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ObjectOutputStream out = new ObjectOutputStream(bytes))
		{
			out.writeObject(original);
		}
		ServoyJSONArray copy;
		try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray())))
		{
			copy = (ServoyJSONArray)in.readObject();
		}

		assertEquals(original.join(","), copy.join(","));
		assertEquals(3, copy.length());
	}

	// ---------------------------------------------------------------- SortedJSONObject

	@Test
	void keySetFollowsTheComparator()
	{
		SortedJSONObject json = new SortedJSONObject("{\"b\":1,\"a\":2,\"c\":3}");

		assertEquals(List.of("a", "b", "c"), List.copyOf(json.keySet()), "natural order without a comparator");

		json.setKeysComparator(Comparator.reverseOrder());
		assertEquals(List.of("c", "b", "a"), List.copyOf(json.keySet()));
		assertSame(json.keySet(), json.keySet(), "the sorted key set is cached");
	}

	@Test
	void everyChangeResetsTheSortedKeyCache()
	{
		SortedJSONObject json = new SortedJSONObject("{}");
		json.setKeysComparator(Comparator.naturalOrder());

		json.put("m", true);
		json.put("d", 1.5d);
		json.put("i", 3);
		json.put("l", 4L);
		json.put("o", "object");
		json.put("c", List.of(1));
		json.put("p", java.util.Map.of("k", "v"));
		json.putOnce("x", "once");
		json.putOpt("y", "opt");
		json.putOpt("skipped", null);

		assertEquals(List.of("c", "d", "i", "l", "m", "o", "p", "x", "y"), List.copyOf(json.keySet()));

		assertEquals("object", json.remove("o"));
		assertEquals(List.of("c", "d", "i", "l", "m", "p", "x", "y"), List.copyOf(json.keySet()));
		assertEquals(Comparator.naturalOrder(), json.getKeysComparator());
	}
}
