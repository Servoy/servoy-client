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
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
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
 * A {@link FoundSet} on an in memory datasource: its records and selection,
 * new, duplicated, deleted and omitted records, sorting with a comparator, the
 * sort string, a copy, clearing it and the foundset events it fires.
 */
@SuppressWarnings("nls")
class FoundSetRecordsTest {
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
		ds.addRow(new Object[] { Integer.valueOf(1), "b" });
		ds.addRow(new Object[] { Integer.valueOf(2), "c" });
		ds.addRow(new Object[] { Integer.valueOf(3), "a" });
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

	private static List<Object> names(FoundSet foundSet) {
		List<Object> names = new ArrayList<>();
		for (int i = 0; i < foundSet.getSize(); i++) {
			names.add(foundSet.getRecord(i).getValue("name"));
		}
		return names;
	}

	@Test
	void theRecordsOfTheDatasourceAreLoaded() throws Exception {
		FoundSet foundSet = items();
		assertEquals(3, foundSet.getSize());
		assertEquals(List.of("b", "c", "a"), names(foundSet));
		assertEquals("mem:items", foundSet.getDataSource());
		assertEquals("mem:items", foundSet.js_getDataSource());
		assertNull(foundSet.getRelationName());
		assertTrue(foundSet.isInitialized());
		assertFalse(foundSet.isInFindMode());
		IRecordInternal second = foundSet.getRecord(1);
		assertSame(second, foundSet.getRecord(new Object[] { Integer.valueOf(2) }));
		assertEquals(1, foundSet.getRecordIndex(second));
		assertNull(foundSet.getRecord(7), "out of range");
		assertEquals(2, foundSet.getRecords(1, 5).length, "only the records that exist");
		assertTrue(
				java.util.Arrays.asList(foundSet.getDataProviderNames(com.servoy.j2db.persistence.IRepository.COLUMNS))
						.containsAll(List.of("pk", "name")));
	}

	@Test
	void theSelectionMovesWithinTheRecords() throws Exception {
		FoundSet foundSet = items();
		assertEquals(0, foundSet.getSelectedIndex());
		assertTrue(foundSet.setSelectedIndex(2));
		assertEquals(2, foundSet.getSelectedIndex());
		assertSame(foundSet.getRecord(2), foundSet.getSelectedRecord());
		assertFalse(foundSet.isMultiSelect());
		foundSet.setMultiSelect(true);
		assertTrue(foundSet.isMultiSelect());
		assertTrue(foundSet.setSelectedIndexes(new int[] { 0, 2 }));
		assertArrayEquals(new int[] { 0, 2 }, foundSet.getSelectedIndexes());
		assertEquals(2, foundSet.getSelectedRecords().length);
	}

	@Test
	void aNewRecordIsAddedOnTopOrAtTheEnd() throws Exception {
		FoundSet foundSet = items();
		assertEquals(0, foundSet.newRecord(true));
		assertEquals(4, foundSet.getSize());
		IRecordInternal top = foundSet.getRecord(0);
		assertFalse(top.existInDataSource());
		assertTrue(top.isEditing());
		assertEquals(0, foundSet.getSelectedIndex(), "the new record is selected");

		int last = foundSet.newRecord(false, false);
		assertEquals(4, last);
		assertEquals(0, foundSet.getSelectedIndex(), "the selection did not change");
		assertEquals(5, foundSet.getSize());
	}

	@Test
	void aDuplicatedRecordCopiesTheValues() throws Exception {
		FoundSet foundSet = items();
		int index = foundSet.duplicateRecord(1, true);
		assertEquals(0, index);
		assertEquals("c", foundSet.getRecord(0).getValue("name"));
		assertFalse(foundSet.getRecord(0).existInDataSource());
		assertEquals(4, foundSet.getSize());
	}

	@Test
	void omittedRecordsAreRemovedFromTheFoundSet() throws Exception {
		FoundSet foundSet = items();
		assertTrue(foundSet.omitState(new int[] { 0 }));
		assertEquals(List.of("c", "a"), names(foundSet));
		assertEquals(1, foundSet.getOmittedPKs().js_getMaxRowIndex());
		assertTrue(foundSet.js_omitRecord(Integer.valueOf(1)), "js indexes start at 1");
		assertEquals(List.of("a"), names(foundSet));
	}

	@Test
	void aComparatorSortsTheRecordsInMemory() throws Exception {
		FoundSet foundSet = items();
		foundSet.sort((Object[] a, Object[] b) -> ((Integer) b[0]).compareTo((Integer) a[0]));
		assertEquals(List.of("a", "c", "b"), names(foundSet), "sorted on the pk, descending");
	}

