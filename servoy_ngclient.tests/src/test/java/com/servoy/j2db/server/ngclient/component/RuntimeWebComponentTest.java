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

package com.servoy.j2db.server.ngclient.component;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.Point;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.sablo.InMemPackageReader;
import org.sablo.specification.WebObjectFunctionDefinition;

import com.servoy.base.persistence.constants.IValueListConstants;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Field;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.GraphicalComponent;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.TabPanel;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.server.ngclient.IWebFormController;
import com.servoy.j2db.server.ngclient.WebFormComponent;
import com.servoy.j2db.server.ngclient.property.AbstractSolutionTest;
import com.servoy.j2db.util.ServoyException;

/**
 * Tests {@link RuntimeWebComponent} through the elements scope of a shown form. The tab panel is used for the
 * server side script api, because its spec has a server script.
 */
@SuppressWarnings("nls")
class RuntimeWebComponentTest extends AbstractSolutionTest
{
	private static final String FORM_NAME = "runtimeForm";

	private IWebFormController controller;

	@Override
	protected InMemPackageReader getTestComponents() throws IOException
	{
		return null;
	}

	@Override
	protected void fillTestSolution() throws ServoyException
	{
		Form form = solution.createNewForm(validator, null, FORM_NAME, null, false, new Dimension(600, 400));
		form.setNavigatorID(Form.NAVIGATOR_NONE);
		form.createNewPart(Part.BODY, 400);
		form.createNewScriptVariable(DummyValidator.INSTANCE, "myvar", IColumnTypes.TEXT);

		ScriptMethod vlMethod = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", "vlMethod");
		vlMethod.setDeclaration("function vlMethod(displayValue, realValue, record, valueListName, findMode, rawDisplayValue) { return null; }");
		ValueList globalValueList = solution.createNewValueList(validator, "globalVL");
		globalValueList.setValueListType(IValueListConstants.GLOBAL_METHOD_VALUES);
		globalValueList.setCustomValues(vlMethod.getUUID().toString());
		ValueList customValueList = solution.createNewValueList(validator, "customVL");
		customValueList.setValueListType(IValueListConstants.CUSTOM_VALUES);
		customValueList.setCustomValues("a\nb");

		Field tf = form.createNewField(new Point(5, 6));
		tf.setName("tf");
		tf.setDisplayType(Field.TEXT_FIELD);
		tf.setDataProviderID("myvar");
		tf.putCustomDesignTimeProperty("dtp", "'hello'");

		GraphicalComponent label = form.createNewGraphicalComponent(new Point(1, 2));
		label.setName("lbl");
		label.setLabelFor("tf");

		Field globalCombo = form.createNewField(new Point(5, 40));
		globalCombo.setName("globalCombo");
		globalCombo.setDisplayType(Field.COMBOBOX);
		globalCombo.setDataProviderID("myvar");
		globalCombo.setValuelistID(globalValueList.getUUID().toString());

		Field customCombo = form.createNewField(new Point(5, 80));
		customCombo.setName("customCombo");
		customCombo.setDisplayType(Field.COMBOBOX);
		customCombo.setDataProviderID("myvar");
		customCombo.setValuelistID(customValueList.getUUID().toString());

		Form child1 = solution.createNewForm(validator, null, "child1", null, false, new Dimension(100, 100));
		Form child2 = solution.createNewForm(validator, null, "child2", null, false, new Dimension(100, 100));
		Form child3 = solution.createNewForm(validator, null, "child3", null, false, new Dimension(100, 100));
		TabPanel tabPanel = form.createNewTabPanel("tp");
		tabPanel.setLocation(new Point(100, 120));
		tabPanel.setSize(new Dimension(50, 60));
		tabPanel.createNewTab("t1", null, child1).setName("t1");
		tabPanel.createNewTab("t2", null, child2).setName("t2");

		TabPanel splitPane = form.createNewTabPanel("sp");
		splitPane.setTabOrientation(TabPanel.SPLIT_HORIZONTAL);
		splitPane.createNewTab("s1", null, child3);
	}

