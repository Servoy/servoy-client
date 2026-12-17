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

package com.servoy.j2db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.IDataServer;
import com.servoy.j2db.dataprocessing.IDataSet;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.ISQLSelect;

/**
 * The i18n {@link Messages}: a key is looked up in the messages a script set,
 * then in the built in messages, a missing key shows as !key!, arguments are
 * formatted, the i18n: prefix is optional; and loading the messages of a
 * messages table: the default messages, then the language and the locale ones
 * on top of them, from the datasource of the solution or the default messages
 * table of the settings.
 */
@SuppressWarnings("nls")
class MessagesTest {
	private final List<String> setKeys = new ArrayList<>();

	@BeforeEach
	void setUp() {
		Messages.invalidConnection = false;
	}

	@AfterEach
	void tearDown() {
		setKeys.forEach(key -> Messages.setI18nScriptingMessage(key, null));
		Messages.customMessageLoader = null;
		Messages.invalidConnection = false;
	}

	private void scriptMessage(String key, String value) {
		setKeys.add(key);
		Messages.setI18nScriptingMessage(key, value);
	}

	@Test
	void aScriptMessageComesBeforeTheBuiltInOne() {
		String builtIn = Messages.getString("servoy.general.status.ready");
		assertFalse(builtIn.startsWith("!"), builtIn);
		scriptMessage("servoy.general.status.ready", "Go");
		assertEquals("Go", Messages.getString("servoy.general.status.ready"));
		assertEquals("Go", Messages.getString("i18n:servoy.general.status.ready"), "the prefix is optional");
		Messages.setI18nScriptingMessage("servoy.general.status.ready", null);
		assertEquals(builtIn, Messages.getString("servoy.general.status.ready"), "removed again");
	}

	@Test
	void aMissingKeyIsShownBetweenExclamationMarks() {
		assertEquals("!no.such.key!", Messages.getString("no.such.key"));
		assertEquals("", Messages.getString(null));
		assertEquals("!no.such.key!", Messages.getString("no.such.key", new Object[] { "x" }));
		assertEquals("", Messages.getString(null, null));
	}

	@Test
	void aMissingMnemonicIsOneCharacter() {
		scriptMessage("my.button.mnemonic", "");
		assertEquals("\0", Messages.getString("my.button.mnemonic"));
	}

	@Test
	void argumentsAreFormattedAndQuotesKept() {
		scriptMessage("test.greeting", "Hello {0}, it's {1}");
		assertEquals("Hello Ann, it's 3",
				Messages.getString("test.greeting", new Object[] { "Ann", Integer.valueOf(3) }));
		assertEquals("Hello {0}, it''s {1}", Messages.getString("test.greeting", null),
				"without arguments the quotes are doubled for a message format");
		scriptMessage("test.broken", "Hello {0");
		assertTrue(Messages.getString("test.broken", new Object[] { "x" }).startsWith("!test.broken!,txt:"),
				"a broken pattern");
	}

	@Test
	void onlyAPrefixedKeyIsTranslatedByGetStringIfPrefix() {
		scriptMessage("test.title", "Title");
		assertEquals("Title", Messages.getStringIfPrefix("i18n:test.title"));
		assertEquals("test.title", Messages.getStringIfPrefix("test.title"));
		assertEquals(null, Messages.getStringIfPrefix(null));
	}

	@Test
	void aLocaleWithAVariantIsLanguageAndCountry() {
		assertEquals("nl_NL", Messages.localeToString(new Locale("nl", "NL")));
		assertEquals("nl_NL", Messages.localeToString(new Locale("nl", "NL", "POSIX")));
		assertEquals("nl", Messages.localeToString(new Locale("nl", "", "POSIX")));
		assertEquals("de", Messages.localeToString(Locale.GERMAN));
	}

	private static BufferedDataSet messages(String... keysAndValues) {
		BufferedDataSet set = new BufferedDataSet(new String[] { "message_key", "message_value" },
				new int[] { IColumnTypes.TEXT, IColumnTypes.TEXT });
		for (int i = 0; i < keysAndValues.length; i += 2) {
			set.addRow(new Object[] { keysAndValues[i], keysAndValues[i + 1] });
		}
		return set;
	}

