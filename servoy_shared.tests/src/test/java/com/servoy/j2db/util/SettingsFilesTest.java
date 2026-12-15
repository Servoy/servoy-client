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

package com.servoy.j2db.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Rectangle;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.servoy.j2db.J2DBGlobals;

/**
 * The settings beyond the variable substitution of {@link SettingsTest}:
 * loading from a file or url, storing with encrypted passwords, the user and
 * prefixed properties, the saved bounds of windows and the system properties
 * and precision the settings set. Every test uses its own settings, not the
 * shared instance.
 */
@SuppressWarnings("nls")
class SettingsFilesTest {
	@TempDir
	Path dir;

	private final Settings settings = new Settings();

	private File propertiesFile(String content) throws IOException {
		return Files.writeString(dir.resolve("servoy.properties"), content, StandardCharsets.ISO_8859_1).toFile();
	}

	@Test
	void aPropertiesFileIsLoadedAndRemembered() throws Exception {
		File file = propertiesFile("servoy.name=crm\nother=1\n");

		settings.loadFromFile(file);

		assertEquals("crm", settings.getProperty("servoy.name"));
		assertSame(file, settings.getFile());
	}

	@Test
	void aMissingPropertiesFileLoadsNothing() throws Exception {
		settings.loadFromFile(dir.resolve("missing.properties").toFile());

		assertTrue(settings.isEmpty());
	}

	@Test
	void passwordsAreStoredEncryptedAndLoadedDecrypted() throws Exception {
		settings.setProperty("server.crm.password", "secret");
		settings.setProperty("ssl.passphrase", "phrase");
		settings.setProperty("server.crm.user", "admin");
		ByteArrayOutputStream out = new ByteArrayOutputStream();

		settings.store(out, "test");

		Properties stored = new Properties();
		stored.load(new ByteArrayInputStream(out.toByteArray()));
		assertTrue(stored.getProperty("server.crm.password").startsWith("encrypted:"),
				stored.getProperty("server.crm.password"));
		assertTrue(stored.getProperty("ssl.passphrase").startsWith("encrypted:"));
		assertEquals("admin", stored.getProperty("server.crm.user"), "only passwords and passphrases are encrypted");
		assertEquals("secret", settings.getProperty("server.crm.password"),
				"the settings themselves keep the plain value");

		Settings loaded = new Settings();
		loaded.load(new ByteArrayInputStream(out.toByteArray()));
		assertEquals("secret", loaded.getProperty("server.crm.password"));
		assertEquals("phrase", loaded.getProperty("ssl.passphrase"));
	}

	@Test
	void aValueThatCannotBeDecryptedFailsTheLoad() {
		assertThrows(IOException.class, () -> settings.load(new ByteArrayInputStream(
				"db.password=encrypted:bm90IGVuY3J5cHRlZA==\n".getBytes(StandardCharsets.ISO_8859_1))));

		assertEquals("encrypted:bm90IGVuY3J5cHRlZA==", settings.getProperty("db.password"), "the value is not replaced by a wrong decryption");
	}

	@Test
	void savingWritesTheFileWithoutTheApplicationServerDirectoryAndObsoleteSettings() throws Exception {
		File file = propertiesFile("");
		settings.loadFromFile(file);
		settings.setProperty("kept", "yes");
		settings.setProperty("db.password", "secret");
		settings.setProperty("gridsize", "10");
		settings.put(J2DBGlobals.SERVOY_APPLICATION_SERVER_DIRECTORY_KEY, "/opt/servoy");

		settings.save();

		Properties saved = new Properties();
		saved.load(new ByteArrayInputStream(Files.readAllBytes(file.toPath())));
		assertEquals("yes", saved.getProperty("kept"));
		assertTrue(saved.getProperty("db.password").startsWith("encrypted:"));
		assertNull(saved.getProperty("gridsize"), "an obsolete setting is removed");
		assertNull(saved.getProperty(J2DBGlobals.SERVOY_APPLICATION_SERVER_DIRECTORY_KEY), "not saved");
		assertEquals("/opt/servoy", settings.get(J2DBGlobals.SERVOY_APPLICATION_SERVER_DIRECTORY_KEY),
				"but kept in the settings");
	}

	@Test
	void withoutAFileOrPropertiesNothingIsSaved() throws Exception {
		settings.setProperty("x", "1");
		settings.save();
		assertNull(settings.getFile());

		File file = propertiesFile("");
		settings.clear();
		settings.loadFromFile(file);
		settings.save();
		assertEquals(0, file.length(), "nothing to save");
	}

	@Test
	void theApplicationServerDirectoryIsFilledInValues() {
		settings.put(J2DBGlobals.SERVOY_APPLICATION_SERVER_DIRECTORY_KEY, "/opt/servoy");
		settings.setProperty("log.dir", "%%servoy_app_server_dir%%/logs");

		assertEquals("/opt/servoy/logs", settings.getProperty("log.dir"));
		assertEquals("false", settings.getProperty(Settings.START_AS_TEAMPROVIDER_SETTING),
				"the team provider is no longer supported");
	}

	@Test
	void aChangedPropertyIsAnnouncedOnlyWhenItsValueChanges() {
		List<String> changes = new ArrayList<>();
		settings.addPropertyChangeListener(e -> changes.add(e.getPropertyName() + "=" + e.getNewValue()), "watched");

		settings.setProperty("watched", "1");
		settings.setProperty("watched", "1");
		settings.setProperty("watched", "2");
		settings.remove("watched");
		settings.remove("watched");
		settings.setProperty("other", "x");

		assertEquals(List.of("watched=1", "watched=2", "watched=null"), changes);
	}

