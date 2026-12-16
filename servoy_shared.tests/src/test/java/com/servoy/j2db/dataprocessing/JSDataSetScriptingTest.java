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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.NativeArray;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.Wrapper;

import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.ServoyWrapFactory;
import com.servoy.j2db.scripting.ServoyWrapFactory;

/**
 * The script side of a {@link JSDataSet}: a row as an array with its column
 * names, the values of the current row by column name, the row_N and rowColumns
 * names, a row by 0-based index, and turning the dataset into an in memory
 * datasource whose foundset holds its rows.
 */
@SuppressWarnings("nls")
class JSDataSetScriptingTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private Scriptable scope;
	private JSDataSet dataset;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		scope = cx.initStandardObjects();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, scope);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		List<Object[]> rows = new ArrayList<>();
		rows.add(new Object[] { Integer.valueOf(1), "bolt" });
		rows.add(new Object[] { Integer.valueOf(2), "nut" });
		dataset = new JSDataSet(fixture.getFoundSetManager().getApplication(), new BufferedDataSet(
				new String[] { "id", "name" }, new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT }, rows));
		dataset.setParentScope(scope);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private static Object unwrap(Object value) {
		return value instanceof Wrapper wrapper ? wrapper.unwrap() : value;
	}

	@Test
	void aRowObjectIsAnArrayWithItsColumnNames() {
		NativeArray row = dataset.js_getRowObject(2);
		assertEquals(Integer.valueOf(2), row.get(0));
		assertEquals("nut", row.get("name", row));
		assertEquals(Integer.valueOf(2), row.get("id", row));
		assertNull(dataset.js_getRowObject(0));
		assertNull(dataset.js_getRowObject(3));
	}

	@Test
	void aColumnNameGivesTheValueOfTheCurrentRow() {
		dataset.js_setRowIndex(2);
		assertEquals("nut", unwrap(dataset.get("name", dataset)));
		assertEquals(Integer.valueOf(2), dataset.get("rowIndex", dataset));
		assertSame(Scriptable.NOT_FOUND, dataset.get("unknown", dataset));
	}

	@Test
	void rowNGivesTheNumberedColumnsOfThatRow() {
		Scriptable row = assertInstanceOf(Scriptable.class, dataset.get("row_1", dataset));
		assertEquals("bolt", row.get("(2) name", row));
		assertEquals(Integer.valueOf(1), row.get("(1) id", row));
		assertSame(Scriptable.NOT_FOUND, dataset.get("row_x", dataset));
	}

	@Test
	void rowColumnsAndRowValueDescribeTheCurrentRow() {
		Object columns = unwrap(dataset.get("rowColumns", dataset));
		assertArrayEquals(new String[] { "id", "name" }, (String[]) columns);
		dataset.js_setRowIndex(2);
		Scriptable value = assertInstanceOf(Scriptable.class, dataset.get("rowValue", dataset));
		assertEquals("nut", value.get("(2) name", value));
	}

	@Test
	void aRowByIndexIsZeroBasedWithoutACurrentRow() {
		// like a client: arrays are wrapped as script arrays
		cx.setWrapFactory(new ServoyWrapFactory(fixture.getFoundSetManager().getApplication()));
		Scriptable row = assertInstanceOf(Scriptable.class, dataset.get(1, dataset));
		assertEquals("nut", unwrap(row.get("name", row)));
		assertSame(Scriptable.NOT_FOUND, dataset.get(5, dataset));
	}

	@Test
	void withACurrentRowAnIndexIsAOneBasedColumn() {
		dataset.js_setRowIndex(1);
		assertEquals("bolt", dataset.get(2, dataset));
		assertSame(Scriptable.NOT_FOUND, dataset.get(3, dataset));
	}

	@Test
	void aDatasetBecomesAnInMemoryDataSource() throws Exception {
		String dataSource = dataset.js_createDataSource("parts",
				new Object[] { Integer.valueOf(IColumnTypes.INTEGER), Integer.valueOf(IColumnTypes.TEXT) },
				new String[] { "id" });
		assertEquals("mem:parts", dataSource);
		IFoundSetInternal foundSet = fixture.getFoundSetManager().getSharedFoundSet(dataSource);
		assertEquals(2, foundSet.getSize());
		assertEquals("nut", foundSet.getRecord(1).getValue("name"));
		assertEquals(dataSource, dataset.js_createDataSource("again", null, null),
				"a dataset that is a datasource already keeps it");
		assertEquals(2, dataset.js_getMaxRowIndex(), "the dataset now reads the foundset");
	}
}
