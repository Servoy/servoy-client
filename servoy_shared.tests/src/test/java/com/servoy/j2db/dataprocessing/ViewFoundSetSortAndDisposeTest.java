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
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * More of a {@link ViewFoundSet}: the sort of its query as a sort string, a
 * sort with a comparison function, the index of a column and of a record by its
 * pk hash, the query it was made from as a copy, and dispose that unregisters
 * it unless a component still listens to it.
 */
@SuppressWarnings("nls")
class ViewFoundSetSortAndDisposeTest {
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
		ds.addRow(new Object[] { Integer.valueOf(3), "axle", Integer.valueOf(1) });
		fsm.insertToDataSource("items", ds, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		// the server of the view datasources, asked for its sort settings
		serverProxies.put("_sv_view", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private ViewFoundSet loaded() throws Exception {
		QBSelect query = (QBSelect) fsm.getQueryFactory().createSelect("mem:items");
		query.result().add("pk").add("name").add("qty");
		ViewFoundSet view = fsm.getViewFoundSet("items_view", query, true);
		view.loadAllRecords();
		return view;
	}

	private static List<Object> names(ViewFoundSet view) {
		List<Object> names = new ArrayList<>();
		for (int i = 0; i < view.getSize(); i++) {
			names.add(view.getRecord(i).getValue("name"));
		}
		return names;
	}

	@Test
	void aColumnAndARecordAreFoundByIndex() throws Exception {
		ViewFoundSet view = loaded();
		assertEquals(0, view.getColumnIndex("pk"));
		assertEquals(2, view.getColumnIndex("qty"));
		assertEquals(-1, view.getColumnIndex("missing"));
		String pkHash = view.getRecord(2).getPKHashKey();
		assertEquals(2, view.getRecordIndex(pkHash, 0));
		assertEquals(2, view.getRecordIndex(pkHash, 10), "a hint beyond the end");
		assertEquals(-1, view.getRecordIndex("nothing", 1));
	}

	@Test
	void theSortIsASortStringOnTheQuery() throws Exception {
		ViewFoundSet view = loaded();
		assertEquals("", view.getSort());
		view.setSort("name desc");
		assertEquals("name desc", view.getSort());
		view.sort(null, true);
		assertEquals("", view.getSort(), "no sort columns: no sort");
	}

	@Test
	void theQueryIsACopy() throws Exception {
		ViewFoundSet view = loaded();
		QBSelect copy = view.getQuery();
		assertNotSame(view.getQuerySelectForReading(), copy.getQuery());
		assertEquals(3, copy.getQuery().getColumns().size());
		copy.where().add(copy.getColumn("qty").gt(Integer.valueOf(2)));
		assertNull(view.getQuerySelectForReading().getCondition("SV:F"), "the view foundset keeps its own query");
	}

	@Test
	void disposeUnregistersUnlessAComponentListens() throws Exception {
		ViewFoundSet view = loaded();
		String dataSource = DataSourceUtils.createViewDataSource("items_view");
		IFoundSetEventListener listener = event -> {
		};
		view.addFoundSetEventListener(listener);
		assertFalse(view.dispose(), "still linked to a component");
		assertEquals(view, fsm.getRegisteredViewFoundSet(dataSource));
		view.removeFoundSetEventListener(listener);
		assertTrue(view.dispose());
		assertNull(fsm.getRegisteredViewFoundSet(dataSource));
		assertEquals(0, view.getSize(), "cleared");
	}
}
