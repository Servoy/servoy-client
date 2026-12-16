/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2024 Servoy BV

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

package com.servoy.j2db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.JSEvent;
import com.servoy.j2db.scripting.info.EVENTS_AGGREGATION_TYPE;
import com.servoy.j2db.scripting.info.EventType;

/**
 * The {@link EventsManager} of a client: the listeners that are added and
 * removed per event type and context, and the call of the listeners with an
 * event object and the arguments, the way the results are combined, and the
 * scripting view of the event types.
 */
@SuppressWarnings("nls")
class EventsManagerTest {
	private EventsManager events;
	private IExecutingEnviroment engine;
	private final List<Object[]> calls = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		IServiceProvider client = mock(IServiceProvider.class);
		when(client.getFlattenedSolution()).thenReturn(new FlattenedSolution());
		engine = mock(IExecutingEnviroment.class);
		when(client.getScriptEngine()).thenReturn(engine);
		events = new EventsManager(client);
	}

	private Function listenerAnswering(Object answer) throws Exception {
		Function function = mock(Function.class);
		when(engine.executeFunction(eq(function), any(), any(), any(Object[].class), anyBoolean(), anyBoolean()))
				.thenAnswer(invocation -> {
					calls.add(invocation.getArgument(3));
					return answer;
				});
		return function;
	}

	@Test
	void listenersAreAddedPerEventTypeAndContext() throws Exception {
		Function onLoad = listenerAnswering(null);
		assertFalse(events.hasListeners(EventType.onLoad, null));
		events.addListener(EventType.onLoad, onLoad, "forms.orders");
		events.addListener(null, onLoad, "forms.orders");
		events.addListener(EventType.onShow, null, "forms.orders");

		assertTrue(events.hasListeners(EventType.onLoad, null), "no context asks for all");
		assertTrue(events.hasListeners(EventType.onLoad, "forms.orders"));
		assertFalse(events.hasListeners(EventType.onLoad, "forms.other"));
		assertFalse(events.hasListeners(EventType.onShow, null), "a listener without a function is not added");
		assertFalse(events.hasListeners(null, null));

		events.addListener(EventType.onHide, onLoad, null);
		assertTrue(events.hasListeners(EventType.onHide, "forms.anything"),
				"a listener without a context is for every context");
	}

	@Test
	void listenersAreRemovedByFunctionAndContext() throws Exception {
		Function first = listenerAnswering(null);
		Function second = listenerAnswering(null);
		events.addListener(EventType.onLoad, first, "forms.a");
		events.addListener(EventType.onLoad, second, "forms.b");

		assertFalse(events.removeListener(null, first, null));
		assertFalse(events.removeListener(EventType.onShow, first, null), "no listeners for that type");
		assertFalse(events.removeListener(EventType.onLoad, first, "forms.b"), "not that combination");
		assertTrue(events.removeListener(EventType.onLoad, first, null));
		assertFalse(events.hasListeners(EventType.onLoad, "forms.a"));
		assertTrue(events.hasListeners(EventType.onLoad, "forms.b"));
		assertTrue(events.removeListener(EventType.onLoad, null, "forms.b"));
		assertFalse(events.hasListeners(EventType.onLoad, null));

		events.addListener(EventType.onLoad, first, "forms.a");
		events.addListener(EventType.onLoad, second, "forms.b");
		assertTrue(events.removeListener(EventType.onLoad, null, null), "all listeners of the type");
		assertFalse(events.removeListener(EventType.onLoad, null, null));
	}

	@Test
	void theListenersOfASolutionAreRemovedWhenTheSolutionCloses() throws Exception {
		Function function = listenerAnswering(null);
		events.addListener(EventType.onLoad, function, "solutions.crm");
		events.addListener(EventType.onShow, function, "solutions.crm");
		events.addListener(EventType.onShow, function, "forms.orders");
		events.addListener(EventType.onHide, function, null);

		events.removeSolutionListeners();
		assertFalse(events.hasListeners(EventType.onLoad, null));
		assertTrue(events.hasListeners(EventType.onShow, "forms.orders"));
		assertFalse(events.hasListeners(EventType.onShow, "solutions.crm"));
		assertTrue(events.hasListeners(EventType.onHide, null));
	}

	@Test
	void listenersAreCalledWithAnEventAndTheArguments() throws Exception {
		Function function = listenerAnswering("done");
		events.addListener(EventType.onShow, function, "forms.orders");

		Object result = events.fireListeners(EventType.onShow, "forms.orders",
				new Object[] { "first", Integer.valueOf(2) }, EVENTS_AGGREGATION_TYPE.RETURN_VALUE_ARRAY);
		assertEquals(List.of("done"), result);
		Object[] arguments = calls.get(0);
		assertEquals(3, arguments.length);
		JSEvent event = (JSEvent) arguments[0];
		assertEquals(EventType.onShow.getName(), event.getType());
		assertEquals(EventType.onShow.getName(), event.getName());
		assertEquals("forms.orders", event.getSource());
		assertEquals("orders", event.getFormName());
		assertEquals("first", arguments[1]);
		assertEquals(Integer.valueOf(2), arguments[2]);

		calls.clear();
		events.fireListeners(EventType.onShow, "forms.orders", null, EVENTS_AGGREGATION_TYPE.RETURN_VALUE_ARRAY);
		assertEquals(1, calls.get(0).length, "only the event");
	}

	@Test
	void theResultsOfTheListenersAreCombined() throws Exception {
		events.addListener(EventType.onLoad, listenerAnswering(Boolean.TRUE), null);
		events.addListener(EventType.onLoad, listenerAnswering(Boolean.FALSE), null);
		assertEquals(Boolean.FALSE,
				events.fireListeners(EventType.onLoad, null, null, EVENTS_AGGREGATION_TYPE.RETURN_VALUE_BOOLEAN));
		assertEquals(List.of(Boolean.TRUE, Boolean.FALSE),
				events.fireListeners(EventType.onLoad, null, null, EVENTS_AGGREGATION_TYPE.RETURN_VALUE_ARRAY));

		events.removeListener(EventType.onLoad, null, null);
		events.addListener(EventType.onLoad, listenerAnswering(Boolean.TRUE), null);
		assertEquals(Boolean.TRUE,
				events.fireListeners(EventType.onLoad, null, null, EVENTS_AGGREGATION_TYPE.RETURN_VALUE_BOOLEAN));
		assertNull(events.fireListeners(EventType.onShow, null, null, EVENTS_AGGREGATION_TYPE.RETURN_VALUE_BOOLEAN),
				"no listeners");
	}

	@Test
	void aListenerThatFailsDoesNotStopTheOthers() throws Exception {
		Function failing = mock(Function.class);
		when(engine.executeFunction(eq(failing), any(), any(), any(Object[].class), anyBoolean(), anyBoolean()))
				.thenThrow(new RuntimeException("broken"));
		events.addListener(EventType.onLoad, failing, null);
		events.addListener(EventType.onLoad, listenerAnswering("fine"), null);
		assertEquals(List.of("fine"),
				events.fireListeners(EventType.onLoad, null, null, EVENTS_AGGREGATION_TYPE.RETURN_VALUE_ARRAY));
	}

	@Test
	void aReloadedFunctionTakesTheListenersOfTheOldOne() throws Exception {
		Function oldFunction = listenerAnswering("old");
		Function newFunction = listenerAnswering("new");
		events.addListener(EventType.onLoad, oldFunction, null);
		events.updateCallbacks(oldFunction, newFunction);
		assertEquals(List.of("new"),
				events.fireListeners(EventType.onLoad, null, null, EVENTS_AGGREGATION_TYPE.RETURN_VALUE_ARRAY));
	}

	@Test
	void theEventTypesAreVisibleToScripts() throws Exception {
		assertSame(EventType.onShow, events.get(EventType.onShow.getName(), null));
		assertNull(events.get("noSuchEvent", null));
		assertTrue(events.has(EventType.onShow.getName(), null));
		assertFalse(events.has("noSuchEvent", null));
		assertFalse(events.has(0, null));
		assertNull(events.get(0, null));
		assertEquals(EventType.getDefaultEvents().size(), events.getIds().length);
		assertNull(events.getClassName());
		assertNull(events.getParentScope());
		assertNull(events.getPrototype());
		assertNull(events.getDefaultValue(String.class));
		assertFalse(events.hasInstance(mock(Scriptable.class)));
	}
}