	@Override
	protected void setupData() throws ServoyException
	{
	}

	private Object eval(String script)
	{
		if (controller == null) controller = (IWebFormController)client.getFormManager().showFormInCurrentContainer(FORM_NAME);
		Context cx = Context.enter();
		try
		{
			return cx.evaluateString(controller.getFormScope(), script, "RuntimeWebComponentTest", 1, null);
		}
		finally
		{
			Context.exit();
		}
	}

	private RuntimeWebComponent runtime(String name)
	{
		return (RuntimeWebComponent)eval("elements." + name);
	}

	private WebFormComponent component(String name)
	{
		return controller.getFormUI().getWebComponent(name);
	}

	@Test
	@DisplayName("a server side api function of the spec is called through the server script")
	void serverSideApi()
	{
		assertAll(
			() -> assertEquals(2, ((Number)eval("elements.tp.getMaxTabIndex()")).intValue()),
			() -> assertEquals("child2", eval("elements.tp.getTabFormNameAt(2)")),
			() -> assertEquals(Boolean.TRUE, eval("elements.tp.addTab('child3', 't3')")),
			() -> assertEquals(3, ((Number)eval("elements.tp.getMaxTabIndex()")).intValue()));
	}

	@Test
	@DisplayName("executeScopeFunction calls a function of the server script and converts the return value")
	void executeScopeFunction()
	{
		RuntimeWebComponent tp = runtime("tp");
		WebObjectFunctionDefinition getMaxTabIndex = component("tp").getSpecification().getApiFunction("getMaxTabIndex");

		Object result = tp.executeScopeFunction(getMaxTabIndex, new Object[0]);

		assertEquals(2, ((Number)result).intValue());
	}

	@Test
	@DisplayName("executeScopeFunction of a function that the server script does not have fails")
	void executeScopeFunctionMissing()
	{
		RuntimeWebComponent tp = runtime("tp");
		WebObjectFunctionDefinition getWidth = component("tp").getSpecification().getApiFunction("getWidth");

		RuntimeException exception = assertThrows(RuntimeException.class, () -> tp.executeScopeFunction(getWidth, new Object[0]));
		assertTrue(exception.getMessage().contains("'getWidth'"), exception.getMessage());
	}

	@Test
	@DisplayName("tabIndex accepts an existing tab and ignores an index outside the tabs")
	void tabIndex()
	{
		eval("elements.tp.tabIndex = 2");
		Object afterValid = component("tp").getProperty("tabIndex");
		eval("elements.tp.tabIndex = 5");
		Object afterInvalid = component("tp").getProperty("tabIndex");
		eval("elements.tp.tabIndex = 't1'");

		assertAll(
			() -> assertEquals(2, ((Number)afterValid).intValue()),
			() -> assertEquals(2, ((Number)afterInvalid).intValue(), "an index outside the tabs must be ignored"),
			() -> assertEquals("t1", component("tp").getProperty("tabIndex")));
	}

	@Test
	@DisplayName("hiding a component also hides the label that is the labelFor of it")
	void visibleIsPropagatedToLabelFor()
	{
		eval("elements.tf.visible = false");

		assertAll(
			() -> assertEquals(Boolean.FALSE, component("tf").getProperty("visible")),
			() -> assertEquals(Boolean.FALSE, component("lbl").getProperty("visible")),
			() -> assertEquals(Boolean.FALSE, eval("elements.tf.visible")));

		eval("elements.tf.visible = true");
		assertEquals(Boolean.TRUE, component("lbl").getProperty("visible"));
	}

