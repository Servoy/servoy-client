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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.util.Map;
import java.util.Properties;

import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.sablo.websocket.IClientService;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.JSWindow;
import com.servoy.j2db.scripting.info.NGCONSTANTS;

/**
 * Behaviour tests of {@link NGRuntimeWindow}: what it sends to the client side window service, with a mocked client.
 */
@SuppressWarnings("nls")
class NGRuntimeWindowTest
{
	private INGApplication application;
	private IClientService windowService;
	private Properties settings;

	@BeforeEach
	void setUp()
	{
		application = mock(INGApplication.class);
		INGClientWebsocketSession session = mock(INGClientWebsocketSession.class);
		windowService = mock(IClientService.class);
		settings = new Properties();
		when(application.getWebsocketSession()).thenReturn(session);
		when(session.getClientService(NGRuntimeWindowManager.WINDOW_SERVICE)).thenReturn(windowService);
		when(application.getSettings()).thenReturn(settings);
		when(application.getI18NMessageIfPrefixed(any())).then(org.mockito.AdditionalAnswers.returnsFirstArg());
	}

	private NGRuntimeWindow window(String name, int type)
	{
		return new NGRuntimeWindow(application, name, type, null);
	}

	private Object[] sentArguments(String function)
	{
		ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
		verify(windowService).executeAsyncServiceCall(eq(function), args.capture());
		return args.getValue();
	}

	@Nested
	class Bounds
	{
		@Test
		void changedLocationIsSentOnce()
		{
			NGRuntimeWindow w = window("dlg", JSWindow.DIALOG);

			w.setLocation(10, 20);
			w.setLocation(10, 20);

			Object[] args = sentArguments("setLocation");
			assertAll(
				() -> assertEquals("dlg", args[0]),
				() -> assertEquals(Map.of("x", 10, "y", 20), args[1]),
				() -> assertEquals(10, w.getX()),
				() -> assertEquals(20, w.getY()));
		}

		@Test
		void locationUpdateFromTheClientIsNotSentBack()
		{
			NGRuntimeWindow w = window("dlg", JSWindow.DIALOG);

			w.updateLocation(3, 4);

			assertEquals(3, w.getX());
			verify(windowService, never()).executeAsyncServiceCall(anyString(), any());
		}

		@Test
		void changedSizeIsSentOnce() throws IOException
		{
			NGRuntimeWindow w = window("dlg", JSWindow.DIALOG);

			w.setSize(300, 200);
			w.setSize(300, 200);

			assertAll(
				() -> assertEquals(Map.of("width", 300, "height", 200), sentArguments("setSize")[1]),
				() -> assertEquals(300, w.getWidth()),
				() -> assertEquals(200, w.getHeight()));
			verify(windowService, never()).executeServiceCall(anyString(), any());
		}

		@Test
		void updateSizeReportsWhetherItChanged()
		{
			NGRuntimeWindow w = window("dlg", JSWindow.DIALOG);

			assertAll(
				() -> assertTrue(w.updateSize(10, 20)),
				() -> assertFalse(w.updateSize(10, 20)),
				() -> assertTrue(w.updateSize(10, 21)));
		}

		@Test
		void unknownSizeIsAskedFromTheClient() throws IOException
		{
			when(windowService.executeServiceCall(eq("getSize"), any())).thenReturn(new JSONObject("{width:640,height:480}"));
			NGRuntimeWindow w = window("dlg", JSWindow.DIALOG);

			assertEquals(640, w.getWidth());
			assertEquals(480, w.getHeight());
		}

		@Test
		void failingSizeRequestKeepsTheSizeUnknown() throws IOException
		{
			when(windowService.executeServiceCall(eq("getSize"), any())).thenThrow(new IOException("closed"));

			assertEquals(-1, window("dlg", JSWindow.DIALOG).getWidth());
		}

		@Test
		void initialBoundsAndResetAreSent()
		{
			NGRuntimeWindow w = window("dlg", JSWindow.DIALOG);

			w.setInitialBounds(1, 2, 3, 4);
			w.resetBounds();

			assertAll(
				() -> assertEquals(Map.of("x", 1, "y", 2, "width", 3, "height", 4), sentArguments("setInitialBounds")[1]),
				() -> assertArrayEquals(new Object[] { "dlg" }, sentArguments("resetBounds")));
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "toFront", "toBack", "requestFullscreen" })
	void windowOperationsAreSentWithTheWindowName(String operation)
	{
		NGRuntimeWindow w = window("dlg", JSWindow.DIALOG);

		switch (operation)
		{
			case "toFront" -> w.toFront();
			case "toBack" -> w.toBack();
			default -> w.requestFullscreen();
		}

		assertArrayEquals(new Object[] { "dlg" }, sentArguments(operation));
	}

