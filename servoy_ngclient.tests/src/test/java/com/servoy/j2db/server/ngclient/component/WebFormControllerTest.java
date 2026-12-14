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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.awt.Dimension;
import java.awt.Point;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.sablo.InMemPackageReader;

import com.servoy.j2db.persistence.Field;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.GraphicalComponent;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.scripting.JSApplication.FormAndComponent;
import com.servoy.j2db.scripting.JSEvent;
import com.servoy.j2db.server.ngclient.IWebFormController;
import com.servoy.j2db.server.ngclient.WebFormComponent;
import com.servoy.j2db.server.ngclient.WebFormUI;
import com.servoy.j2db.server.ngclient.property.AbstractSolutionTest;
import com.servoy.j2db.server.ngclient.property.types.ReadonlySabloValue;
import com.servoy.j2db.util.ServoyException;

/**
 * Tests {@link WebFormController} on a shown form of a test client.
 */
@SuppressWarnings("nls")
class WebFormControllerTest extends AbstractSolutionTest
{
	private static final String FORM_NAME = "controllerForm";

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
		form.createNewPart(Part.HEADER, 50);
		form.createNewPart(Part.BODY, 400);

		Field first = form.createNewField(new Point(5, 60));
		first.setName("first");
		first.setDisplayType(Field.TEXT_FIELD);
		Field second = form.createNewField(new Point(5, 100));
		second.setName("second");
		second.setDisplayType(Field.TEXT_FIELD);
		GraphicalComponent label = form.createNewGraphicalComponent(new Point(5, 150));
		label.setName("label");