	@Test
	@DisplayName("hiding and showing a tab panel and a split pane keeps their tabs")
	void visibleOfContainers()
	{
		eval("elements.sp.visible = false; elements.tp.visible = false");
		eval("elements.sp.visible = true; elements.tp.visible = true");

		assertAll(
			() -> assertEquals(Boolean.TRUE, eval("elements.tp.visible")),
			() -> assertEquals(Boolean.TRUE, eval("elements.sp.visible")),
			() -> assertEquals(2, ((List< ? >)component("tp").getProperty("tabs")).size()));
	}

	@Test
	@DisplayName("refreshValueList refills a global method value list and refuses other value lists")
	void refreshValueList()
	{
		assertAll(
			() -> assertTrue(runtime("globalCombo").refreshValueList(null)),
			() -> assertTrue(runtime("globalCombo").refreshValueList("valuelistID")),
			() -> assertFalse(runtime("customCombo").refreshValueList(null)),
			() -> assertFalse(runtime("tf").refreshValueList(null)));
	}

	@Test
	@DisplayName("instanceof, class name and ids describe a runtime component")
	void instanceAndIds()
	{
		RuntimeWebComponent tf = runtime("tf");
		List<Object> ids = Arrays.asList(tf.getIds());
		assertAll(
			() -> assertTrue(tf.isInstance("RuntimeWebComponent")),
			() -> assertTrue(tf.isInstance("Component")),
			() -> assertTrue(tf.isInstance("RuntimeTextField"), "delegated to the legacy prototype"),
			() -> assertFalse(tf.isInstance("RuntimeTabPanel")),
			() -> assertEquals("RuntimeComponent", tf.getClassName()),
			() -> assertTrue(ids.contains("visible")),
			() -> assertTrue(ids.contains("requestFocus")),
			() -> assertFalse(ids.contains("dataProviderID"), "design properties are not listed"),
			() -> assertTrue(tf.toString().startsWith("Component: ")));
	}

	@Test
	@DisplayName("has knows the spec properties and the api of the component")
	void has()
	{
		RuntimeWebComponent tf = runtime("tf");
		assertAll(
			() -> assertTrue(tf.has("visible", tf)),
			() -> assertTrue(tf.has("requestFocus", tf)),
			() -> assertFalse(tf.has("notExisting", tf)),
			() -> assertFalse(tf.has(0, tf)));
	}

	@Test
	@DisplayName("has knows the functions that get handles itself: getFormName, getDesignTimeProperty and getDesignProperties")
	void hasTheFunctionsThatGetHandlesItself()
	{
		RuntimeWebComponent tf = runtime("tf");
		assertAll(
			() -> assertTrue(tf.has("getFormName", tf)),
			() -> assertTrue(tf.has("getDesignTimeProperty", tf)),
			() -> assertTrue(tf.has("getDesignProperties", tf)),
			() -> assertEquals(Boolean.TRUE, eval("'getFormName' in elements.tf")),
			() -> assertFalse(tf.has("getDesigntimeProperty", tf), "the name is case sensitive, as in get()"));
	}

	@Test
	@DisplayName("svyMarkupId, form name and design properties are available on every component")
	void specialNames()
	{
		assertAll(
			() -> assertNotNull(eval("elements.tf.svyMarkupId")),
			() -> assertEquals(FORM_NAME, eval("elements.tf.getFormName()")),
			() -> assertEquals("hello", eval("elements.tf.getDesignTimeProperty('dtp')")),
			() -> assertEquals("hello", eval("elements.tf.getDesignProperties()['dtp']")));
	}

	@Test
	@DisplayName("a component without server side setters does not handle a custom type property")
	void noCustomTypeSetter()
	{
		RuntimeWebComponent tf = runtime("tf");
		assertFalse(tf.setCustomTypePropertyUsingSetter(tf, "something", "value"));
	}

	@Test
	@DisplayName("a value put that is not a spec property goes to the prototype")
	void putNonSpecProperty()
	{
		eval("elements.tf.myOwnProperty = 'x'");
		assertEquals("x", eval("elements.tf.myOwnProperty"));
	}
}
