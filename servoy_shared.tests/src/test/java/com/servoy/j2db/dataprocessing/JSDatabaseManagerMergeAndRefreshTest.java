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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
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
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The record level functions of {@link JSDatabaseManager} that go through the
 * data server: merging two records into one, refreshing a record from the
 * database, recalculating, flushing calculations and the data that changed in a
 * record, and the record locks of the foundset manager.
 */
@SuppressWarnings("nls")
class JSDatabaseManagerMergeAndRefreshTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private JSDatabaseManager databaseManager;
	private final List<SQLStatement> statements = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet customers = new BufferedDataSet(new String[] { "pk", "name", "city" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.TEXT });
		customers.addRow(new Object[] { Integer.valueOf(1), "Ikea", "Delft" });
		customers.addRow(new Object[] { Integer.valueOf(2), "IKEA", null });
		fsm.insertToDataSource("customers", customers, null,
				new WrappedObjectReference<String[]>(new String[] { "pk" }), true, false);
		BufferedDataSet pairs = new BufferedDataSet(new String[] { "a", "b", "label" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.TEXT });
		pairs.addRow(new Object[] { Integer.valueOf(1), Integer.valueOf(1), "x" });
		fsm.insertToDataSource("pairs", pairs, null, new WrappedObjectReference<String[]>(new String[] { "a", "b" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		fixture.answerUpdatesWith(sent -> {
			for (com.servoy.j2db.dataprocessing.ISQLStatement statement : sent) {
				statements.add((SQLStatement) statement);
			}
			return sent;
		});
		databaseManager = new JSDatabaseManager((IApplication) fsm.getApplication());
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private FoundSet customers() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:customers"));
		foundSet.loadAllRecords();
		return foundSet;
	}

	@Test
	void mergingTwoRecordsDeletesTheSourceAndCopiesTheGivenColumns() throws Exception {
		FoundSet foundSet = customers();
		IRecordInternal source = foundSet.getRecord(0);
		IRecordInternal destination = foundSet.getRecord(1);
		assertTrue(databaseManager.js_mergeRecords(source, destination, new String[] { "city", null, "missing" }));
		assertEquals("Delft", destination.getValue("city"), "the data of the named column is copied");
		SQLStatement delete = statements.get(statements.size() - 1);
		assertEquals(ISQLActionTypes.DELETE_ACTION, delete.getAction());
		assertEquals(1, delete.getExpectedUpdateCount(), "the delete must really remove one row");
		assertEquals(Integer.valueOf(1), delete.getPKs().getRow(0)[0]);
	}

	@Test
	void mergingWithoutColumnsOnlyDeletesTheSource() throws Exception {
		FoundSet foundSet = customers();
		assertTrue(databaseManager.js_mergeRecords(foundSet.getRecord(0), foundSet.getRecord(1)));
		assertEquals(1, statements.size());
		assertEquals(ISQLActionTypes.DELETE_ACTION, statements.get(0).getAction());
	}

	@Test
	void recordsThatCannotBeMergedAreRefused() throws Exception {
		FoundSet foundSet = customers();
		FoundSet other = customers();
		assertFalse(databaseManager.js_mergeRecords(null, foundSet.getRecord(0)));
		assertFalse(databaseManager.js_mergeRecords(foundSet.getRecord(0), null));
		assertFalse(databaseManager.js_mergeRecords(foundSet.getRecord(0), other.getRecord(1)),
				"from different foundsets");
		assertTrue(statements.isEmpty());

	}

	@Test
	void aFailingDeleteMakesTheMergeFail() throws Exception {
		FoundSet foundSet = customers();
		fixture.answerUpdatesWith(sent -> new Object[] { new com.servoy.j2db.util.ServoyException(0) });
		assertFalse(databaseManager.js_mergeRecords(foundSet.getRecord(0), foundSet.getRecord(1)));
	}

	@Test
	void aRecordIsRefreshedFromTheDatabaseByIndexOrAll() throws Exception {
		FoundSet foundSet = customers();
		foundSet.setSelectedIndex(1);
		assertTrue(databaseManager.js_refreshRecordFromDatabase(foundSet, 1));
		assertTrue(databaseManager.js_refreshRecordFromDatabase(foundSet, 0), "0 is the selected record");
		assertFalse(databaseManager.js_refreshRecordFromDatabase(foundSet, 99), "no such record");
		assertTrue(databaseManager.js_refreshRecordFromDatabase(foundSet, -1), "all records of the datasource");
		assertFalse(databaseManager.js_refreshRecordFromDatabase("not a foundset", 1));
		assertEquals(2, foundSet.getSize());
		assertEquals("Ikea", foundSet.getRecord(0).getValue("name"));
	}

	@Test
	void theChangedDataOfARecordListsTheOldAndNewValue() throws Exception {
		FoundSet foundSet = customers();
		IRecordInternal record = foundSet.getRecord(0);
		JSDataSet unchanged = databaseManager.js_getChangedRecordData(record);
		assertEquals(0, unchanged.js_getMaxRowIndex());

		record.startEditing();
		record.setValue("name", "Ikea BV");
		JSDataSet changed = databaseManager.js_getChangedRecordData(record);
		assertEquals(1, changed.js_getMaxRowIndex());
		assertArrayEquals(new String[] { "col_name", "old_value", "new_value" }, changed.js_getColumnNames());
		assertEquals("name", changed.js_getValue(1, 1));
		assertEquals("Ikea", changed.js_getValue(1, 2));
		assertEquals("Ikea BV", changed.js_getValue(1, 3));
		assertNull(databaseManager.js_getChangedRecordData("not a record"));
		foundSet.revertEditedRecords();
	}

	@Test
	void recalculatingARecordOrAFoundSetFiresAnUpdate() throws Exception {
		FoundSet foundSet = customers();
		List<FoundSetEvent> events = new ArrayList<>();
		foundSet.addFoundSetEventListener(events::add);
		databaseManager.js_recalculate(foundSet.getRecord(1));
		assertFalse(events.isEmpty());
		assertEquals(FoundSetEvent.CHANGE_UPDATE, events.get(0).getChangeType());
		assertEquals(1, events.get(0).getFirstRow());
		events.clear();
		databaseManager.js_recalculate(foundSet);
		assertFalse(events.isEmpty());
		databaseManager.js_recalculate("something else");
	}

	@Test
	void flushingCalculationsOfADatasourceNeedsAKnownDatasource() throws Exception {
		customers();
		databaseManager.js_flushCalculations("mem:customers", true, null);
		databaseManager.js_flushCalculations("mem:customers", false, new String[] { "label" });
		databaseManager.js_flushCalculations("mem:customers", false, null);
		databaseManager.js_flushCalculations(null, true, null);
		assertNotNull(fsm.getRowManager("mem:customers"));
	}

	@Test
	void recordLocksAreRefusedWhenTheDataServerDoesNotGrantThem() throws Exception {
		FoundSet foundSet = customers();
		assertFalse(fsm.acquireLock(foundSet, -1, "lock"), "the data server does not grant it");
		assertFalse(fsm.acquireLock(foundSet, 0, "lock"));
		assertFalse(fsm.acquireLock(foundSet, -2, "lock"));
		assertFalse(fsm.acquireLock(foundSet, 99, "lock"), "no such index");
		assertFalse(fsm.acquireLock(null, -1, "lock"));
		assertFalse(fsm.hasLocks("lock"));
		assertTrue(fsm.releaseAllLocks("lock"), "nothing to release");
	}
}