	@Test
	void theSortStringIsKeptAsSortColumns() throws Exception {
		FoundSet foundSet = items();
		foundSet.setSort("name desc");
		assertEquals("name desc", foundSet.getSort());
		assertEquals(1, foundSet.getSortColumns().size());
		assertEquals("name", foundSet.getSortColumns().get(0).getDataProviderID());
		assertEquals(SortColumn.DESCENDING, foundSet.getSortColumns().get(0).getSortOrder());
	}

	@Test
	void aRecordIsDeleted() throws Exception {
		FoundSet foundSet = items();
		foundSet.deleteRecord(0);
		assertEquals(List.of("c", "a"), names(foundSet));
		assertTrue(foundSet.js_deleteRecord(Integer.valueOf(2)));
		assertEquals(List.of("c"), names(foundSet));
	}

	@Test
	void aCopyHasTheSameRecordsAndClearingEmptiesIt() throws Exception {
		FoundSet foundSet = items();
		IFoundSetInternal copy = foundSet.copy(false);
		assertNotSame(foundSet, copy);
		assertEquals(3, copy.getSize());
		assertEquals("b", copy.getRecord(0).getValue("name"));

		List<FoundSetEvent> events = new ArrayList<>();
		foundSet.addFoundSetEventListener(events::add);
		foundSet.js_clear();
		assertEquals(0, foundSet.getSize());
		assertTrue(foundSet.js_isCleared());
		assertEquals(1, events.size(), "clearing fires a foundset event");
		assertEquals(FoundSetEvent.CHANGE_DELETE, events.get(0).getChangeType());
		assertEquals(0, events.get(0).getFirstRow());
		assertEquals(2, events.get(0).getLastRow());
		assertEquals(3, copy.getSize(), "the copy keeps its records");
	}

	@Test
	void aJsRecordIsFoundByItsPkAndIndex() throws Exception {
		FoundSet foundSet = items();
		IJSBaseSQLRecord record = foundSet.js_getRecordByPk(Integer.valueOf(3));
		assertSame(foundSet.getRecord(2), record);
		assertEquals(3, foundSet.jsFunction_getRecordIndex((com.servoy.base.scripting.api.IJSRecord) record),
				"js indexes start at 1");
		assertSame(foundSet.getRecord(0), foundSet.js_getRecord(1));
		assertEquals(3, foundSet.js_getMaxRecordIndex());
	}

	@Test
	void anExternalPkListLoadsOnlyThoseRecords() throws Exception {
		FoundSet foundSet = items();
		BufferedDataSet pks = new BufferedDataSet(new String[] { "pk" }, new int[] { IColumnTypes.INTEGER });
		pks.addRow(new Object[] { Integer.valueOf(3) });
		pks.addRow(new Object[] { Integer.valueOf(1) });
		assertTrue(foundSet.loadExternalPKList(pks));
		assertEquals(2, foundSet.getSize());
		assertEquals(List.of("a", "b"), names(foundSet), "in the order of the pk list");
		assertTrue(foundSet.js_loadAllRecords());
		assertEquals(3, foundSet.getSize());
	}

	@Test
	void aFilterParamIsKeptByNameUntilRemoved() throws Exception {
		FoundSet foundSet = items();
		assertTrue(foundSet.addFilterParam("onlyA", "name", "=", "a"));
		Object[][] params = foundSet.getFoundSetFilterParams("onlyA");
		assertEquals(1, params.length);
		assertTrue(java.util.Arrays.asList(params[0]).containsAll(List.of("name", "=", "a")),
				java.util.Arrays.toString(params[0]));
		assertEquals(0, foundSet.getFoundSetFilterParams("other").length);
		assertTrue(foundSet.removeFilterParam("onlyA"));
		assertFalse(foundSet.removeFilterParam("onlyA"), "already removed");
		assertEquals(0, foundSet.getFoundSetFilterParams(null).length);
		assertFalse(foundSet.addFilterParam("bad", "missing", "=", "a"), "an unknown column");
	}

	@Test
	void findModeGivesOneFindStateUntilCancelled() throws Exception {
		FoundSet foundSet = items();
		assertTrue(foundSet.find());
		assertTrue(foundSet.isInFindMode());
		assertEquals(1, foundSet.getSize());
		assertInstanceOf(FindState.class, foundSet.getRecord(0));
		assertFalse(foundSet.js_hasConditions(), "conditions only exist after a search");
		foundSet.getRecord(0).setValue("name", "a");
		assertEquals("a", foundSet.getRecord(0).getValue("name"), "the find state keeps the condition");
		assertTrue(foundSet.cancelFind());
		assertFalse(foundSet.isInFindMode());
		assertEquals(3, foundSet.getSize(), "the records from before the find");
	}

	@Test
	void aDisposedFoundSetIsNoLongerUsable() throws Exception {
		FoundSet foundSet = items();
		assertFalse(foundSet.isDisposed());
		assertTrue(foundSet.dispose());
		assertTrue(foundSet.isDisposed());
	}
}
