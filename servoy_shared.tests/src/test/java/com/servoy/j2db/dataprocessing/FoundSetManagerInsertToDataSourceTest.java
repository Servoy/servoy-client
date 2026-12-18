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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Types;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.persistence.IBaseColumn;
import com.servoy.j2db.persistence.ColumnInfo;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.util.ServoyJSONObject;
import com.servoy.j2db.util.WrappedObjectReference;
import com.servoy.j2db.util.serialize.JSONSerializerWrapper;

/**
 * Filling an in memory datasource ({@link FoundSetManager#insertToDataSource}):
 * a datasource designed in the solution decides the columns, their order and
 * the pk, a database identity column is not filled from the data, rows that do
 * not match the columns are refused, array and string serializer columns are
 * stored as text, and appending to a datasource that does not exist is refused.
 */
@SuppressWarnings("nls")
class FoundSetManagerInsertToDataSourceTest {
	private Context cx;
	private Solution solution;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private static String column(int index, String name, int type, int flags, String extra) {
		return "{\"creationOrderIndex\":" + index + ",\"name\":\"" + name + "\",\"dataType\":" + type
				+ ",\"allowNull\":true,\"flags\":" + flags + (extra == null ? "" : "," + extra) + "}";
	}

	private void design(String name, String... columns) throws Exception {
		solution.getOrCreateTableNode("mem:" + name).setColumns(new ServoyJSONObject(
				"{\"name\":\"" + name + "\",\"tableType\":0,\"columns\":[" + String.join(",", columns) + "]}", false));
	}

	@Test
	void aDesignedDataSourceDecidesTheColumnsAndThePk() throws Exception {
		design("items", column(0, "pk", IColumnTypes.INTEGER, IBaseColumn.PK_COLUMN, null),
				column(1, "name", IColumnTypes.TEXT, 0, null));
		BufferedDataSet data = new BufferedDataSet(new String[] { "name", "pk" },
				new int[] { IColumnTypes.TEXT, IColumnTypes.INTEGER });
		data.addRow(new Object[] { "bolt", Integer.valueOf(1) });
		WrappedObjectReference<String[]> pkNames = new WrappedObjectReference<String[]>(null);
		fsm.insertToDataSource("items", data, null, pkNames, true, false);
		assertArrayEquals(new String[] { "pk" }, pkNames.o, "the pk of the design");
		Table table = assertInstanceOf(Table.class, fsm.getTable("mem:items"));
		assertEquals(2, table.getColumnCount());
		assertTrue(table.getColumn("pk").isDatabasePK());
	}

	@Test
	void aDatabaseIdentityColumnIsNotFilledFromTheData() throws Exception {
		design("items",
				column(0, "id", IColumnTypes.INTEGER, IBaseColumn.PK_COLUMN, "\"autoEnterType\":"
						+ ColumnInfo.SEQUENCE_AUTO_ENTER + ",\"autoEnterSubType\":" + ColumnInfo.DATABASE_IDENTITY),
				column(1, "name", IColumnTypes.TEXT, 0, null));
		BufferedDataSet withId = new BufferedDataSet(new String[] { "id", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		withId.addRow(new Object[] { Integer.valueOf(1), "bolt" });
		RepositoryException refused = assertThrows(RepositoryException.class,
				() -> fsm.insertToDataSource("items", withId, null, null, true, false));
		assertEquals("Data set rows do not match column count", refused.getMessage());

		BufferedDataSet names = new BufferedDataSet(new String[] { "name" }, new int[] { IColumnTypes.TEXT });
		names.addRow(new Object[] { "bolt" });
		fsm.insertToDataSource("items", names, null, null, true, false);
		assertEquals(1, ((Table) fsm.getTable("mem:items")).getColumnCount(),
				"only the settable column is made by the fixed data set");
	}

	@Test
	void rowsThatDoNotMatchTheColumnTypesAreRefused() {
		BufferedDataSet data = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		data.addRow(new Object[] { Integer.valueOf(1), "bolt" });
		ColumnType[] oneType = { ColumnType.getColumnType(IColumnTypes.INTEGER) };
		RepositoryException refused = assertThrows(RepositoryException.class,
				() -> fsm.insertToDataSource("items", data, oneType, null, true, false));
		assertEquals("Data set rows do not match column count", refused.getMessage());
	}

	@Test
	void anArrayColumnIsStoredAsText() throws Exception {
		BufferedDataSet data = new BufferedDataSet(new String[] { "pk", "tags" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		data.addRow(new Object[] { Integer.valueOf(1), new Object[] { "a", "b" } });
		ColumnType[] types = { ColumnType.getColumnType(IColumnTypes.INTEGER),
				ColumnType.getInstance(Types.ARRAY, 0, 0) };
		fsm.insertToDataSource("items", data, types, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		Object stored = data.getRow(0)[1];
		assertInstanceOf(String.class, stored);
		assertTrue(((String) stored).contains("\"a\"") && ((String) stored).contains("\"b\""), (String) stored);
	}

	@Test
	void aStringSerializerColumnOfTheDesignIsStoredAsText() throws Exception {
		design("items", column(0, "pk", IColumnTypes.INTEGER, IBaseColumn.PK_COLUMN, null), column(1, "data",
				IColumnTypes.TEXT, 0, "\"converterName\":\"" + JSONSerializerWrapper.STRING_SERIALIZER_NAME + "\""));
		BufferedDataSet data = new BufferedDataSet(new String[] { "pk", "data" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		data.addRow(new Object[] { Integer.valueOf(1), new Object[] { Integer.valueOf(3) } });
		fsm.insertToDataSource("items", data, null, null, true, false);
		assertInstanceOf(String.class, data.getRow(0)[1]);
	}

	@Test
	void appendingToADataSourceThatDoesNotExistIsRefused() {
		BufferedDataSet data = new BufferedDataSet(new String[] { "pk" }, new int[] { IColumnTypes.INTEGER });
		RepositoryException refused = assertThrows(RepositoryException.class,
				() -> fsm.insertToDataSource("nowhere", data, null, null, false, false));
		assertEquals("Appending to non-existing datasource: mem:nowhere", refused.getMessage());
	}

	@Test
	void noNameMakesNothing() throws Exception {
		assertNull(fsm.insertToDataSource(null, new BufferedDataSet(), null, null, true, false));
	}
}
