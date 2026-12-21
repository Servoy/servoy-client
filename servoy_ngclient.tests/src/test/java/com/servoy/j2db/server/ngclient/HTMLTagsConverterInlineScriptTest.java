/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2026 Servoy BV

 This program is free software; you can redistribute it and/or modify it under
 the terms of the Mozilla Public License, v. 2.0. If a copy of the MPL was not
 distributed with this file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

package com.servoy.j2db.server.ngclient;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.stream.Stream;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.FlattenedSolution;

/**
 * Tests that browser supplied argument values cannot change the structure of an inline script (SVY-21992).
 * The decrypted script is evaluated in a plain Rhino scope that defines pwned() and forms.f.m(...).
 */
class HTMLTagsConverterInlineScriptTest
{
	private static final String SETUP = "var pwnedCalled = false; function pwned() { pwnedCalled = true; return ''; }" +
		" var recorded = []; var forms = { f: { m: function() { recorded.push(Array.prototype.slice.call(arguments)); } } };";

	/** Result of evaluating an inline script in the test scope. */
	private record Outcome(boolean pwnedCalled, int callCount, Object[] firstCallArgs)
	{
	}

	private static String decrypt(String script, JSONObject params)
	{
		FlattenedSolution fs = new FlattenedSolution();
		String token;
		try
		{
			token = fs.getEncryptionHandler().encryptScript(script);
		}
		catch (Exception e)
		{
			throw new IllegalStateException("Could not encrypt test script", e);
		}
		assertNotNull(token, "encryptScript should return a token");
		return HTMLTagsConverter.decryptInlineScript(token, params, fs);
	}

	private static Outcome evaluate(String javascript, int argCount)
	{
		Context cx = Context.enter();
		try
		{
			Scriptable scope = cx.initStandardObjects();
			cx.evaluateString(scope, SETUP, "setup", 1, null);
			cx.evaluateString(scope, javascript, "inline", 1, null);
			boolean pwned = Context.toBoolean(cx.evaluateString(scope, "pwnedCalled", "check", 1, null));
			int calls = (int)Context.toNumber(cx.evaluateString(scope, "recorded.length", "check", 1, null));
			Object[] args = new Object[argCount];
			if (calls > 0)
			{
				for (int i = 0; i < argCount; i++)
				{
					Object value = cx.evaluateString(scope, "recorded[0][" + i + "]", "check", 1, null);
					args[i] = value instanceof CharSequence ? value.toString() : value;
				}
			}
			return new Outcome(pwned, calls, args);
		}
		finally
		{
			Context.exit();
		}
	}

	private static String runSingle(String value)
	{
		String javascript = decrypt("forms.f.m(browser:v)", new JSONObject().put("v", value));
		assertNotNull(javascript, "decryptInlineScript should return a script");
		Outcome outcome = evaluate(javascript, 1);
		assertAll("value '" + value + "'",
			() -> assertFalse(outcome.pwnedCalled(), "pwned() must never be called"),
			() -> assertEquals(1, outcome.callCount(), "m must be called exactly once"));
		return (String)outcome.firstCallArgs()[0];
	}

	static Stream<Arguments> stringValues()
	{
		return Stream.of(
			Arguments.of("injection with statement", "x'); pwned(); ('"),
			Arguments.of("injection with expression", "'+pwned()+'"),
			Arguments.of("single backslash", "\\"),
			Arguments.of("backslash breakout with comment", "\\'); pwned(); //"),
			Arguments.of("apostrophe", "O'Brien"),
			Arguments.of("CR", "a\rb"),
			Arguments.of("LF", "a\nb"),
			Arguments.of("multi line", "line1\nline2"),
			Arguments.of("U+2028", "a\u2028b"),
			Arguments.of("U+2029", "a\u2029b"),
			Arguments.of("NUL", "a\0b"),
			Arguments.of("double quote", "say \"hi\""),
			Arguments.of("closing script tag", "</script>"),
			Arguments.of("line comment", "//"),
			Arguments.of("block comment start", "/*"),
			Arguments.of("empty string", ""),
			Arguments.of("plain text", "hello world"));
	}

	@Nested
	class StringValues
	{
		@ParameterizedTest(name = "{0}")
		@MethodSource("com.servoy.j2db.server.ngclient.HTMLTagsConverterInlineScriptTest#stringValues")
		void valueReachesScriptUnchanged(String description, String value)
		{
			assertEquals(value, runSingle(value), "m must receive exactly the original string (" + description + ")");
		}

