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
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.query.ISQLSelect;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.query.SetCondition;

/**
 * The search and filter of the messages loaded from a messages table
 * ({@link Messages#loadMessagesFromDatabaseInternal}): a search on the key or
 * the text selects the keys that match, a filter column loads the messages
 * without a value first and then those of each filter value from the last to
 * the first, so the first value wins, the loading type decides which languages
 * are asked, an unknown filter column loads nothing, and a failing data server
 * loads nothing.
 */
@SuppressWarnings("nls")
class MessagesSearchAndFilterTest {
	private final List<ISQLSelect> queries = new ArrayList<>();
	private IDataServer dataServer;
	private Table table;
	private IRepository repository;

	@BeforeEach
	void setUp() throws Exception {
		Messages.customMessageLoader = null;
		dataServer = mock(IDataServer.class);
		when(dataServer.performQuery(anyString(), eq("i18n"), any(), any(ISQLSelect.class), any(), any(), anyBoolean(),
				anyInt(), anyInt(), anyInt())).thenAnswer(invocation -> {
					queries.add(invocation.getArgument(3));
					BufferedDataSet set = new BufferedDataSet(new String[] { "message_key", "message_value" },
							new int[] { IColumnTypes.TEXT, IColumnTypes.TEXT });
					set.addRow(new Object[] { "k" + queries.size(), "v" + queries.size() });
					return set;
				});
		table = new Table("i18n", "messages", true, ITable.TABLE, null, null);
		table.addColumn(new Column(table, "message_key", ColumnType.getInstance(IColumnTypes.TEXT, 150, 0), true));
		table.addColumn(new Column(table, "message_value", ColumnType.getInstance(IColumnTypes.TEXT, 2000, 0), true));
		table.addColumn(new Column(table, "message_language", ColumnType.getInstance(IColumnTypes.TEXT, 150, 0), true));
		table.addColumn(new Column(table, "tenant", ColumnType.getInstance(IColumnTypes.TEXT, 50, 0), true));
		repository = mock(IRepository.class);
		IServer server = mock(IServer.class);
		when(server.getName()).thenReturn("i18n");
		when(server.getTable("messages")).thenReturn(table);
		when(repository.getServer("i18n")).thenReturn(server);
	}

	@AfterEach
	void tearDown() {
		Messages.customMessageLoader = null;
	}

	private Properties load(String searchKey, String searchText, String filterColumn, String[] filterValues) {
		Properties properties = new Properties();
		Messages.loadMessagesFromDatabaseInternal("db:/i18n/messages", "client", new Properties(), dataServer,
				repository, properties, Locale.ENGLISH, Messages.ALL_LOCALES, searchKey, searchText, filterColumn,
				filterValues, null);
		return properties;
	}

	@Test
	void aSearchOnTheKeyOrTextSelectsTheMatchingKeys() {
		Properties properties = load("greet", "hello", null, null);
		assertFalse(queries.isEmpty());
		for (ISQLSelect query : queries) {
			String sql = query.toString();
			assertTrue(sql.contains("%greet%") && sql.contains("%hello%"), sql);
			assertTrue(((QuerySelect) query).getWhere().getAllConditions().stream()
					.anyMatch(SetCondition.class::isInstance), "the keys of a subselect");
		}
		assertFalse(properties.isEmpty());
	}

	@Test
	void aFilterColumnLoadsTheMessagesOfEachValue() {
		load(null, null, "tenant", new String[] { "a", "b" });
		assertEquals(9, queries.size(), "three languages for the messages without a value, then for each value");
		String[] tenants = { "<null>", "<null>", "<null>", "b", "b", "b", "a", "a", "a" };
		for (int i = 0; i < tenants.length; i++) {
			assertTrue(queries.get(i).toString().contains("tenant<12,50,0>)=([<anonymous>=" + tenants[i] + "])"),
					i + ": " + queries.get(i));
		}
	}

	@Test
	void anUnknownFilterColumnLoadsNothing() {
		assertTrue(load(null, null, "missing", new String[] { "a" }).isEmpty());
		assertTrue(queries.isEmpty());
	}

	@Test
	void aFailingDataServerLoadsNothing() throws Exception {
		when(dataServer.performQuery(anyString(), eq("i18n"), any(), any(ISQLSelect.class), any(), any(), anyBoolean(),
				anyInt(), anyInt(), anyInt())).thenThrow(new IllegalStateException("down"));
		assertTrue(load(null, null, null, null).isEmpty());
	}

	@Test
	void theLoadingTypeDecidesWhichLanguagesAreAsked() {
		Properties properties = new Properties();
		Messages.loadMessagesFromDatabaseRepositoryInternal("db:/i18n/messages", "client", new Properties(), dataServer,
				repository, properties, null, new Locale("nl", "NL"), Messages.SPECIFIED_LOCALE, null, null, null, null,
				null);
		assertEquals(1, queries.size(), "only the locale");
		assertTrue(queries.get(0).toString().contains("nl_NL"), queries.get(0).toString());
		queries.clear();
		Messages.loadMessagesFromDatabaseRepositoryInternal("db:/i18n/messages", "client", new Properties(), dataServer,
				repository, properties, null, new Locale("nl", "NL"), Messages.SPECIFIED_LANGUAGE, null, null, null,
				null, null);
		assertEquals(1, queries.size(), "only the language");
		assertFalse(queries.get(0).toString().contains("nl_NL"), queries.get(0).toString());
	}
}
