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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;

import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.sablo.services.client.SabloService;
import org.sablo.services.server.FormServiceHandler;
import org.sablo.websocket.CurrentWindow;
import org.sablo.websocket.DelayedReturnValue;
import org.sablo.websocket.WebsocketSessionKey;

import com.servoy.j2db.DesignModeCallbacks;
import com.servoy.j2db.IBasicFormManager.History;
import com.servoy.j2db.server.ngclient.component.RuntimeWebComponent;

/**
 * Behaviour tests of the form service methods of {@link NGFormServiceHandler}, called with the json arguments the
 * client sends, against a mocked client, form manager and current window.
 */
@SuppressWarnings("nls")
class NGFormServiceHandlerTest
{
	private static final int DONT_CARE = 7;

	private INGClientWebsocketSession session;
	private INGApplication client;
	private INGFormManager formManager;
	private INGClientWindow window;
	private NGFormServiceHandler handler;

	private IWebFormController controller;
	private WebFormUI formUI;
	private IDataAdapterList dal;
	private WebFormComponent component;

	@BeforeEach
	void setUp()
	{
		session = mock(INGClientWebsocketSession.class);
		client = mock(INGApplication.class);
		formManager = mock(INGFormManager.class);
		when(session.getClient()).thenReturn(client);
		when(session.getSessionKey()).thenReturn(new WebsocketSessionKey("http", 1));
		when(session.isValid()).thenReturn(true);
		when(client.getFormManager()).thenReturn(formManager);

		window = mock(INGClientWindow.class);
		when(window.getSession()).thenReturn(session);
		CurrentWindow.set(window);

		controller = mock(IWebFormController.class);
		formUI = mock(WebFormUI.class);
		dal = mock(IDataAdapterList.class);
		component = mock(WebFormComponent.class);
		when(controller.getFormUI()).thenReturn(formUI);
		when(formUI.getController()).thenReturn(controller);
		when(formUI.getDataAdapterList()).thenReturn(dal);
		when(formUI.getWebComponent("myBean")).thenReturn(component);
		when(formUI.getComponent("myBean")).thenReturn(component);
		// a parent container means the form is nested; checkAndSetParentWindow then does not touch the window name
		when(formUI.getParentContainer()).thenReturn(new Object());

		handler = new NGFormServiceHandler(session);
	}

	@AfterEach
	void tearDown()
	{
		CurrentWindow.set(null);
	}

	private Object call(String method, String json) throws Exception
	{
		return handler.executeMethod(method, new JSONObject(json));
	}

	@Nested
	class SvyPush
	{
		@Test
		void unknownFormIsIgnored() throws Exception
		{
			assertNull(call("svyPush", "{formname:'nope', beanname:'myBean', property:'dataProviderID', changes:{dataProviderID:'x'}}"));
			// the third argument (fslRowID) is null here, so match it with any() and not anyString()
			verify(dal, never()).pushChanges(any(), anyString(), any());
			verify(formUI, never()).getWebComponent(anyString());
		}

		@Test
		void changedValueIsPushedToTheDataAdapterList() throws Exception
		{
			when(window.getForm("myForm")).thenReturn(formUI);

			call("svyPush", "{formname:'myForm', beanname:'myBean', property:'dataProviderID', changes:{dataProviderID:'x'}, fslRowID:'row1'}");

			verify(component).putBrowserProperty("dataProviderID", "x");
			verify(dal).pushChanges(component, "dataProviderID", "row1");
		}

		@Test
		void emptyStringForANullValueIsNotPushed() throws Exception
		{
			when(window.getForm("myForm")).thenReturn(formUI);
			when(dal.getDataProviderID(component, "dataProviderID")).thenReturn("name");

			call("svyPush", "{formname:'myForm', beanname:'myBean', property:'dataProviderID', changes:{dataProviderID:''}}");

			verify(dal, never()).pushChanges(any(), anyString(), any());
		}
	}

	@Nested
	class StartEdit
	{
		@Test
		void startsEditingTheProperty() throws Exception
		{
			when(formManager.getFormAndSetCurrentWindow("myForm")).thenReturn(controller);

			call("startEdit", "{formname:'myForm', beanname:'myBean', property:'dataProviderID', fslRowID:'r1'}");

			verify(dal).startEdit(component, "dataProviderID", "r1");
		}

