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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.awt.Point;
import java.io.IOException;
import java.util.Arrays;

import org.json.JSONObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.sablo.InMemPackageReader;

import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Field;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.GraphicalComponent;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.server.ngclient.IWebFormController;
import com.servoy.j2db.server.ngclient.WebFormComponent;
import com.servoy.j2db.server.ngclient.property.AbstractSolutionTest;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.UUID;

/**
 * Tests {@link EventExecutor} by executing the events of components of a shown form.
 */
@SuppressWarnings("nls")
class EventExecutorTest extends AbstractSolutionTest
{
	private static final String FORM_NAME = "eventForm";

	private String formMethodUUID;
	private String argsMethodUUID;
	private String globalMethodUUID;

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
		form.createNewScriptVariable(DummyValidator.INSTANCE, "lastType", IColumnTypes.TEXT);
		form.createNewScriptVariable(DummyValidator.INSTANCE, "lastElement", IColumnTypes.TEXT);
		form.createNewScriptVariable(DummyValidator.INSTANCE, "myvar", IColumnTypes.TEXT);

		ScriptMethod formMethod = form.createNewScriptMethod(DummyValidator.INSTANCE, "onEvent");
		formMethod
			.setDeclaration("function onEvent(event) { lastType = event.getType(); lastElement = event.getElementName(); return 'form:' + event.getType(); }");
		formMethodUUID = formMethod.getUUID().toString();

		ScriptMethod argsMethod = form.createNewScriptMethod(DummyValidator.INSTANCE, "onArgs");
		argsMethod.setDeclaration("function onArgs(a, b, c) { return String(a) + '|' + String(b) + '|' + String(c); }");
		argsMethodUUID = argsMethod.getUUID().toString();

		ScriptMethod globalMethod = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", "globalEvent");
		globalMethod.setDeclaration("function globalEvent(event) { return 'global:' + event.getType(); }");
		globalMethodUUID = globalMethod.getUUID().toString();

		GraphicalComponent button = form.createNewGraphicalComponent(new Point(10, 10));
		button.setName("btn");
		button.setOnActionMethodID(formMethodUUID);
		button.setShowClick(true);

		GraphicalComponent buttonWithArgs = form.createNewGraphicalComponent(new Point(10, 50));
		buttonWithArgs.setName("btnArgs");
		buttonWithArgs.setOnActionMethodID(argsMethodUUID);
		buttonWithArgs.setShowClick(true);
		buttonWithArgs.putMethodArguments("onActionMethodID", Arrays.asList(null, "'fromDesign'", "42"));

