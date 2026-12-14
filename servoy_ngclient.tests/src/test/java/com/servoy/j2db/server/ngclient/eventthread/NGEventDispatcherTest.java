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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.sablo.eventthread.IEventDispatcher;
import org.sablo.websocket.CurrentWindow;
import org.sablo.websocket.IClientService;
import org.sablo.websocket.IWebsocketEndpoint;
import org.sablo.websocket.WebsocketSessionKey;

import com.servoy.j2db.IServiceProvider;
import com.servoy.j2db.J2DBGlobals;
import com.servoy.j2db.server.ngclient.INGApplication;
import com.servoy.j2db.server.ngclient.INGClientWebsocketSession;
import com.servoy.j2db.server.ngclient.INGClientWindow;
import com.servoy.j2db.server.ngclient.NGRuntimeWindowManager;
import com.servoy.j2db.server.shared.ApplicationServerRegistry;
import com.servoy.j2db.server.shared.IApplicationServerSingleton;
import com.servoy.j2db.util.Settings;

/**
 * Tests of {@link NGEventDispatcher}. The dispatcher runs on the test thread: the events posted before {@link NGEventDispatcher#run()}
 * destroy the dispatcher, so the run loop ends on its own. The thread locals ({@link CurrentWindow}, {@link J2DBGlobals}) and the
 * error page setting are reset after each test.
 */
@SuppressWarnings("nls")
@Timeout(10) // run() blocks until destroy(); fail instead of hanging the build if that breaks
class NGEventDispatcherTest
{
	private static final String ERROR_PAGE_SETTING = "servoy.webclient.error.page";

	private INGApplication client;
	private INGClientWebsocketSession session;
	private NGEventDispatcher dispatcher;

	@BeforeEach
	void setUp()
	{
		client = mock(INGApplication.class);
		when(client.getClientID()).thenReturn("client1");
		session = mock(INGClientWebsocketSession.class);
		when(session.getSessionKey()).thenReturn(new WebsocketSessionKey("httpsession", 1));
		when(session.getWindows()).thenReturn(new ArrayList<>());
		when(client.getWebsocketSession()).thenReturn(session);
		when(client.getRuntimeWindowManager()).thenReturn(mock(NGRuntimeWindowManager.class));
		dispatcher = new NGEventDispatcher(client);
		when(session.getEventDispatcher()).thenReturn(dispatcher);
	}

	@AfterEach
	void tearDown()
	{
		CurrentWindow.set(null);
		J2DBGlobals.setServiceProvider(null);
		Settings.getInstance().remove(ERROR_PAGE_SETTING);
	}

	@Test
	void runExecutesPostedEventsWithTheClientAsServiceProviderAndShutsTheClientDown()
	{
		List<IServiceProvider> providerDuringEvent = new ArrayList<>();
		dispatcher.postEvent(() -> {
			providerDuringEvent.add(J2DBGlobals.getThreadServiceProvider());
			dispatcher.destroy();
		});

		dispatcher.run();

		assertAll(
			() -> assertEquals(List.of(client), providerDuringEvent),
			() -> assertNull(J2DBGlobals.getThreadServiceProvider()),
			() -> verify(client).shutDown(true));
	}

	@Test
	void clientThatIsAlreadyShutDownIsNotShutDownAgain()
	{
		when(client.isShutDown()).thenReturn(true);
		dispatcher.destroy();

		dispatcher.run();

		verify(client, never()).shutDown(anyBoolean());
	}

