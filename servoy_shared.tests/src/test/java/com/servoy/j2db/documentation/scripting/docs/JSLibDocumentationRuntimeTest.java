/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2024 Servoy BV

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

package com.servoy.j2db.documentation.scripting.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.lang.Boolean;
import java.lang.Class;
import java.lang.Integer;
import java.lang.String;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

/**
 * The documentation stubs of the JavaScript library (Array, Date, String, Math,
 * ...) must describe the api the Rhino runtime really has. Each documented
 * member is translated to its JavaScript name with the rules of the
 * documentation generator (MethodStoragePlace in docgenerator-ui: js_ /
 * jsFunction_ prefixes, js_getX with js_setX is the property x, samecase_ keeps
 * the case) and looked up with the JavaScript in operator on the constructor,
 * its prototype or an instance; for JSLib in the global scope. On an E4X object
 * the in operator and typeof look for child elements, so for XML and XMLList
 * the own property names of the prototype are checked as well.
 * <p>
 * The names are the behaviour under test here: the test compares the names that the stubs document with the names that
 * the runtime has, so reading the stubs by reflection and looking names up in the script is the point, not a shortcut.
 * </p>
 * <p>
 * This package has stub classes named String, Object, Number, Math, Date, Map,
 * Set, Function and Boolean, so the java.lang ones are imported explicitly and
 * the stubs are named by their full name.
 */
@SuppressWarnings("nls")
class JSLibDocumentationRuntimeTest {
	/**
	 * documented class, the expression of its constructor (or object) and of an
	 * instance
	 */
	private static final java.util.Map<Class<?>, String[]> RUNTIME = new LinkedHashMap<>();
	static {
		RUNTIME.put(Array.class, new String[] { "Array", "[]" });
		RUNTIME.put(BigInt.class, new String[] { "BigInt", "Object(BigInt(1))" });
		RUNTIME.put(com.servoy.j2db.documentation.scripting.docs.Date.class, new String[] { "Date", "new Date()" });
		RUNTIME.put(com.servoy.j2db.documentation.scripting.docs.Function.class,
				new String[] { "Function", "(function(a) {})" });
		RUNTIME.put(JSON.class, new String[] { "JSON", "JSON" });
		RUNTIME.put(com.servoy.j2db.documentation.scripting.docs.Map.class, new String[] { "Map", "new Map()" });
		RUNTIME.put(com.servoy.j2db.documentation.scripting.docs.Math.class, new String[] { "Math", "Math" });
		RUNTIME.put(com.servoy.j2db.documentation.scripting.docs.Number.class,
				new String[] { "Number", "new Number(1)" });
		RUNTIME.put(com.servoy.j2db.documentation.scripting.docs.Object.class, new String[] { "Object", "({})" });
		RUNTIME.put(Promise.class, new String[] { "Promise", "Promise.resolve(1)" });
		RUNTIME.put(RegExp.class, new String[] { "RegExp", "/a/g" });
		RUNTIME.put(com.servoy.j2db.documentation.scripting.docs.Set.class, new String[] { "Set", "new Set()" });
		RUNTIME.put(com.servoy.j2db.documentation.scripting.docs.String.class,
				new String[] { "String", "new String('s')" });
		RUNTIME.put(XML.class, new String[] { "XML", "new XML('<a/>')" });
		RUNTIME.put(XMLList.class, new String[] { "XMLList", "new XMLList('<a/><b/>')" });
		RUNTIME.put(Namespace.class, new String[] { "Namespace", "new Namespace('p', 'http://x')" });
		RUNTIME.put(QName.class, new String[] { "QName", "new QName('http://x', 'l')" });
		RUNTIME.put(JSLib.class, new String[] { "this", "this" });
	}

	private Context context;
	private Scriptable scope;

	@BeforeEach
	void enterContext() {
		context = Context.enter();
		context.setLanguageVersion(Context.VERSION_ES6);
		scope = context.initStandardObjects();
	}

	@AfterEach
	void exitContext() {
		Context.exit();
	}

