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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;

/**
 * A dataset after it became an in memory datasource: it reads and writes the
 * records of the foundset of that datasource, rows are added at the end,
 * changed and sorted on a column or with a script function, and its columns
 * cannot be changed any more. With pk names the pk is a column of the dataset,
 * without them the hidden pk column of servoy is left out.
 */
@SuppressWarnings("nls")
class JSDataSetAsDataSourceTest {
	private Context cx;
	private Scriptable scope;
	private InMemFoundSetFixture fixture;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		scope = cx.initStandardObjects();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, scope);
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

	private JSDataSet dataSource(String name, String[] pkNames) throws Exception {
		List<Object[]> rows = new ArrayList<>();
		rows.add(new Object[] { Integer.valueOf(2), "nut" });
		rows.add(new Object[] { Integer.valueOf(1), "bolt" });
		rows.add(new Object[] { Integer.valueOf(3), "axle" });
		JSDataSet dataset = new JSDataSet(fixture.getFoundSetManager().getApplication(), new BufferedDataSet(
				new String[] { "id", "name" }, new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT }, rows));
		dataset.setParentScope(scope);
		dataset.js_createDataSource(name,
				new Object[] { Integer.valueOf(IColumnTypes.INTEGER), Integer.valueOf(IColumnTypes.TEXT) }, pkNames);
		return dataset;
	}

	private static List<Object> column(JSDataSet dataset, int column) {
		List<Object> values = new ArrayList<>();
		for (int row = 1; row <= dataset.js_getMaxRowIndex(); row++) {
			values.add(dataset.js_getValue(row, column));
		}
		return values;
	}

	@Test
	void withPkNamesThePkIsAColumnOfTheDataset() throws Exception {
		JSDataSet dataset = dataSource("parts", new String[] { "id" });
		assertArrayEquals(new String[] { "id", "name" }, dataset.js_getColumnNames());
		assertEquals(2, dataset.js_getMaxColumnIndex());
		assertEquals(3, dataset.js_getMaxRowIndex());
		assertEquals("nut", dataset.js_getValue(1, 2));
	}

	@Test
	void aRowIsAddedAtTheEndAndChanged() throws Exception {
		JSDataSet dataset = dataSource("added", new String[] { "id" });
		dataset.js_addRow(new Object[] { Integer.valueOf(4), "washer" });
		dataset.js_addRow(1, new Object[] { Integer.valueOf(5), "spring" });
		assertEquals(5, dataset.js_getMaxRowIndex());
		assertEquals(List.of("nut", "bolt", "axle", "washer", "spring"), column(dataset, 2),
				"the index of a new row is ignored");
		dataset.js_setValue(1, 2, "changed");
		assertEquals("changed", dataset.js_getValue(1, 2));
		assertNull(dataset.js_getRowAsArray(99));
	}

	@Test
	void theDatasetIsSortedOnAColumnOrWithAFunction() throws Exception {
		JSDataSet dataset = dataSource("sorted", new String[] { "id" });
		dataset.js_sort(Integer.valueOf(2), Boolean.FALSE);
		IFoundSetInternal foundSet = fixture.getFoundSetManager().getSharedFoundSet("mem:sorted");
		assertEquals("name desc", foundSet.getSort(),
				"a column sort is a sort of the foundset (the in memory test server does not run it)");

		Function byNameDescending = (Function) cx.evaluateString(scope,
				"(function(a, b) { return a[1] < b[1] ? 1 : a[1] > b[1] ? -1 : 0; })", "sort.js", 1, null);
		dataset.js_sort(byNameDescending);
		assertEquals(List.of("nut", "bolt", "axle"), column(dataset, 2));
	}

	@Test
	void theColumnsCannotBeChangedAnyMore() throws Exception {
		JSDataSet dataset = dataSource("fixed", new String[] { "id" });
		assertThrows(UnsupportedOperationException.class, () -> dataset.js_addColumn("extra", 3, IColumnTypes.TEXT));
		assertThrows(UnsupportedOperationException.class, () -> dataset.js_removeColumn(1));
		assertThrows(UnsupportedOperationException.class, () -> dataset.js_setColumnName(1, "other"));
	}
}
