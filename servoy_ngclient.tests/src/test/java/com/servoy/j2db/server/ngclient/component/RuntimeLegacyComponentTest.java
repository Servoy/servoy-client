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
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.Point;
import java.io.IOException;
import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.NativeArray;
import org.mozilla.javascript.Scriptable;
import org.sablo.InMemPackageReader;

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
import com.servoy.j2db.scripting.FormScope;
import com.servoy.j2db.server.ngclient.IWebFormController;
import com.servoy.j2db.server.ngclient.property.AbstractSolutionTest;
import com.servoy.j2db.util.ServoyException;

/**
 * Tests the legacy scripting api that {@link RuntimeLegacyComponent} adds to the servoydefault components,
 * through the elements scope of a shown form, the way scripting reaches it.
 */
@SuppressWarnings("nls")
class RuntimeLegacyComponentTest extends AbstractSolutionTest
{
	private static final String FORM_NAME = "legacyForm";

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

		ValueList valuelist = solution.createNewValueList(validator, "myValueList");
		valuelist.setValueListType(IValueListConstants.CUSTOM_VALUES);
		valuelist.setCustomValues("a\nb");

		Field tf = form.createNewField(new Point(5, 6));
		tf.setName("tf");
		tf.setDisplayType(Field.TEXT_FIELD);
		tf.setDataProviderID("myvar");
		tf.setStyleClass("a b");
		tf.putCustomDesignTimeProperty("dtp", "'hello'");

		int[] displayTypes = { Field.COMBOBOX, Field.RADIOS, Field.CHECKS, Field.CALENDAR, Field.TYPE_AHEAD, Field.TEXT_AREA, Field.PASSWORD, Field.SPINNER, Field.LIST_BOX, Field.MULTISELECT_LISTBOX, Field.IMAGE_MEDIA, Field.HTML_AREA };
		for (int displayType : displayTypes)
		{
			Field field = form.createNewField(new Point(5, 40));
			field.setName("field" + displayType);
			field.setDisplayType(displayType);
		}
		Field combo = form.createNewField(new Point(5, 80));
		combo.setName("comboWithValueList");
		combo.setDisplayType(Field.COMBOBOX);
		combo.setDataProviderID("myvar");
		combo.setValuelistID(valuelist.getUUID().toString());

		GraphicalComponent label = form.createNewGraphicalComponent(new Point(1, 2));
		label.setName("lbl");
		label.setLabelFor("tf");

		GraphicalComponent dataLabel = form.createNewGraphicalComponent(new Point(1, 30));
		dataLabel.setName("dataLbl");
		dataLabel.setDataProviderID("myvar");

		GraphicalComponent button = form.createNewGraphicalComponent(new Point(1, 50));
		button.setName("btn");
		ScriptMethod method = form.createNewScriptMethod(DummyValidator.INSTANCE, "doIt");
		method.setDeclaration("function doIt() {}");
		button.setOnActionMethodID(method.getUUID().toString());
		button.setShowClick(true);

		Form child1 = solution.createNewForm(validator, null, "child1", null, false, new Dimension(100, 100));
		Form child2 = solution.createNewForm(validator, null, "child2", null, false, new Dimension(100, 100));
		TabPanel tabPanel = form.createNewTabPanel("tp");
		tabPanel.setLocation(new Point(100, 120));
		tabPanel.setSize(new Dimension(50, 60));
		tabPanel.createNewTab("t1", null, child1);
		tabPanel.createNewTab("t2", null, child2);

		TabPanel splitPane = form.createNewTabPanel("sp");
		splitPane.setTabOrientation(TabPanel.SPLIT_HORIZONTAL);
		TabPanel accordion = form.createNewTabPanel("ac");
		accordion.setTabOrientation(TabPanel.ACCORDION_PANEL);

