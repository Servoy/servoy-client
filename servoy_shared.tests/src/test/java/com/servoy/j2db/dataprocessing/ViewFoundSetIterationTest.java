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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Iterator;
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
import com.servoy.j2db.util.SafeArrayList;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Going through the records of a view foundset ({@link ViewFoundSet}): the
 * iterator and forEach give every record once, forEach stops at the first value
 * its callback gives, a record is found by its pk and its pk hash, and the next
 * chunk of records is loaded when the last loaded record is reached.
 */
@SuppressWarnings("nls")
class ViewFoundSetIterationTest {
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
		fixture.useRealScriptEngine();
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private QBSelect query() throws Exception {
		QBSelect query = (QBSelect) fsm.getQueryFactory().createSelect("mem:items");
		query.result().add("pk").add("name");
		return query;
	}

	private ViewFoundSet view() throws Exception {
		ViewFoundSet view = fsm.getViewFoundSet("items_view", query(), true);
		view.loadAllRecords();
		return view;
	}

	private static List<Object> names(Iterable<IRecord> records) {
		List<Object> names = new ArrayList<>();
		records.forEach(record -> names.add(record.getValue("name")));
		return names;
	}

	@Test
	void theIteratorGivesEveryRecordOnce() throws Exception {
		ViewFoundSet view = view();
		assertEquals(List.of("bolt", "nut", "axle"), names(view));
		Iterator<IRecord> iterator = view.iterator();
		iterator.next();
		assertThrows(UnsupportedOperationException.class, iterator::remove);
	}

	@Test
	void forEachStopsAtTheFirstValueOfTheCallback() throws Exception {
		ViewFoundSet view = view();
		List<Integer> indexes = new ArrayList<>();
		assertNull(view.forEach((record, index, foundset) -> {
			indexes.add(Integer.valueOf(index));
			return null;
		}));
		assertEquals(List.of(Integer.valueOf(0), Integer.valueOf(1), Integer.valueOf(2)), indexes);
		Object found = view.forEach((record, index, foundset) -> "nut".equals(record.getValue("name")) ? record : null);
		assertSame(view.getRecord(1), found);
	}

	@Test
	void aRecordIsFoundByItsPkAndPkHash() throws Exception {
		ViewFoundSet view = view();
		ViewRecord axle = view.getRecord(2);
		assertSame(axle, view.getRecord(axle.getPK()));
		assertNull(view.getRecord(new Object[] { "unknown" }));
		assertEquals(2, view.getRecordIndex(axle.getPKHashKey(), 0), "the hint is only a start");
		assertEquals(2, view.getRecordIndex(axle.getPKHashKey(), 2));
		assertEquals(-1, view.getRecordIndex("unknown", 1));
	}

	@Test
	void theNextChunkIsLoadedWhenTheLastLoadedRecordIsReached() throws Exception {
		int[] loads = { 0 };
		fixture.answerQueryWith(select -> {
			loads[0]++;
			List<Object[]> rows = new SafeArrayList<>(3);
			rows.add(new Object[] { Integer.valueOf(1), "bolt" });
			rows.add(new Object[] { Integer.valueOf(2), "nut" });
			if (loads[0] > 1)
				rows.add(new Object[] { Integer.valueOf(3), "axle" });
			return BufferedDataSetInternal.createBufferedDataSet(new String[] { "pk", "name" }, null, rows,
					loads[0] == 1);
		});
		ViewFoundSet view = new ViewFoundSet("view:chunked", query().build(), fsm, 2);
		view.loadAllRecords();
		assertEquals(2, view.getSize());
		assertEquals(true, view.hadMoreRows());
		view.getRecord(1);
		assertEquals(2, loads[0], "the last loaded record: the next chunk");
		assertEquals(3, view.getSize());
		assertEquals(false, view.hadMoreRows());
		view.getRecord(2);
		assertEquals(2, loads[0], "no more rows: not asked again");
	}
}
