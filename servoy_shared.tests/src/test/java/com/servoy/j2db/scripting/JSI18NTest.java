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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TimeZone;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.INGClientApplication;
import com.servoy.j2db.dataprocessing.IDataSet;
import com.servoy.j2db.dataprocessing.JSDataSet;

/**
 * The i18n object of scripting ({@link JSI18N}): the locale with country and
 * extensions, the formats of the locale and the settings, time zones and their
 * offsets, the messages that go to the client, and the languages and system
 * messages as datasets.
 */
@SuppressWarnings({ "nls", "deprecation" })
class JSI18NTest {
	private IApplication application;
	private JSI18N i18n;
	private Properties settings;

	@BeforeEach
	void setUp() {
		application = mock(IApplication.class);
		settings = new Properties();
		when(application.getSettings()).thenReturn(settings);
		when(application.getI18NMessageIfPrefixed(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
		when(application.getLocale()).thenReturn(new Locale("nl", "NL"));
		IExecutingEnviroment engine = mock(IExecutingEnviroment.class);
		when(application.getScriptEngine()).thenReturn(engine);
		when(application.getTimeZone()).thenReturn(TimeZone.getTimeZone("Europe/Amsterdam"));
		i18n = new JSI18N(application);
	}

	@Test
	void theLocaleIsSetWithCountryAndAnExtension() {
		i18n.setLocale("de", "AT");
		verify(application).setLocale(new Locale("de", "AT"));
		i18n.setLocale("en", "US", new String[] { "abc12", "not valid!" });
		verify(application).setLocale(new Locale.Builder().setLanguage("en").setRegion("US")
				.setExtension(Locale.PRIVATE_USE_EXTENSION, "abc12").build());
		i18n.setLocale("fr", "FR", null);
		verify(application).setLocale(new Locale("fr", "FR"));
	}

	@Test
	void theCurrentLocaleAndTimeZone() {
		assertEquals("nl", i18n.getCurrentLanguage());
		assertEquals("NL", i18n.getCurrentCountry());
		assertArrayEquals(new String[0], i18n.getCurrentExtensions());
		when(application.getLocale()).thenReturn(Locale.forLanguageTag("en-US-x-ab-cd"));
		assertArrayEquals(new String[] { "ab", "cd" }, i18n.getCurrentExtensions());
		assertEquals("Europe/Amsterdam", i18n.getCurrentTimeZone());
		i18n.setTimeZone("UTC");
		verify(application).setTimeZone(TimeZone.getTimeZone("UTC"));
	}

	@Test
	void theFormatsComeFromTheSettingsOrTheLocale() {
		settings.setProperty("locale.dateformat", "dd-MM-yyyy");
		settings.setProperty("locale.numberformat", "#,##0.0");
		assertEquals("dd-MM-yyyy", i18n.getDefaultDateFormat());
		assertEquals("#,##0.0", i18n.getDefaultNumberFormat());
		assertEquals(
				((java.text.SimpleDateFormat) java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.DEFAULT,
						java.text.DateFormat.DEFAULT, new Locale("nl", "NL"))).toLocalizedPattern(),
				i18n.getDateFormat());
		assertEquals("#.##0,###", i18n.getNumberFormat(), "the localized pattern of the dutch locale");
		assertTrue(i18n.getCurrencyFormat().contains("\u20ac") || i18n.getCurrencyFormat().contains("\u00a4"),
				i18n.getCurrencyFormat());
	}

	@Test
	void timeZoneOffsets() {
		assertEquals(2 * 60 * 60 * 1000, i18n.getTimeZoneOffset("GMT+02:00"));
		assertEquals(0, i18n.getTimeZoneOffset("UTC", new java.util.Date(0)));
		assertTrue(Arrays.asList(i18n.getTimeZones()).contains("Europe/Amsterdam"));
		assertArrayEquals(i18n.getTimeZones(), i18n.getAvailableTimeZoneIDs());
		assertTrue(Arrays.asList(i18n.getCountries()).contains("NL"));
	}

	@Test
	void theMessagesGoToTheClient() {
		when(application.getI18NMessage("k")).thenReturn("one");
		when(application.getI18NMessage("k", "de", "DE")).thenReturn("two");
		Object[] values = { "x" };
		when(application.getI18NMessage("k", values)).thenReturn("three");
		when(application.getI18NMessage("k", values, "de", "DE")).thenReturn("four");
		assertEquals("one", i18n.getI18NMessage("k"));
		assertEquals("two", i18n.getI18NMessage("k", "de", "DE"));
		assertEquals("three", i18n.getI18NMessage("k", values));
		assertEquals("four", i18n.getI18NMessage("k", values, "de", "DE"));
		i18n.setI18NMessage("k", "v");
		verify(application).setI18NMessage("k", "v");
		i18n.js_setI18NMessagesFilter("lang", "nl");
		verify(application).setI18NMessagesFilter("lang", new String[] { "nl" });
		i18n.js_setI18NMessagesFilter("lang", (String) null);
		verify(application).setI18NMessagesFilter("lang", null);
		assertEquals("i18n", i18n.toString());
	}

	@Test
	void theFirstDayOfTheWeekIsOnlyForTiNG() {
		INGClientApplication ng = mock(INGClientApplication.class);
		Map<Object, Object> runtime = new HashMap<>();
		when(ng.getRuntimeProperties()).thenReturn(runtime);
		JSI18N ngI18n = new JSI18N(ng);
		ngI18n.setFirstDayOfTheWeek(2);
		verify(ng, never()).setFirstDayOfTheWeek(any(int.class));
		runtime.put("NG2", Boolean.TRUE);
		ngI18n.setFirstDayOfTheWeek(2);
		verify(ng).setFirstDayOfTheWeek(2);
	}

	@Test
	void theLanguagesAndSystemMessagesAreDatasets() {
		JSDataSet languages = i18n.getLanguages();
		IDataSet set = languages.getDataSet();
		assertArrayEquals(new String[] { "language_key", "language_name" }, set.getColumnNames());
		boolean dutch = false;
		for (int i = 0; i < set.getRowCount(); i++) {
			if ("nl".equals(set.getRow(i)[0]))
				dutch = "Nederlands".equals(set.getRow(i)[1]);
		}
		assertTrue(dutch, "the name of a language in that language");

		IDataSet messages = i18n.getSystemMessages().getDataSet();
		assertEquals("locale (Nederlands)", messages.getColumnNames()[2]);
		boolean cancel = false;
		for (int i = 0; i < messages.getRowCount(); i++) {
			if ("servoy.button.cancel".equals(messages.getRow(i)[0]))
				cancel = "Cancel".equals(messages.getRow(i)[1]) && "Annuleren".equals(messages.getRow(i)[2]);
		}
		assertTrue(cancel);
	}
}
