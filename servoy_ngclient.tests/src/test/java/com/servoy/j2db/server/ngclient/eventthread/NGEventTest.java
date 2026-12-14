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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.sablo.eventthread.IEventDispatcher;
import org.sablo.websocket.CurrentWindow;
import org.sablo.websocket.WebsocketSessionKey;

import com.servoy.j2db.server.ngclient.INGApplication;
import com.servoy.j2db.server.ngclient.INGClientWebsocketSession;
import com.servoy.j2db.server.ngclient.INGClientWindow;
import com.servoy.j2db.server.ngclient.NGRuntimeWindow;
import com.servoy.j2db.server.ngclient.NGRuntimeWindowManager;

/**
 * Tests of {@link NGEvent} with a mocked client, session and window manager. The {@link CurrentWindow} thread local is cleared after each test.
 */
@SuppressWarnings("nls")
class NGEventTest
{
	private INGApplication client;
	private INGClientWebsocketSession session;
	private NGRuntimeWindowManager windowManager;
	private IEventDispatcher dispatcher;
	private INGClientWindow window;

	@BeforeEach
	void setUp()
	{
		client = mock(INGApplication.class);
		session = mock(INGClientWebsocketSession.class);
		when(session.getSessionKey()).thenReturn(new WebsocketSessionKey("httpsession", 1));
		when(session.getWindows()).thenReturn(new ArrayList<>());
		when(client.getWebsocketSession()).thenReturn(session);
		windowManager = mock(NGRuntimeWindowManager.class);
		when(client.getRuntimeWindowManager()).thenReturn(windowManager);
		dispatcher = mock(IEventDispatcher.class);
		when(session.getEventDispatcher()).thenReturn(dispatcher);
		when(dispatcher.getExecuteImmediateRunnablesAndClearList()).thenReturn(new ArrayList<>());

		window = mock(INGClientWindow.class);
		when(window.getNr()).thenReturn(3);
		when(window.getSession()).thenReturn(session);
	}

	@AfterEach
	void tearDown()
	{
		CurrentWindow.set(null);
	}

	private NGEvent eventInWindow(Runnable runnable)
	{
		CurrentWindow.set(window);
		try
		{
			return new NGEvent(client, runnable, IEventDispatcher.EVENT_LEVEL_DEFAULT, null);
		}
		finally
		{
			CurrentWindow.set(null);
		}
	}

	@Test
	void executeRunsInTheWindowOfTheEventAndRestoresTheWindowName()
	{
		when(windowManager.getCurrentWindowName()).thenReturn("previous");
		List<Object> windowDuringRun = new ArrayList<>();
		NGEvent event = eventInWindow(() -> windowDuringRun.add(CurrentWindow.get()));

		event.execute();

		InOrder order = inOrder(session, windowManager);
		assertAll(
			() -> assertEquals(List.of(window), windowDuringRun),
			() -> assertTrue(event.isExecuted()),
			() -> assertNull(event.getException()),
			() -> assertNull(CurrentWindow.safeGet()));
		order.verify(session).startHandlingEvent();
		order.verify(windowManager).setCurrentWindowName("3");
		order.verify(windowManager).setCurrentWindowName("previous");
		order.verify(session).stopHandlingEvent();
	}

	@Test
	void immediateRunnablesAreRunUntilNoneAreLeftAndTheirExceptionIsKept()
	{
		List<String> ran = new ArrayList<>();
		IllegalStateException failure = new IllegalStateException("immediate");
		List<Runnable> firstBatch = List.of(() -> ran.add("a"), () -> {
			throw failure;
		});
		List<Runnable> secondBatch = List.of(() -> ran.add("b"));
		when(dispatcher.getExecuteImmediateRunnablesAndClearList()).thenReturn(firstBatch, secondBatch, List.of());
		NGEvent event = eventInWindow(() -> ran.add("event"));

		event.execute();

		assertAll(
			() -> assertEquals(List.of("event", "a", "b"), ran),
			() -> assertSame(failure, event.getException()));
	}

	@Test
	void eventWithoutWindowRunsInTheSessionWindows()
	{
		List<Object> windowDuringRun = new ArrayList<>();
		NGEvent event = new NGEvent(client, () -> windowDuringRun.add(CurrentWindow.get()), IEventDispatcher.EVENT_LEVEL_DEFAULT, null);

		event.execute();

		assertAll(
			() -> assertInstanceOf(NGClientWebsocketSessionWindows.class, windowDuringRun.get(0)),
			() -> verify(windowManager).setCurrentWindowName("-1"));
	}

	@Test
	void suspendRestoresThePreviousWindowAndResumeGoesBackToTheSuspendedWindow()
	{
		NGEvent event = eventInWindow(null);
		when(windowManager.getCurrentWindowName()).thenReturn("before", "suspended", "other");
		when(windowManager.getWindow("suspended")).thenReturn(mock(NGRuntimeWindow.class));
		event.execute(); // previous = "before"

		event.willSuspend();
		event.willResume();

		InOrder order = inOrder(windowManager);
		order.verify(windowManager).setCurrentWindowName("3");
		order.verify(windowManager).setCurrentWindowName("before");
		order.verify(windowManager).setCurrentWindowName("before");
		order.verify(windowManager).setCurrentWindowName("suspended");
		assertAll(
			() -> assertEquals(false, event.isSuspended()));
	}

	@Test
	void resumeStaysInTheCurrentWindowWhenTheSuspendedWindowIsGone()
	{
		NGEvent event = eventInWindow(null);
		when(windowManager.getCurrentWindowName()).thenReturn("suspended");

		event.willSuspend();
		event.willResume();

		verify(windowManager, never()).setCurrentWindowName("suspended");
		verify(windowManager).getWindow("suspended");
		verify(windowManager).setCurrentWindowName(null); // willSuspend restores the (null) previous window name
	}
}
