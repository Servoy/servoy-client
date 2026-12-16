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
import com.servoy.j2db.query.IQuerySelectValue;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.querybuilder.impl.QBSelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The data broadcast of a {@link ViewFoundSet} (enableDatabroadcastFor): a
 * saved change of a selected column of a row updates the view records, a change
 * by another client is read again with a query on the pk, an insert loads the
 * view again and a delete of a row of the main table removes its view record;
 * monitoring columns needs the pk in the query.
 */
@SuppressWarnings("nls")
class ViewFoundSetDatabroadcastTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private BufferedDataSet items;
	private final List<FoundSetEvent> events = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		items = new BufferedDataSet(new String[] { "pk", "name", "qty" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.INTEGER });
		items.addRow(new Object[] { Integer.valueOf(1), "bolt", Integer.valueOf(3) });
		items.addRow(new Object[] { Integer.valueOf(2), "nut", Integer.valueOf(5) });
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

	private QBSelect query(String... columns) throws Exception {
		QBSelect query = (QBSelect) fsm.getQueryFactory().createSelect("mem:items");
		for (String column : columns) {
			query.result().add(column);
		}
		return query;
	}

	private ViewFoundSet view(QBSelect query, int flags) throws Exception {
		ViewFoundSet view = fsm.getViewFoundSet("items_view", query, true);
		view.loadAllRecords();
		view.addFoundSetEventListener(events::add);
		view.enableDatabroadcastFor(query, flags);
		return view;
	}

	private FoundSet items() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		return foundSet;
	}

	@Test
	void aSavedChangeOfAMonitoredColumnUpdatesTheViewRecord() throws Exception {
		ViewFoundSet view = view(query("pk", "name", "qty"), ViewFoundSet.MONITOR_COLUMNS);
		IRecordInternal nut = items().getRecord(1);
		assertTrue(nut.startEditing());
		nut.setValue("name", "big nut");
		assertEquals(ISaveConstants.STOPPED, fsm.getEditRecordList().stopEditing(true));

		assertEquals("big nut", view.getRecord(1).getValue("name"));
		assertEquals("bolt", view.getRecord(0).getValue("name"), "another row is not touched");
	}

	@Test
	void aChangeByAnotherClientIsReadAgainWithAQueryOnThePk() throws Exception {
		ViewFoundSet view = view(query("pk", "name", "qty"), ViewFoundSet.MONITOR_COLUMNS);
		List<String> asked = new ArrayList<>();
		fixture.answerQueryWith(select -> {
			if (select instanceof QuerySelect querySelect && querySelect.getColumns() != null
					&& querySelect.getWhere() != null && !querySelect.getWhere().isEmpty()) {
				asked.add(String.join(",",
						querySelect.getColumns().stream().map(IQuerySelectValue::getColumnName).toList()));
				BufferedDataSet row = new BufferedDataSet(new String[] { "name" }, new int[] { IColumnTypes.TEXT });
				row.addRow(new Object[] { "other nut" });
				return row;
			}
			return null;
		});
		BufferedDataSet pk = new BufferedDataSet(new String[] { "pk" }, new int[] { IColumnTypes.INTEGER });
		pk.addRow(new Object[] { Integer.valueOf(2) });
		fsm.notifyDataChange("mem:items", pk, ISQLActionTypes.UPDATE_ACTION, new Object[] { "name" });

		assertEquals(List.of("name"), asked, "only the changed column is asked");
		assertEquals("other nut", view.getRecord(1).getValue("name"));
	}

	@Test
	void anInsertLoadsTheViewAgain() throws Exception {
		ViewFoundSet view = view(query("pk", "name", "qty"), ViewFoundSet.MONITOR_INSERT);
		items.addRow(new Object[] { Integer.valueOf(3), "washer", Integer.valueOf(7) });
		FoundSet foundSet = items();
		IRecordInternal record = foundSet.getRecord(foundSet.newRecord(0, false));
		record.setValue("pk", Integer.valueOf(3));
		record.setValue("name", "washer");
		assertEquals(ISaveConstants.STOPPED, fsm.getEditRecordList().stopEditing(true));

		assertEquals(3, view.getSize(), "the view is loaded again");
		assertFalse(events.isEmpty());
	}

	@Test
	void aDeleteOfAMainRowRemovesItsViewRecord() throws Exception
	{
		ViewFoundSet view = view(query("pk", "name"), ViewFoundSet.MONITOR_DELETES_FOR_PRIMARY_TABLE);
		items().deleteRecord(0);
		assertEquals(1, view.getSize());
		assertEquals("nut", view.getRecord(0).getValue("name"));
		assertTrue(events.stream().anyMatch(e -> e.getChangeType() == FoundSetEvent.CHANGE_DELETE));
	}

	@Test
	void monitoringColumnsNeedsThePkInTheQuery() throws Exception {
		QBSelect query = query("name", "qty");
		ViewFoundSet view = fsm.getViewFoundSet("items_view", query, true);
		view.loadAllRecords();
		assertThrows(RuntimeException.class, () -> view.enableDatabroadcastFor(query, ViewFoundSet.MONITOR_COLUMNS));
		view.enableDatabroadcastFor(query, 0); // nothing to monitor, nothing happens
	}
}
