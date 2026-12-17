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

package com.servoy.j2db.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.ICustomMessageLoader;
import com.servoy.j2db.Messages;
import com.servoy.j2db.i18n.I18NMessagesModel.I18NMessagesModelEntry;
import com.servoy.j2db.persistence.I18NUtil.MessageEntry;

/**
 * The {@link I18NMessagesModel} of the i18n editors: the messages of the jar in
 * the default and the chosen language, the messages of the i18n table added to
 * them, filtered on key or text or on mobile keys, and the selected entry that
 * stays in the list.
 */
@SuppressWarnings("nls")
class I18NMessagesModelTest {
	private ICustomMessageLoader previous;
	private String loadedDatasource;

	@BeforeEach
	void setUp() {
		previous = Messages.customMessageLoader;
		// the i18n table of the solution: one key, also translated
		Messages.customMessageLoader = new ICustomMessageLoader() {
			public void loadMessages(String i18nDatasource, Properties properties, Locale language, int loadingType,
					String searchKey) {
			}

			public void loadMessages(String i18nDatasource, Properties defaultProperties, Properties localeProperties,
					Locale language, String searchKey) {
				if (i18nDatasource == null)
					return;
				loadedDatasource = i18nDatasource;
				defaultProperties.put("crm.title", "Customers");
				localeProperties.put("crm.title", "Klanten");
				localeProperties.put("crm.only.dutch", "Alleen");
			}

			public TreeMap<String, MessageEntry> readMessages(String serverName, String tableName) {
				return null;
			}

			public void save(String serverName, String tableName, TreeMap<String, MessageEntry> messages) {
			}

			public String getI18nMessage(String i18nDatasource, String key, Locale language) {
				return null;
			}
		};
	}

	@AfterEach
	void tearDown() {
		Messages.customMessageLoader = previous;
	}

	private static Map<String, I18NMessagesModelEntry> byKey(Collection<I18NMessagesModelEntry> entries) {
		Map<String, I18NMessagesModelEntry> map = new TreeMap<>();
		entries.forEach(entry -> map.put(entry.key, entry));
		return map;
	}

	@Test
	void theMessagesOfTheJarComeInBothLanguages() {
		I18NMessagesModel model = new I18NMessagesModel("db:/crm/messages", null, null, null, null);
		model.setLanguage(new Locale("nl"));
		I18NMessagesModelEntry cancel = model.getDefaultMap().get("servoy.button.cancel");
		assertEquals("Cancel", cancel.defaultvalue);
		assertEquals("Annuleren", cancel.localeValue);
		assertEquals(Messages.JRE_DEFAULT_KEY_VALUE,
				model.getDefaultMap().get(Messages.JRE_DEFAULT_KEYS[0]).defaultvalue);
	}

	@Test
	void theMessagesOfTheTableAreAdded() {
		I18NMessagesModel model = new I18NMessagesModel("db:/crm/messages", null, null, null, null);
		model.setLanguage(new Locale("nl"));
		Map<String, I18NMessagesModelEntry> messages = byKey(model.getMessages(null, null, null, null, false, null));
		assertEquals("db:/crm/messages", loadedDatasource);
		assertEquals("Klanten", messages.get("crm.title").localeValue);
		assertEquals("Customers", messages.get("crm.title").defaultvalue);
		assertEquals("Alleen", messages.get("crm.only.dutch").defaultvalue,
				"a key only in the language has that text as default too");
		assertTrue(messages.containsKey("servoy.button.cancel"));
	}

	@Test
	void theJarMessagesAreFilteredOnKeyOrText() {
		I18NMessagesModel model = new I18NMessagesModel("db:/crm/messages", null, null, null, null);
		model.setLanguage(new Locale("nl"));
		Map<String, I18NMessagesModelEntry> byText = byKey(
				model.getMessages("annuleren", null, null, null, false, null));
		assertTrue(byText.containsKey("servoy.button.cancel"), "found by its translation");
		assertFalse(byText.containsKey("servoy.button.ok"));
		Map<String, I18NMessagesModelEntry> byKeyPart = byKey(
				model.getMessages("BUTTON.OK", null, null, null, false, null));
		assertTrue(byKeyPart.containsKey("servoy.button.ok"));
		assertFalse(byKeyPart.containsKey("servoy.button.cancel"));
	}

	@Test
	void mobileKeysOnlyKeepTheMobileJarMessages() {
		I18NMessagesModel model = new I18NMessagesModel("db:/crm/messages", null, null, null, null);
		model.setLanguage(Locale.ENGLISH);
		Map<String, I18NMessagesModelEntry> mobile = byKey(model.getMessages(null, null, null, null, true, null));
		assertFalse(mobile.containsKey("servoy.button.cancel"));
		assertTrue(mobile.keySet().stream().filter(key -> key.startsWith("servoy."))
				.allMatch(key -> key.startsWith("servoy.mobile.")), mobile.keySet().toString());
	}

	@Test
	void theSelectedEntryStaysInTheList() {
		I18NMessagesModel model = new I18NMessagesModel("db:/crm/messages", null, null, null, null);
		model.setLanguage(Locale.ENGLISH);
		I18NMessagesModelEntry selected = new I18NMessagesModelEntry("new.key", "New", null);
		Collection<I18NMessagesModelEntry> messages = model.getMessages("nothing matches this", null, null, null, false,
				selected);
		assertEquals(List.of(selected),
				List.copyOf(messages).stream().filter(entry -> !entry.key.startsWith("crm.")).toList());
	}

	@Test
	void withoutADatasourceOnlyTheJarMessagesAreThere() {
		I18NMessagesModel model = new I18NMessagesModel((com.servoy.j2db.persistence.Solution) null, null, null, null,
				null);
		model.setLanguage(Locale.ENGLISH);
		assertFalse(byKey(model.getMessages(null, null, null, null, false, null)).containsKey("crm.title"));
	}

	@Test
	void entriesAreEqualByKeyAndTexts() {
		assertEquals(new I18NMessagesModelEntry("k", "a", "b"), new I18NMessagesModelEntry("k", "a", "b"));
		assertEquals(new I18NMessagesModelEntry("k", null, null), new I18NMessagesModelEntry("k", null, null));
		assertNotEquals(new I18NMessagesModelEntry("k", "a", "b"), new I18NMessagesModelEntry("k", "a", "c"));
		assertNotEquals(new I18NMessagesModelEntry("k", "a", "b"), "k");
	}

	@Test
	void addKeysCombinesTheDefaultAndLocaleProperties() {
		Properties defaults = new Properties();
		defaults.put("a", "A");
		defaults.put("b", "B");
		Properties locale = new Properties();
		locale.put("a", "AA");
		locale.put("c", "CC");
		Map<String, I18NMessagesModelEntry> map = new TreeMap<>();
		I18NMessagesModel.addKeys(map, defaults, locale);
		assertEquals(new I18NMessagesModelEntry("a", "A", "AA"), map.get("a"));
		assertEquals(new I18NMessagesModelEntry("b", "B", null), map.get("b"));
		assertEquals(new I18NMessagesModelEntry("c", "CC", "CC"), map.get("c"));
	}
}
