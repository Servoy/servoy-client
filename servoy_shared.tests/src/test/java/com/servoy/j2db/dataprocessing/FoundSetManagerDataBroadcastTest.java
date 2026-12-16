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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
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
 * What a client does when another client changed data
 * ({@link FoundSetManager#notifyDataChange}): a deleted row leaves the
 * foundsets that show it, an inserted row with all its column data shows up in
 * a foundset that shows all records, an updated row that the client shows is
 * read again, and a change of a datasource the client never used is ignored.
 */
@SuppressWarnings("nls")
class FoundSetManagerDataBroadcastTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private BufferedDataSet items;
	private FoundSet foundSet;
	private final List<FoundSetEvent> events = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		items = new BufferedDataSet(new String[] { "pk", "name" },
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
		assertEquals(2, foundSet.getSize());
		assertEquals("bolt", foundSet.getRecord(0).getValue("name"), "the records are loaded and cached");
		foundSet.addFoundSetEventListener(events::add);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private static IDataSet pks(int... pks) {
		BufferedDataSet set = new BufferedDataSet(new String[] { "pk" }, new int[] { IColumnTypes.INTEGER });
		for (int pk : pks) {
			set.addRow(new Object[] { Integer.valueOf(pk) });
		}
		return set;
	}

	/** the column data of a row in the order of the columns of the sql sheet */
	private Object[] columnData(int pk, String name) throws Exception {
		String[] columns = fsm.getRowManager("mem:items").getSQLSheet().getColumnNames();
		Object[] data = new Object[columns.length];
		data[Arrays.asList(columns).indexOf("pk")] = Integer.valueOf(pk);
		data[Arrays.asList(columns).indexOf("name")] = name;
		return data;
	}

	@Test
	void aRowDeletedByAnotherClientLeavesTheFoundSet() throws Exception {
		fsm.notifyDataChange("mem:items", pks(1), ISQLActionTypes.DELETE_ACTION, null);
		assertEquals(1, foundSet.getSize());
		assertEquals("nut", foundSet.getRecord(0).getValue("name"));
		assertTrue(events.stream().anyMatch(e -> e.getChangeType() == FoundSetEvent.CHANGE_DELETE),
				"the foundset tells it lost a record");
	}

	@Test
	void aRowInsertedByAnotherClientShowsUpInAFoundSetOfAllRecords() throws Exception {
		items.addRow(new Object[] { Integer.valueOf(3), "washer" }); // the other client stored it in the database
		fsm.notifyDataChange("mem:items", pks(3), ISQLActionTypes.INSERT_ACTION, columnData(3, "washer"));
		assertEquals(3, foundSet.getSize());
		boolean found = false;
		for (int i = 0; i < foundSet.getSize(); i++) {
			found |= "washer".equals(foundSet.getRecord(i).getValue("name"));
		}
		assertTrue(found, "the new row is a record of the foundset");
	}

	@Test
	void aRowInsertedByAnotherClientWithoutAllDataIsNotAdded() throws Exception {
		fsm.notifyDataChange("mem:items", pks(3), ISQLActionTypes.INSERT_ACTION, new Object[] { Integer.valueOf(3) });
		assertEquals(2, foundSet.getSize());
	}

	@Test
	void aShownRowUpdatedByAnotherClientIsReadAgain() throws Exception {
		items.setRow(0, new Object[] { Integer.valueOf(1), "big bolt" });
		fsm.notifyDataChange("mem:items", pks(1), ISQLActionTypes.UPDATE_ACTION, new Object[] { "name" });
		assertEquals("big bolt", foundSet.getRecord(0).getValue("name"));
		assertEquals(2, foundSet.getSize());
	}

	@Test
	void aChangeOfADataSourceThatWasNeverUsedIsIgnored() throws Exception {
		fsm.notifyDataChange("mem:unknown", pks(1), ISQLActionTypes.DELETE_ACTION, null);
		assertEquals(2, foundSet.getSize());
		assertTrue(events.isEmpty());
	}
}
