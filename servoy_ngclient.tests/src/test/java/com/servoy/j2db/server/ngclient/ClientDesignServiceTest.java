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

package com.servoy.j2db.server.ngclient;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.awt.Point;

import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mozilla.javascript.Undefined;

import com.servoy.base.scripting.api.IJSEvent;
import com.servoy.j2db.DesignModeCallbacks;
import com.servoy.j2db.persistence.StaticContentSpecLoader;
import com.servoy.j2db.scripting.JSEvent;
import com.servoy.j2db.server.ngclient.component.RuntimeWebComponent;

/**
 * Tests of {@link ClientDesignService} with a mocked application, form controller and design mode callbacks.
 */
@SuppressWarnings("nls")
class ClientDesignServiceTest
{
	private DesignModeCallbacks callbacks;
	private IWebFormController controller;
	private WebFormComponent buttonComponent;
	private RuntimeWebComponent button;
	private ClientDesignService service;

	@BeforeEach
	void setUp()
	{
		INGApplication application = mock(INGApplication.class);
		INGFormManager formManager = mock(INGFormManager.class);
		when(application.getFormManager()).thenReturn(formManager);
		controller = mock(IWebFormController.class);
		when(formManager.getForm("myForm")).thenReturn(controller);
		callbacks = mock(DesignModeCallbacks.class);
		when(controller.getDesignModeCallbacks()).thenReturn(callbacks);

		WebFormComponent otherComponent = mock(WebFormComponent.class);
		when(otherComponent.getName()).thenReturn("label");
		RuntimeWebComponent label = mock(RuntimeWebComponent.class);
		when(label.getComponent()).thenReturn(otherComponent);
		buttonComponent = mock(WebFormComponent.class);
		when(buttonComponent.getName()).thenReturn("button");
		button = mock(RuntimeWebComponent.class);
		when(button.getComponent()).thenReturn(buttonComponent);
		when(controller.getWebComponentElements()).thenReturn(new RuntimeWebComponent[] { label, button });

		service = new ClientDesignService(application);
	}

	private JSEvent capturedOnSelectEvent()
	{
		ArgumentCaptor<JSEvent> captor = ArgumentCaptor.forClass(JSEvent.class);
		verify(callbacks).executeOnSelect(captor.capture());
		return captor.getValue();
	}

	@Test
	void selectWithoutCallbackResultIsAllowedAndCarriesTheEventData() throws Exception
	{
		Object result = service.executeMethod("onselect",
			new JSONObject("{formname:'myForm', element:'button', event:{timestamp:1000, x:5, y:7, modifiers:2}}"));

		JSEvent event = capturedOnSelectEvent();
		assertAll(
			() -> assertEquals(Boolean.TRUE, result),
			() -> assertEquals("myForm", event.getFormName()),
			() -> assertEquals("onselect", event.getName()),
			() -> assertEquals(IJSEvent.ACTION, event.getType()),
			() -> assertEquals(1000L, event.getTimestamp().getTime()),
			() -> assertEquals(5, event.getX()),
			() -> assertEquals(7, event.getY()),
			() -> assertEquals(2, event.getModifiers()),
			() -> assertArrayEquals(new Object[] { button }, (Object[])event.getData()));
	}

	@Test
	void selectReturningFalseIsPassedOn() throws Exception
	{
		when(callbacks.executeOnSelect(any())).thenReturn(Boolean.FALSE);

		assertEquals(Boolean.FALSE, service.executeMethod("onselect", new JSONObject("{formname:'myForm', element:'button'}")));
	}

	@Test
	void selectReturningUndefinedIsAllowed() throws Exception
	{
		when(callbacks.executeOnSelect(any())).thenReturn(Undefined.instance);

		assertEquals(Boolean.TRUE, service.executeMethod("onselect", new JSONObject("{formname:'myForm', element:'button'}")));
	}