		@Test
		void withoutFormManagerNothingHappens() throws Exception
		{
			when(client.getFormManager()).thenReturn(null);

			assertNull(call("startEdit", "{formname:'myForm'}"));
			verify(dal, never()).startEdit(any(), anyString(), any());
		}
	}

	@Nested
	class ExecuteInlineScript
	{
		@BeforeEach
		void form()
		{
			when(formManager.getFormAndSetCurrentWindow("myForm")).thenReturn(controller);
		}

		@Test
		void scriptOfAVisibleFormIsExecuted() throws Exception
		{
			when(controller.isFormVisible()).thenReturn(true);
			when(dal.executeInlineScript(eq("encryptedScript"), any(), isNull())).thenReturn("result");

			assertEquals("result", call("executeInlineScript", "{formname:'myForm', script:'encryptedScript', params:{a:1}}"));
			verify(client).updateLastAccessed();
		}

		@Test
		void withoutFormNameTheCurrentFormIsUsed() throws Exception
		{
			when(controller.isFormVisible()).thenReturn(true);
			when(controller.getName()).thenReturn("myForm");
			when(formManager.getCurrentForm()).thenReturn(controller);
			when(dal.executeInlineScript(anyString(), any(), any())).thenReturn(Integer.valueOf(3));

			assertEquals(Integer.valueOf(3), call("executeInlineScript", "{script:'s'}"));
		}

		@Test
		void scriptOfAnInvisibleFormIsNotExecuted() throws Exception
		{
			assertNull(call("executeInlineScript", "{formname:'myForm', script:'s'}"));
			verify(dal, never()).executeInlineScript(anyString(), any(), any());
		}

		@Test
		void scriptInDesignModeIsIgnored() throws Exception
		{
			when(controller.isFormVisible()).thenReturn(true);
			when(controller.getDesignModeCallbacks()).thenReturn(mock(DesignModeCallbacks.class));

			assertNull(call("executeInlineScript", "{formname:'myForm', script:'s'}"));
			verify(dal, never()).executeInlineScript(anyString(), any(), any());
		}

		@Test
		void failingScriptReturnsNull() throws Exception
		{
			when(controller.isFormVisible()).thenReturn(true);
			when(dal.executeInlineScript(anyString(), any(), any())).thenThrow(new IllegalStateException("script error"));

			assertNull(call("executeInlineScript", "{formname:'myForm', script:'s'}"));
		}
	}

	@Nested
	class FormVisibility
	{
		private NGRuntimeWindowManager windowManager;

		@BeforeEach
		void form()
		{
			when(formManager.getForm("myForm")).thenReturn(controller);
			when(formManager.getFormAndSetCurrentWindow("myForm")).thenReturn(controller);
			windowManager = mock(NGRuntimeWindowManager.class);
			when(client.getRuntimeWindowManager()).thenReturn(windowManager);
		}

		@Test
		void hideOfATopLevelFormSetsItsWindowAndReturnsTheResult() throws Exception
		{
			when(formUI.getParentContainer()).thenReturn(null);
			NGRuntimeWindow current = mock(NGRuntimeWindow.class);
			when(current.getName()).thenReturn("dialog");
			when(windowManager.getCurrentWindow()).thenReturn(current);
			when(controller.notifyVisible(eq(false), anyList(), eq(true))).thenReturn(true);

			Object result = call("formvisibility", "{formname:'myForm', visible:false}");

			assertAll(
				() -> assertEquals(Boolean.TRUE, result),
				() -> verify(formUI).setParentWindowName("dialog"));
		}

		@Test
		void blockedHideReturnsFalse() throws Exception
		{
			when(controller.notifyVisible(eq(false), anyList(), eq(true))).thenReturn(false);

			assertEquals(Boolean.FALSE, call("formvisibility", "{formname:'myForm', visible:false}"));
		}

		@Test
		void showReturnsADelayedValueThatTellsTheClientTheFormIsShown() throws Exception
		{
			SabloService sabloService = mock(SabloService.class);
			when(session.getSabloService()).thenReturn(sabloService);
			when(controller.notifyVisible(eq(true), anyList(), eq(true))).thenReturn(true);

			Object result = call("formvisibility", "{formname:'myForm', visible:true}");

			DelayedReturnValue delayed = assertInstanceOf(DelayedReturnValue.class, result);
			verify(sabloService).setExpectFormToShowOnClient(true);
			assertAll(
				() -> assertEquals(FormServiceHandler.EVENT_LEVEL_INITIAL_FORM_DATA_REQUEST, delayed.getEventLevelForPostponedReturn()),
				() -> assertEquals(Boolean.TRUE, delayed.getValueToReturn()));
			verify(sabloService).setExpectFormToShowOnClient(false);
			verify(window).isVisibleAllowed("myForm", null, null);
		}

