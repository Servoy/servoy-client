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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.querybuilder.impl.QBSelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The ways a {@link FoundSet} loads its records: all records, a pk dataset, a
 * single pk, another foundset, a query builder or the legacy argument array;
 * selecting a record by pk, omitting and loading the omitted records,
 * inverting, foundset filters and the query of the foundset.
 */
@SuppressWarnings("nls")
class FoundSetLoadingTest {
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
		ds.addRow(new Object[] { Integer.valueOf(1), "a" });
		ds.addRow(new Object[] { Integer.valueOf(2), "b" });
		ds.addRow(new Object[] { Integer.valueOf(3), "c" });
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
	void aNewFoundSetIsNotInitializedUntilItLoadsRecords() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		assertFalse(foundSet.isInitialized() && foundSet.getSize() > 0);
		assertTrue(foundSet.js_loadAllRecords());
		assertTrue(foundSet.isInitialized());
		assertEquals(3, foundSet.getSize());
	}

	@Test
	void loadingAPkDatasetShowsTheRecordsOfThoseKeysInThatOrder() throws Exception {
		FoundSet foundSet = items();
		BufferedDataSet pks = new BufferedDataSet(new String[] { "pk" }, new int[] { IColumnTypes.INTEGER });
		pks.addRow(new Object[] { Integer.valueOf(3) });
		pks.addRow(new Object[] { Integer.valueOf(1) });
		assertTrue(foundSet.js_loadRecords(pks));
		assertEquals(List.of("c", "a"), names(foundSet));
		assertTrue(foundSet.js_loadRecords(pks, Boolean.TRUE), "the deprecated variant with an ignored argument");
		assertEquals(2, foundSet.getSize());
	}

	@Test
	void aSinglePkLoadsOneRecord() throws Exception {
		FoundSet foundSet = items();
		assertTrue(foundSet.js_loadRecords(Integer.valueOf(2)));
		assertEquals(List.of("b"), names(foundSet));
		assertTrue(foundSet.js_loadRecords(Integer.valueOf(3), Boolean.TRUE));
		assertEquals(List.of("c"), names(foundSet));
	}

	@Test
	void loadingFromAnotherFoundSetCopiesItsRecords() throws Exception {
		FoundSet source = items();
		source.omitState(new int[] { 0 });
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		assertTrue(foundSet.js_loadRecords(source));
		assertEquals(List.of("b", "c"), names(foundSet));
		assertTrue(foundSet.js_loadRecords(source, Boolean.TRUE));
	}

	@Test
	void theLegacyArgumentArrayDispatchesOnTheTypeOfItsOnlyArgument() throws Exception {
		FoundSet foundSet = items();
		assertTrue(foundSet.js_loadRecords(new Object[] { Integer.valueOf(1) }));
		assertEquals(List.of("a"), names(foundSet));
		assertTrue(foundSet.js_loadRecords(new Object[] { null }), "null loads all records");
		assertEquals(3, foundSet.getSize());
		assertThrows(IllegalArgumentException.class,
				() -> foundSet.js_loadRecords(new Object[] { Integer.valueOf(1), Integer.valueOf(2) }));
		assertThrows(IllegalArgumentException.class, () -> foundSet.js_loadRecords((Object[]) null));
		assertThrows(IllegalArgumentException.class, () -> foundSet.js_loadRecords(new Object[] { new Object() }));
	}

	@Test
	void loadingRecordsWhileInFindModeLeavesFindMode() throws Exception {
		FoundSet foundSet = items();
		assertTrue(foundSet.find());
		assertTrue(foundSet.js_loadAllRecords());
		assertFalse(foundSet.isInFindMode());
		assertEquals(3, foundSet.getSize());

		assertTrue(foundSet.find());
		assertTrue(foundSet.js_loadRecords(), "without arguments in find mode the find is cancelled");
		assertFalse(foundSet.isInFindMode());
	}

	@Test
	void aSelectedRecordIsFoundByItsPk() throws Exception {
		FoundSet foundSet = items();
		assertTrue(foundSet.js_selectRecord(new Object[] { Integer.valueOf(3) }));
		assertEquals(2, foundSet.getSelectedIndex());
		assertFalse(foundSet.js_selectRecord(new Object[] { Integer.valueOf(99) }));
		assertFalse(foundSet.js_selectRecord(new Object[0]));
		assertEquals(2, foundSet.getSelectedIndex(), "an unknown pk leaves the selection");
		assertEquals(1, foundSet.getRecordIndex(foundSet.getRecord(1).getPKHashKey(), 0));
	}

	@Test
	void selectingARecordInMultiSelectTogglesIt() throws Exception {
		FoundSet foundSet = items();
		foundSet.setMultiSelect(true);
		assertTrue(foundSet.js_selectRecord(new Object[] { Integer.valueOf(2) }));
		assertTrue(foundSet.js_selectRecord(new Object[] { Integer.valueOf(3) }));
		assertEquals(3, foundSet.getSelectedIndexes().length, "the first record was already selected");
		assertTrue(foundSet.js_selectRecord(new Object[] { Integer.valueOf(3) }));
		assertEquals(2, foundSet.getSelectedIndexes().length, "toggled off again");
	}

	@Test
	void omittedRecordsCanBeLoadedAsTheFoundSet() throws Exception {
		FoundSet foundSet = items();
		assertTrue(foundSet.js_omitRecord(Integer.valueOf(1)));
		assertEquals(List.of("b", "c"), names(foundSet));
		JSDataSet omitted = foundSet.getOmittedPKs();
		assertEquals(1, omitted.js_getMaxRowIndex());
		assertEquals(Integer.valueOf(1), omitted.js_getValue(1, 1));
		assertEquals("pk", omitted.js_getColumnName(1));

		assertTrue(foundSet.js_loadOmittedRecords());
		assertEquals(List.of("a"), names(foundSet));
	}

	@Test
	void foundSetFiltersAreKeptByNameAndRemoved() throws Exception {
		FoundSet foundSet = items();
		assertTrue(foundSet.js_addFoundSetFilterParam("name", "=", "a", "onlyA"));
		Object[][] params = foundSet.js_getFoundSetFilterParams("onlyA");
		assertEquals(1, params.length);
		assertEquals("name", params[0][1]);
		assertEquals("onlyA", params[0][4]);
		assertEquals(1, foundSet.js_getFoundSetFilterParams().length);
		assertEquals(0, foundSet.js_getFoundSetFilterParams("other").length);
		assertFalse(foundSet.js_addFoundSetFilterParam("missing", "=", "a", "bad"), "an unknown column");

		assertTrue(foundSet.js_removeFoundSetFilterParam("onlyA"));
		assertEquals(0, foundSet.js_getFoundSetFilterParams().length);
		assertFalse(foundSet.js_removeFoundSetFilterParam("onlyA"));
		assertNotNull(foundSet.js_createTableFilterParam("name", "=", "a"));
	}

	@Test
	void theQueryOfAFoundSetCanBeLoadedAgainAndAQueryOfAnotherTableIsRefused() throws Exception {
		FoundSet foundSet = items();
		QBSelect query = foundSet.getQuery();
		assertEquals("mem:items", query.getDataSource());
		assertTrue(foundSet.js_loadRecords(query));
		assertEquals(3, foundSet.getSize());
		QuerySelect clone = foundSet.getQuerySelectForReading();
		assertNotNull(clone);
		assertSame(foundSet.getQuerySelectForReading().getTable(), foundSet.getCreationSqlSelect().getTable(),
				"one table object for both queries");

		BufferedDataSet other = new BufferedDataSet(new String[] { "pk" }, new int[] { IColumnTypes.INTEGER });
		other.addRow(new Object[] { Integer.valueOf(1) });
		fsm.insertToDataSource("others", other, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		QBSelect otherQuery = (QBSelect) fsm.getQueryFactory().createSelect("mem:others");
		assertThrows(RepositoryException.class, () -> foundSet.loadByQuery(otherQuery));
	}

	@Test
	void aFoundSetWithoutTableCannotLoadRecords() throws Exception {
		FoundSet noTable = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet((String) null, null, null));
		assertThrows(IllegalStateException.class, () -> noTable.js_loadRecords(Integer.valueOf(1)));
		assertNull(noTable.getTable());
	}
}
