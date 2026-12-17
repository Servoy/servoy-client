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

package com.servoy.j2db.scripting;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.ScriptRuntime;
import org.mozilla.javascript.Scriptable;

/**
 * A java array as javascript array ({@link ServoyNativeArray}): unwrapped again
 * to an array of its component type, to an object array when a script put
 * another kind of value in it, and not at all when a script gave it named
 * properties.
 */
@SuppressWarnings("nls")
class ServoyNativeArrayTest {
	private Scriptable scope;

	@BeforeEach
	void setUp() {
		scope = Context.enter().initStandardObjects();
	}

	@AfterEach
	void tearDown() {
		Context.exit();
	}

	private ServoyNativeArray array(Object[] values, Class<?> componentType) {
		ServoyNativeArray array = new ServoyNativeArray(values, componentType);
		ScriptRuntime.setBuiltinProtoAndParent(array, scope, org.mozilla.javascript.TopLevel.Builtins.Array);
		return array;
	}

	@Test
	void itIsUnwrappedToItsComponentType() {
		ServoyNativeArray array = array(new Object[] { "a", "b" }, String.class);
		String[] unwrapped = assertInstanceOf(String[].class, array.unwrap());
		assertArrayEquals(new String[] { "a", "b" }, unwrapped);
	}

	@Test
	void anotherKindOfValueGivesAnObjectArray() {
		ServoyNativeArray array = array(new Object[] { "a", "b" }, String.class);
		array.put(1, array, Integer.valueOf(3));
		array.put(3, array, "d");
		Object[] unwrapped = (Object[]) array.unwrap();
		assertEquals(Object[].class, unwrapped.getClass());
		assertArrayEquals(new Object[] { "a", Integer.valueOf(3), null, "d" }, unwrapped, "a gap is null");
	}

	@Test
	void namedPropertiesKeepItAJavascriptArray() {
		ServoyNativeArray array = array(new Object[] { "a" }, String.class);
		array.put("extra", array, "x");
		assertSame(array, array.unwrap());
	}
}