	@Test
	void eventsAreNGEventsThatRememberTheEventThatAddedThem()
	{
		List<Object> events = new ArrayList<>();
		// created outside the event thread: no triggering event
		Object outside = dispatcher.createEvent(null, IEventDispatcher.EVENT_LEVEL_DEFAULT);
		dispatcher.postEvent(() -> {
			// on the event thread, addEvent executes right away with an event created by createEvent
			dispatcher.addEvent(() -> events.add("nested"));
			events.add(dispatcher.createEvent(null, IEventDispatcher.EVENT_LEVEL_DEFAULT).getTriggeringEvent());
			dispatcher.destroy();
		});

		dispatcher.run();

		assertAll(
			() -> assertEquals("nested", events.get(0)),
			() -> assertInstanceOf(NGEvent.class, events.get(1), "the event running on the thread is the triggering event"),
			() -> assertInstanceOf(NGEvent.class, outside),
			() -> assertNull(((NGEvent)outside).getTriggeringEvent()));
	}

	@Test
	void exceptionIsSentToTheClientInTheWindowOfTheEvent()
	{
		INGClientWindow window = mock(INGClientWindow.class);
		when(window.getSession()).thenReturn(session);
		IWebsocketEndpoint endpoint = mock(IWebsocketEndpoint.class);
		when(endpoint.hasSession()).thenReturn(true);
		when(window.getEndpoint()).thenReturn(endpoint);
		IClientService sessionService = mock(IClientService.class);
		when(session.getClientService("$sessionService")).thenReturn(sessionService);
		Settings.getInstance().setProperty(ERROR_PAGE_SETTING, "error.html");
		CurrentWindow.set(window);
		NGEvent event = (NGEvent)dispatcher.createEvent(null, IEventDispatcher.EVENT_LEVEL_DEFAULT);
		CurrentWindow.set(null);

		IApplicationServerSingleton applicationServer = mock(IApplicationServerSingleton.class);
		when(applicationServer.isDeveloperStartup()).thenReturn(true);
		try (MockedStatic<ApplicationServerRegistry> registry = mockStatic(ApplicationServerRegistry.class))
		{
			registry.when(ApplicationServerRegistry::get).thenReturn(applicationServer);

			dispatcher.handleException(event, new IllegalStateException("boom"));
		}

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
		verify(sessionService).executeAsyncServiceCall(eq("setInternalServerError"), args.capture());
		@SuppressWarnings("unchecked")
		Map<String, String> internalError = (Map<String, String>)args.getValue()[0];
		assertAll(
			() -> assertEquals("error.html", internalError.get("viewUrl")),
			() -> assertTrue(internalError.get("stack").contains("boom"), internalError.get("stack")),
			() -> assertNull(CurrentWindow.safeGet(), "the window of the event must be removed again"));
	}

	@Test
	void exceptionOutsideDeveloperHasNoStackAndKeepsTheCurrentWindow()
	{
		INGClientWindow window = mock(INGClientWindow.class);
		when(window.getSession()).thenReturn(session);
		IWebsocketEndpoint endpoint = mock(IWebsocketEndpoint.class);
		when(endpoint.hasSession()).thenReturn(true);
		when(window.getEndpoint()).thenReturn(endpoint);
		IClientService sessionService = mock(IClientService.class);
		when(session.getClientService("$sessionService")).thenReturn(sessionService);
		CurrentWindow.set(window);

		try (MockedStatic<ApplicationServerRegistry> registry = mockStatic(ApplicationServerRegistry.class))
		{
			registry.when(ApplicationServerRegistry::get).thenReturn(mock(IApplicationServerSingleton.class));

			dispatcher.handleException(null, new IllegalStateException("boom"));
		}

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
		verify(sessionService).executeAsyncServiceCall(eq("setInternalServerError"), args.capture());
		assertAll(
			() -> assertEquals(Map.of(), args.getValue()[0]),
			() -> assertSame(window, CurrentWindow.safeGet()));
	}

	@Test
	void exceptionWithoutAWindowIsNotSent()
	{
		dispatcher.handleException(null, new IllegalStateException("boom"));

		assertAll(
			() -> verify(session, never()).getClientService(anyString()),
			() -> assertFalse(CurrentWindow.exists()));
		verify(session, never()).getClientService(any());
	}
}