		Field field = form.createNewField(new Point(10, 90));
		field.setName("field");
		field.setDisplayType(Field.TEXT_FIELD);
		field.setDataProviderID("myvar");
		field.setOnDataChangeMethodID(argsMethodUUID);
	}

	@Override
	protected void setupData() throws ServoyException
	{
	}

	private IWebFormController show()
	{
		return (IWebFormController)client.getFormManager().showFormInCurrentContainer(FORM_NAME);
	}

	private static JSONObject event(String eventName)
	{
		JSONObject event = new JSONObject();
		event.put("type", "event");
		event.put("eventName", eventName);
		event.put("modifiers", 0);
		event.put("timestamp", 1430912492641L);
		event.put("x", 1);
		event.put("y", 2);
		return event;
	}

	@ParameterizedTest(name = "{0} gives a JSEvent of type {1}")
	@CsvSource({ "onActionMethodID, action", "onDoubleClickMethodID, doubleClick", "onRightClickMethodID, rightClick" })
	@DisplayName("a form method gets a JSEvent with the type of the event handler")
	void formMethodGetsEventOfTheHandlerType(String handler, String expectedType)
	{
		IWebFormController controller = show();
		WebFormComponent button = controller.getFormUI().getWebComponent("btn");

		Object result = new EventExecutor(controller).executeEvent(button, handler, formMethodUUID, new Object[] { event(handler) });

		assertAll(
			() -> assertEquals("form:" + expectedType, result),
			() -> assertEquals(expectedType, controller.getFormScope().get("lastType")),
			() -> assertEquals("btn", controller.getFormScope().get("lastElement")));
	}

	@Test
	@DisplayName("a global method is executed in its global scope")
	void globalMethod()
	{
		IWebFormController controller = show();
		WebFormComponent button = controller.getFormUI().getWebComponent("btn");

		Object result = new EventExecutor(controller).executeEvent(button, "onActionMethodID", globalMethodUUID,
			new Object[] { event("onActionMethodID") });

		assertEquals("global:action", result);
	}

	@Test
	@DisplayName("design time method arguments replace the callback arguments that they define")
	void instanceMethodArguments()
	{
		IWebFormController controller = show();
		WebFormComponent button = controller.getFormUI().getWebComponent("btnArgs");

		Object result = new EventExecutor(controller).executeEvent(button, "onActionMethodID", argsMethodUUID,
			new Object[] { event("onActionMethodID") });

		// the first design argument is null, so the callback argument (the event) stays; the others are parsed JS expressions
		assertTrue(String.valueOf(result).startsWith("JSEvent(type = action"), String.valueOf(result));
		assertTrue(String.valueOf(result).endsWith("|fromDesign|42"), String.valueOf(result));
	}

	@Test
	@DisplayName("plain arguments are converted by the parameter types of the handler and JSON null becomes null")
	void plainArgumentsAreConverted()
	{
		IWebFormController controller = show();
		WebFormComponent field = controller.getFormUI().getWebComponent("field");

		Object result = new EventExecutor(controller).executeEvent(field, "onDataChangeMethodID", argsMethodUUID,
			new Object[] { JSONObject.NULL, "new", event("onDataChangeMethodID") });

		// JSONObject.NULL is turned into null (the script sees it as undefined), not passed as the JSONObject.NULL object
		assertTrue(String.valueOf(result).startsWith("undefined|new|JSEvent(type = dataChange"), String.valueOf(result));
	}

	@Test
	@DisplayName("an event with an unknown method uuid executes nothing")
	void unknownMethod()
	{
		IWebFormController controller = show();
		WebFormComponent button = controller.getFormUI().getWebComponent("btn");

		Object result = new EventExecutor(controller).executeEvent(button, "onActionMethodID", UUID.randomUUID().toString(),
			new Object[] { event("onActionMethodID") });

		assertAll(
			() -> assertNull(result),
			() -> assertNull(controller.getFormScope().get("lastType")));
	}

	@Test
	@DisplayName("an event with an invalid method id executes nothing")
	void invalidMethodId()
	{
		IWebFormController controller = show();
		WebFormComponent button = controller.getFormUI().getWebComponent("btn");

		Object result = new EventExecutor(controller).executeEvent(button, "onActionMethodID", "-1", new Object[] { event("onActionMethodID") });

		assertAll(
			() -> assertNull(result),
			() -> assertNull(controller.getFormScope().get("lastType")));
	}

	@Test
	@DisplayName("in find mode an unknown or invalid method executes nothing and does not throw")
	void unknownMethodInFindMode()
	{
		WebFormComponent button = show().getFormUI().getWebComponent("btn");
		// the form of this test has no datasource, so it cannot really be put in find mode: mock the controller
		IWebFormController controller = mock(IWebFormController.class);
		when(controller.getApplication()).thenReturn(client);
		when(controller.isInFindMode()).thenReturn(Boolean.TRUE);

		EventExecutor executor = new EventExecutor(controller);
		Object[] args = new Object[] { event("onActionMethodID") };

		assertAll(
			() -> assertNull(executor.executeEvent(button, "onActionMethodID", UUID.randomUUID().toString(), args)),
			() -> assertNull(executor.executeEvent(button, "onActionMethodID", "-1", args)));
	}

	@Test
	@DisplayName("createEvent builds an event JSON with the type and the selected index")
	void createEvent()
	{
		JSONObject event = EventExecutor.createEvent("onAction", 3);
		assertAll(
			() -> assertEquals("event", event.getString("type")),
			() -> assertEquals("onAction", event.getString("eventName")),
			() -> assertEquals(3, event.getInt("selectedIndex")),
			() -> assertEquals(0, event.getInt("modifiers")),
			() -> assertTrue(event.getLong("timestamp") > 0));
	}
}
