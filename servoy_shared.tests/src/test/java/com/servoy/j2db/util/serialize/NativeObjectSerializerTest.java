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

package com.servoy.j2db.util.serialize;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.jabsorb.serializer.UnmarshallException;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.Undefined;

import com.servoy.j2db.scripting.JSMap;

/**
 * The {@link NativeObjectSerializer} that writes javascript objects and arrays
 * as json and reads them back: nested values, functions left out, number keys,
 * arrays as java arrays, and the old format with a javaClass hint and prefixed
 * property names.
 */
@SuppressWarnings("nls")
class NativeObjectSerializerTest {
	private Context cx;
	private Scriptable scope;
	private JSONSerializerWrapper wrapper;

	@BeforeEach
	void setUp() {
		cx = Context.enter();
		scope = cx.initStandardObjects();
		wrapper = new JSONSerializerWrapper(false);
	}

	@AfterEach
	void tearDown() {
		Context.exit();
	}

	private Object js(String source) {
		return cx.evaluateString(scope, source, "test", 1, null);
	}

	@Test
	void anObjectIsWrittenWithoutItsFunctions() throws Exception {
		JSONObject json = assertInstanceOf(JSONObject.class, wrapper
				.toJSON(js("({a: 1, b: 'x', c: [1, 'two', null], d: {e: true}, f: function() {}, 3: 'three'})")));
		assertEquals(1, json.getInt("a"));
		assertEquals("x", json.getString("b"));
		assertEquals("three", json.getString("3"), "a number key as text");
		assertTrue(json.getJSONObject("d").getBoolean("e"));
		JSONArray c = json.getJSONArray("c");
		assertEquals(3, c.length());
		assertTrue(c.isNull(2));
		assertFalse(json.has("f"), "functions are left out");
	}

	@Test
	void anObjectIsReadBackAsAMapWithArrays() throws Exception {
		Object json = wrapper.toJSON(js("({a: 1, c: [1, 'two'], d: {e: true}, 3: 'three'})"));
		JSMap<?, ?> map = assertInstanceOf(JSMap.class, wrapper.fromJSON(json.toString()));
		assertEquals(Integer.valueOf(1), map.get("a"));
		assertEquals("three", map.get(Integer.valueOf(3)), "a number key is a number again");
		assertArrayEquals(new Object[] { Integer.valueOf(1), "two" }, (Object[]) map.get("c"));
		assertEquals(Boolean.TRUE, ((JSMap<?, ?>) map.get("d")).get("e"));
	}

	@Test
	void anArrayIsWrittenAndReadAsAnArray() throws Exception {
		JSONArray json = assertInstanceOf(JSONArray.class, wrapper.toJSON(js("[1, 'a', {x: 2}]")));
		assertEquals(3, json.length());
		assertEquals(2, json.getJSONObject(2).getInt("x"));
		Object[] back = assertInstanceOf(Object[].class, wrapper.fromJSON(json.toString()));
		assertEquals(Integer.valueOf(1), back[0]);
		assertEquals("a", back[1]);
		assertEquals(Integer.valueOf(2), ((JSMap<?, ?>) back[2]).get("x"));
	}

	@Test
	void theOldFormatWithAClassHintIsRead() throws Exception {
		JSMap<?, ?> map = assertInstanceOf(JSMap.class, wrapper.fromJSON(
				"{\"javaClass\":\"org.mozilla.javascript.NativeObject\",\"_a\":1,\"b\":2,\"u\":{\"javaClass\":\"org.mozilla.javascript.Undefined\"}}"));
		assertEquals(Integer.valueOf(1), map.get("a"), "the property mark is taken off");
		assertEquals(Integer.valueOf(2), map.get("b"));
		assertSame(Undefined.instance, map.get("u"));
		assertFalse(map.containsKey("javaClass"));
	}

	@Test
	void theSerializerOnlyTakesJavascriptObjectsAndJson() throws Exception {
		NativeObjectSerializer serializer = new NativeObjectSerializer();
		assertEquals(4, serializer.getSerializableClasses().length);
		assertEquals(4, serializer.getJSONClasses().length);
		assertThrows(org.jabsorb.serializer.MarshallException.class, () -> serializer.marshall(null, null, "text"));
		assertThrows(UnmarshallException.class, () -> serializer.tryUnmarshall(null, null, "text"));
		assertSame(org.jabsorb.serializer.ObjectMatch.OKAY, serializer.tryUnmarshall(null, null, new JSONObject()));
		assertSame(org.jabsorb.serializer.ObjectMatch.OKAY, serializer.tryUnmarshall(null, null, new JSONArray()));
	}
}
