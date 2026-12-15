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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Set;

import org.json.JSONObject;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.Undefined;

/**
 * The exception of the Servoy runtime with its error codes and messages, the
 * scope names of variables and methods, the map view on a json object, and the
 * conversion between javascript objects and maps.
 */
@SuppressWarnings("nls")
class ExceptionsScopesAndMapsTest {
	@Nested
	class Exceptions {
		@Test
		void anErrorCodeGivesItsMessageWithTheValues() {
			assertEquals("Server crm not found",
					new ServoyException(ServoyException.InternalCodes.SERVER_NOT_FOUND, new Object[] { "crm" })
							.getMessage());
			assertEquals("Table orders is missing",
					new ServoyException(ServoyException.InternalCodes.TABLE_NOT_FOUND, new Object[] { "orders" })
							.getMessage());
			assertEquals("Record is locked", new ServoyException(ServoyException.RECORD_LOCKED).getMessage());
			assertEquals("Record validation failed: name is empty",
					new ServoyException(ServoyException.RECORD_VALIDATION_FAILED, new Object[] { "name is empty" })
							.getMessage());
		}

		@Test
		void someMessagesAreFixedTexts() {
			assertEquals("Bad SQL syntax", new ServoyException(ServoyException.BAD_SQL_SYNTAX).getMessage());
			assertEquals("Operation cancelled",
					new ServoyException(ServoyException.InternalCodes.OPERATION_CANCELLED).getMessage());
			assertEquals("Connection pool for server crm exhausted",
					new ServoyException(ServoyException.InternalCodes.CONNECTION_POOL_EXHAUSTED, new Object[] { "crm" })
							.getMessage());
			assertEquals("Update/insert failed, unexpected nr of records affected: expected 1, actual 0",
					new ServoyException(ServoyException.UNEXPECTED_UPDATE_COUNT, new Object[] { "1", "0" })
							.getMessage());
			assertEquals(
					"Old repository found in the database. Repository version: 40, software version: 50. Upgrade the repository first.",
					new ServoyException(ServoyException.InternalCodes.ERROR_OLD_REPOSITORY_IN_DB,
							new Object[] { "40", "50" }).getMessage());
			assertEquals("custom", new ServoyException(ServoyException.InternalCodes.CUSTOM_REPOSITORY_ERROR,
					new Object[] { "custom" }).getMessage());
			assertEquals("",
					new ServoyException(ServoyException.InternalCodes.CUSTOM_REPOSITORY_ERROR, new Object[] { null })
							.getMessage());
		}

		@Test
		void anInvalidInputNamesTheMessageOfItsCause() {
			ServoyException invalid = new ServoyException(ServoyException.INVALID_INPUT);
			assertEquals("Invalid input", invalid.getMessage());

			invalid.initCause(new IllegalArgumentException("not a number"));
			assertEquals("Invalid input, not a number", invalid.js_getMessage());
		}

		@Test
		void anUnknownCodeIsNamedWithItsNumber() {
			assertEquals("Unknown errorCode 999", new ServoyException(999).getMessage());
		}

		@Test
		void withoutAnErrorCodeTheCauseGivesTheMessage() {
			ServoyException wrapped = new ServoyException();
			wrapped.initCause(new IllegalStateException("broken"));

			assertEquals("java.lang.IllegalStateException: broken", wrapped.getMessage());
			assertEquals("Unknown errorCode 0", new ServoyException().getMessage(), "no code and no cause");
			assertEquals("ServoyException", new ServoyException().toString());
			assertTrue(new ServoyException(ServoyException.RECORD_LOCKED).toString().contains("Record is locked"));
		}

		@Test
		void theErrorCodeIsFoundInTheCausesToo() {
			ServoyException inner = new ServoyException(ServoyException.DEADLOCK);
			ServoyException outer = new ServoyException();
			outer.initCause(inner);

			assertEquals(0, outer.getErrorCode());
			assertEquals(0, outer.js_getErrorCode());
			assertEquals(ServoyException.DEADLOCK, outer.findErrorCode());
			assertTrue(outer.hasErrorCode(ServoyException.DEADLOCK));
			assertFalse(outer.hasErrorCode(ServoyException.BAD_SQL_SYNTAX));
			assertEquals(0, new ServoyException().findErrorCode());
		}

		@Test
		void theContextAndStackTraceAreGivenToScripts() {
			ServoyException exception = new ServoyException(ServoyException.SAVE_FAILED).setContext("orders form");

			assertEquals("orders form", exception.js_getContext());
			assertEquals("orders form", exception.getContext());
			assertTrue(exception.js_getStackTrace().contains(ExceptionsScopesAndMapsTest.class.getName()),
					exception.js_getStackTrace());
			assertTrue(exception.js_isServoyException());
			// no script frames: null, or empty when an other test of the thread left a
			// rhino context entered
			String scriptStack = exception.getScriptStackTrace();
			assertTrue(scriptStack == null || scriptStack.isEmpty(), "no script was running: " + scriptStack);
		}

