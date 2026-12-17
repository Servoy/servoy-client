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

package com.servoy.j2db.dataprocessing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.persistence.ColumnInfo;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.QueryColumn;
import com.servoy.j2db.query.QueryUpdate;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The update statement a save sends for a changed row
 * (RowManager.getRowUpdateInfo): only the changed columns are updated, a column
 * that is filled on modification gets its value, a database managed column
 * makes the row be read again, a value changed back sends nothing and a delete
 * sends a delete on the pk.
 */
@SuppressWarnings("nls")
class RowManagerUpdateStatementTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private final List<ISQLStatement> sent = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name", "qty", "changed_by", "version" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.INTEGER, IColumnTypes.TEXT,
						IColumnTypes.INTEGER });
		items.addRow(new Object[] { Integer.valueOf(1), "bolt", Integer.valueOf(3), null, Integer.valueOf(1) });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		fixture.answerUpdatesWith(statements -> {
			sent.addAll(List.of(statements));
			return statements;
		});
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private void autoEnter(String column, int subType) throws Exception {
		ColumnInfo info = new ColumnInfo(true);
		info.setAutoEnterType(ColumnInfo.SYSTEM_VALUE_AUTO_ENTER);
		info.setAutoEnterSubType(subType);
		((Table) fsm.getTable("mem:items")).getColumn(column).setColumnInfo(info);
	}

	private IRecordInternal item() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		return foundSet.getRecord(0);
	}

	private static List<String> updatedColumns(ISQLStatement statement) {
		return assertInstanceOf(QueryUpdate.class, statement.getUpdate()).getColumns().stream()
				.map(QueryColumn::getName).toList();
	}

	private void change(IRecordInternal record, String column, Object value) {
		assertTrue(record.startEditing());
		record.setValue(column, value);
	}

	@Test
	void onlyTheChangedColumnsAreUpdatedOnThePk() throws Exception {
		IRecordInternal record = item();
		change(record, "qty", Integer.valueOf(4));
		assertEquals(ISaveConstants.STOPPED, fsm.getEditRecordList().stopEditing(true));

		assertEquals(1, sent.size());
		ISQLStatement statement = sent.get(0);
		assertEquals(ISQLActionTypes.UPDATE_ACTION, statement.getAction());
		assertEquals(List.of("qty"), updatedColumns(statement));
		assertEquals(List.of(Integer.valueOf(4)), ((QueryUpdate) statement.getUpdate()).getValues());
		assertEquals(Integer.valueOf(1), statement.getPKs().getRow(0)[0]);
		assertNull(statement.getRequerySelect());
	}

	@Test
	void aColumnFilledOnModificationGetsTheUserName() throws Exception {
		autoEnter("changed_by", ColumnInfo.SYSTEM_VALUE_MODIFICATION_USERNAME);
		when(fsm.getApplication().getUserName()).thenReturn("jane");
		IRecordInternal record = item();
		change(record, "name", "nut");
		assertEquals(ISaveConstants.STOPPED, fsm.getEditRecordList().stopEditing(true));

		List<String> columns = updatedColumns(sent.get(0));
		assertTrue(columns.contains("name") && columns.contains("changed_by"), columns.toString());
		assertEquals("jane", record.getValue("changed_by"));
	}

	@Test
	void aDatabaseManagedColumnMakesTheRowBeReadAgain() throws Exception {
		autoEnter("version", ColumnInfo.DATABASE_MANAGED);
		IRecordInternal record = item();
		change(record, "name", "nut");
		assertEquals(ISaveConstants.STOPPED, fsm.getEditRecordList().stopEditing(true));
		assertNotNull(sent.get(0).getRequerySelect(), "the database sets the version, the client reads it back");
	}

	@Test
	void aValueChangedBackSendsNothing() throws Exception {
		IRecordInternal record = item();
		change(record, "name", "nut");
		record.setValue("name", "bolt");
		assertEquals(ISaveConstants.STOPPED, fsm.getEditRecordList().stopEditing(true));
		assertTrue(sent.isEmpty());
	}

	@Test
	void aDeleteIsSentOnThePk() throws Exception
	{
		item().getParentFoundSet().deleteRecord(0);
		assertEquals(1, sent.size());
		assertEquals(ISQLActionTypes.DELETE_ACTION, sent.get(0).getAction());
		assertEquals(Integer.valueOf(1), sent.get(0).getPKs().getRow(0)[0]);
	}
}