		@Test
		void destroyedFormIsNotNotified() throws Exception
		{
			when(controller.isDestroyed()).thenReturn(true);

			assertEquals(Boolean.TRUE, call("formvisibility", "{formname:'myForm', visible:false}"));
			verify(controller, never()).notifyVisible(anyBoolean(), anyList(), anyBoolean());
		}
	}

	@Test
	void formLoadedAndUnloadedMarkTheFormResolvedOnTheWindow() throws Exception
	{
		call("formLoaded", "{formname:'myForm'}");
		call("formUnloaded", "{formname:'myForm'}");

		verify(window).setFormResolved("myForm", true);
		verify(window).setFormResolved("myForm", false);
	}

	@Nested
	class GotoForm
	{
		@Test
		void goesBackInTheHistoryOfTheWindowOfTheForm() throws Exception
		{
			when(formManager.getForm("myForm")).thenReturn(controller);
			when(formUI.getParentWindowName()).thenReturn("main");
			NGRuntimeWindowManager windowManager = mock(NGRuntimeWindowManager.class);
			NGRuntimeWindow runtimeWindow = mock(NGRuntimeWindow.class);
			History history = mock(History.class);
			when(client.getRuntimeWindowManager()).thenReturn(windowManager);
			when(windowManager.getWindow("main")).thenReturn(runtimeWindow);
			when(runtimeWindow.getHistory()).thenReturn(history);
			when(history.getFormIndex("myForm")).thenReturn(1);
			when(history.getIndex()).thenReturn(3);

			call("gotoform", "{formname:'myForm'}");

			verify(history).go(-2);
		}

		@Test
		void formNotInTheHistoryIsNotNavigated() throws Exception
		{
			when(formManager.getForm("myForm")).thenReturn(controller);
			when(formUI.getParentWindowName()).thenReturn("main");
			NGRuntimeWindowManager windowManager = mock(NGRuntimeWindowManager.class);
			NGRuntimeWindow runtimeWindow = mock(NGRuntimeWindow.class);
			History history = mock(History.class);
			when(client.getRuntimeWindowManager()).thenReturn(windowManager);
			when(windowManager.getWindow("main")).thenReturn(runtimeWindow);
			when(runtimeWindow.getHistory()).thenReturn(history);
			when(history.getFormIndex("myForm")).thenReturn(-1);

			call("gotoform", "{formname:'myForm'}");

			verify(history, never()).go(org.mockito.ArgumentMatchers.anyInt());
		}

		@Test
		void unknownFormIsIgnored() throws Exception
		{
			assertNull(call("gotoform", "{formname:'nope'}"));
			verify(client, never()).getRuntimeWindowManager();
		}
	}

	@Nested
	class CallServerSideApi
	{
		@Test
		void withoutFormManagerNothingIsCalled() throws Exception
		{
			when(client.getFormManager()).thenReturn(null);

			assertNull(call("callServerSideApi", "{formname:'myForm', beanname:'myBean', methodName:'m', args:[]}"));
		}

		@Test
		void formThatIsNotInUseIsIgnored() throws Exception
		{
			assertNull(call("callServerSideApi", "{formname:'myForm', beanname:'myBean', methodName:'m', args:[]}"));
		}

		@Test
		void designModeIgnoresTheCall() throws Exception
		{
			when(formManager.getCachedFormController("myForm")).thenReturn(controller);
			when(controller.getDesignModeCallbacks()).thenReturn(mock(DesignModeCallbacks.class));

			assertNull(call("callServerSideApi", "{formname:'myForm', beanname:'myBean', methodName:'m', args:[]}"));
			verify(controller, never()).getWebComponentElements();
		}

		@Test
		void unknownBeanFails() throws Exception
		{
			when(formManager.getCachedFormController("myForm")).thenReturn(controller);

			RuntimeException e = assertThrows(RuntimeException.class,
				() -> call("callServerSideApi", "{formname:'myForm', beanname:'otherBean', methodName:'m', args:[]}"));
			assertEquals("callServerSideApi for unknown bean 'otherBean' of form 'myForm'", e.getMessage());
		}

