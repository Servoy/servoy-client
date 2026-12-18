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

package com.servoy.j2db.documentation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.scripting.IScriptObject;

/**
 * The documentation of a script object as the developer shows it
 * ({@link XMLScriptObjectAdapter}): the parameters, signature, sample, tooltip,
 * return type, since, until and deprecation of a documented function come from
 * its documentation, an undocumented function or an unknown one falls back to
 * the original script object, and the extended tooltip puts the description,
 * sample, parameters and return value together.
 */
@SuppressWarnings("nls")
class XMLScriptObjectAdapterTest {
	private static <T> T proxy(Class<T> type, Map<String, Object> answers) {
		return type.cast(Proxy.newProxyInstance(XMLScriptObjectAdapterTest.class.getClassLoader(),
				new Class<?>[] { type }, (p, method, args) -> {
					if (answers.containsKey(method.getName()))
						return answers.get(method.getName());
					if (method.getReturnType() == boolean.class)
						return Boolean.FALSE;
					if (method.getReturnType() == int.class)
						return Integer.valueOf(0);
					return null;
				}));
	}

	private static IParameterDocumentation parameter(String name, boolean optional) {
		return proxy(IParameterDocumentation.class, Map.of("getName", name, "isOptional", Boolean.valueOf(optional),
				"getDescription", "the " + name, "getType", String.class));
	}

	private static IFunctionDocumentation function(boolean documented) {
		LinkedHashMap<String, IParameterDocumentation> arguments = new LinkedHashMap<>();
		arguments.put("text", parameter("text", false));
		arguments.put("count", parameter("count", true));
		Map<String, Object> answers = new java.util.HashMap<>();
		answers.put("getArguments", arguments);
		answers.put("isDocumented", Boolean.valueOf(documented));
		answers.put("getSample", "repeat('a', 2)");
		answers.put("getDescription", "Repeats the text.");
		answers.put("getFullSignature", "repeat(String, Number)");
		answers.put("getFullJSTranslatedSignature", "repeat(text:String, count:Number)");
		answers.put("getReturnedType", String[].class);
		answers.put("getReturnDescription", "the repeated texts");
		answers.put("getSince", "2020.3");
		answers.put("getUntil", "2030.3");
		answers.put("isDeprecated", Boolean.TRUE);
		answers.put("getDeprecatedText", "use other");
		answers.put("isVarargs", Boolean.TRUE);
		answers.put("isSpecial", Boolean.TRUE);
		answers.put("getType", IFunctionDocumentation.TYPE_FUNCTION);
		return proxy(IFunctionDocumentation.class, answers);
	}

	private static IObjectDocumentation object(IFunctionDocumentation repeat) {
		return (IObjectDocumentation) Proxy.newProxyInstance(XMLScriptObjectAdapterTest.class.getClassLoader(),
				new Class<?>[] { IObjectDocumentation.class }, (p, method, args) -> {
					switch (method.getName()) {
					case "getFunction":
						return "repeat".equals(args[0]) ? repeat : null;
					case "getReturnedTypes":
						return new TreeSet<>(java.util.List.of(String.class.getName(), "no.such.Type"));
					case "getQualifiedName":
						return "test.Object";
					default:
						return method.getReturnType() == boolean.class ? Boolean.FALSE : null;
					}
				});
	}

	private static final IScriptObject ORIGINAL = new IScriptObject() {
		public Class<?>[] getAllReturnedTypes() {
			return null;
		}

		public String getSample(String methodName) {
			return "original sample of " + methodName;
		}

		public String getToolTip(String methodName) {
			return "original tooltip of " + methodName;
		}

		public String[] getParameterNames(String methodName) {
			return new String[] { "original" };
		}

		public boolean isDeprecated(String methodName) {
			return true;
		}
	};

