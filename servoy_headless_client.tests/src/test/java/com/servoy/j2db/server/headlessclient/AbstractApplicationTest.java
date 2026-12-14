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
package com.servoy.j2db.server.headlessclient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

import java.util.Locale;
import java.util.TimeZone;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.server.shared.WebCredentials;
import com.servoy.j2db.util.Utils;

/**
 * Tests the parts of {@link AbstractApplication} that do not need a started client. The abstract class is instantiated through its real
 * constructor (a Mockito mock that calls the real methods), everything that needs the application server is not touched.
 */
class AbstractApplicationTest
{
	private AbstractApplication app;

	@BeforeEach
	void setUp()
	{
		app = mock(AbstractApplication.class,
			withSettings().useConstructor(new WebCredentials("user", "pass")).defaultAnswer(CALLS_REAL_METHODS));
	}

	@Test
	void clientPlatformIsOtherAndOsNameComesFromSystem()
	{
		assertEquals(Utils.PLATFORM_OTHER, app.getClientPlatform());
		assertEquals(System.getProperty("os.name"), app.getClientOSName());
		assertFalse(app.isRunningRemote());
	}

	@Test
	void localeDefaultsToJvmDefaultAndCanBeSet()
	{
		assertEquals(Locale.getDefault(), app.getLocale());
		app.setLocale(Locale.GERMANY);
		assertEquals(Locale.GERMANY, app.getLocale());
		// setting the same locale again keeps it
		app.setLocale(Locale.GERMANY);
		assertEquals(Locale.GERMANY, app.getLocale());
	}

	@Test
	void timeZoneDefaultsToJvmDefault()
	{
		assertEquals(TimeZone.getDefault(), app.getTimeZone());
	}

	@Test
	void i18nWithoutLanguageOrCountryReturnsKey()
	{
		assertEquals("some.key", app.getI18NMessage("some.key", null, null, "US"));
		assertEquals("some.key", app.getI18NMessage("some.key", null, "en", null));
		assertEquals("some.key", app.getI18NMessage("some.key", "en", null));
	}

	@Test
	void i18nIfPrefixedOnlyResolvesPrefixedKeys()
	{
		assertEquals("plain", app.getI18NMessageIfPrefixed("plain"));
		assertNull(app.getI18NMessageIfPrefixed(null));
	}

	@Test
	void defaultMessageOfUnknownKeyIsNull()
	{
		assertNull(AbstractApplication.getDefaultMessage("this.key.does.not.exist", Locale.ENGLISH));
	}

	@Test
	void cmdManagerIsCreatedOnceAndDoesNothing()
	{
		assertSame(app.getCmdManager(), app.getCmdManager());
		assertNull(app.getCmdManager().getRegisteredAction("x"));
	}

	@Test
	void noUiBehaviour()
	{
		assertTrue(app.saveSolution());
		assertNull(app.loadImage("x"));
		assertNull(app.showSolutionSelection(null));
	}

	@Test
	void defaultUserPropertiesMapIsStable()
	{
		assertSame(app.getDefaultUserProperties(), app.getDefaultUserProperties());
	}
}
