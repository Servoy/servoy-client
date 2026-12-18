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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Reading the records of a foundset again from the database
 * ({@link FoundSet#loadAllRecords()} and the refresh behind it): the selected
 * record stays selected by its pk, a new record that is not saved yet stays on
 * top and is selected, an edited record that exists stays in edit at its place,
 * a cleared query gives no records, and flushing the cached items keeps the
 * records near the selection.
 */
@SuppressWarnings("nls")
class FoundSetRefreshTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		for (int i = 1; i <= 5; i++) {
			items.addRow(new Object[] { Integer.valueOf(i), "item" + i });
		}
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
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

	private static List<Object> pks(FoundSet foundSet) {
		List<Object> pks = new ArrayList<>();
		for (int i = 0; i < foundSet.getSize(); i++) {
			pks.add(foundSet.getRecord(i).getValue("pk"));
		}
		return pks;
	}

	@Test
	void theSelectedRecordStaysSelectedByItsPk() throws Exception {
		FoundSet foundSet = items();
		foundSet.setSelectedIndex(3);
		Object selectedPk = foundSet.getRecord(3).getValue("pk");
		foundSet.loadAllRecords();
		assertEquals(5, foundSet.getSize());
		assertEquals(selectedPk, foundSet.getRecord(foundSet.getSelectedIndex()).getValue("pk"));
	}

	@Test
	void aNewRecordThatIsNotSavedStaysOnTopAndIsSelected() throws Exception {
		FoundSet foundSet = items();
		int index = foundSet.newRecord(0, true);
		IRecordInternal record = foundSet.getRecord(index);
		record.setValue("pk", Integer.valueOf(99));
		record.setValue("name", "new");
		foundSet.loadAllRecords();
		assertEquals(6, foundSet.getSize(), "the five records and the new one");
		assertSame(record, foundSet.getRecord(0));
		assertEquals(0, foundSet.getSelectedIndex());
		assertTrue(record.isEditing());
	}

	@Test
	void aNewRecordAtTheEndStaysAtTheEnd() throws Exception {
		FoundSet foundSet = items();
		int index = foundSet.newRecord(Integer.MAX_VALUE, true);
		IRecordInternal record = foundSet.getRecord(index);
		record.setValue("pk", Integer.valueOf(98));
		foundSet.loadAllRecords();
		assertEquals(6, foundSet.getSize());
		assertSame(record, foundSet.getRecord(5));
		assertEquals(5, foundSet.getSelectedIndex());
	}

	@Test
	void anEditedRecordThatExistsStaysAtItsPlaceInEdit() throws Exception {
		FoundSet foundSet = items();
		IRecordInternal second = foundSet.getRecord(1);
		second.startEditing();
		second.setValue("name", "changed");
		fsm.getEditRecordList().setAutoSave(false);
		try {
			foundSet.loadAllRecords();
		} finally {
			fsm.getEditRecordList().setAutoSave(true);
		}
		assertEquals(5, foundSet.getSize());
		assertSame(second, foundSet.getRecord(1), "the record in edit is put back at its pk");
		assertEquals("changed", foundSet.getRecord(1).getValue("name"));
	}

	@Test
	void theRecordsAreReadAgainInTheSameOrder() throws Exception {
		FoundSet foundSet = items();
		List<Object> before = pks(foundSet);
		foundSet.loadAllRecords();
		assertEquals(before, pks(foundSet));
		assertTrue(foundSet.isInitialized());
	}

	@Test
	void flushingTheCachedItemsKeepsTheRecordsNearTheSelection() throws Exception {
		FoundSet foundSet = items();
		foundSet.setSelectedIndex(2);
		foundSet.flushAllCachedItems();
		assertEquals(5, foundSet.getSize(), "the pks are kept");
		assertEquals("item3", foundSet.getRecord(2).getValue("name"));
		foundSet.setFindMode();
		foundSet.flushAllCachedItems();
		assertTrue(foundSet.isInFindMode(), "no flushing in find mode");
		assertTrue(foundSet.js_loadRecords(), "loading records in find mode cancels the find");
		assertFalse(foundSet.isInFindMode());
	}
}