		@Test
		void anExceptionMadeWhileAScriptRunsKnowsTheScriptStack() {
			Context cx = Context.enter();
			try {
				Scriptable scope = cx.initStandardObjects();
				scope.put("make", scope, new org.mozilla.javascript.BaseFunction() {
					@Override
					public Object call(Context c, Scriptable s, Scriptable thisObj, Object[] args) {
						return new ServoyException(ServoyException.SAVE_FAILED).getScriptStackTrace();
					}
				});
				Object stack = cx.evaluateString(scope, "function outer() { return make(); }\nouter();", "orders.js", 1,
						null);

				assertTrue(String.valueOf(stack).contains("orders.js"), String.valueOf(stack));
			} finally {
				Context.exit();
			}
		}
	}

	@Nested
	class Scopes {
		@ParameterizedTest
		@CsvSource({ //
				"globals.counter, globals, counter", //
				"scopes.crm.total, crm, total", //
				"orders.globals.x, globals, x", //
				"forms.orders.globals.x, , forms.orders.globals.x", //
				"orders.scopes.crm.y, crm, y", //
				"plain, , plain", //
				"scopes.onlyscope, , scopes.onlyscope" })
		void anIdIsSplitInItsScopeAndName(String id, String scope, String name) {
			Pair<String, String> split = ScopesUtils.getVariableScope(id);

			assertEquals(scope, split.getLeft());
			assertEquals(name, split.getRight());
		}

		@Test
		void aScopeStringIsBuiltFromItsScopeAndName() {
			assertEquals("scopes.crm.total", ScopesUtils.getScopeString("crm", "total"));
			assertEquals("total", ScopesUtils.getScopeString(null, "total"));
			assertEquals("scopes.globals.x", ScopesUtils.getScopeString(new Pair<>("globals", "x")));
			assertNull(ScopesUtils.getScopeString((Pair<String, String>) null));
			assertNull(ScopesUtils.getScopeString((com.servoy.j2db.persistence.ISupportScope) null));
			assertNull(ScopesUtils.getVariableScope(null));
		}

		@Test
		void onlyGlobalsAndScopesAreVariableScopes() {
			assertTrue(ScopesUtils.isVariableScope("globals.x"));
			assertTrue(ScopesUtils.isVariableScope("scopes.crm.x"));
			assertFalse(ScopesUtils.isVariableScope("forms.orders.x"));
			assertFalse(ScopesUtils.isVariableScope(null));
		}

		@Test
		void aDestructuredNameIsTakenFromTheObjectOrArray() {
			Context cx = Context.enter();
			try {
				Scriptable scope = cx.initStandardObjects();
				Scriptable object = (Scriptable) cx.evaluateString(scope, "({a: 1, b: 'two'})", "test", 1, null);
				Scriptable array = (Scriptable) cx.evaluateString(scope, "[10, 20]", "test", 1, null);

				assertEquals("two", ScopesUtils.destructureObject(object, "{ a, b = 5 }", "b"));
				assertSame(Undefined.instance, ScopesUtils.destructureObject(object, "{ a, c }", "c"));
				assertEquals(Integer.valueOf(20), ScopesUtils.destructureObject(array, "[x, y]", "y"));
				assertSame(Undefined.instance, ScopesUtils.destructureObject(array, "[x, y, z]", "z"));
				assertNull(ScopesUtils.destructureObject(object, "{ a }", "other"), "not in the pattern");
				assertNull(ScopesUtils.destructureObject(null, "{ a }", "a"));
			} finally {
				Context.exit();
			}
		}
	}

	@Nested
	class JsonMaps {
		@Test
		void theMapReadsAndChangesItsJson() {
			JSONWrapperMap<Object> map = new JSONWrapperMap<>("{a:1,b:'x'}");

			assertEquals(2, map.size());
			assertEquals(Set.of("a", "b"), map.keySet());
			assertEquals(Integer.valueOf(1), map.get("a"));
			assertTrue(map.containsKey("b"));
			assertFalse(map.containsKey(Integer.valueOf(1)));
			assertNull(map.get(Integer.valueOf(1)));

			assertEquals("x", map.put("b", "y"));
			assertEquals("y", map.getJson().get("b"));
			assertEquals(Integer.valueOf(1), map.remove("a"));
			assertNull(map.remove(Integer.valueOf(1)));
			assertEquals(1, map.size());
			assertTrue(map.toString().contains("\"b\":\"y\""), map.toString());
		}

		@Test
		void theEntriesAreLiveViewsOnTheJson() {
			JSONWrapperMap<Object> map = new JSONWrapperMap<>(new JSONObject("{a:1}"));

			Map.Entry<String, Object> entry = map.entrySet().iterator().next();
			assertEquals("a", entry.getKey());
			assertEquals(Integer.valueOf(1), entry.getValue());
			entry.setValue("changed");
			assertEquals("changed", map.get("a"));
		}

		@Test
		void mergedMapsTakeTheSecondValueAndMergeNestedMaps() {
			JSONWrapperMap<Object> first = new JSONWrapperMap<>("{a:1,keep:'x',nested:{p:1,q:1}}");
			JSONWrapperMap<Object> second = new JSONWrapperMap<>("{a:2,nested:{q:2}}");

			JSONWrapperMap<?> merged = JSONWrapperMap.mergeMaps(first, second);

			assertEquals(Integer.valueOf(2), merged.get("a"));
			assertEquals("x", merged.get("keep"));
			assertSame(first, JSONWrapperMap.mergeMaps(first, null));
			assertSame(second, JSONWrapperMap.mergeMaps(null, second));
		}
	}
}
