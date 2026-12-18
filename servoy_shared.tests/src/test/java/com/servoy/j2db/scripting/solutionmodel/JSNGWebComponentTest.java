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

package com.servoy.j2db.scripting.solutionmodel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Undefined;
import org.sablo.InMemPackageReader;
import org.sablo.specification.Package.IPackageReader;
import org.sablo.specification.WebComponentSpecProvider;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.IFormManagerInternal;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.ScriptEngine;

/**
 * Web components of the solution model in the NG client
 * ({@link JSNGWebComponent}): properties are looked up in the spec of the
 * component, a value that is not set gives the default of the spec, an unknown
 * property is kept as it is, a handler is found by its name or its name with
 * MethodID, and the property names come from the spec or from what is set.
 */
@SuppressWarnings("nls")
class JSNGWebComponentTest {
	private static final String MANIFEST = "Manifest-Version: 1.0\n\nName: mybutton.spec\nWeb-Component: True\n";
	private static final String SPEC = "{ name: 'test-mybutton', displayName: 'My Button', definition: 'mybutton.js', libraries: [], "
			+ "model: { text: 'string', count: { type: 'int', default: 7 }, data: 'object', imageMediaID: 'string', styleClass: 'string' }, "
			+ "handlers: { onActionMethodID: 'function', onClick: 'function' } }";

	private Context cx;
	private InMemFoundSetFixture fixture;
	private JSForm form;

	@BeforeEach
	void setUp() throws Exception {
		Map<String, String> files = new HashMap<>();
		files.put("mybutton.spec", SPEC);
		WebComponentSpecProvider.init(new IPackageReader[] { new InMemPackageReader(MANIFEST, files) }, null);
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		solution.createNewForm(DummyValidator.INSTANCE, null, "page", null, false, new Dimension(400, 300));
		ScriptEngine engine = fixture.useRealScriptEngine();
		IApplication application = (IApplication) fixture.getFoundSetManager().getApplication();
		IFormManagerInternal formManager = (IFormManagerInternal) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { IFormManagerInternal.class }, (proxy, method, args) -> {
					if (method.getReturnType() == List.class)
						return List.of();
					return method.getReturnType() == boolean.class ? Boolean.TRUE : null;
				});
		when(application.getFormManager()).thenReturn(formManager);
		when(application.getApplicationType()).thenReturn(Integer.valueOf(IApplication.NG_CLIENT));
		form = engine.getSolutionModifier().getForm("page");
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
		WebComponentSpecProvider.disposeInstance();
	}

	private JSNGWebComponent newButton() {
		return assertInstanceOf(JSNGWebComponent.class, form.newWebComponent("btn", "test-mybutton", 10, 10, 80, 20));
	}

	@Test
	void aPropertyIsSetReadAndReset() {
		JSNGWebComponent button = newButton();
		assertFalse(button.isJSONPropertySet("text"));
		button.setJSONProperty("text", "Save");
		assertTrue(button.isJSONPropertySet("text"));
		assertEquals("Save", button.getJSONProperty("text"));
		button.resetJSONProperty("text");
		assertFalse(button.isJSONPropertySet("text"));
		assertSame(Undefined.instance, button.getJSONProperty("text"),
				"a property without default is undefined when not set");
	}

	@Test
	void aPropertyThatIsNotSetGivesTheDefaultOfTheSpec() {
		JSNGWebComponent button = newButton();
		assertSame(Undefined.instance, button.getJSONProperty("count"), "nothing set yet: no json at all");
		button.setJSONProperty("text", "Save");
		assertEquals(Integer.valueOf(7), button.getJSONProperty("count"));
		button.setJSONProperty("count", Integer.valueOf(3));
		assertEquals(3, ((Number) button.getJSONProperty("count")).intValue());
	}

	@Test
	void aPropertyIsFoundWithItsIdSuffix() {
		JSNGWebComponent button = newButton();
		button.setJSONProperty("imageMedia", "logo.png");
		assertEquals("logo.png", button.getBaseComponent(false).getProperty("imageMediaID"),
				"stored under the name of the spec");
		assertTrue(button.isJSONPropertySet("imageMediaID"));
	}

	@Test
	void aPropertyThatIsNotInTheSpecIsNotStored() {
		JSNGWebComponent button = newButton();
		button.setJSONProperty("custom", "x");
		assertFalse(button.isJSONPropertySet("custom"));
		assertSame(Undefined.instance, button.getJSONProperty("custom"));
		button.resetJSONProperty("custom");
		assertFalse(button.isJSONPropertySet("custom"));
		button.setJSONProperty("text", null);
		assertTrue(button.isJSONPropertySet("text"), "null is stored as json null");
		assertSame(Undefined.instance, button.getJSONProperty("text"), "a json null becomes undefined");
	}

	@Test
	void thePropertyNamesComeFromTheSpecOrFromWhatIsSet() {
		JSNGWebComponent button = newButton();
		button.setJSONProperty("text", "Save");
		List<String> all = Arrays.asList(button.getJSONPropertyNames(true));
		assertTrue(all.containsAll(List.of("text", "count", "imageMediaID", "styleClass")), all.toString());
		List<String> set = Arrays.asList(button.getJSONPropertyNames(false));
		assertTrue(set.contains("text"), set.toString());
		assertFalse(set.contains("count"), set.toString());
	}

	@Test
	void aComponentOfAnUnknownTypeHasNoProperties() {
		JSNGWebComponent other = assertInstanceOf(JSNGWebComponent.class,
				form.newWebComponent("o", "test-unknown", 0, 0, 10, 10));
		other.setJSONProperty("text", "a");
		assertFalse(other.isJSONPropertySet("text"));
		assertSame(Undefined.instance, other.getJSONProperty("text"));
		assertArrayEquals(new String[0], other.getJSONPropertyNames(true), "no spec: no property names");
		other.setHandler("onAction", form.newMethod("function act() {}"));
		assertNull(other.getHandler("onAction"));
		other.resetHandler("onAction");
		assertFalse(other.isJSONPropertySet("onActionMethodID"));
	}

	@Test
	void aHandlerIsStoredUnderItsNameOrWithMethodID() {
		JSMethod method = form.newMethod("function save(event) {}");
		JSNGWebComponent button = newButton();
		button.setHandler("onAction", method);
		assertTrue(button.isJSONPropertySet("onActionMethodID"), "onAction is stored as onActionMethodID");
		assertFalse(button.isJSONPropertySet("onAction"));
		// without the function type of the NG client the method is stored as json null,
		// so no handler is given back
		assertNull(button.getHandler("onAction"));
		button.resetHandler("onAction");
		assertFalse(button.isJSONPropertySet("onActionMethodID"));

		button.setHandler("onClick", method);
		assertTrue(button.isJSONPropertySet("onClick"));
		assertFalse(button.isJSONPropertySet("onClickMethodID"));
		button.resetHandler("onClick");
		assertFalse(button.isJSONPropertySet("onClick"));

		button.setHandler("onMissing", method);
		assertFalse(button.isJSONPropertySet("onMissingMethodID"), "a handler that is not in the spec is not set");
		assertFalse(button.isJSONPropertySet("onMissing"));
	}

	@Test
	void anObjectValueBecomesJson() {
		JSNGWebComponent button = newButton();
		Object value = cx.evaluateString(cx.initStandardObjects(), "({ a: 1, b: 'x' })", "test", 1, null);
		button.setJSONProperty("data", value);
		Object read = button.getJSONProperty("data");
		JSONObject json = assertInstanceOf(JSONObject.class, read);
		assertEquals(1, json.getInt("a"));
		assertEquals("x", json.getString("b"));
	}
}