		Form other = solution.createNewForm(validator, null, "otherForm", null, false, new Dimension(600, 400));
		other.setNavigatorID(Form.NAVIGATOR_NONE);
	}

	@Override
	protected void setupData() throws ServoyException
	{
	}

	private WebFormController show()
	{
		return (WebFormController)client.getFormManager().showFormInCurrentContainer(FORM_NAME);
	}

	private Object eval(WebFormController controller, String script)
	{
		Context cx = Context.enter();
		try
		{
			return cx.evaluateString(controller.getFormScope(), script, "WebFormControllerTest", 1, null);
		}
		finally
		{
			Context.exit();
		}
	}

	@Test
	@DisplayName("the default tab sequence follows the form index of the named elements")
	void defaultTabSequence()
	{
		WebFormController controller = show();
		// the label has no tab sequence, so it is not part of it
		assertArrayEquals(new String[] { "first", "second" }, controller.getTabSequence(), Arrays.toString(controller.getTabSequence()));
	}

	@Test
	@DisplayName("setTabSequence stores the order of the runtime components and updates their tabSeq")
	void setTabSequence()
	{
		WebFormController controller = show();
		Object second = eval(controller, "elements.second");
		Object first = eval(controller, "elements.first");

		controller.setTabSequence(new Object[] { new Object[] { second, first } });

		assertAll(
			() -> assertArrayEquals(new String[] { "second", "first" }, controller.getTabSequence()),
			() -> assertEquals(Integer.valueOf(1), controller.getFormUI().getWebComponent("second").getProperty("tabSeq")),
			() -> assertEquals(Integer.valueOf(2), controller.getFormUI().getWebComponent("first").getProperty("tabSeq")));
	}

	@Test
	@DisplayName("setTabSequence ignores null and a single null element")
	void setTabSequenceWithNull()
	{
		WebFormController controller = show();
		String[] before = controller.getTabSequence();

		controller.setTabSequence(null);
		controller.setTabSequence(new Object[] { null });

		assertArrayEquals(before, controller.getTabSequence());
	}

	@Test
	@DisplayName("setTabSequence leaves an entry empty for something that is not a runtime component")
	void setTabSequenceWithInvalidElement()
	{
		WebFormController controller = show();
		controller.setTabSequence(new Object[] { "notAComponent", eval(controller, "elements.first") });
		assertArrayEquals(new String[] { null, "first" }, controller.getTabSequence());
	}

	@Test
	@DisplayName("focusField finds a component by name and asks it to request focus")
	void focusField()
	{
		WebFormController controller = show();
		assertAll(
			() -> assertTrue(controller.focusField("first", false)),
			() -> assertFalse(controller.focusField("label", false), "a label has no requestFocus api"),
			() -> assertFalse(controller.focusField("doesNotExist", false)));
	}

	@Test
	@DisplayName("focusFirstField focuses the first visible component of the tab sequence")
	void focusFirstField()
	{
		WebFormController controller = show();
		assertTrue(controller.focusFirstField());
	}

	@Test
	@DisplayName("focusField with skipReadonly skips a read-only first component")
	void focusFirstFieldSkipsReadOnly()
	{
		WebFormController controller = show();
		controller.getFormUI().getWebComponent("first").setProperty("readOnly", Boolean.TRUE);
		controller.getFormUI().getWebComponent("second").setProperty("readOnly", Boolean.TRUE);

		assertAll(
			() -> assertFalse(controller.focusField(null, true), "all components are read-only"),
			() -> assertTrue(controller.focusField(null, false)));
	}

	@Test
	@DisplayName("the elements scope gives the runtime components by name and as an array")
	void webComponentElements()
	{
		WebFormController controller = show();
		RuntimeWebComponent first = controller.getWebComponentElement("first");
		RuntimeWebComponent[] all = controller.getWebComponentElements();

		assertAll(
			() -> assertNotNull(first),
			() -> assertSame(controller.getFormUI().getWebComponent("first"), first.getComponent()),
			() -> assertNull(controller.getWebComponentElement("doesNotExist")),
			() -> assertTrue(Arrays.stream(all).anyMatch(c -> "second".equals(c.getComponent().getName()))));
	}

	@Test
	@DisplayName("getPartYOffset is the height of the part before the requested part")
	void partYOffset()
	{
		WebFormController controller = show();
		assertAll(
			() -> assertEquals(0, controller.getPartYOffset(Part.HEADER)),
			() -> assertEquals(50, controller.getPartYOffset(Part.BODY)));
	}

	@Test
	@DisplayName("a form event carries the form name, the source and its element name")
	void jsEvent()
	{
		WebFormController controller = show();
		WebFormComponent component = controller.getFormUI().getWebComponent("first");

		JSEvent event = controller.getJSEvent(component, "onShowMethodID");
		JSEvent noSource = controller.getJSEvent(null, null);

		assertAll(
			() -> assertEquals(FORM_NAME, event.getFormName()),
			() -> assertSame(component, event.getSource()),
			() -> assertEquals("first", event.getElementName()),
			() -> assertEquals("onShow", event.getName()),
			() -> assertNull(noSource.getElementName()),
			() -> assertEquals(JSEvent.EventType.form.toString(), noSource.getType()));
	}

	@Test
	@DisplayName("the application names use the form scope as source when asked to")
	void jsApplicationNames()
	{
		WebFormController controller = show();
		FormAndComponent withFormScope = controller.getJSApplicationNames(null, null, true);
		FormAndComponent withoutSource = controller.getJSApplicationNames(null, null, false);
		assertAll(
			() -> assertSame(controller.getFormScope(), withFormScope.src),
			() -> assertEquals(FORM_NAME, withFormScope.formName),
			() -> assertNull(withoutSource.src));
	}

	@Test
	@DisplayName("setReadOnly and setComponentEnabled are applied to the form ui and remembered by the form manager")
	void readOnlyAndEnabled()
	{
		WebFormController controller = show();
		WebFormComponent first = controller.getFormUI().getWebComponent("first");
		controller.setReadOnly(true);
		controller.setComponentEnabled(false);
		Object readOnly = first.getProperty("readOnly");
		Object enabled = ((WebFormUI)controller.getFormUI()).getProperty("enabled");

		controller.pushParentReadOnly(false);
		controller.setComponentEnabled(true);

		assertAll(
			() -> assertTrue(readOnly instanceof ReadonlySabloValue r ? r.getValue() : Boolean.TRUE.equals(readOnly), String.valueOf(readOnly)),
			() -> assertEquals(Boolean.FALSE, enabled),
			() -> assertFalse(
				first.getProperty("readOnly") instanceof ReadonlySabloValue r ? r.getValue() : Boolean.TRUE.equals(first.getProperty("readOnly"))),
			() -> assertEquals(Boolean.TRUE, ((WebFormUI)controller.getFormUI()).getProperty("enabled")));
	}

	@Test
	@DisplayName("propagateFindMode puts the data adapter list in find mode and back")
	void propagateFindMode()
	{
		WebFormController controller = show();
		WebFormUI formUI = (WebFormUI)controller.getFormUI();
		controller.propagateFindMode(true);
		Object inFind = formUI.getProperty("findmode");
		controller.propagateFindMode(false);
		assertAll(
			() -> assertEquals(Boolean.TRUE, inFind),
			() -> assertEquals(Boolean.FALSE, formUI.getProperty("findmode")));
	}

	@Test
	@DisplayName("setRendering refuses to set the value it already has")
	void rendering()
	{
		WebFormController controller = show();
		controller.setRendering(true);
		assertAll(
			() -> assertTrue(controller.isRendering()),
			() -> assertThrows(IllegalArgumentException.class, () -> controller.setRendering(true)));
		controller.setRendering(false);
		assertFalse(controller.isRendering());
	}

	@Test
	@DisplayName("the parent form controller and the navigator properties are kept")
	void parentAndNavigatorProperties()
	{
		WebFormController controller = show();
		assertNull(controller.getParentFormController());
		IWebFormController parent = mock(IWebFormController.class);
		Map<String, Object> navigator = new HashMap<>();

		controller.setParentFormController(parent);
		controller.setNavigatorProperties(navigator);

		assertAll(
			() -> assertSame(parent, controller.getParentFormController()),
			() -> assertSame(navigator, controller.getNavigatorProperties()));
	}

	@Test
	@DisplayName("toString names the form and its state")
	void toStringNamesTheForm()
	{
		WebFormController controller = show();
		String text = controller.toString();
		assertAll(
			() -> assertTrue(text.startsWith("FormController[form: " + FORM_NAME), text),
			() -> assertTrue(text.contains("visible: true"), text));
	}

	@Test
	@DisplayName("setView -1 takes the view of the form")
	void view()
	{
		WebFormController controller = show();
		controller.setView(-1);
		int formView = controller.getForm().getView();
		assertEquals(formView, controller.getView());
		controller.setView(3);
		assertEquals(3, controller.getView());
	}

	@Test
	@DisplayName("recreateUI of a form that did not change since it was sent to the client keeps the ui as it is")
	void recreateUIWithoutChange()
	{
		WebFormController controller = show();
		controller.setTabSequence(new Object[] { eval(controller, "elements.second") });
		WebFormComponent before = controller.getFormUI().getWebComponent("first");

		assertTrue(controller.recreateUI());

		assertAll(
			() -> assertArrayEquals(new String[] { "second" }, controller.getTabSequence()),
			() -> assertSame(before, controller.getFormUI().getWebComponent("first")));
	}

	@Test
	@DisplayName("design mode is switched on with callbacks and off with null")
	void designMode()
	{
		WebFormController controller = show();
		com.servoy.j2db.DesignModeCallbacks callbacks = mock(com.servoy.j2db.DesignModeCallbacks.class);

		controller.setDesignMode(callbacks);
		boolean inDesign = controller.getDesignMode();
		controller.setDesignMode(null);

		assertAll(
			() -> assertTrue(inDesign),
			() -> assertFalse(controller.getDesignMode()),
			() -> assertNull(controller.getDesignModeCallbacks()));
	}

	@Test
	@DisplayName("hiding a form makes it invisible and showing another form hides it")
	void hideForm()
	{
		WebFormController controller = show();
		assertTrue(controller.isFormVisible());

		client.getFormManager().showFormInCurrentContainer("otherForm");

		assertFalse(controller.isFormVisible());
	}
}
