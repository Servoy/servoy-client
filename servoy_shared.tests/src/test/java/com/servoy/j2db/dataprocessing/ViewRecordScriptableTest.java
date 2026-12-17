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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.querybuilder.impl.QBSelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * A {@link ViewRecord} as scripts see it: its columns, foundset and exception,
 * a value a script puts in is a change that is listed with the old and new
 * value and can be reverted, and the names and markers of the record.
 */
@SuppressWarnings("nls")
class ViewRecordScriptableTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private ViewFoundSet view;
	private ViewRecord record;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		FoundSetManager fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		items.addRow(new Object[] { Integer.valueOf(1), "bolt" });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		QBSelect query = (QBSelect) fsm.getQueryFactory().createSelect("mem:items");
		query.result().add("pk").add("name");
		view = fsm.getViewFoundSet("items_view", query, true);
		view.loadAllRecords();
		record = assertInstanceOf(ViewRecord.class, view.getRecord(0));
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void aRecordGivesItsColumnsFoundsetAndException() {
		assertEquals("bolt", record.getValue("name"));
		assertSame(view, record.getValue("foundset"));
		assertTrue(record.has("foundset"));
		assertTrue(record.has("exception"));
		assertTrue(record.has("name", record));
		assertFalse(record.has("other", record));
		assertFalse(record.has(0, record));
		assertSame(Scriptable.NOT_FOUND, record.get(0, record));
		assertEquals("ViewRecord", record.getClassName());
		Set<Object> ids = new HashSet<>(Arrays.asList(record.getIds()));
		assertTrue(ids.contains("name") && ids.contains("pk"), ids.toString());
	}

	@Test
	void aValuePutByAScriptIsAChangeThatCanBeReverted() {
		assertFalse(record.hasChangedData());
		record.put("name", record, "nut");
		assertEquals("nut", record.getValue("name"));
		assertTrue(record.hasChangedData());
		JSDataSet changed = (JSDataSet) record.getChangedData();
		assertEquals(1, changed.js_getMaxRowIndex());
		assertArrayEquals(new Object[] { "name", "bolt", "nut" }, ((JSDataSet) changed).js_getRowAsArray(1));
		assertEquals(1, view.getEditedRecords().length);

		record.revertChanges();
		assertEquals("bolt", record.getValue("name"));
		assertFalse(record.hasChangedData());
		assertEquals(0, ((JSDataSet) record.getChangedData()).js_getMaxRowIndex());
	}

	@Test
	void markersCanBeCreatedForTheRecord() {
		JSRecordMarkers markers = record.createMarkers();
		assertSame(record, markers.getRecord());
		assertSame(markers, record.getRecordMarkers());
	}
}
