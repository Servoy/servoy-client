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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The {@link JSFoundSetUpdater} (databaseManager.getFoundSetUpdater) on an in
 * memory foundset: iterating the records and setting a column per record,
 * setting arrays of values for the first records, and updating the whole
 * foundset in one statement; and the table objects of the database manager.
 */
@SuppressWarnings("nls")
class JSFoundSetUpdaterTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private JSDatabaseManager databaseManager;
	private final List<ISQLStatement> sent = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet ds = new BufferedDataSet(new String[] { "pk", "name", "flag" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.INTEGER });
		ds.addRow(new Object[] { Integer.valueOf(1), "a", Integer.valueOf(0) });
		ds.addRow(new Object[] { Integer.valueOf(2), "b", Integer.valueOf(0) });
		ds.addRow(new Object[] { Integer.valueOf(3), "c", Integer.valueOf(0) });
		fsm.insertToDataSource("items", ds, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ITable itemsTable = fsm.getTable("mem:items");
		IServer serverProxy = InMemFoundSetFixture.inMemServer();
		org.mockito.Mockito.when(serverProxy.getTable(org.mockito.ArgumentMatchers.anyString())).thenReturn(itemsTable);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put(itemsTable.getServerName(), serverProxy);
		solution.setServerProxies(serverProxies);
		fixture.answerUpdatesWith(statements -> {
			sent.addAll(java.util.Arrays.asList(statements));
			return statements;
		});
		databaseManager = new JSDatabaseManager((IApplication) fsm.getApplication());
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private FoundSet items() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		return foundSet;
	}

	@Test
	void onlyAFoundSetGetsAnUpdater() throws Exception {
		assertNotNull(databaseManager.js_getFoundSetUpdater(items()));
		assertNull(databaseManager.js_getFoundSetUpdater("not a foundset"));
	}

	@Test
	void theIteratorWalksFromTheSelectedRecordAndSetsAColumnPerRecord() throws Exception {
		FoundSet foundSet = items();
		foundSet.setSelectedIndex(1);
		JSFoundSetUpdater updater = databaseManager.js_getFoundSetUpdater(foundSet);
		int count = 0;
		while (updater.js_next()) {
			assertTrue(updater.js_setColumn("flag", Integer.valueOf(++count)));
		}
		assertEquals(2, count, "starting at the selected record");
		assertEquals(Integer.valueOf(0), foundSet.getRecord(0).getValue("flag"));
		assertEquals(Integer.valueOf(1), foundSet.getRecord(1).getValue("flag"));
		assertEquals(Integer.valueOf(2), foundSet.getRecord(2).getValue("flag"));
		assertFalse(fsm.getEditRecordList().isEditing(), "the records are saved");
		assertFalse(updater.js_next(), "at the end");

		updater.js_resetIterator();
		assertTrue(updater.js_next(), "starts over at the selected record");
	}

	@Test
	void anEmptyFoundSetHasNoNextRecord() throws Exception {
		FoundSet foundSet = items();
		foundSet.clear();
		assertFalse(databaseManager.js_getFoundSetUpdater(foundSet).js_next());
	}

	@Test
	void onlyColumnsCanBeSet() throws Exception {
		JSFoundSetUpdater updater = databaseManager.js_getFoundSetUpdater(items());
		assertFalse(updater.js_setColumn("missing", "x"));
		assertTrue(updater.js_setColumn("name", "x"));
		assertFalse(databaseManager.js_getFoundSetUpdater(items()).js_performUpdate(),
				"nothing was set: nothing to update");
	}

	@Test
	void anArrayOfValuesUpdatesTheFirstRecordsOneByOne() throws Exception {
		FoundSet foundSet = items();
		JSFoundSetUpdater updater = databaseManager.js_getFoundSetUpdater(foundSet);
		assertTrue(updater.js_setColumn("flag", new Object[] { Integer.valueOf(5), Integer.valueOf(6) }));
		assertTrue(updater.js_performUpdate());
		assertEquals(Integer.valueOf(5), foundSet.getRecord(0).getValue("flag"));
		assertEquals(Integer.valueOf(6), foundSet.getRecord(1).getValue("flag"));
		assertEquals(Integer.valueOf(0), foundSet.getRecord(2).getValue("flag"), "only as many records as values");
	}

	@Test
	void aSingleValueUpdatesTheWholeFoundSetInOneStatement() throws Exception {
		FoundSet foundSet = items();
		JSFoundSetUpdater updater = databaseManager.js_getFoundSetUpdater(foundSet);
		assertTrue(updater.js_setColumn("flag", Integer.valueOf(9)));
		assertTrue(updater.js_performUpdate());
		assertEquals(1, sent.size());
		assertEquals(ISQLActionTypes.UPDATE_ACTION, sent.get(0).getAction());
		assertEquals(3, sent.get(0).getPKs().getRowCount(), "the pks of all records of the foundset");
		assertFalse(updater.js_performUpdate(), "the values are cleared after the update");
	}

	@Test
	void anUpdateOfAnEmptyFoundSetDoesNothing() throws Exception {
		FoundSet foundSet = items();
		foundSet.clear();
		JSFoundSetUpdater updater = databaseManager.js_getFoundSetUpdater(foundSet);
		updater.js_setColumn("flag", Integer.valueOf(1));
		assertTrue(updater.js_performUpdate());
		assertTrue(sent.isEmpty());
	}

	@Test
	void theTableOfARecordFoundSetOrDatasourceIsGivenAsAJsTable() throws Exception {
		FoundSet foundSet = items();
		Table table = (Table) fsm.getTable("mem:items");
		assertEquals(table, databaseManager.js_getTable(foundSet).getTable());
		assertEquals(table, databaseManager.js_getTable(foundSet.getRecord(0)).getTable());
		assertEquals(table, databaseManager.js_getTable("mem:items").getTable());
		assertEquals(table, databaseManager.js_getTable(table.getServerName(), table.getName()).getTable());
		assertNull(databaseManager.js_getTable((IFoundSetInternal) null));
		assertNull(databaseManager.js_getTable("mem:missing"));
		assertNull(databaseManager.js_getTable("unknown_server", "missing"));
		assertNull(databaseManager.js_getTable(null, table.getName()));
	}
}