	@Test
	void eventWithoutTimestampGetsTheCurrentTime() throws Exception
	{
		long before = System.currentTimeMillis();

		service.executeMethod("onselect", new JSONObject("{formname:'myForm', element:'button', event:{}}"));

		long after = System.currentTimeMillis();
		long timestamp = capturedOnSelectEvent().getTimestamp().getTime();
		assertAll(
			() -> assertTrue(timestamp >= before, "timestamp not before the call"),
			() -> assertTrue(timestamp <= after, "timestamp not after the call"));
	}

	@Test
	void layoutPrefixIsStrippedAndLocationAndSizeAreApplied() throws Exception
	{
		service.executeMethod("ondrop",
			new JSONObject("{formname:'myForm', element:'layout.button', location:{x:10, y:20}, size:{width:30, height:40}}"));

		ArgumentCaptor<JSEvent> captor = ArgumentCaptor.forClass(JSEvent.class);
		verify(callbacks).executeOnDrop(captor.capture());
		assertAll(
			() -> verify(buttonComponent).setProperty(StaticContentSpecLoader.PROPERTY_LOCATION.getPropertyName(), new Point(10, 20)),
			() -> verify(buttonComponent).setProperty(StaticContentSpecLoader.PROPERTY_SIZE.getPropertyName(), new Dimension(30, 40)),
			() -> assertEquals(IJSEvent.EventType.onDrop.toString(), captor.getValue().getType()),
			() -> assertArrayEquals(new Object[] { button }, (Object[])captor.getValue().getData()));
	}

	@Test
	void unknownElementGivesAnEmptySelection() throws Exception
	{
		service.executeMethod("onselect", new JSONObject("{formname:'myForm', element:'nothere'}"));

		assertAll(
			() -> assertArrayEquals(new Object[0], (Object[])capturedOnSelectEvent().getData()),
			() -> verify(buttonComponent, never()).setProperty(any(), any()));
	}

	@ParameterizedTest
	@CsvSource({ "ondrag, onDrag", "onrightclick, rightClick", "ondoubleclick, doubleClick" })
	void eachMethodCallsItsCallbackWithItsEventType(String methodName, String eventType) throws Exception
	{
		ArgumentCaptor<JSEvent> captor = ArgumentCaptor.forClass(JSEvent.class);
		when(callbacks.executeOnDrag(captor.capture())).thenReturn("drag");
		when(callbacks.executeOnRightClick(captor.capture())).thenReturn("rightclick");
		when(callbacks.executeOnDblClick(captor.capture())).thenReturn("dblclick");

		Object result = service.executeMethod(methodName, new JSONObject("{formname:'myForm'}"));

		assertAll(
			() -> assertEquals(methodName.substring(2).replace("double", "dbl"), result),
			() -> assertEquals(eventType, captor.getValue().getType()),
			() -> assertEquals(methodName, captor.getValue().getName()));
	}

	@Test
	void resizeReturnsTheCallbackResultAndUndefinedBecomesNull() throws Exception
	{
		when(callbacks.executeOnResize(any())).thenReturn("resized", Undefined.instance);

		assertAll(
			() -> assertEquals("resized", service.executeMethod("onresize", new JSONObject("{formname:'myForm'}"))),
			() -> assertNull(service.executeMethod("onresize", new JSONObject("{formname:'myForm'}"))));
	}

	@Test
	void unknownMethodReturnsNull() throws Exception
	{
		assertNull(service.executeMethod("other", new JSONObject("{formname:'myForm'}")));
	}

	@Test
	void formNotInDesignModeIsIgnored() throws Exception
	{
		when(controller.getDesignModeCallbacks()).thenReturn(null);

		assertAll(
			() -> assertNull(service.executeMethod("onselect", new JSONObject("{formname:'myForm', element:'button'}"))),
			() -> assertNull(service.executeMethod("onselect", new JSONObject("{formname:'unknownForm'}"))));
	}
}
