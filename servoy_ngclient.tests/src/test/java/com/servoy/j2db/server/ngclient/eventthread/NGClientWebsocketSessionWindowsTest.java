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

package com.servoy.j2db.server.ngclient.eventthread;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.sablo.Container;

import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.server.ngclient.INGApplication;
import com.servoy.j2db.server.ngclient.INGClientWebsocketSession;
import com.servoy.j2db.server.ngclient.INGClientWindow;
import com.servoy.j2db.server.ngclient.INGClientWindow.IFormHTMLAndJSGenerator;
import com.servoy.j2db.server.ngclient.INGFormElement;
import com.servoy.j2db.server.ngclient.NGRuntimeWindow;
import com.servoy.j2db.server.ngclient.NGRuntimeWindowManager;

/**
 * Tests of {@link NGClientWebsocketSessionWindows} with a mocked session and mocked windows.
 */
@SuppressWarnings("nls")
class NGClientWebsocketSessionWindowsTest
{
	private INGClientWebsocketSession session;
	private NGRuntimeWindowManager windowManager;
	private final List<INGClientWindow> windows = new ArrayList<>();

	@BeforeEach
	void setUp()
	{
		session = mock(INGClientWebsocketSession.class);
		when(session.getWindows()).thenReturn(windows);
		INGApplication client = mock(INGApplication.class);
		when(session.getClient()).thenReturn(client);
		windowManager = mock(NGRuntimeWindowManager.class);
		when(client.getRuntimeWindowManager()).thenReturn(windowManager);
	}

	private INGClientWindow window(int nr)
	{
		INGClientWindow window = mock(INGClientWindow.class);
		when(window.getNr()).thenReturn(nr);
		when(window.getName()).thenReturn("window" + nr);
		when(window.getCurrentFormUrl()).thenReturn("url" + nr);
		windows.add(window);
		return window;
	}

	@Nested
	class LastKnownWindow
	{
		@Test
		void singleWindowIsUsedForTheWindowCalls()
		{
			INGClientWindow only = window(4);
			Container form = mock(Container.class);
			when(only.getForm("f")).thenReturn(form);
			Container container = mock(Container.class);

			NGClientWebsocketSessionWindows sessionWindows = new NGClientWebsocketSessionWindows(session);
			sessionWindows.registerContainer(container);

			assertAll(
				() -> assertEquals(4, sessionWindows.getNr()),
				() -> assertEquals("window4", sessionWindows.getName()),
				() -> assertEquals("url4", sessionWindows.getCurrentFormUrl()),
				() -> assertSame(form, sessionWindows.getForm("f")),
				() -> verify(only).registerContainer(container),
				() -> assertSame(session, sessionWindows.getSession()));
		}

		@Test
		void withSeveralWindowsTheCurrentRuntimeWindowIsUsed()
		{
			window(1);
			INGClientWindow second = window(2);
			NGRuntimeWindow current = mock(NGRuntimeWindow.class);
			when(current.getName()).thenReturn("2");
			when(windowManager.getCurrentWindow()).thenReturn(current);

			NGClientWebsocketSessionWindows sessionWindows = new NGClientWebsocketSessionWindows(session);

			assertAll(
				() -> assertEquals(2, sessionWindows.getNr()),
				() -> assertEquals("window2", sessionWindows.getName()));
			verify(second).getName();
		}

		@Test
		void withSeveralWindowsAndNoMatchingCurrentWindowTheSessionDefaultsAreUsed()
		{
			INGClientWindow first = window(1);
			window(2);
			NGRuntimeWindow current = mock(NGRuntimeWindow.class);
			when(current.getName()).thenReturn("9");
			when(windowManager.getCurrentWindow()).thenReturn(current);
			Container container = mock(Container.class);

			NGClientWebsocketSessionWindows sessionWindows = new NGClientWebsocketSessionWindows(session);
			sessionWindows.registerContainer(container);

			assertAll(
				() -> assertEquals(-1, sessionWindows.getNr()),
				() -> assertNull(sessionWindows.getName()),
				() -> assertNull(sessionWindows.getCurrentFormUrl()),
				() -> assertNull(sessionWindows.getForm("f")),
				() -> verify(first, never()).registerContainer(any()));
		}