	private static IRepository repositoryWithMessagesTable(String serverName, String tableName) throws Exception {
		IRepository repository = mock(IRepository.class);
		IServer server = mock(IServer.class);
		when(server.getName()).thenReturn(serverName);
		when(server.getTable(tableName)).thenReturn(new Table(serverName, tableName, true, ITable.TABLE, null, null));
		when(repository.getServer(serverName)).thenReturn(server);
		return repository;
	}

	@Test
	void theLanguageAndLocaleMessagesComeOnTopOfTheDefaultOnes() throws Exception {
		IDataServer dataServer = mock(IDataServer.class);
		IDataSet[] answers = { messages("greeting", "Hello", "bye", "Bye", "empty", null),
				messages("greeting", "Hallo"), messages("greeting", "Hoi", "skipped", "") };
		int[] call = { 0 };
		when(dataServer.performQuery(anyString(), eq("i18n"), any(), any(ISQLSelect.class), any(), any(), anyBoolean(),
				anyInt(), anyInt(), anyInt())).thenAnswer(invocation -> answers[call[0]++]);

		Properties properties = new Properties();
		Messages.loadMessagesFromDatabaseInternal("db:/i18n/messages", "client", new Properties(), dataServer,
				repositoryWithMessagesTable("i18n", "messages"), properties, new Locale("nl", "NL"), null);

		assertEquals(3, call[0], "the default, the language and the locale messages");
		assertEquals("Hoi", properties.getProperty("greeting"), "the locale wins");
		assertEquals("Bye", properties.getProperty("bye"));
		assertFalse(properties.containsKey("empty"));
		assertFalse(properties.containsKey("skipped"), "an empty translation is no translation");
	}

	@Test
	void theDefaultMessagesTableOfTheSettingsIsUsedWithoutADatasource() throws Exception {
		IDataServer dataServer = mock(IDataServer.class);
		when(dataServer.performQuery(anyString(), eq("srv"), any(), any(ISQLSelect.class), any(), any(), anyBoolean(),
				anyInt(), anyInt(), anyInt())).thenReturn(messages("k", "v"));
		Properties settings = new Properties();
		settings.setProperty("defaultMessagesServer", "srv");
		settings.setProperty("defaultMessagesTable", "msgs");

		Properties properties = new Properties();
		Messages.loadMessagesFromDatabaseInternal(null, "client", settings, dataServer,
				repositoryWithMessagesTable("srv", "msgs"), properties, Locale.ENGLISH, null);
		assertEquals("v", properties.getProperty("k"));
	}

	@Test
	void withoutAMessagesTableNothingIsLoaded() throws Exception {
		IDataServer dataServer = mock(IDataServer.class);
		Properties properties = new Properties();
		Messages.loadMessagesFromDatabaseInternal(null, "client", new Properties(), dataServer, mock(IRepository.class),
				properties, Locale.ENGLISH, null);
		Messages.loadMessagesFromDatabaseInternal("db:/i18n/missing", "client", new Properties(), dataServer,
				mock(IRepository.class), properties, Locale.ENGLISH, null);
		assertTrue(properties.isEmpty());
	}

	@Test
	void aCustomLoaderLoadsTheMessagesInstead() throws Exception {
		String[] asked = new String[1];
		Messages.customMessageLoader = new ICustomMessageLoader() {
			public void loadMessages(String i18nDatasource, Properties properties, Locale language, int loadingType,
					String searchKey) {
				asked[0] = i18nDatasource;
				properties.setProperty("custom", "yes");
			}

			public void loadMessages(String i18nDatasource, Properties defaultProperties, Properties localeProperties,
					Locale language, String searchKey) {
			}

			public java.util.TreeMap<String, com.servoy.j2db.persistence.I18NUtil.MessageEntry> readMessages(
					String serverName, String tableName) {
				return null;
			}

			public void save(String serverName, String tableName,
					java.util.TreeMap<String, com.servoy.j2db.persistence.I18NUtil.MessageEntry> messages) {
			}

			public String getI18nMessage(String i18nDatasource, String key, Locale language) {
				return null;
			}
		};
		Properties properties = new Properties();
		Messages.loadMessagesFromDatabaseInternal("db:/i18n/messages", "client", new Properties(),
				mock(IDataServer.class), mock(IRepository.class), properties, Locale.ENGLISH, null);
		assertEquals("db:/i18n/messages", asked[0]);
		assertEquals("yes", properties.getProperty("custom"));
	}
}
