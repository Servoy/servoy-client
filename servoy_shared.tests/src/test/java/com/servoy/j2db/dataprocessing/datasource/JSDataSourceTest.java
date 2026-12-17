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

package com.servoy.j2db.dataprocessing.datasource;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.IFoundSet;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.querybuilder.impl.QBSelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * A datasource as scripting sees it ({@link JSDataSource}, datasources.mem.x):
 * its foundsets, plain or named, its records loaded by pks or a query, its
 * column names without the internal row id, its table, the queries made on it,
 * and equality by datasource.
 */
@SuppressWarnings("nls")
class JSDataSourceTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private JSDataSource items;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet ds = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		ds.addRow(new Object[] { Integer.valueOf(1), "bolt" });
		ds.addRow(new Object[] { Integer.valueOf(2), "nut" });
		fsm.insertToDataSource("items", ds, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		items = new JSDataSource((IApplication) fsm.getApplication(), "mem:items");
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void theFoundSetsOfTheDatasource() throws Exception {
		IFoundSet foundSet = items.getFoundSet();
		assertEquals("mem:items", foundSet.getDataSource());
		IFoundSet named = items.getFoundSet("shared");
		assertSame(named, items.getFoundSet("shared"), "a named foundset is shared");
		assertTrue(Arrays.asList(items.getLoadedFoundSets()).contains(named));
		assertEquals("mem:items", items.getFoundSet(items.createSelect()).getDataSource());
	}

	@Test
	void recordsAreLoadedByPksOrAQuery() throws Exception {
		BufferedDataSet pks = new BufferedDataSet(new String[] { "pk" }, new int[] { IColumnTypes.INTEGER });
		pks.addRow(new Object[] { Integer.valueOf(2) });
		IFoundSet byPks = items.loadRecords(pks);
		assertEquals(1, byPks.getSize());
		assertEquals("nut", byPks.getRecord(0).getValue("name"));

		IFoundSet byQuery = items.loadRecords(items.createSelect("i"));
		assertEquals(2, byQuery.getSize());
	}

	@Test
	void theColumnNamesHaveNoInternalRowId() {
		String[] names = items.getColumnNames();
		Arrays.sort(names);
		assertArrayEquals(new String[] { "name", "pk" }, names);
		assertNull(new JSDataSource((IApplication) fsm.getApplication(), "mem:missing").getColumnNames(),
				"an unknown datasource has no columns");
	}

	@Test
	void theTableOfTheDatasource() {
		assertNotNull(items.getTable());
		assertEquals("mem:items", items.getTable().js_getDataSource());
		assertNull(new JSDataSource((IApplication) fsm.getApplication(), "mem:missing").getTable(),
				"an unknown datasource has no table");
	}

	@Test
	void datasourcesAreEqualByName() {
		assertEquals("mem:items", items.getDataSource());
		assertEquals("mem:items", items.getDatasource());
		assertEquals(items, new JSDataSource(null, "mem:items"));
		assertEquals(items.hashCode(), new JSDataSource(null, "mem:items").hashCode());
		assertNotEquals(items, new JSDataSource(null, "mem:other"));
		assertNotEquals(items, "mem:items");
		assertEquals("JSDataSource(mem:items)", items.toString());
	}

	@Test
	void aQueryOnTheDatasourceHasItsAlias() throws Exception {
		QBSelect select = items.createSelect("i");
		assertEquals("i", select.getTableAlias());
		assertEquals("mem:items", items.createSelect().getDataSource());
	}
}
