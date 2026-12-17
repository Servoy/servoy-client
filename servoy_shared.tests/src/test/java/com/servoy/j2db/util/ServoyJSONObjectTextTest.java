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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.Date;
import java.util.List;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

/**
 * The text form of a {@link ServoyJSONObject} as solution files use it: keys
 * sorted, with or without quotes around the keys, with or without brackets and
 * new lines, newlines inside strings, dates in iso format, equality on that
 * text, a clone and the java serialization, and the deep merge of json objects
 * and arrays.
 */
@SuppressWarnings("nls")
class ServoyJSONObjectTextTest {
	@Test
	void theKeysAreSortedAndQuotedUnlessAskedOtherwise() {
		ServoyJSONObject json = new ServoyJSONObject(false, false);
		json.put("b", 2);
		json.put("a", "x");
		assertEquals("{\"a\":\"x\",\"b\":2}", json.toString());
		json.setNoQuotes(true);
		assertEquals("{a:\"x\",b:2}", json.toString());
		assertEquals("a:\"x\",b:2", json.toString(true), "without brackets");
		assertEquals(List.of("a", "b"), List.copyOf(Utils.asList(json.keys())));
	}

	@Test
	void newLinesIndentEachLevel() {
		ServoyJSONObject json = new ServoyJSONObject(true, true);
		json.put("list", new JSONArray(List.of(1, 2)));
		json.put("name", "n");
		assertEquals("{\n    list:[\n        1,\n        2\n    ],\n    name:\"n\"\n}", json.toString());
	}

	@Test
	void nestedObjectsListsArraysAndDatesAreWritten() {
		ServoyJSONObject json = new ServoyJSONObject(false, false);
		json.put("nested", new JSONObject(Map.of("k", true)));
		json.put("list", List.of("a"));
		json.put("array", new int[] { 1 });
		json.put("nothing", JSONObject.NULL);
		Date date = new Date(0);
		json.put("date", date);
		String text = json.toString();
		assertTrue(text.contains("\"nested\":{\"k\":true}"), text);
		assertTrue(text.contains("\"list\":[\"a\"]"), text);
		assertTrue(text.contains("\"array\":[1]"), text);
		assertTrue(text.contains("\"nothing\":null"), text);
		String iso = text.substring(text.indexOf("\"date\":\"") + 8,
				text.indexOf('"', text.indexOf("\"date\":\"") + 8));
		assertEquals(date, ServoyJSONObject.parseDate(iso), "the iso text parses back to the date");
		assertNull(ServoyJSONObject.parseDate("not a date"));
		assertNull(ServoyJSONObject.parseDate(null));
	}

	@Test
	void dataWithoutBracketsIsReadAndANewlineInAStringKept() {
		ServoyJSONObject json = new ServoyJSONObject("a:1,b:\"two\"", true);
		assertEquals(1, json.getInt("a"));
		assertTrue(json.isNoBrackets());

		ServoyJSONObject multiLine = new ServoyJSONObject("{text:\"line1\nline2\"}", false, true, true);
		assertEquals("line1\nline2", multiLine.getString("text"));
		assertTrue(multiLine.toString().contains("line1\\\nline2"),
				"written as a backslash and a real newline: " + multiLine);
		assertEquals("line1\nline2", new ServoyJSONObject(multiLine.toString(), false, true, true).getString("text"),
				"and read back");
	}

	@Test
	void anEscapedNewlineInAStringBecomesARealOne() {
		assertEquals("{\"t\":\"a\\\nb\"}", ServoyJSONObject.replaceEmbeddedStringEscapedNewlines("{\"t\":\"a\\nb\"}"));
		assertEquals("a\\nb", ServoyJSONObject.replaceEmbeddedStringEscapedNewlines("a\\nb"),
				"outside a string it stays");
		assertEquals("plain", ServoyJSONObject.replaceEmbeddedStringEscapedNewlines("plain"));
		assertNull(ServoyJSONObject.replaceEmbeddedStringEscapedNewlines(null));
	}

	@Test
	void objectsWithTheSameContentAndFlagsAreEqualAndACloneIsEqual() {
		ServoyJSONObject one = new ServoyJSONObject(true, false);
		one.put("a", 1);
		ServoyJSONObject other = new ServoyJSONObject(true, false);
		other.put("a", 1);
		assertEquals(one, other);
		other.put("b", 2);
		assertNotEquals(one, other);
		assertNotEquals(one, new JSONObject(Map.of("a", 1)), "only another ServoyJSONObject");

		ServoyJSONObject clone = one.clone();
		assertNotSame(one, clone);
		assertEquals(one, clone);
		assertTrue(clone.isNoQuotes());
		assertFalse(clone.isNewLines());
	}

	@Test
	void aSerializedObjectKeepsItsContentAndFlags() throws Exception {
		ServoyJSONObject json = new ServoyJSONObject(true, true);
		json.put("a", 1);
		json.put("nested", new JSONObject(Map.of("k", "v")));
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
			out.writeObject(json);
		}
		ServoyJSONObject copy;
		try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
			copy = (ServoyJSONObject) in.readObject();
		}
		assertEquals(1, copy.getInt("a"));
		assertEquals("v", copy.getJSONObject("nested").getString("k"));
		assertTrue(copy.isNoQuotes());
		assertTrue(copy.isNewLines());
	}

	@Test
	void aMergeCopiesDeepAndOverwritesValues() {
		JSONObject source = new JSONObject("{a:{x:1},list:[{y:2},3],v:'s'}");
		JSONObject destination = new JSONObject("{a:{z:9},list:[{w:4}],v:'old',keep:true}");
		ServoyJSONObject.mergeAndDeepCloneJSON(source, destination);
		assertEquals(1, destination.getJSONObject("a").getInt("x"));
		assertEquals(9, destination.getJSONObject("a").getInt("z"), "merged, not replaced");
		assertEquals(2, destination.getJSONArray("list").getJSONObject(0).getInt("y"));
		assertEquals(4, destination.getJSONArray("list").getJSONObject(0).getInt("w"));
		assertEquals(3, destination.getJSONArray("list").getInt(1));
		assertEquals("s", destination.getString("v"));
		assertTrue(destination.getBoolean("keep"));
		assertNotSame(source.getJSONObject("a"), destination.getJSONObject("a"));

		JSONObject clone = assertInstanceOf(JSONObject.class, ServoyJSONObject.deepCloneJSONArrayOrObj(source));
		assertNotSame(source.getJSONObject("a"), clone.getJSONObject("a"));
		assertEquals(1, clone.getJSONObject("a").getInt("x"));
	}

	@Test
	void jsonValuesBecomeJavaValues() {
		assertInstanceOf(Map.class, ServoyJSONObject.toJava(new JSONObject()));
		assertInstanceOf(List.class, ServoyJSONObject.toJava(new JSONArray()));
		assertNull(ServoyJSONObject.toJava(JSONObject.NULL));
		assertEquals("s", ServoyJSONObject.toJava("s"));
	}
}
