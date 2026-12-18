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
 * A change of a row by another client as the row manager handles it
 * ({@link RowManager#changeByOther}): a delete of a row in use is told to the
 * foundset, an update of a row in use reads it again, a row that is no longer
 * in use is forgotten, an insert with all the data of a row that nobody uses is
 * not kept, and an update of a row this client never read is only told to
 * aggregates.
 */
@SuppressWarnings("nls")
class RowManagerChangeByOtherTest {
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
		items.addRow(new Object[] { Integer.valueOf(1), "bolt" });
		items.addRow(new Object[] { Integer.valueOf(2), "nut" });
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

	private static String key(int pk) {
		return RowManager.createPKHashKey(new Object[] { Integer.valueOf(pk) });
	}

	@Test
	void anUpdateOfARowInUseReadsItAgain() throws Exception {
		FoundSet foundSet = items();
		IRecordInternal nut = foundSet.getRecord(1);
		assertEquals("nut", nut.getValue("name"));
		RowManager rowManager = fsm.getRowManager("mem:items");
		fixture.answerQueryWith(select -> {
			BufferedDataSet changed = new BufferedDataSet(new String[] { "pk", "name" },
					new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
			changed.addRow(new Object[] { Integer.valueOf(2), "big nut" });
			return changed;
		});
		assertTrue(rowManager.changeByOther(key(2), ISQLActionTypes.UPDATE_ACTION, new Object[] { "name" }, null));
		assertEquals("big nut", nut.getValue("name"), "the row was read again");
	}

	@Test
	void anUpdateOfARowThatIsGoneIsADelete() throws Exception {
		FoundSet foundSet = items();
		foundSet.getRecord(1).getValue("name");
		RowManager rowManager = fsm.getRowManager("mem:items");
		fixture.answerQueryWith(select -> new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT }));
		assertTrue(rowManager.changeByOther(key(2), ISQLActionTypes.UPDATE_ACTION, new Object[] { "name" }, null));
		assertEquals(1, foundSet.getSize(), "the row was not found any more: it is deleted from the foundset");
	}

	@Test
	void aDeleteOfARowInUseLeavesTheFoundSet() throws Exception {
		FoundSet foundSet = items();
		foundSet.getRecord(0).getValue("name");
		RowManager rowManager = fsm.getRowManager("mem:items");
		assertFalse(rowManager.changeByOther(key(1), ISQLActionTypes.DELETE_ACTION, null, null),
				"a delete is not kept as a change");
		assertEquals(1, foundSet.getSize());
		assertEquals("nut", foundSet.getRecord(0).getValue("name"));
	}

	@Test
	void anInsertWithAllDataOfARowNobodyUsesIsNotKept() throws Exception {
		items();
		RowManager rowManager = fsm.getRowManager("mem:items");
		int before = rowManager.getRowCount();
		assertFalse(rowManager.changeByOther(key(3), ISQLActionTypes.INSERT_ACTION,
				new Object[] { Integer.valueOf(3), "axle" }, null));
		assertEquals(before, rowManager.getRowCount());
		assertFalse(rowManager.changeByOther(key(4), ISQLActionTypes.INSERT_ACTION, new Object[] { Integer.valueOf(4) },
				null), "not all the columns: not made");
	}

	@Test
	void anUpdateOfARowThisClientNeverReadIsNotKept() throws Exception {
		RowManager rowManager = fsm.getRowManager("mem:items");
		assertFalse(rowManager.changeByOther(key(7), ISQLActionTypes.UPDATE_ACTION, new Object[] { "name" }, null));
		assertFalse(rowManager.changeByOther(key(7), ISQLActionTypes.UPDATE_ACTION, null, null));
		assertEquals(0, rowManager.getRowCount());
	}
}
