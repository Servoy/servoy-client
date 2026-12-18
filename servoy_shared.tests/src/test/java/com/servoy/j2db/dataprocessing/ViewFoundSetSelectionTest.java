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
import static org.junit.jupiter.api.Assertions.assertNotSame;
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
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.querybuilder.impl.QBSelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The selection, multi select and the operations a view foundset does not
 * support ({@link ViewFoundSet}): records are selected one or many at a time,
 * multi select is pinned by the form that needs it most, a view cannot make,
 * delete, find or duplicate records, a copy has the same query, its records are
 * found by index or pk, and the data providers are the columns of the query.
 */
@SuppressWarnings("nls")
class ViewFoundSetSelectionTest {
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
		items.addRow(new Object[] { Integer.valueOf(3), "axle" });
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

	private ViewFoundSet view() throws Exception {
		QBSelect query = (QBSelect) fsm.getQueryFactory().createSelect("mem:items");
		query.result().add("pk").add("name");
		ViewFoundSet view = fsm.getViewFoundSet("items_view", query, true);
		view.loadAllRecords();
		return view;
	}

	@Test
	void oneRecordIsSelectedUnlessMultiSelectIsOn() throws Exception {
		ViewFoundSet view = view();
		List<String> events = new ArrayList<>();
		view.addSelectionChangeListener((oldRecords, newRecords) -> events.add("selection"));
		assertTrue(view.setSelectedIndex(1));
		assertEquals(1, view.getSelectedIndex());
		assertEquals("nut", view.getSelectedRecord().getValue("name"));
		assertTrue(view.setSelectedIndex(9),
				"an index outside the records is kept by the selection model, not refused");
		assertTrue(view.setSelectedIndex(1));
		assertFalse(view.isMultiSelect());

		view.setMultiSelect(true);
		assertTrue(view.isMultiSelect());
		assertTrue(view.setSelectedIndexes(new int[] { 0, 2 }));
		assertArrayEquals(new int[] { 0, 2 }, view.getSelectedIndexes());
		assertEquals(2, view.getSelectedRecords().length);
		assertFalse(events.isEmpty());
	}

	@Test
	void multiSelectIsPinnedByTheFormThatNeedsItMost() throws Exception {
		ViewFoundSet view = view();
		view.pinMultiSelectIfNeeded(true, "list", 2);
		assertTrue(view.isMultiSelect());
		view.setMultiSelect(false);
		assertTrue(view.isMultiSelect(), "pinned: a script cannot change it");
		view.pinMultiSelectIfNeeded(false, "detail", 5);
		assertTrue(view.isMultiSelect(), "a weaker pin does not take over");
		view.pinMultiSelectIfNeeded(false, "main", 1);
		assertFalse(view.isMultiSelect(), "a stronger pin decides");
		view.unpinMultiSelectIfNeeded("main");
		view.unpinMultiSelectIfNeeded("list");
		view.setMultiSelect(true);
		assertTrue(view.isMultiSelect(), "no pin left: a script decides again");
	}

	@Test
	void aViewDoesNotMakeDeleteFindOrDuplicateRecords() throws Exception {
		ViewFoundSet view = view();
		assertThrows(UnsupportedOperationException.class, () -> view.newRecord(0, true));
		assertThrows(UnsupportedOperationException.class, () -> view.duplicateRecord(0, 1));
		assertThrows(UnsupportedOperationException.class, () -> view.deleteRecord(0));
		assertThrows(UnsupportedOperationException.class, view::deleteAllRecords);
		assertFalse(view.find());
		assertFalse(view.isInFindMode());
		assertEquals(0, view.search());
		assertTrue(view.isRecordEditable(0), "a view record is always editable");
	}

	@Test
	void aCopyHasTheSameQueryAndRecords() throws Exception {
		ViewFoundSet view = view();
		ViewFoundSet copy = (ViewFoundSet) view.copy(false);
		assertNotSame(view, copy);
		assertEquals(3, copy.getSize());
		assertEquals(view.getDataSource(), copy.getDataSource());
		ViewFoundSet duplicate = view.duplicateFoundSet();
		assertEquals(3, duplicate.getSize());
	}

	@Test
	void recordsAreFoundByIndexOrPk() throws Exception {
		ViewFoundSet view = view();
		ViewRecord axle = view.js_getRecord(3);
		assertEquals("axle", axle.getValue("name"), "the script index is one based");
		assertNull(view.js_getRecord(99));
		assertSame(axle, view.getRecord(2));
		assertEquals(2, view.getRecordIndex(axle));
		IRecordInternal[] some = view.getRecords(1, 2);
		assertEquals(2, some.length);
		assertEquals("nut", some[0].getValue("name"));
		assertTrue(view.hasRecords());
		assertFalse(view.hadMoreRows());
	}

	@Test
	void theDataProvidersAreTheColumnsOfTheQuery() throws Exception {
		ViewFoundSet view = view();
		assertTrue(view.getColumnIndex("name") >= 0);
		assertEquals(-1, view.getColumnIndex("missing"));
		assertNull(view.getDataProviderNames(0), "not supported on a view");
		assertFalse(view.containsAggregate("name"));
		assertFalse(view.containsCalculation("name"));
		assertFalse(view.isValidRelation("anything"));
		assertTrue(view.toString().startsWith("ViewFoundset[size:3"), view.toString());
		assertEquals(3, view.getRowCount());
		assertNull(view.getValueAt(0, view.getColumnIndex("name")),
				"the table model values come from the cell adapters");
		assertTrue(view.isCellEditable(0, 0));
	}
}