		@Test
		void apostropheIsEscapedInScriptText()
		{
			String javascript = decrypt("forms.f.m(browser:v)", new JSONObject().put("v", "O'Brien"));
			assertEquals("forms.f.m('O\\'Brien')", javascript, "apostrophe must be backslash escaped inside the literal");
		}
	}

	@Nested
	class Substitution
	{
		@Test
		void prefixNamesGetTheirOwnValue()
		{
			String javascript = decrypt("forms.f.m(browser:a, browser:ab)", new JSONObject().put("a", "x").put("ab", "y"));
			assertNotNull(javascript, "script should be returned");
			Outcome outcome = evaluate(javascript, 2);
			assertAll(
				() -> assertFalse(outcome.pwnedCalled(), "pwned() must not be called"),
				() -> assertEquals("x", outcome.firstCallArgs()[0], "browser:a gets value of a"),
				() -> assertEquals("y", outcome.firstCallArgs()[1], "browser:ab gets value of ab"));
		}

		@Test
		void prefixNamesInReverseOrderGetTheirOwnValue()
		{
			String javascript = decrypt("forms.f.m(browser:ab, browser:a)", new JSONObject().put("a", "x").put("ab", "y"));
			assertNotNull(javascript, "script should be returned");
			Outcome outcome = evaluate(javascript, 2);
			assertAll(
				() -> assertEquals("y", outcome.firstCallArgs()[0], "browser:ab gets value of ab"),
				() -> assertEquals("x", outcome.firstCallArgs()[1], "browser:a gets value of a"));
		}

		@Test
		void insertedValueIsNotSubstitutedAgain()
		{
			String javascript = decrypt("forms.f.m(browser:v, browser:w)", new JSONObject().put("v", "browser:w").put("w", "real"));
			assertNotNull(javascript, "script should be returned");
			Outcome outcome = evaluate(javascript, 2);
			assertAll(
				() -> assertEquals("browser:w", outcome.firstCallArgs()[0], "value of v must stay literal"),
				() -> assertEquals("real", outcome.firstCallArgs()[1], "w gets its own value"));
		}

		@Test
		void missingKeyReturnsNull()
		{
			assertNull(decrypt("forms.f.m(browser:v)", new JSONObject()), "missing key should give null without exception");
		}

		@Test
		void scriptWithoutArgumentsIsReturnedAsIs()
		{
			assertEquals("forms.f.m(1)", decrypt("forms.f.m(1)", new JSONObject()), "script without browser arguments is unchanged");
		}
	}

	@Nested
	class NonStringValues
	{
		@Test
		void numberBooleanAndNullKeepTheirType()
		{
			String javascript = decrypt("forms.f.m(browser:n, browser:b, browser:z)",
				new JSONObject().put("n", 42).put("b", true).put("z", JSONObject.NULL));
			assertNotNull(javascript, "script should be returned");
			Outcome outcome = evaluate(javascript, 3);
			assertAll(
				() -> assertFalse(outcome.pwnedCalled(), "pwned() must not be called"),
				() -> assertEquals(42, ((Number)outcome.firstCallArgs()[0]).intValue(), "number"),
				() -> assertEquals(Boolean.TRUE, outcome.firstCallArgs()[1], "boolean"),
				() -> assertNull(outcome.firstCallArgs()[2], "JSONObject.NULL renders as null"));
		}

		@Test
		void jsonObjectAndArrayEvaluateWithoutError()
		{
			String javascript = decrypt("forms.f.m(browser:o, browser:a)",
				new JSONObject().put("o", new JSONObject().put("k", "v")).put("a", new JSONArray().put(1).put("two")));
			assertNotNull(javascript, "script should be returned");
			Outcome outcome = evaluate(javascript, 2);
			assertAll(
				() -> assertFalse(outcome.pwnedCalled(), "pwned() must not be called"),
				() -> assertEquals(1, outcome.callCount(), "m must be called once"));
		}

		@Test
		void stringInsideJsonObjectCannotInject()
		{
			String javascript = decrypt("forms.f.m(browser:o)",
				new JSONObject().put("o", new JSONObject().put("k", "'); pwned(); ('")));
			assertNotNull(javascript, "script should be returned");
			Outcome outcome = evaluate(javascript, 1);
			assertAll(
				() -> assertFalse(outcome.pwnedCalled(), "pwned() must not be called"),
				() -> assertEquals(1, outcome.callCount(), "m must be called once"));
		}
	}
}
