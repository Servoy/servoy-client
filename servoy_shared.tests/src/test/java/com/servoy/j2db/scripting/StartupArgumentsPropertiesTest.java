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

package com.servoy.j2db.scripting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * The {@link StartupArguments} of a client: the solution, method, first
 * argument and client id under their long and short keys, the keys of the
 * client that are left out, and the map scripting gets, without the solution
 * and method, with the short and long arguments together.
 */
@SuppressWarnings("nls")
class StartupArgumentsPropertiesTest {
	@Test
	void theSolutionMethodArgumentAndClientId() {
		StartupArguments arguments = new StartupArguments();
		arguments.setSolutionName("crm");
		arguments.setMethodName("start");
		arguments.setFirstArgument("one");
		arguments.setClientIdentifier("ci1");
		assertEquals("crm", arguments.getSolutionName());
		assertEquals("crm", arguments.get("s"));
		assertEquals("start", arguments.getMethodName());
		assertEquals("start", arguments.get("m"));
		assertEquals("one", arguments.getFirstArgument());
		assertEquals("one", arguments.get("a"));
		assertEquals("ci1", arguments.getClientIdentifier());

		arguments.setSolutionName(null);
		arguments.setMethodName(null);
		arguments.setFirstArgument(null);
		arguments.setClientIdentifier(null);
		assertNull(arguments.getSolutionName());
		assertNull(arguments.getMethodName());
		assertNull(arguments.getFirstArgument());
		assertNull(arguments.getClientIdentifier());
		assertTrue(arguments.isEmpty());
	}

	@Test
	void theShortKeysAreReadToo() {
		StartupArguments arguments = new StartupArguments(
				new String[] { "s:crm", "m:start", "a:x", "empty:", "noseparator", null });
		assertEquals("crm", arguments.getSolutionName());
		assertEquals("start", arguments.getMethodName());
		assertEquals("x", arguments.getFirstArgument());
		assertEquals("", arguments.get("empty"));
		assertFalse(arguments.containsKey("noseparator"));
	}

	@Test
	void theKeysOfTheClientAndEmptyValuesAreLeftOut() {
		StartupArguments arguments = new StartupArguments(Map.of("clienttype", "2", "windownr", "1", "x", "1"));
		assertEquals(Map.of("x", "1"), Map.copyOf(arguments));
		assertNull(arguments.put("y", new String[0]));
		assertNull(arguments.put("z", List.of()));
		assertNull(arguments.put("n", Integer.valueOf(3)), "only texts, arrays and lists");
		assertFalse(arguments.containsKey("y") || arguments.containsKey("z") || arguments.containsKey("n"));
		arguments.put("single", List.of("only"));
		assertEquals("only", arguments.get("single"));
	}

	@Test
	void theFirstOfSeveralArguments() {
		StartupArguments arguments = new StartupArguments();
		arguments.put("argument", new String[] { "first", "second" });
		assertEquals("first", arguments.getFirstArgument());
	}

	@Test
	void theScriptingMapCombinesTheArguments() {
		StartupArguments arguments = new StartupArguments();
		arguments.setSolutionName("crm");
		arguments.setMethodName("start");
		arguments.setClientIdentifier("ci1");
		arguments.put("system.property.x", "hidden");
		arguments.put("argument", "long");
		arguments.put("a", new String[] { "s1", "s2" });
		arguments.put("other", "value");
		JSMap<?, ?> map = arguments.toJSMap();
		assertEquals("value", map.get("other"));
		assertFalse(
				map.containsKey("solution") || map.containsKey("s") || map.containsKey("method") || map.containsKey("m")
						|| map.containsKey("CI") || map.containsKey("system.property.x") || map.containsKey("a"));
		JSMap<?, ?> all = (JSMap<?, ?>) map.get("argument");
		assertEquals("long", all.get(Integer.valueOf(0)));
		assertEquals("s1", all.get(Integer.valueOf(1)));
		assertEquals("s2", all.get(Integer.valueOf(2)));

		StartupArguments onlyShort = new StartupArguments();
		onlyShort.put("a", "short");
		assertEquals("short", onlyShort.toJSMap().get("argument"));

		StartupArguments both = new StartupArguments();
		both.put("argument", "long");
		both.put("a", "short");
		JSMap<?, ?> combined = (JSMap<?, ?>) both.toJSMap().get("argument");
		assertEquals("long", combined.get(Integer.valueOf(0)));
		assertEquals("short", combined.get(Integer.valueOf(1)));
	}
}