		@Test
		void withoutWindowsTheSessionDefaultsAreUsed()
		{
			NGClientWebsocketSessionWindows sessionWindows = new NGClientWebsocketSessionWindows(session);

			assertAll(
				() -> assertEquals(-1, sessionWindows.getNr()),
				() -> assertNull(sessionWindows.getName()),
				() -> verify(windowManager, never()).getCurrentWindow());
		}
	}

	@Nested
	class Broadcasts
	{
		private INGClientWindow first;
		private INGClientWindow second;
		private NGClientWebsocketSessionWindows sessionWindows;
		private final Form form = mock(Form.class);
		private final INGFormElement element = mock(INGFormElement.class);

		@BeforeEach
		void twoWindows()
		{
			first = window(1);
			second = window(2);
			sessionWindows = new NGClientWebsocketSessionWindows(session);
		}

		@Test
		void formCallsGoToAllWindows()
		{
			IFormHTMLAndJSGenerator generator = mock(IFormHTMLAndJSGenerator.class);

			sessionWindows.updateForm(form, "f", generator);
			sessionWindows.setFormResolved("f", true);
			sessionWindows.destroyForm("f");
			sessionWindows.touchForm(form, "f", true, false);
			sessionWindows.registerAllowedForm("f", element);

			for (INGClientWindow window : List.of(first, second))
			{
				assertAll(
					() -> verify(window).updateForm(form, "f", generator),
					() -> verify(window).setFormResolved("f", true),
					() -> verify(window).destroyForm("f"),
					() -> verify(window).touchForm(form, "f", true, false),
					() -> verify(window).registerAllowedForm("f", element));
			}
		}

		@Test
		void registerAllowedRelationRegistersOnAllWindowsAndReturnsTheLastName()
		{
			when(first.registerAllowedRelation("rel", element)).thenReturn("r1");
			when(second.registerAllowedRelation("rel", element)).thenReturn("r2");

			assertAll(
				() -> assertEquals("r2", sessionWindows.registerAllowedRelation("rel", element)),
				() -> verify(first).registerAllowedRelation("rel", element));
		}

		@Test
		void hasFormIsTrueWhenAnyWindowHasIt()
		{
			when(second.hasForm("f")).thenReturn(true);
			when(second.hasFormChangedSinceLastSendToClient(form, "f")).thenReturn(true);

			assertAll(
				() -> assertTrue(sessionWindows.hasForm("f")),
				() -> assertFalse(sessionWindows.hasForm("g")),
				() -> assertTrue(sessionWindows.hasFormChangedSinceLastSendToClient(form, "f")),
				() -> assertFalse(sessionWindows.hasFormChangedSinceLastSendToClient(form, "g")));
		}

		@Test
		void relationNameComesFromTheFirstWindow()
		{
			when(first.getRelationName("uuid", element)).thenReturn("rel1");

			assertEquals("rel1", sessionWindows.getRelationName("uuid", element));
		}

		@Test
		void visibleIsAllowedWhenOneWindowAllowsIt() throws Exception
		{
			when(first.isVisibleAllowed("f", "rel", element)).thenThrow(new IllegalAccessException("first"));
			when(second.isVisibleAllowed("f", "rel", element)).thenReturn("allowed");

			assertEquals("allowed", sessionWindows.isVisibleAllowed("f", "rel", element));
		}

		@Test
		void visibleIsNotAllowedWhenNoWindowAllowsIt() throws Exception
		{
			when(first.isVisibleAllowed("f", "rel", element)).thenThrow(new IllegalAccessException("first"));
			when(second.isVisibleAllowed("f", "rel", element)).thenThrow(new IllegalAccessException("second"));

			IllegalAccessException e = assertThrows(IllegalAccessException.class, () -> sessionWindows.isVisibleAllowed("f", "rel", element));

			assertEquals("second", e.getMessage());
		}
	}

	@Test
	void relationNameWithoutWindowsIsNull()
	{
		assertNull(new NGClientWebsocketSessionWindows(session).getRelationName("uuid", mock(INGFormElement.class)));
	}
}