	@Test
	void prefixedPropertiesAreGivenWithoutTheirPrefixAndRemovedTogether() {
		settings.setProperty("mail.smtp.host", "smtp.example.com");
		settings.setProperty("mail.smtp.port", "25");
		settings.setProperty("other", "x");

		assertEquals(Map.of("host", "smtp.example.com", "port", "25"), settings.getPrefixedProperties("mail.smtp."));
		assertNull(settings.getPrefixedProperties("none."));

		settings.removePrefixedProperties("mail.");
		assertEquals(Map.of("other", "x"), new HashMap<>(settings));
	}

	@Test
	void userPropertiesAreCutTo255CharactersAndRemovedWithANullValue() {
		String longName = "n".repeat(300);
		String longValue = "v".repeat(300);

		settings.setUserProperty(Settings.USER, longName, longValue);

		assertEquals(255, settings.getUserProperty(Settings.USER, longName).length());
		assertTrue(settings.containsKey(Settings.USER + "n".repeat(255)));
		settings.setUserProperty(Settings.USER, "theme", "dark");
		Map<String, String> user = new HashMap<>();
		settings.loadUserProperties(user);
		assertEquals("dark", user.get("theme"));
		assertEquals(2, user.size());

		settings.setUserProperty(Settings.USER, "theme", null);
		assertNull(settings.getUserProperty(Settings.USER, "theme"));
		settings.removeUserProperty(Settings.USER, longName);
		assertNull(settings.getUserProperty(Settings.USER, longName));
	}

	@Test
	void removingAllUserPropertiesEmptiesTheSettings() {
		settings.setProperty("a", "1");
		settings.setProperty("b", "2");

		settings.removeAllUserProperties();

		assertTrue(settings.getAsProperties().isEmpty());
	}

	@Test
	void theBoundsOfAWindowAreSavedPerSolutionAndDeleted() {
		Component window = new Component() {
		};
		window.setName("main");
		window.setBounds(new Rectangle(10, 20, 300, 200));

		settings.saveBounds(window, "crm");
		settings.saveBounds(window);

		assertEquals(PersistHelper.createRectangleString(new Rectangle(10, 20, 300, 200)),
				settings.getProperty("rect_crm_main_bounds"));
		assertEquals(PersistHelper.createRectangleString(new Rectangle(10, 20, 300, 200)),
				settings.getProperty("rect_main_bounds"));

		settings.saveLocation(window, "crm");
		assertNull(settings.getProperty("rect_crm_main_bounds"), "a saved location replaces the saved bounds");
		assertEquals(PersistHelper.createPointString(new java.awt.Point(10, 20)),
				settings.getProperty("point_crm_main_location"));

		settings.deleteBounds("main", "crm");
		assertNull(settings.getProperty("point_crm_main_location"));
		assertEquals(PersistHelper.createRectangleString(new Rectangle(10, 20, 300, 200)),
				settings.getProperty("rect_main_bounds"));

		settings.setProperty("window_state_main", "6");
		settings.setProperty("kept", "1");
		settings.deleteAllBounds();
		assertEquals(Map.of("kept", "1"), new HashMap<>(settings));
	}

	@Test
	void aComponentWithoutNameOrSavedBoundsIsNotPlaced() {
		Component unnamed = new Component() {
		};
		assertFalse(settings.loadBounds(unnamed));
		assertFalse(settings.loadLocation(unnamed));
		assertFalse(settings.loadBounds(null, "crm"));
		settings.saveBounds(unnamed);
		settings.saveLocation(null);
		assertTrue(settings.isEmpty());

		Component named = new Component() {
		};
		named.setName("dialog");
		assertFalse(settings.loadBounds(named, "crm"));
		assertFalse(settings.loadLocation(named, "crm"));
	}

	@Test
	void systemPropertiesAndTheEqualsPrecisionOfALoadedFileAreApplied() throws Exception {
		double precision = Utils.DEFAULT_EQUALS_PRECISION;
		try {
			File file = propertiesFile(
					"system.property.svy21958.test=from settings\nsablo.svy21958.test=sablo value\nservoy.client.equals.decimal.precision=3\n");

			settings.loadFromURL(file.toURI().toURL());

			assertEquals("from settings", System.getProperty("svy21958.test"));
			assertEquals("sablo value", System.getProperty("sablo.svy21958.test"));
			assertEquals(0.001, Utils.DEFAULT_EQUALS_PRECISION, 1e-12);
		} finally {
			Utils.DEFAULT_EQUALS_PRECISION = precision;
			System.clearProperty("svy21958.test");
			System.clearProperty("sablo.svy21958.test");
		}
	}

	@Test
	void anInvalidEqualsPrecisionIsIgnored() throws Exception {
		double precision = Utils.DEFAULT_EQUALS_PRECISION;
		try {
			settings.loadFromFile(propertiesFile("servoy.client.equals.decimal.precision=none\n"));

			assertEquals(precision, Utils.DEFAULT_EQUALS_PRECISION);
		} finally {
			Utils.DEFAULT_EQUALS_PRECISION = precision;
		}
	}

	@Test
	void aRelativePropertiesFileIsResolvedInTheApplicationServerDirectory() {
		File resolved = Settings.resolvePropertiesFile(dir.toString());

		if (new File(Settings.FILE_NAME).isAbsolute())
			assertEquals(new File(Settings.FILE_NAME), resolved);
		else
			assertEquals(new File(dir.toString(), Settings.FILE_NAME), resolved);
	}
}
