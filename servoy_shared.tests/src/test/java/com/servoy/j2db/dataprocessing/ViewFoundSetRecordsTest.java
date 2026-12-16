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
import com.servoy.j2db.util.DataSourceUtils;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * A {@link ViewFoundSet} on a query of an in memory datasource: registering it
 * under its view datasource, loading its records, their values and pk, the
 * selection, a changed record that is edited until saved or reloaded, and
 * clearing it.
 */
@SuppressWarnings("nls")
class ViewFoundSetRecordsTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet ds = new BufferedDataSet(new String[] { "pk", "name", "qty" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.INTEGER });
		ds.addRow(new Object[] { Integer.valueOf(1), "bolt", Integer.valueOf(3) });
		ds.addRow(new Object[] { Integer.valueOf(2), "nut", Integer.valueOf(5) });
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

	/**
	 * a query on all columns, in the order of the in memory dataset the fake data
	 * server answers with
	 */
	private QBSelect allColumns() throws Exception {
		QBSelect query = (QBSelect) fsm.getQueryFactory().createSelect("mem:items");
		query.result().add("pk").add("name").add("qty");
		return query;
	}

	private ViewFoundSet loaded() throws Exception {
		ViewFoundSet view = fsm.getViewFoundSet("items_view", allColumns(), true);
		view.loadAllRecords();
		return view;
	}

	@Test
	void aViewFoundSetNeedsColumnsAndIsRegisteredUnderItsViewDatasource() throws Exception {
		assertThrows(RuntimeException.class,
				() -> fsm.getViewFoundSet("empty", (QBSelect) fsm.getQueryFactory().createSelect("mem:items"), true));

		ViewFoundSet view = fsm.getViewFoundSet("items_view", allColumns(), true);
		String dataSource = DataSourceUtils.createViewDataSource("items_view");
		assertEquals(dataSource, view.getDataSource());
		assertSame(view, fsm.getRegisteredViewFoundSet(dataSource));
		assertTrue(fsm.getViewFoundsetDataSourceNames().contains("items_view"));
		assertNull(view.getRelationName());
		assertFalse(view.isInFindMode());
		assertFalse(view.find(), "a view foundset has no find mode");

		assertTrue(fsm.unregisterViewFoundSet(dataSource));
		assertNull(fsm.getRegisteredViewFoundSet(dataSource));
	}

	@Test
	void theRecordsHaveTheValuesOfTheQuery() throws Exception {
		ViewFoundSet view = loaded();
		assertEquals(2, view.getSize());
		assertTrue(view.isInitialized());
		ViewRecord first = (ViewRecord) view.getRecord(0);
		assertEquals("bolt", first.getValue("name"));
		assertEquals(Integer.valueOf(3), first.getValue("qty"));
		assertTrue(first.has("name"));
		assertFalse(first.has("missing"));
		assertSame(view, first.getParentFoundSet());
		assertEquals(view.getDataSource(), first.getDataSource());
		assertTrue(first.existInDataSource());
		assertFalse(first.isNew());
		assertEquals(0, view.getRecordIndex(first));
		assertEquals(1, view.getRecordIndex(view.getRecord(1)));

		List<Object> names = new ArrayList<>();
		view.forEach((record, index, foundset) -> {
			names.add(record.getValue("name"));
			return null;
		});
		assertEquals(List.of("bolt", "nut"), names);
	}

	@Test
	void theSelectionMovesWithinTheRecords() throws Exception {
		ViewFoundSet view = loaded();
		assertEquals(0, view.getSelectedIndex());
		assertTrue(view.setSelectedIndex(1));
		assertSame(view.getRecord(1), view.getSelectedRecord());
		view.setMultiSelect(true);
		assertTrue(view.isMultiSelect());
		assertTrue(view.setSelectedIndexes(new int[] { 0, 1 }));
		assertArrayEquals(new int[] { 0, 1 }, view.getSelectedIndexes());
		assertEquals(2, view.getSelectedRecords().length);
	}

	@Test
	void aChangedRecordIsEditedUntilTheRecordsAreLoadedAgain() throws Exception {
		ViewFoundSet view = loaded();
		ViewRecord first = (ViewRecord) view.getRecord(0);
		first.setValue("name", "changed");
		assertEquals("changed", first.getValue("name"));
		assertEquals("bolt", first.getOldVaue("name"));
		assertTrue(first.isEditing());
		assertArrayEquals(new ViewRecord[] { first }, view.getEditedRecords());

		view.js_loadAllRecords();
		assertEquals(0, view.getEditedRecords().length, "loading all records drops the changes");
		assertEquals("bolt", view.getRecord(0).getValue("name"));
	}

	@Test
	void clearingEmptiesTheFoundSetAndFiresAnEvent() throws Exception {
		ViewFoundSet view = loaded();
		List<FoundSetEvent> events = new ArrayList<>();
		view.addFoundSetEventListener(events::add);
		view.clear();
		assertEquals(0, view.getSize());
		assertFalse(events.isEmpty());
		view.removeFoundSetEventListener(events::add);
	}

	@Test
	void aSavedRecordSendsAnUpdateOnThePkAndHasNoChangesLeft() throws Exception {
		java.util.List<ISQLStatement> sent = new ArrayList<>();
		fixture.answerUpdatesWith(statements -> {
			sent.addAll(java.util.Arrays.asList(statements));
			return statements;
		});
		ViewFoundSet view = loaded();
		ViewRecord first = (ViewRecord) view.getRecord(0);
		first.setValue("name", "saved");

		assertTrue(view.save());
		assertEquals(1, sent.size());
		assertEquals(ISQLActionTypes.UPDATE_ACTION, sent.get(0).getAction());
		assertArrayEquals(new Object[] { Integer.valueOf(1) }, sent.get(0).getPKs().getRow(0),
				"updated on the pk of the record");
		assertArrayEquals(new String[] { "name" }, ((SQLStatement) sent.get(0)).getChangedColumns());
		assertEquals(0, view.getEditedRecords().length);
		assertFalse(first.isEditing());
		assertEquals("saved", first.getValue("name"));
		assertTrue(view.save(), "nothing left to save");
	}

	@Test
	void aRejectedUpdateMakesTheRecordFail() throws Exception {
		ServoyException rejected = new ServoyException(ServoyException.DATA_INTEGRITY_VIOLATION);
		fixture.answerUpdatesWith(statements -> new Object[] { rejected });
		ViewFoundSet view = loaded();
		ViewRecord first = (ViewRecord) view.getRecord(0);
		first.setValue("name", "rejected");
		assertFalse(view.save(first));
		assertSame(rejected, first.getException());
	}

	@Test
	void aRecordOfAnotherFoundSetIsNotSaved() throws Exception {
		ViewFoundSet view = loaded();
		ViewFoundSet other = fsm.getViewFoundSet("other_view", allColumns(), false);
		other.loadAllRecords();
		ViewRecord foreign = (ViewRecord) other.getRecord(0);
		foreign.setValue("name", "foreign");
		assertFalse(view.save(foreign));
		assertTrue(foreign.isEditing());
	}

	@Test
	void aChangeOnATableWithoutItsPkInTheQueryCannotBeSaved() throws Exception {
		QBSelect withoutPk = (QBSelect) fsm.getQueryFactory().createSelect("mem:items");
		withoutPk.result().add("name").add("qty");
		ViewFoundSet view = fsm.getViewFoundSet("no_pk_view", withoutPk, true);
		view.loadAllRecords();
		ViewRecord first = (ViewRecord) view.getRecord(0);
		first.setValue("name", "lost");

		assertThrows(RuntimeException.class, view::save, "the pk of the table is needed for the update");
		assertTrue(first.getException() instanceof RuntimeException);
	}
}
