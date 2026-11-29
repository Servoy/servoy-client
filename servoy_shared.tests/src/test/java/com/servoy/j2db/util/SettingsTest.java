/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2017 Servoy BV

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

package com.servoy.j2db.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * @author lvostinar
 *
 */
public class SettingsTest
{
	@BeforeEach
	protected void setUp() throws Exception
	{
		Settings.getInstance().put("test.settings.name", "Johan");
		Settings.getInstance().put("test.settings.hello", "Hello ${test.settings.name}");
		Settings.getInstance().put("test.settings.whatsup", "${test.settings.hello}, what's up?");

		Settings.getInstance().put("test.settings.recursion1", "${test.settings.recursion2}");
		Settings.getInstance().put("test.settings.recursion2", "${test.settings.recursion1}");

		Settings.getInstance().put("test.settings.multiple", "${test.settings.one} - ${test.settings.two}");
		Settings.getInstance().put("test.settings.one", "${test.settings.three}");
		Settings.getInstance().put("test.settings.two", "${test.settings.three}");
		Settings.getInstance().put("test.settings.three", "works");

		Settings.getInstance().put("test.settings.test1", "value: ${test.settings.nonexisting}");

		Settings.getInstance().put("test.settings.test2", "${test.settings.value}");
		Settings.getInstance().put("test.settings.value", "from property");

		Settings.getInstance().put("test.settings.test3", "${PATH}");
	}

	@Test
	public void testSettingsVariable() throws Exception
	{
		assertEquals(Settings.getInstance().getProperty("test.settings.whatsup"), "Hello Johan, what's up?");

		assertEquals(Settings.getInstance().getProperty("test.settings.recursion1"), "${test.settings.recursion1}");

		assertEquals(Settings.getInstance().getProperty("test.settings.multiple"), "works - works");

		assertEquals(Settings.getInstance().getProperty("test.settings.test1"), "value: ${test.settings.nonexisting}");

		System.setProperty("test.settings.value", "from system");
		assertEquals(Settings.getInstance().getProperty("test.settings.test2"), "from system");

		assertEquals(Settings.getInstance().getProperty("test.settings.test3"), System.getenv("PATH"));
	}

	@AfterEach
	protected void tearDown() throws Exception
	{
		Settings.getInstance().remove("test.settings.name");
		Settings.getInstance().remove("test.settings.hello");
		Settings.getInstance().remove("test.settings.whatsup");

		Settings.getInstance().remove("test.settings.recursion1");
		Settings.getInstance().remove("test.settings.recursion2");

		Settings.getInstance().remove("test.settings.multiple");
		Settings.getInstance().remove("test.settings.one");
		Settings.getInstance().remove("test.settings.two");
		Settings.getInstance().remove("test.settings.three");

		Settings.getInstance().remove("test.settings.test1");

		Settings.getInstance().remove("test.settings.test2");
		Settings.getInstance().remove("test.settings.value");

		Settings.getInstance().remove("test.settings.test3");
	}
}