		form.createNewRectangle(new Point(1, 1)).setName("rect");
	}

	@Override
	protected void setupData() throws ServoyException
	{
	}

	private Object eval(String script)
	{
		if (controller == null) controller = (IWebFormController)client.getFormManager().showFormInCurrentContainer(FORM_NAME);
		FormScope formScope = controller.getFormScope();
		Context cx = Context.enter();
		try
		{
			return cx.evaluateString(formScope, script, "RuntimeLegacyComponentTest", 1, null);
		}
		finally
		{
			Context.exit();
		}
	}

	private RuntimeLegacyComponent legacy(String elementName)
	{
		return (RuntimeLegacyComponent)((RuntimeWebComponent)eval("elements." + elementName)).getPrototype();
	}

	@Nested
	@DisplayName("element type and runtime type")
	class ElementTypes
	{
		@ParameterizedTest(name = "{0} is a {1} and an instance of {2}")
		@CsvSource({ "tf, TEXT_FIELD, RuntimeTextField", "field2, COMBOBOX, RuntimeComboBox", "field3, RADIOS, RuntimeRadio", "field4, CHECK, RuntimeCheck", "field5, CALENDAR, RuntimeCalendar", "field10, TYPE_AHEAD, RuntimeTextField", "field1, TEXT_AREA, RuntimeTextArea", "field6, PASSWORD, RuntimePassword", "field13, SPINNER, RuntimeSpinner", "field11, LIST_BOX, RuntimeListBox", "field12, MULTISELECT_LISTBOX, RuntimeListBox", "field9, IMAGE_MEDIA, RuntimeMediaField", "field8, HTML_AREA, RuntimeHtmlArea", "lbl, LABEL, RuntimeLabel", "dataLbl, LABEL, RuntimeDataLabel", "btn, BUTTON, RuntimeButton", "tp, TABPANEL, RuntimeTabPanel", "sp, SPLITPANE, RuntimeSplitPane", "ac, ACCORDIONPANEL, RuntimeAccordionPanel" })
		void elementTypeAndInstanceOf(String elementName, String elementType, String runtimeName)
		{
			assertAll(
				() -> assertEquals(elementType, eval("elements." + elementName + ".getElementType()")),
				() -> assertEquals(Boolean.TRUE, eval("elements." + elementName + " instanceof " + runtimeName)),
				() -> assertEquals(Boolean.TRUE, eval("elements." + elementName + " instanceof RuntimeComponent")));
		}

		@Test
		@DisplayName("a rectangle reports RECTANGLE")
		void rectangle()
		{
			assertEquals("RECTANGLE", eval("elements.rect.getElementType()"));
		}

		@Test
		@DisplayName("a text field is not an instance of an unrelated runtime type")
		void notAnInstanceOfOtherType()
		{
			assertFalse(legacy("tf").isInstance("RuntimeComboBox"));
		}
	}

	@Nested
	@DisplayName("design values")
	class DesignValues
	{
		@Test
		@DisplayName("name, dataprovider id and design time properties come from the persist")
		void designValues()
		{
			assertAll(
				() -> assertEquals("tf", eval("elements.tf.getName()")),
				() -> assertEquals("myvar", eval("elements.tf.getDataProviderID()")),
				() -> assertEquals("myvar", eval("elements.tf.dataProviderID")),
				() -> assertEquals("hello", eval("elements.tf.getDesignTimeProperty('dtp')")),
				() -> assertNull(eval("elements.tf.getDesignTimeProperty('none')")),
				() -> assertEquals("hello", eval("elements.tf.getDesignProperties()['dtp']")),
				() -> assertEquals(FORM_NAME, eval("elements.tf.getFormName()")));
		}

		@Test
		@DisplayName("labelFor links are resolved in both directions")
		void labelFor()
		{
			assertAll(
				() -> assertEquals("tf", eval("elements.lbl.getLabelForElementName()")),
				() -> assertEquals("lbl", eval("elements.tf.getLabelForElementNames().join(',')")),
				() -> assertNull(eval("elements.btn.getLabelForElementName()")),
				() -> assertEquals(0, ((Number)eval("elements.lbl.getLabelForElementNames().length")).intValue()));
		}

		@Test
		@DisplayName("getValueListName returns the name of the attached value list, null without one")
		void valueListName()
		{
			assertAll(
				() -> assertEquals("myValueList", eval("elements.comboWithValueList.getValueListName()")),
				() -> assertNull(eval("elements.tf.getValueListName()")));
		}
	}

	@Nested
	@DisplayName("geometry")
	class Geometry
	{
		@Test
		@DisplayName("width, height and location come from size and location of the component")
		void readGeometry()
		{
			assertAll(
				() -> assertEquals(50, ((Number)eval("elements.tp.width")).intValue()),
				() -> assertEquals(60, ((Number)eval("elements.tp.height")).intValue()),
				() -> assertEquals(100, ((Number)eval("elements.tp.locationX")).intValue()),
				() -> assertEquals(120, ((Number)eval("elements.tp.locationY")).intValue()),
				() -> assertEquals(120, ((Number)eval("elements.tp.getAbsoluteFormLocationY()")).intValue()));
		}

		@Test
		@DisplayName("a component without size/location in its spec reports no width")
		void noGeometryInSpec()
		{
			assertEquals(Scriptable.NOT_FOUND, legacy("tf").get("width", legacy("tf")));
		}

		@Test
		@DisplayName("getAbsoluteFormLocationY of a component without location in its spec uses the design location")
		void absoluteFormLocationYWithoutLocationInSpec()
		{
			assertEquals(Scriptable.NOT_FOUND, legacy("tf").get("locationY", legacy("tf")), "precondition: no locationY for this component");
			assertEquals(6, ((Number)eval("elements.tf.getAbsoluteFormLocationY()")).intValue());
		}
	}

	@Nested
	@DisplayName("style classes")
	class StyleClasses
	{
		@Test
		@DisplayName("addStyleClass adds once, hasStyleClass finds it, removeStyleClass removes it")
		void addHasRemove()
		{
			assertAll(
				() -> assertEquals(Boolean.TRUE, eval("elements.tf.hasStyleClass('a')")),
				() -> assertEquals(Boolean.FALSE, eval("elements.tf.hasStyleClass('c')")),
				() -> assertEquals("a,b,c", eval("elements.tf.addStyleClass('c'); elements.tf.getStyleClasses().join(',')")),
				() -> assertEquals("a,b,c", eval("elements.tf.addStyleClass('c'); elements.tf.getStyleClasses().join(',')")),
				() -> assertEquals("b,c", eval("elements.tf.removeStyleClass('a'); elements.tf.getStyleClasses().join(',')")),
				() -> assertEquals(Boolean.FALSE, eval("elements.tf.hasStyleClass('a')")));
		}

		@Test
		@DisplayName("getStyleClasses of a component without style class is empty")
		void emptyStyleClasses()
		{
			Object classes = eval("elements.lbl.getStyleClasses()");
			if (classes instanceof NativeArray array) assertEquals(0, array.getLength());
			else assertArrayEquals(new String[0], (String[])classes);
		}
	}

	@Nested
	@DisplayName("properties")
	class Properties
	{
		@Test
		@DisplayName("the legacy readOnly is the opposite of editable, both for get and put")
		void readOnly()
		{
			// the text field spec has its own readOnly property, so the legacy prototype is called directly here
			RuntimeLegacyComponent tf = legacy("tf");
			assertEquals(Boolean.FALSE, tf.get("readOnly", tf));

			tf.put("readOnly", tf, Boolean.TRUE);

			assertAll(
				() -> assertEquals(Boolean.TRUE, tf.get("readOnly", tf)),
				() -> assertEquals(Boolean.FALSE, controller.getFormUI().getWebComponent("tf").getProperty("editable")));
		}

		@Test
		@DisplayName("bgcolor maps to the background property")
		void bgcolor()
		{
			assertEquals("#ff0000", eval("elements.tf.bgcolor = '#ff0000'; elements.tf.background"));
		}

		@Test
		@DisplayName("client properties are stored and read back")
		void clientProperty()
		{
			assertAll(
				() -> assertNull(legacy("tf").getClientProperty("k", legacy("tf"))),
				() -> assertEquals("v", eval("elements.tf.putClientProperty('k', 'v'); elements.tf.getClientProperty('k')")));
		}

		@Test
		@DisplayName("an unknown property is not found so the object prototype is searched")
		void unknownProperty()
		{
			RuntimeLegacyComponent tf = legacy("tf");
			assertAll(
				() -> assertEquals(Scriptable.NOT_FOUND, tf.get("notExisting", tf)),
				() -> assertEquals(Boolean.FALSE, eval("elements.tf.hasOwnProperty('x')")));
		}

		@Test
		@DisplayName("has knows the legacy api, spec properties and style class functions")
		void has()
		{
			RuntimeLegacyComponent tf = legacy("tf");
			assertAll(
				// the text field declares readOnly as a private spec property, a label does not declare it at all
				() -> assertFalse(tf.has("readOnly", tf), "private readOnly"),
				() -> assertTrue(legacy("lbl").has("readOnly", legacy("lbl")), "legacy readOnly"),
				() -> assertTrue(tf.has("getLabelForElementNames", tf), "getLabelForElementNames"),
				() -> assertTrue(tf.has("bgcolor", tf), "bgcolor"),
				() -> assertTrue(tf.has("requestFocus", tf), "requestFocus"),
				() -> assertTrue(tf.has("background", tf), "background"),
				() -> assertTrue(tf.has("getBackground", tf), "getBackground"),
				() -> assertFalse(tf.has("notExisting", tf), "notExisting"),
				() -> assertFalse(tf.has("dataProviderID", tf), "dataProviderID"),
				() -> assertFalse(tf.has(0, tf)),
				() -> assertNull(tf.get(0, tf)),
				() -> assertTrue(Arrays.asList(tf.getIds()).contains("getElementType")));
		}

		@Test
		@DisplayName("setSize and setLocation on a tab panel update size and location")
		void setSizeAndLocation()
		{
			eval("elements.tp.setSize(70, 80); elements.tp.setLocation(7, 8)");
			assertAll(
				() -> assertEquals(new Dimension(70, 80), controller.getFormUI().getWebComponent("tp").getProperty("size")),
				() -> assertEquals(new Point(7, 8), controller.getFormUI().getWebComponent("tp").getProperty("location")));
		}

		@Test
		@DisplayName("setSize and setLocation on a component without size/location in its spec do not store the arguments as a property")
		void setSizeAndLocationWithoutGeometryInSpec()
		{
			eval("elements.tf.setSize(80, 30); elements.tf.setLocation(7, 8)");
			assertAll(
				() -> assertNull(controller.getFormUI().getWebComponent("tf").getProperty("size")),
				() -> assertNull(controller.getFormUI().getWebComponent("tf").getProperty("location")),
				() -> assertEquals(Scriptable.NOT_FOUND, legacy("tf").get("width", legacy("tf"))));
		}
	}

	@Test
	@DisplayName("generatePropertyName follows the bean naming rules")
	void generatePropertyName()
	{
		RuntimeLegacyComponent tf = legacy("tf");
		assertAll(
			() -> assertEquals("background", tf.generatePropertyName("getBackground")),
			() -> assertEquals("enabled", tf.generatePropertyName("isEnabled")),
			() -> assertEquals("x", tf.generatePropertyName("getX")),
			() -> assertEquals("URL", tf.generatePropertyName("getURL")),
			() -> assertEquals("size", tf.generatePropertyName("setSize")));
	}
}
