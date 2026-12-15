/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2024 Servoy BV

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

package com.servoy.j2db.persistence;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Types;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.servoy.base.persistence.IBaseColumn;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.IDataServer;
import com.servoy.j2db.dataprocessing.ISQLActionTypes;
import com.servoy.j2db.dataprocessing.ISQLStatement;
import com.servoy.j2db.dataprocessing.SQLStatement;
import com.servoy.j2db.persistence.I18NUtil.MessageEntry;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.query.ISQLSelect;
import com.servoy.j2db.query.QueryInsert;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.query.QueryUpdate;

/**
 * Loading and writing i18n messages with {@link I18NUtil} on a messages table
 * of a mocked server: the loaded messages are keyed by language and key, and
 * writing compares the local messages with the stored ones into one insert per
 * language kind, an update per changed value and a delete per removed message,
 * with the filter and tenant conditions and the servoy sequence for the pk.
 */
@SuppressWarnings("nls")
class I18NUtilTest {
	private static final String[] MESSAGE_COLUMNS = { "message_language", "message_key", "message_value" };

	private Table messagesTable;
	private IRepository repository;
	private IDataServer dataServer;
	private BufferedDataSet stored = new BufferedDataSet(MESSAGE_COLUMNS, new ArrayList<>());

	private static Column column(Table table, String name, int type) {
		Column column = new Column(table, name, ColumnType.getInstance(type, 150, 0), true);
		table.addColumn(column);
		return column;
	}

	@BeforeEach
	void setUp() throws Exception {
		messagesTable = new Table("i18n", "messages", true, ITable.TABLE, null, null);
		column(messagesTable, "message_id", Types.INTEGER).setDatabasePK(true);
		column(messagesTable, "message_key", Types.VARCHAR);
		column(messagesTable, "message_language", Types.VARCHAR);
		column(messagesTable, "message_value", Types.VARCHAR);
		column(messagesTable, "app", Types.VARCHAR);
		IServer server = mock(IServer.class);
		when(server.getTable("messages")).thenReturn(messagesTable);
		repository = mock(IRepository.class);
		when(repository.getServer("i18n")).thenReturn(server);
		dataServer = mock(IDataServer.class);
		when(dataServer.performQuery(anyString(), anyString(), isNull(), any(ISQLSelect.class), isNull(), any(),
				anyBoolean(), anyInt(), anyInt(), anyInt())).thenAnswer(invocation -> stored);
	}

	private void storedMessages(Object[]... rows) {
		stored = new BufferedDataSet(MESSAGE_COLUMNS, new ArrayList<>(Arrays.asList(rows)));
	}

	private static TreeMap<String, MessageEntry> messages(String[]... entries) {
		TreeMap<String, MessageEntry> map = new TreeMap<>();
		for (String[] e : entries) {
			MessageEntry entry = new MessageEntry(e[0], e[1], e[2]);
			map.put(entry.getLanguageKey(), entry);
		}
		return map;
	}

	private List<SQLStatement> written(String filterName, String[] filterValue, TreeMap<String, MessageEntry> local,
			boolean noUpdates, boolean noRemoves) throws Exception {
		I18NUtil.writeMessagesToRepository("i18n", "messages", repository, dataServer, "client", local, noUpdates,
				noRemoves, filterName, filterValue, null);
		ArgumentCaptor<ISQLStatement[]> statements = ArgumentCaptor.forClass(ISQLStatement[].class);
		verify(dataServer).performUpdates(eq("client"), statements.capture());
		return Arrays.stream(statements.getValue()).map(SQLStatement.class::cast).toList();
	}

	@Test
	void aMessageEntryHasNoNullParts() {
		MessageEntry entry = new MessageEntry(null, null, null);
		assertEquals("", entry.getLanguage());
		assertEquals("", entry.getKey());
		assertEquals("", entry.getValue());
		assertEquals(".", entry.getLanguageKey());
		MessageEntry nl = new MessageEntry("nl", "hello", "hallo");
		assertEquals("nl.hello", nl.getLanguageKey());
		assertEquals("hallo", nl.toString());
	}

	@Test
	void loadedMessagesAreKeyedByLanguageAndKeyWithTheFilterAndTenantConditionsInTheQuery() throws Exception {
		column(messagesTable, "tenant", Types.VARCHAR).setFlag(IBaseColumn.TENANT_COLUMN, true);
		storedMessages(new Object[] { "nl", "hello", "hallo" }, new Object[] { null, "hello", "hello" });

		TreeMap<String, MessageEntry> loaded = I18NUtil.loadSortedMessagesFromRepository(repository, dataServer,
				"client", "i18n", "messages", "app", new String[] { "crm" }, null);

		assertEquals(List.of(".hello", "nl.hello"), List.copyOf(loaded.keySet()));
		assertEquals("hallo", loaded.get("nl.hello").getValue());
		ArgumentCaptor<ISQLSelect> query = ArgumentCaptor.forClass(ISQLSelect.class);
		// no table filters without a foundset manager, all rows, a messages query
		verify(dataServer).performQuery(eq("client"), eq("i18n"), isNull(), query.capture(), isNull(), isNull(),
				eq(false), eq(0), eq(Integer.MAX_VALUE), eq(IDataServer.MESSAGES_QUERY));
		QuerySelect select = (QuerySelect) query.getValue();
		assertArrayEquals(MESSAGE_COLUMNS, select.getColumnNames());
		assertEquals(Set.of("_svy_tenant_id_filter_tenant", "FILTER"), Set.of(select.getConditionNames()));
		assertEquals(2, select.getSorts().size(), "sorted on language and key");
	}