	@Test
	void aDocumentedFunctionIsDescribedByItsDocumentation() {
		XMLScriptObjectAdapter adapter = new XMLScriptObjectAdapter(object(function(true)), ORIGINAL);
		Class<?>[] types = { String.class, Integer.class };
		assertArrayEquals(new String[] { "text", "[count]" }, adapter.getParameterNames("repeat"),
				"an optional parameter between brackets");
		assertArrayEquals(new String[] { "text", "count" }, adapter.getParameterNames("repeat", types));
		IParameter[] parameters = adapter.getParameters("repeat", types);
		assertTrue(parameters[1].isOptional());
		assertTrue(parameters[1].isVarArgs(), "the last parameter of a varargs function");
		assertFalse(parameters[0].isVarArgs());
		assertEquals("repeat(String, Number)", adapter.getSignature("repeat", types));
		assertEquals("repeat(text:String, count:Number)", adapter.getJSTranslatedSignature("repeat", types));
		assertEquals("repeat('a', 2)", adapter.getSample("repeat"));
		assertEquals("Repeats the text.", adapter.getToolTip("repeat"));
		assertSame(String[].class, adapter.getReturnedType("repeat", types));
		assertEquals("the repeated texts", adapter.getReturnDescription("repeat", types));
		assertEquals("2020.3", adapter.getSince("repeat", types));
		assertEquals("2030.3", adapter.getUntil("repeat", types));
		assertTrue(adapter.isDeprecated("repeat"));
		assertTrue(adapter.isDeprecated("repeat", types));
		assertEquals("use other", adapter.getDeprecatedText("repeat", types));
		assertTrue(adapter.isSpecial("repeat"));
	}

	@Test
	void anUndocumentedOrUnknownFunctionFallsBackToTheOriginal() {
		XMLScriptObjectAdapter undocumented = new XMLScriptObjectAdapter(object(function(false)), ORIGINAL);
		assertEquals("original sample of repeat", undocumented.getSample("repeat"));
		assertEquals("original tooltip of repeat", undocumented.getToolTip("repeat"));
		XMLScriptObjectAdapter adapter = new XMLScriptObjectAdapter(object(function(true)), ORIGINAL);
		assertArrayEquals(new String[] { "original" }, adapter.getParameterNames("unknown"));
		assertEquals("original sample of unknown", adapter.getSample("unknown"));
		assertEquals("original tooltip of unknown", adapter.getToolTip("unknown"));
		assertTrue(adapter.isDeprecated("unknown"));
		assertNull(adapter.getSignature("unknown", null));
		assertNull(adapter.getParameters("unknown", null));
		assertNull(adapter.getParameterNames("unknown", null));
		assertFalse(adapter.isSpecial("unknown"));

		XMLScriptObjectAdapter withoutOriginal = new XMLScriptObjectAdapter(object(function(true)), null);
		assertNull(withoutOriginal.getParameterNames("unknown"));
		assertNull(withoutOriginal.getSample("unknown"));
		assertFalse(withoutOriginal.isDeprecated("unknown"));
		assertSame(ORIGINAL, adapter.getScriptObject());
	}

	@Test
	void theExtendedTooltipPutsTheDescriptionSampleParametersAndReturnTogether() {
		XMLScriptObjectAdapter adapter = new XMLScriptObjectAdapter(object(function(true)), ORIGINAL);
		String tooltip = adapter.getExtendedTooltip("repeat", new Class<?>[] { String.class, Integer.class },
				ClientSupport.Default, null);
		assertTrue(tooltip.startsWith("Repeats the text."), tooltip);
		assertTrue(tooltip.contains("<b>@sample</b><pre><i>repeat(&#039;a&#039;, 2)</i></pre>"), tooltip); // the sample
																											// is
																											// escaped
		assertTrue(tooltip.contains("<b>@param</b> {String} text the text"), tooltip);
		assertTrue(tooltip.contains("<b>@return</b> {String[]} the repeated texts"), tooltip);
		assertEquals("*unknown*", XMLScriptObjectAdapter.getReturnTypeString(null));
		assertEquals("Number[][]", XMLScriptObjectAdapter.getReturnTypeString(int[][].class));
	}

	@Test
	void theReturnedTypesAreTheLoadableClassesOfTheDocumentation() {
		XMLScriptObjectAdapter adapter = new XMLScriptObjectAdapter(object(function(true)), ORIGINAL);
		assertArrayEquals(new Class<?>[] { String.class }, adapter.getAllReturnedTypes(),
				"an unknown class is left out");
		adapter.setReturnTypes(new Class<?>[] { Integer.class });
		assertArrayEquals(new Class<?>[] { Integer.class }, adapter.getAllReturnedTypes());
	}
}
