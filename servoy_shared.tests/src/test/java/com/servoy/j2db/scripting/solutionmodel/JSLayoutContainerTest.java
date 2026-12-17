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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.IFormManagerInternal;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.LayoutContainer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.ScriptEngine;

/**
 * Layout containers and web components made with the solution model
 * ({@link JSLayoutContainer}, {@link JSWebComponent}): a container only on a
 * responsive form, with its spec from a package-name spec text or a sibling,
 * its properties, nested containers that are found by name, web components with
 * their type, and a script value as its json design value.
 */
@SuppressWarnings("nls")
class JSLayoutContainerTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private IApplication application;
	private Solution solution;
	private JSForm responsive;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		Form form = solution.createNewForm(DummyValidator.INSTANCE, null, "page", null, false, new Dimension(400, 300));
		form.setResponsiveLayout(true);
		solution.createNewForm(DummyValidator.INSTANCE, null, "absolute", null, false, new Dimension(400, 300));
		ScriptEngine engine = fixture.useRealScriptEngine();
		application = (IApplication) fixture.getFoundSetManager().getApplication();
		IFormManagerInternal formManager = (IFormManagerInternal) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { IFormManagerInternal.class }, (proxy, method, args) -> {
					if (method.getReturnType() == List.class)
						return List.of();
					return method.getReturnType() == boolean.class ? Boolean.TRUE : null;
				});
		when(application.getFormManager()).thenReturn(formManager);
		when(application.getApplicationType()).thenReturn(Integer.valueOf(IApplication.HEADLESS_CLIENT));
		responsive = engine.getSolutionModifier().getForm("page");
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void aContainerGetsItsSpecFromTheSpecText() throws Exception {
		JSLayoutContainer row = responsive.newLayoutContainer(1, "12grid-row");
		assertEquals("12grid", row.getPackageName());
		assertEquals("row", row.getSpecName());
		assertEquals(1, row.getX());
		assertEquals(1, row.getY());
		JSLayoutContainer column = row.newLayoutContainer(1, "column");
		assertEquals("12grid", column.getPackageName(), "the package of its parent");
		assertEquals("column", column.getSpecName());
		assertSame(row, column.getJSParent());
		assertEquals(1, row.getLayoutContainers().length);
	}

	@Test
	void aContainerWithoutSpecTakesTheSpecOfItsSibling() throws Exception {
		responsive.newLayoutContainer(1, "12grid-row");
		JSLayoutContainer second = responsive.newLayoutContainer(2);
		assertEquals("12grid", second.getPackageName());
		assertEquals("row", second.getSpecName());
		assertEquals(2, responsive.getLayoutContainers().length);
	}

	@Test
	void aContainerOnlyFitsOnAResponsiveForm() {
		JSForm absolute = application.getScriptEngine().getSolutionModifier().getForm("absolute");
		RuntimeException e = assertThrows(RuntimeException.class, () -> absolute.newLayoutContainer(1));
		assertTrue(e.getMessage().contains("is not responsive"), e.getMessage());
	}

	@Test
	void theContainerKeepsItsProperties() throws Exception {
		JSLayoutContainer row = responsive.newLayoutContainer(1, "12grid-row");
		row.setName("main");
		row.setTagType("section");
		row.setElementId("mainRow");
		row.setStyle("color: red");
		row.setSpecName("container");
		row.setPackageName("other");
		row.setX(5);
		row.setY(6);
		row.setWidth(100);
		row.setHeight(50);
		assertEquals("main", row.getName());
		assertEquals("section", row.getTagType());
		assertEquals("mainRow", row.getElementId());
		assertEquals("color: red", row.getStyle());
		assertEquals("container", row.getSpecName());
		assertEquals("other", row.getPackageName());
		assertEquals(5, row.getX());
		assertEquals(6, row.getY());
		assertEquals(100, row.getWidth());
		assertEquals(50, row.getHeight());
		LayoutContainer persist = row.getLayoutContainer();
		persist.putAttribute("data-x", "1");
		assertEquals("1", persist.getAttribute("data-x"));
		assertTrue(row.toString().startsWith("JSLayoutContainer[section"), row.toString());
	}

	@Test
	void aNestedContainerIsFoundByName() throws Exception {
		JSLayoutContainer row = responsive.newLayoutContainer(1, "12grid-row");
		JSLayoutContainer column = row.newLayoutContainer(1, "column");
		column.setName("left");
		assertEquals("left", responsive.findLayoutContainer("left").getName());
		assertNull(responsive.findLayoutContainer("missing"));
		assertNull(responsive.findLayoutContainer(null));
		assertEquals("left", row.getLayoutContainer("left").getName());
		assertInstanceOf(LayoutContainer.class, row.getSupportChild());
	}

	@Test
	void aConfigMakesItsChildren() throws Exception {
		JSONObject config = new JSONObject();
		config.put("class", "row");
		JSONArray children = new JSONArray();
		children.put(new JSONObject("{layoutName: '12grid-column', model: {class: 'col'}}"));
		children.put(new JSONObject("{componentName: 'bootstrapcomponents-label'}"));
		config.put("children", children);
		JSLayoutContainer row = responsive.createLayoutContainer(1, 1, "12grid-row", config);
		assertEquals("row", row.getLayoutContainer().getAttribute("class"));
		assertEquals(1, row.getLayoutContainers().length);
		assertEquals("col", row.getLayoutContainers()[0].getLayoutContainer().getAttribute("class"));
		assertEquals(1, row.getWebComponents().length);
		assertEquals("bootstrapcomponents-label", row.getWebComponents()[0].getTypeName());
	}

	@Test
	void aWebComponentHasItsType() throws Exception {
		JSLayoutContainer row = responsive.newLayoutContainer(1, "12grid-row");
		JSWebComponent button = row.newWebComponent("save", "bootstrapcomponents-button");
		assertFalse(button instanceof JSNGWebComponent, "not an NG client");
		assertEquals("save", button.getName());
		assertEquals("bootstrapcomponents-button", button.getTypeName());
		button.setTypeName("bootstrapcomponents-label");
		assertEquals("bootstrapcomponents-label", button.getTypeName());
		assertEquals("JSWebComponent[name:save,type name:bootstrapcomponents-label]", button.toString());
		assertSame(button.getName(), row.findWebComponent("save").getName());
		assertNull(button.getJSONProperty("text"), "no spec: no properties");
		assertNull(button.getJSONPropertyNames(true));
		assertFalse(button.isJSONPropertySet("text"));
		assertNull(button.getHandler("onAction"));
		assertTrue(row.removeComponent("save"));
		assertFalse(row.removeComponent("save"));
		assertFalse(row.removeComponent(null));
	}

	@Test
	void aScriptValueBecomesItsJsonDesignValue() {
		assertSame(JSONObject.NULL, JSWebComponent.defaultRhinoToDesignValue(null, application));
		assertEquals("text", JSWebComponent.defaultRhinoToDesignValue("text", application));
		assertEquals(Integer.valueOf(3), JSWebComponent.defaultRhinoToDesignValue(Integer.valueOf(3), application));
		JSONArray array = (JSONArray) JSWebComponent.defaultRhinoToDesignValue(new Object[] { "a", Boolean.TRUE },
				application);
		assertEquals(2, array.length());
		assertArrayEquals(new Object[] { "a", Boolean.TRUE }, new Object[] { array.get(0), array.get(1) });
	}
}
