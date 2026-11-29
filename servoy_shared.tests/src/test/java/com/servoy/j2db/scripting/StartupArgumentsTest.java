/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2015 Servoy BV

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

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * @author jcompagner
 *
 */
public class StartupArgumentsTest
{
	@Test
	public void testWithPlainArgumentsInMap() throws Exception
	{
		Map<String, String> strings = new HashMap<String, String>();
		strings.put("s", "test");
		strings.put("m", "method");
		strings.put("a", "argument");
		StartupArguments test = new StartupArguments(strings);

		assertEquals("test", test.getSolutionName());
		assertEquals("method", test.getMethodName());
		assertEquals("argument", test.getFirstArgument());

		Map<String, String> strings2 = new HashMap<String, String>();
		strings2.put("solution", "test");
		strings2.put("method", "method");
		strings2.put("argument", "argument");
		StartupArguments test2 = new StartupArguments(strings);

		assertEquals("test", test2.getSolutionName());
		assertEquals("method", test2.getMethodName());
		assertEquals("argument", test2.getFirstArgument());
	}

	@Test
	public void testWithListArgumentsInMap() throws Exception
	{
		Map<String, List<String>> strings = new HashMap<String, List<String>>();
		strings.put("s", Arrays.asList("test"));
		strings.put("m", Arrays.asList("method"));
		strings.put("a", Arrays.asList("argument"));
		StartupArguments test = new StartupArguments(strings);

		assertEquals("test", test.getSolutionName());
		assertEquals("method", test.getMethodName());
		assertEquals("argument", test.getFirstArgument());

		Map<String, List<String>> strings2 = new HashMap<String, List<String>>();
		strings2.put("solution", Arrays.asList("test"));
		strings2.put("method", Arrays.asList("method"));
		strings2.put("argument", Arrays.asList("argument"));
		StartupArguments test2 = new StartupArguments(strings);

		assertEquals("test", test2.getSolutionName());
		assertEquals("method", test2.getMethodName());
		assertEquals("argument", test2.getFirstArgument());
	}

	@Test
	public void testWithListArgumentsInMapMultiplyValues() throws Exception
	{
		Map<String, List<String>> strings = new HashMap<String, List<String>>();
		strings.put("s", Arrays.asList("test"));
		strings.put("m", Arrays.asList("method"));
		strings.put("a", Arrays.asList("argument", "argument2"));
		StartupArguments test = new StartupArguments(strings);

		assertEquals("test", test.getSolutionName());
		assertEquals("method", test.getMethodName());
		assertEquals("argument", test.getFirstArgument());

		JSMap< ? , ? > map = test.toJSMap();
		assertTrue(map.get("argument") instanceof JSMap< ? , ? >);

		JSMap< ? , ? > argument = (JSMap< ? , ? >)map.get("argument");
		assertEquals(2, argument.size());
		assertEquals("Array", argument.getConstructorName());
		assertEquals("argument", argument.get(Integer.valueOf(0)));
		assertEquals("argument2", argument.get(Integer.valueOf(1)));
	}

	@Test
	public void testWithArrayArgumentsInMap() throws Exception
	{
		Map<String, String[]> strings = new HashMap<String, String[]>();
		strings.put("s", new String[] { "test" });
		strings.put("m", new String[] { "method" });
		strings.put("a", new String[] { "argument" });
		StartupArguments test = new StartupArguments(strings);

		assertEquals("test", test.getSolutionName());
		assertEquals("method", test.getMethodName());
		assertEquals("argument", test.getFirstArgument());

		Map<String, String[]> strings2 = new HashMap<String, String[]>();
		strings2.put("solution", new String[] { "test" });
		strings2.put("method", new String[] { "method" });
		strings2.put("argument", new String[] { "argument" });
		StartupArguments test2 = new StartupArguments(strings);

		assertEquals("test", test2.getSolutionName());
		assertEquals("method", test2.getMethodName());
		assertEquals("argument", test2.getFirstArgument());
	}


	@Test
	public void testWithStringConstructor() throws Exception
	{
		StartupArguments test = new StartupArguments(new String[] { "s:test", "m:method", "a:argument" });
		assertEquals("test", test.getSolutionName());
		assertEquals("method", test.getMethodName());
		assertEquals("argument", test.getFirstArgument());

		test = new StartupArguments(new String[] { "solution:test", "method:method", "argument:argument" });
		assertEquals("test", test.getSolutionName());
		assertEquals("method", test.getMethodName());
		assertEquals("argument", test.getFirstArgument());
	}
}
