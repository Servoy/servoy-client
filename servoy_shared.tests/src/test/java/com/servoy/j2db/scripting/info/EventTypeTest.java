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

package com.servoy.j2db.scripting.info;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.persistence.MethodTemplate;
import com.servoy.j2db.persistence.WebComponent;
import com.servoy.j2db.util.Pair;

/**
 * A custom {@link EventType} of a solution: it is made from its json model with
 * a JSEvent as first argument, it writes the same json back, it makes a method
 * template for its handler, it belongs to a kind of persist through its persist
 * link, and default events are known by name.
 */
@SuppressWarnings("nls")
class EventTypeTest {
	private static EventType custom() {
		return new EventType("onPay", new JSONObject(
				"{description:'Paid', persistLink:'WebComponent', returnType:'Boolean', returnTypeDescription:'ok', arguments:[{name:'amount',type:'Number'}]}"));
	}

	@Test
	void aCustomEventGetsAJSEventFirst() {
		EventType event = custom();
		assertEquals("onPay", event.getName());
		assertEquals("Paid", event.getDescription());
		assertEquals(List.of(new Pair<>("event", "JSEvent"), new Pair<>("amount", "Number")), event.getArguments());
		assertFalse(event.isDefaultEvent());
		EventType withEvent = new EventType("onX", new JSONObject("{arguments:[{name:'e',type:'JSEvent'}]}"));
		assertEquals(1, withEvent.getArguments().size(), "a JSEvent that is there already is not added again");
	}

	@Test
	void aCustomEventWritesItsJsonBack() {
		JSONObject json = custom().toJSONObject();
		assertEquals("onPay", json.getString("name"));
		assertEquals("WebComponent", json.getString("persistLink"));
		assertEquals("Boolean", json.getString("returnType"));
		assertEquals("ok", json.getString("returnTypeDescription"));
		assertEquals(2, json.getJSONArray("arguments").length());
		assertEquals("JSEvent", json.getJSONArray("arguments").getJSONObject(0).getString("type"));

		JSONObject plain = new EventType("onPlain", (JSONObject) null).toJSONObject();
		assertFalse(plain.has("persistLink"));
		assertFalse(plain.has("returnType"));
	}

	@Test
	void theMethodTemplateHasTheArgumentsAndReturnType() {
		MethodTemplate template = custom().getMethodTemplate();
		assertEquals("onPay", template.getName());
		assertEquals("Paid", template.getDescription());
		assertEquals(2, template.getArguments().length);
		assertEquals("amount", template.getArguments()[1].getName());
		assertEquals("Boolean", template.getReturnType().getName());
		assertNull(new EventType("onPlain", (JSONObject) null).getMethodTemplate().getReturnType());
	}

	@Test
	void anEventBelongsToTheKindOfPersistOfItsLink() throws Exception {
		EventType event = custom();
		WebComponent component = com.servoy.j2db.testutils.InMemRepository.newSolution("s")
				.createNewForm(com.servoy.j2db.persistence.DummyValidator.INSTANCE, null, "f", null, false,
						new java.awt.Dimension(1, 1))
				.createNewWebComponent("c", "svy-button");
		assertTrue(event.isUIEvent(component));
		assertFalse(event.isUIEvent(null));
		assertFalse(new EventType("x", (JSONObject) null).isUIEvent(component), "no link");
	}

	@Test
	void eventsAreEqualByNameAndPropertiesCanBeChanged() {
		EventType event = custom();
		assertEquals(event, new EventType("onPay", (JSONObject) null));
		assertEquals(event.hashCode(), new EventType("onPay", (JSONObject) null).hashCode());
		assertNotEquals(event, "onPay");
		event.updateName("onPaid");
		event.setDescription("done");
		event.setPersistLink("Form");
		event.setReturnType("String");
		event.setReturnTypeDescription("text");
		assertEquals("onPaid", event.getName());
		assertEquals("done", event.getDescription());
		assertEquals("Form", event.getPersistLink());
		assertEquals("String", event.getReturnType());
		assertEquals("text", event.getReturnTypeDescription());
	}

	@Test
	void defaultEventsAreKnownByName() {
		assertTrue(EventType.getDefaultEvents().containsKey(EventType.onElementDataChange.getName()));
		assertTrue(EventType.onElementDataChange.isDefaultEvent());
		assertFalse(EventType.getDefaultEvents().containsKey("onPay"), "a custom event is not a default one");
	}
}
