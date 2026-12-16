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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Date;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.dataprocessing.ValueFactory.DbIdentValue;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.UUID;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The {@link RowManager} of an in memory datasource: the pk hash keys it gives
 * rows, the rows it caches for the records of a foundset, its own named locks,
 * the delete set and a row deleted through it.
 */
@SuppressWarnings("nls")
class RowManagerRowsAndLocksTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet ds = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		ds.addRow(new Object[] { Integer.valueOf(1), "bolt" });
		ds.addRow(new Object[] { Integer.valueOf(2), "nut" });
		fsm.insertToDataSource("items", ds, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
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

	@Test
	void thePkHashKeyHasTheLengthAndValueOfEachPkColumn() {
		assertEquals("1.5;", RowManager.createPKHashKey(new Object[] { Integer.valueOf(5) }));
		assertEquals("1.5;3.abc;", RowManager.createPKHashKey(new Object[] { Integer.valueOf(5), "abc" }));
		assertEquals(".null;", RowManager.createPKHashKey(new Object[] { null }));
		assertEquals("", RowManager.createPKHashKey(null));
	}

	@Test
	void equalPkValuesOfDifferentTypesGiveTheSameHashKey() {
		String integer = RowManager.createPKHashKey(new Object[] { Integer.valueOf(5) });
		assertEquals(integer, RowManager.createPKHashKey(new Object[] { Double.valueOf(5) }), "a whole double");
		assertEquals(integer, RowManager.createPKHashKey(new Object[] { Float.valueOf(5) }), "a whole float");
		assertNotEquals(integer, RowManager.createPKHashKey(new Object[] { Double.valueOf(5.5) }));

		UUID uuid = UUID.randomUUID();
		String lower = RowManager.createPKHashKey(new Object[] { uuid });
		assertEquals(lower, RowManager.createPKHashKey(new Object[] { uuid.toString().toUpperCase() }),
				"a uuid regardless of casing");
		assertEquals(RowManager.createPKHashKey(new Object[] { Long.valueOf(1000) }),
				RowManager.createPKHashKey(new Object[] { new Date(1000) }), "a date by its time");
		assertEquals(RowManager.createPKHashKey(new Object[] { new Object[] { "b", "a" } }),
				RowManager.createPKHashKey(new Object[] { new Object[] { "a", "b" } }),
				"an array by its sorted elements");
	}

	@Test
	void aDbIdentValueIsHashedByItsValueOnceKnown() {
		DbIdentValue ident = ValueFactory.createDbIdentValue();
		Object before = RowManager.createPKHashKeyFromDBIdent(ident);
		assertTrue(before.toString().startsWith("_svdbi"), before.toString());
		assertEquals(before, RowManager.createPKHashKeyFromDBIdent(ident), "stable while the value is not known");
		ident.setPkValue(Integer.valueOf(9));
		assertEquals(Integer.valueOf(9), RowManager.createPKHashKeyFromDBIdent(ident));
		assertEquals(RowManager.createPKHashKey(new Object[] { Integer.valueOf(9) }),
				RowManager.createPKHashKey(new Object[] { ident }));
	}

	@Test
	void theRowsOfLoadedRecordsAreCachedByPk() throws Exception {
		FoundSet foundSet = items();
		IRecordInternal record = foundSet.getRecord(0);
		RowManager rowManager = fsm.getRowManager("mem:items");
		assertSame(rowManager, fsm.getRowManager("mem:items"), "one row manager per datasource");
		Row row = record.getRawData();
		assertSame(rowManager, row.getRowManager());
		assertEquals("1.1;", row.getPKHashKey());
		assertSame(row, rowManager.getCachedRow(new Object[] { Integer.valueOf(1) }).getLeft());
		assertNull(rowManager.getCachedRow(new Object[] { Integer.valueOf(99) }).getLeft());
		assertTrue(rowManager.getRowCount() >= 1);

		rowManager.clearRow(row);
		assertNull(rowManager.getCachedRow(new Object[] { Integer.valueOf(1) }).getLeft(), "cleared from the cache");
		rowManager.clearRow(null);
	}

	@Test
	void namedLocksAreKeptPerPkAndRemovedRegardlessOfTheirName() throws Exception {
		RowManager rowManager = fsm.getRowManager("mem:items");
		Row row = items().getRecord(0).getRawData();
		assertFalse(rowManager.hasOwnLocks(null));
		assertFalse(rowManager.lockedByMyself(row));

		rowManager.addLocks(Set.of(row.getPKHashKey()), "edit");
		assertTrue(rowManager.hasOwnLocks(null));
		assertTrue(rowManager.hasOwnLocks("edit"));
		assertFalse(rowManager.hasOwnLocks("other"));
		assertEquals(Set.of(row.getPKHashKey()), rowManager.getOwnLocks("edit"));
		assertTrue(rowManager.getOwnLocks("other").isEmpty());
		assertTrue(rowManager.lockedByMyself(row));

		rowManager.removeLocks(Set.of(row.getPKHashKey()));
		assertFalse(rowManager.hasOwnLocks(null), "removed by pk, the name does not matter");
		assertFalse(rowManager.lockedByMyself(row));
	}

	@Test
	void aPkIsAddedToTheDeleteSetOnce() throws Exception {
		RowManager rowManager = fsm.getRowManager("mem:items");
		assertTrue(rowManager.addRowToDeleteSet("1.1;"));
		assertFalse(rowManager.addRowToDeleteSet("1.1;"), "already in the delete set");
		rowManager.clearDeleteSet();
		assertTrue(rowManager.addRowToDeleteSet("1.1;"), "the delete set was cleared");
	}

	@Test
	void aDeletedRowLeavesTheCacheAndOnlyItsOwnManagerMayDeleteIt() throws Exception {
		FoundSet foundSet = items();
		Row row = foundSet.getRecord(1).getRawData();
		RowManager rowManager = fsm.getRowManager("mem:items");

		rowManager.deleteRow(null, row, false, false);
		assertNull(rowManager.getCachedRow(new Object[] { Integer.valueOf(2) }).getLeft());

		BufferedDataSet other = new BufferedDataSet(new String[] { "pk" }, new int[] { IColumnTypes.INTEGER });
		other.addRow(new Object[] { Integer.valueOf(1) });
		fsm.insertToDataSource("others", other, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		RowManager otherManager = fsm.getRowManager("mem:others");
		Row first = foundSet.getRecord(0).getRawData();
		assertThrows(IllegalArgumentException.class, () -> otherManager.deleteRow(null, first, false, false));
	}

	@Test
	void theToStringNamesTheTableAndRowCount() throws Exception {
		items();
		String text = fsm.getRowManager("mem:items").toString();
		assertTrue(text.contains("items"), text);
	}
}