	private boolean existsInRuntime(String constructor, String instance, String name) {
		String n = "'" + name + "'";
		String check = "(function(c, i) { return (typeof c == 'function' && " + n + " in c.prototype) || " + n
				+ " in Object(c) || " + n
				+ " in Object(i) || (typeof c == 'function' && Object.getOwnPropertyNames(c.prototype).indexOf(" + n
				+ ") >= 0) })(" + constructor + ", " + instance + ")";
		return Boolean.TRUE.equals(context.evaluateString(scope, check, "check", 1, null));
	}

	@TestFactory
	Stream<DynamicTest> everyDocumentedMemberExistsInTheRhinoRuntime() {
		return RUNTIME.entrySet().stream().map(entry -> DynamicTest.dynamicTest(entry.getKey().getSimpleName(), () -> {
			Set<String> missing = new TreeSet<>();
			for (String name : documentedNames(entry.getKey())) {
				if (!existsInRuntime(entry.getValue()[0], entry.getValue()[1], name))
					missing.add(name);
			}
			assertEquals(Set.of(), missing, entry.getKey().getSimpleName() + ": documented but not in the runtime");
		}));
	}

	@Test
	void theCheckFindsAMemberThatDoesNotExist() {
		assertFalse(existsInRuntime("Array", "[]", "flatMapX"), "otherwise the check above proves nothing");
		assertFalse(existsInRuntime("XML", "new XML('<a><b/></a>')", "noSuchMethod"),
				"an XML instance answers any name with an XMLList");
		assertEquals(List.of("E", "PI", "abs"),
				documentedNames(com.servoy.j2db.documentation.scripting.docs.Math.class).stream()
						.filter(n -> List.of("E", "PI", "abs").contains(n)).toList(),
				"samecase_E, an upper case property and a function");
		assertEquals(List.of("length"), documentedNames(Array.class).stream().filter(n -> n.equals("length")).toList(),
				"js_getLength/js_setLength");
	}

	/**
	 * the documentation generator treats js_getX() with a js_setX(value) as the
	 * property x
	 */
	private static boolean isProperty(java.util.Map<String, Integer> parameterCounts, String property) {
		Integer getter = parameterCounts.get("js_get" + property);
		Integer setter = parameterCounts.get("js_set" + property);
		return getter != null && getter.intValue() == 0 && setter != null && setter.intValue() == 1;
	}

	/**
	 * the javascript names of the documented members; constructors and the [index]
	 * properties have no name of their own
	 */
	static Set<String> documentedNames(Class<?> stub) {
		Set<String> interfaceMethods = Arrays.stream(stub.getInterfaces()).flatMap(i -> Arrays.stream(i.getMethods()))
				.map(Method::getName).collect(Collectors.toSet());
		java.util.Map<String, Integer> parameterCounts = new LinkedHashMap<>();
		Arrays.stream(stub.getDeclaredMethods())
				.filter(m -> Modifier.isPublic(m.getModifiers()) && !interfaceMethods.contains(m.getName()))
				.forEach(m -> parameterCounts.merge(m.getName(), Integer.valueOf(m.getParameterCount()),
						(a, b) -> Integer.valueOf(java.lang.Math.min(a.intValue(), b.intValue()))));
		Set<String> names = new TreeSet<>();
		for (String method : parameterCounts.keySet()) {
			if (method.startsWith("jsConstructor_") || method.contains("__indexedby_"))
				continue;
			String name = method.startsWith("jsFunction_") ? method.substring("jsFunction_".length())
					: method.startsWith("js_") ? method.substring(3) : method;
			if (method.startsWith("js_") && name.length() > 3 && (name.startsWith("get") || name.startsWith("set"))
					&& isProperty(parameterCounts, name.substring(3))) {
				name = name.substring(3);
				if (name.startsWith("samecase_"))
					name = name.substring("samecase_".length());
				else if (!name.equals(name.toUpperCase()) || name.length() == 1)
					name = Character.toLowerCase(name.charAt(0)) + name.substring(1);
			}
			names.add(name);
		}
		return names;
	}
}