		@Test
		void beanWithoutRuntimeComponentFails() throws Exception
		{
			when(formManager.getCachedFormController("myForm")).thenReturn(controller);
			when(controller.getWebComponentElements()).thenReturn(new RuntimeWebComponent[0]);

			assertThrows(RuntimeException.class, () -> call("callServerSideApi", "{formname:'myForm', beanname:'myBean', methodName:'m', args:[]}"));
		}

		@Test
		void controllerWithoutUIFails() throws Exception
		{
			when(formManager.getCachedFormController("myForm")).thenReturn(controller);
			when(controller.getFormUI()).thenReturn(null);

			assertThrows(RuntimeException.class, () -> call("callServerSideApi", "{formname:'myForm', beanname:'myBean', methodName:'m', args:[]}"));
		}
	}

	@Test
	void performFindIsPassedToTheController() throws Exception
	{
		when(formManager.getForm("myForm")).thenReturn(controller);

		call("performFind", "{formname:'myForm', clear:true, reduce:false, showDialogOnNoResults:true}");

		verify(controller).performFind(true, false, true);
	}

	@Test
	void requestDataSetsTheCurrentWindowOfTheForm() throws Exception
	{
		assertNull(call("requestData", "{formname:'myForm'}"));
		verify(formManager).getFormAndSetCurrentWindow("myForm");
	}

	@Nested
	class ExecuteEvent
	{
		@BeforeEach
		void form()
		{
			when(formManager.getFormAndSetCurrentWindow("myForm")).thenReturn(controller);
		}

		@Test
		void eventInDesignModeIsIgnored() throws Exception
		{
			when(controller.getDesignModeCallbacks()).thenReturn(mock(DesignModeCallbacks.class));
			when(window.getForm("myForm")).thenReturn(formUI);

			assertNull(call("executeEvent", "{formname:'myForm', beanname:'myBean', event:'onAction', args:[], changes:{}}"));
			verify(component, never()).executeEvent(anyString(), any());
		}

		@Test
		void eventIsExecutedOnTheComponent() throws Exception
		{
			when(window.getForm("myForm")).thenReturn(formUI);

			call("executeEvent", "{formname:'myForm', beanname:'myBean', event:'onAction', args:[1], changes:{}}");

			verify(component).executeEvent("onAction", new Object[] { Integer.valueOf(1) });
		}
	}

	@Nested
	class EventThreadLevel
	{
		private final Map<Object, Object> runtimeProperties = new HashMap<>();

		@BeforeEach
		void properties()
		{
			when(client.getRuntimeProperties()).thenReturn(runtimeProperties);
		}

		@Test
		void formUnloadedAlwaysRunsWithTheInitialDataLevel()
		{
			runtimeProperties.put("NG2", Boolean.TRUE);
			assertEquals(FormServiceHandler.EVENT_LEVEL_INITIAL_FORM_DATA_REQUEST,
				handler.getMethodEventThreadLevel("formUnloaded", new JSONObject(), DONT_CARE));
		}

		@Test
		void ng1FormLoadedAndShowOfAStableFormGetTheInitialDataLevel()
		{
			assertAll(
				() -> assertEquals(FormServiceHandler.EVENT_LEVEL_INITIAL_FORM_DATA_REQUEST,
					handler.getMethodEventThreadLevel("formLoaded", new JSONObject(), DONT_CARE)),
				() -> assertEquals(FormServiceHandler.EVENT_LEVEL_INITIAL_FORM_DATA_REQUEST,
					handler.getMethodEventThreadLevel("formvisibility", new JSONObject("{formname:'myForm', visible:true}"), DONT_CARE)));
		}

		@Test
		void ng1ShowOfAChangingFormIsPostponed()
		{
			when(formManager.getCachedFormController("myForm")).thenReturn(controller);
			when(formUI.isChanging()).thenReturn(true);

			assertEquals(DONT_CARE, handler.getMethodEventThreadLevel("formvisibility", new JSONObject("{formname:'myForm', visible:true}"), DONT_CARE));
		}

		@Test
		void titaniumFormLoadedUsesTheDefaultLevel()
		{
			runtimeProperties.put("NG2", Boolean.TRUE);
			assertAll(
				() -> assertEquals(DONT_CARE, handler.getMethodEventThreadLevel("formLoaded", new JSONObject(), DONT_CARE)),
				() -> assertEquals(FormServiceHandler.EVENT_LEVEL_INITIAL_FORM_DATA_REQUEST,
					handler.getMethodEventThreadLevel("requestData", new JSONObject(), DONT_CARE)));
		}
	}
}