	@Test
	void windowPropertiesAreSentToTheClient()
	{
		NGRuntimeWindow w = window("dlg", JSWindow.DIALOG);

		w.setOpacity(0.5f);
		w.setResizable(false);
		w.setUndecorated(true);
		w.setCloseOnEscape(true);
		w.setTransparent(true);
		w.setStoreBounds(true);
		w.setCSSClass("myClass");

		assertAll(
			() -> assertArrayEquals(new Object[] { "dlg", 0.5f }, sentArguments("setOpacity")),
			() -> assertArrayEquals(new Object[] { "dlg", false }, sentArguments("setResizable")),
			() -> assertArrayEquals(new Object[] { "dlg", true }, sentArguments("setUndecorated")),
			() -> assertArrayEquals(new Object[] { "dlg", true }, sentArguments("setCloseOnEscape")),
			() -> assertArrayEquals(new Object[] { "dlg", true }, sentArguments("setTransparent")),
			() -> assertArrayEquals(new Object[] { "dlg", Boolean.TRUE }, sentArguments("setStoreBounds")),
			() -> assertArrayEquals(new Object[] { "dlg", "myClass" }, sentArguments("setCSSClassName")),
			() -> assertFalse(w.isResizable()),
			() -> assertTrue(w.isUndecorated()));
	}

	@Nested
	class Title
	{
		private Solution solution;

		@BeforeEach
		void solution()
		{
			solution = mock(Solution.class);
			when(solution.getName()).thenReturn("mySolution");
			when(application.getSolution()).thenReturn(solution);
		}

		@Test
		void dialogTitleIsSentAsIs()
		{
			window("dlg", JSWindow.DIALOG).setTitle("My dialog");

			assertArrayEquals(new Object[] { "dlg", "My dialog" }, sentArguments("setTitle"));
		}

		@Test
		void mainWindowTitleCombinesSolutionTitleAndAppName()
		{
			window("main", JSWindow.WINDOW).setTitle("Orders");

			assertEquals("mySolution - Orders - Servoy NG Client", sentArguments("setTitle")[1]);
		}

		@Test
		void emptySolutionTitleIsLeftOut()
		{
			when(solution.getTitleText()).thenReturn("<empty>");

			window("main", JSWindow.WINDOW).setTitle("Orders");

			assertEquals("Orders - Servoy NG Client", sentArguments("setTitle")[1]);
		}

		@Test
		void brandingTitleReplacesTheAppName()
		{
			when(solution.getTitleText()).thenReturn("<empty>");
			settings.setProperty("servoy.branding", "true");
			when(application.getClientProperty(NGCONSTANTS.WINDOW_BRANDING_TITLE)).thenReturn("Acme");

			window("main", JSWindow.WINDOW).setTitle((String)null);

			assertEquals("Acme", sentArguments("setTitle")[1]);
		}
	}

	@Nested
	class Navigator
	{
		@Test
		void noNavigatorWhenNotSet()
		{
			assertNull(window("dlg", JSWindow.DIALOG).getNavigator());
		}

		@Test
		void navigatorFormIsLookedUpOnce()
		{
			FlattenedSolution fs = mock(FlattenedSolution.class);
			Form navForm = mock(Form.class);
			when(navForm.getName()).thenReturn("nav");
			when(fs.getForm("uuid-1")).thenReturn(navForm);
			when(application.getFlattenedSolution()).thenReturn(fs);
			INGFormManager formManager = mock(INGFormManager.class);
			IWebFormController navController = mock(IWebFormController.class);
			when(formManager.getForm("nav")).thenReturn(navController);
			when(application.getFormManager()).thenReturn(formManager);
			NGRuntimeWindow w = window("main", JSWindow.WINDOW);

			w.setNavigator("uuid-1");

			assertSame(navController, w.getNavigator());
			assertNull(w.getNavigator(), "the navigator is consumed by the first lookup");
		}

		@Test
		void noneAndIgnoreAreNoNavigatorForm()
		{
			NGRuntimeWindow w = window("main", JSWindow.WINDOW);

			w.setNavigator(Form.NAVIGATOR_NONE);
			assertNull(w.getNavigator());
			w.setNavigator(Form.NAVIGATOR_IGNORE);
			assertNull(w.getNavigator());
		}
	}

	@Test
	void controllerIsLookedUpByTheFormName()
	{
		NGRuntimeWindow w = window("dlg", JSWindow.DIALOG);
		assertNull(w.getController());

		w.setController(null);

		assertAll(
			() -> assertNull(w.getController()),
			() -> assertEquals("dlg", w.getContainerName()),
			() -> assertSame(w, w.getWrappedObject()),
			() -> assertEquals(0, w.getHistory().getLength()));
	}
}
