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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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
 * Record locks of a {@link FoundSetManager}: the selected record, one record or
 * all records are locked when the data server grants the locks, a locked row
 * gets the current data from the server, a refused lock is not kept, an index
 * outside the foundset locks nothing, a record that is already locked is not
 * asked again, and releasing the locks by name keeps the others.
 */
@SuppressWarnings("nls")
class FoundSetManagerLocksTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private FoundSet foundSet;
	private final List<Set<?>> asked = new ArrayList<>();
	private String newName = null;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		items.addRow(new Object[] { Integer.valueOf(1), "bolt" });
		items.addRow(new Object[] { Integer.valueOf(2), "nut" });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		// the server grants the locks and answers the current data of the locked rows
		fixture.answerLocksWith(ids -> {
			asked.add(new HashSet<>(ids));
			String[] columns = foundSet.getSQLSheet().getColumnNames();
			BufferedDataSet rows = new BufferedDataSet(columns, new int[columns.length]);
			for (int i = 0; i < foundSet.getSize(); i++) {
				IRecordInternal record = foundSet.getRecord(i);
				if (ids.contains(record.getPKHashKey())) {
					Object[] data = record.getRawData().getRawColumnData().clone();
					if (newName != null)
						data[java.util.Arrays.asList(columns).indexOf("name")] = newName;
					rows.addRow(data);
				}
			}
			return rows;
		});
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private boolean locked(int index) {
		return foundSet.getRecord(index).getRawData().lockedByMyself();
	}

	@Test
	void theSelectedRecordIsLocked() {
		foundSet.setSelectedIndex(1);
		assertTrue(fsm.acquireLock(foundSet, -1, "edit"));
		assertTrue(locked(1));
		assertFalse(locked(0));
		assertTrue(fsm.hasLocks("edit"));
		assertFalse(fsm.hasLocks("other"));
		assertTrue(fsm.hasLocks(null));
	}

	@Test
	void allRecordsAreLockedInOneRequest() {
		assertTrue(fsm.acquireLock(foundSet, -2, null));
		assertTrue(locked(0) && locked(1));
		assertEquals(1, asked.size());
		assertEquals(2, asked.get(0).size());
	}

	@Test
	void aLockedRowGetsTheCurrentDataOfTheServer() {
		newName = "changed elsewhere";
		assertTrue(fsm.acquireLock(foundSet, 0, null));
		assertEquals("changed elsewhere", foundSet.getRecord(0).getValue("name"));
	}

	@Test
	void aRecordThatIsLockedAlreadyIsNotAskedAgain() {
		assertTrue(fsm.acquireLock(foundSet, 0, null));
		assertTrue(fsm.acquireLock(foundSet, 0, null), "nothing to lock is a success");
		assertEquals(1, asked.size());
	}

	@Test
	void aRefusedLockIsNotKept() {
		fixture.answerLocksWith(ids -> null);
		assertFalse(fsm.acquireLock(foundSet, 0, null));
		assertFalse(locked(0));
		assertFalse(fsm.hasLocks(null));
	}

	@Test
	void anIndexOutsideTheFoundSetLocksNothing() throws Exception {
		assertFalse(fsm.acquireLock(foundSet, 5, null));
		FoundSet empty = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		empty.clear();
		assertFalse(fsm.acquireLock(empty, -1, null), "no selected record");
		assertFalse(fsm.acquireLock(null, 0, null));
		assertTrue(asked.isEmpty());
	}

	@Test
	void releasingLocksByNameKeepsTheOthers() {
		assertTrue(fsm.acquireLock(foundSet, 0, "first"));
		assertTrue(fsm.acquireLock(foundSet, 1, "second"));
		assertTrue(fsm.releaseAllLocks("first"));
		assertFalse(locked(0));
		assertTrue(locked(1));
		assertTrue(fsm.releaseAllLocks(null));
		assertFalse(fsm.hasLocks(null));
	}

	@Test
	void aLockTheServerDoesNotReleaseStays() {
		assertTrue(fsm.acquireLock(foundSet, 0, null));
		fixture.answerReleaseLocksWith(false);
		assertFalse(fsm.releaseAllLocks(null));
		assertTrue(locked(0));
	}
}