	@Test
	void anUnknownServerOrTableHasNoMessages() throws Exception {
		assertTrue(I18NUtil.loadSortedMessagesFromRepository(repository, dataServer, "client", "other", "messages",
				null, null, null).isEmpty());
		assertTrue(I18NUtil
				.loadSortedMessagesFromRepository(repository, dataServer, "client", "i18n", "other", null, null, null)
				.isEmpty());
		I18NUtil.writeMessagesToRepository("i18n", "other", repository, dataServer, "client", messages(), false, false,
				new TreeMap<>(), null, null, null);
		verify(dataServer, never()).performQuery(anyString(), anyString(), any(), any(ISQLSelect.class), any(), any(),
				anyBoolean(), anyInt(), anyInt(), anyInt());
		verify(dataServer, never()).performUpdates(anyString(), any());
	}

	@Test
	void newMessagesAreInsertedInOneBatchPerLanguageKind() throws Exception {
		List<SQLStatement> statements = written(null, null, messages(new String[] { "nl", "hello", "hallo" },
				new String[] { "de", "hello", "hallo" }, new String[] { null, "bye", "bye" }), false, false);

		assertEquals(2, statements.size(), "one insert with a language, one without");
		QueryInsert withLanguage = assertInstanceOf(QueryInsert.class, statements.get(0).getUpdate());
		assertEquals(List.of("message_key", "message_language", "message_value"),
				Arrays.stream(withLanguage.getColumns()).map(c -> c.getName()).toList());
		Object[][] values = (Object[][]) withLanguage.getValues();
		assertEquals(List.of("hello", "hello"), List.of(values[0]));
		assertEquals(List.of("de", "nl"), List.of(values[1]), "in the order of the sorted messages");
		QueryInsert withoutLanguage = (QueryInsert) statements.get(1).getUpdate();
		assertEquals(List.of("message_key", "message_value"),
				Arrays.stream(withoutLanguage.getColumns()).map(c -> c.getName()).toList());
		for (SQLStatement statement : statements) {
			assertEquals(ISQLActionTypes.INSERT_ACTION, statement.getAction());
			assertEquals(ISQLStatement.I18N_DATA_TYPE, statement.getDataType());
		}
	}

	@Test
	void aServoySequencePkGetsTheNextSequenceAndTheFilterValueIsInserted() throws Exception {
		ColumnInfo info = new ColumnInfo(true);
		info.setAutoEnterType(ColumnInfo.SEQUENCE_AUTO_ENTER);
		info.setAutoEnterSubType(ColumnInfo.SERVOY_SEQUENCE);
		messagesTable.getColumn("message_id").setColumnInfo(info);
		when(dataServer.getNextSequence("i18n", "messages", "message_id", null, "i18n"))
				.thenReturn(Integer.valueOf(77));

		List<SQLStatement> statements = written("app", new String[] { "crm" },
				messages(new String[] { "nl", "hello", "hallo" }), false, false);

		QueryInsert insert = (QueryInsert) statements.get(0).getUpdate();
		assertEquals(List.of("message_id", "message_key", "message_language", "message_value", "app"),
				Arrays.stream(insert.getColumns()).map(c -> c.getName()).toList());
		Object[][] values = (Object[][]) insert.getValues();
		assertEquals(Integer.valueOf(77), values[0][0]);
		assertEquals("crm", values[4][0]);
	}

	@Test
	void changedValuesAreUpdatedAndRemovedMessagesDeleted() throws Exception {
		column(messagesTable, "tenant", Types.VARCHAR).setFlag(IBaseColumn.TENANT_COLUMN, true);
		storedMessages(new Object[] { "nl", "hello", "hoi" }, new Object[] { "nl", "bye", "doei" },
				new Object[] { "nl", "same", "zelfde" });

		List<SQLStatement> statements = written("app", new String[] { "crm" },
				messages(new String[] { "nl", "hello", "hallo" }, new String[] { "nl", "same", "zelfde" }), false,
				false);

		assertEquals(
				List.of(Integer.valueOf(ISQLActionTypes.UPDATE_ACTION), Integer.valueOf(ISQLActionTypes.DELETE_ACTION)),
				statements.stream().map(s -> Integer.valueOf(s.getAction())).toList());
		QueryUpdate update = (QueryUpdate) statements.get(0).getUpdate();
		assertEquals(List.of("hallo"), update.getValues());
		String updateText = update.toString();
		assertTrue(updateText.contains("FILTER") && updateText.contains("=crm") && updateText.contains("tenant"),
				updateText);
		String deleteText = statements.get(1).getUpdate().toString();
		assertTrue(deleteText.contains("[bye]") && deleteText.contains("=crm") && deleteText.contains("tenant"),
				deleteText);
	}

	@Test
	void noUpdatesAndNoRemovesOnlyInsert() throws Exception {
		storedMessages(new Object[] { "nl", "hello", "hoi" }, new Object[] { "nl", "bye", "doei" });

		List<SQLStatement> statements = written(null, null,
				messages(new String[] { "nl", "hello", "hallo" }, new String[] { "nl", "new", "nieuw" }), true, true);

		assertEquals(1, statements.size());
		assertEquals(ISQLActionTypes.INSERT_ACTION, statements.get(0).getAction());
	}
}
