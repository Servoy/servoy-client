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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The {@link SQLSheet} of an in memory datasource: its columns and their index,
 * the queries it holds, the default pk sort, the data of a new or duplicated
 * record, the conversion of values to and from the database, the calculations
 * and the aggregates it knows.
 */
@SuppressWarnings("nls")
class SQLSheetColumnsAndRecordDataTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private SQLSheet sheet;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet ds = new BufferedDataSet(new String[] { "pk", "name", "qty" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.INTEGER });
		ds.addRow(new Object[] { Integer.valueOf(1), "bolt", Integer.valueOf(3) });
		fsm.insertToDataSource("items", ds, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		sheet = fsm.getSQLGenerator().getCachedTableSQLSheet("mem:items");
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private FoundSet items() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		return foundSet;
	}

	@Test
	void theSheetListsTheColumnsAndTheirPositions() throws Exception {
		assertSame(fsm.getTable("mem:items"), sheet.getTable());
		assertEquals(fsm.getTable("mem:items").getServerName(), sheet.getServerName());
		assertArrayEquals(new String[] { "pk", "name", "qty" }, sheet.getColumnNames());
		assertEquals(0, sheet.getColumnIndex("pk"));
		assertEquals(2, sheet.getColumnIndex("qty"));
		assertEquals(-1, sheet.getColumnIndex("missing"));
		assertEquals(Integer.valueOf(1), sheet.getDataProviderIDsColumnMap().get("name"));
		assertArrayEquals(new String[] { "pk" }, sheet.getPKColumnDataProvidersAsArray());
		assertArrayEquals(new int[] { 0 }, sheet.getPKIndexes());
		assertTrue(sheet.getSheetID() > 0);
		assertNotNull(sheet.toString());
		assertSame(sheet, fsm.getSQLGenerator().getCachedTableSQLSheet("mem:items"), "cached per datasource");
	}

	@Test
	void theSheetHoldsAQueryPerKindOfStatement() throws Exception {
		assertNotNull(sheet.getSQL(SQLSheet.SELECT));
		assertNotNull(sheet.getSQL(SQLSheet.INSERT));
		assertNotNull(sheet.getSQL(SQLSheet.UPDATE));
		assertNotNull(sheet.getSQL(SQLSheet.DELETE));
		assertNull(sheet.getSQL(99));
		assertEquals(sheet.getSQL(SQLSheet.SELECT).toString(), sheet.getSelectQuery().toString());
		assertEquals(List.of("pk"), sheet.getSQLDescription(SQLSheet.SELECT).getRequiredDataProviderIDs());
		assertEquals(List.of("pk", "name", "qty"),
				sheet.getSQLDescription(SQLSheet.SELECT).getDataProviderIDsDilivery());
	}

	@Test
	void theDefaultSortIsThePkInTheOrderOfTheColumns() throws Exception {
		List<SortColumn> sort = sheet.getDefaultPKSort();
		assertEquals(1, sort.size());
		assertEquals("pk", sort.get(0).getDataProviderID());
		assertSame(sort, sheet.getDefaultPKSort(), "kept");
		assertNull(fsm.getSQLGenerator().getCachedTableSQLSheet(null).getDefaultPKSort(), "a sheet without a table");
	}

	@Test
	void aNewRecordGetsDefaultValuesForItsColumns() throws Exception {
		Object[] data = sheet.getNewRowData(fsm.getApplication(), items());
		assertEquals(3, data.length);
		assertNull(data[1]);
	}

	@Test
	void aDuplicatedRecordKeepsTheValuesAndGetsNewIdentifiers() throws Exception {
		FoundSet foundSet = items();
		Row row = foundSet.getRecord(0).getRawData();
		Object[] copy = sheet.getDuplicateRecordData(fsm.getApplication(), row);
		assertEquals("bolt", copy[1]);
		assertEquals(Integer.valueOf(3), copy[2]);
	}

	@Test
	void valuesAreConvertedToTheColumnTypeBeforeTheyAreStored() throws Exception {
		Object converted = sheet.convertObjectToValue("qty", "7", fsm.getColumnConverterManager(),
				fsm.getColumnValidatorManager(), null);
		assertEquals(Integer.valueOf(7), converted, "a text is converted to the integer column");
		assertEquals("x", sheet.convertObjectToValue("name", "x", fsm.getColumnConverterManager(),
				fsm.getColumnValidatorManager(), null));
		assertNull(sheet.convertObjectToValue("name", null, fsm.getColumnConverterManager(),
				fsm.getColumnValidatorManager(), null));
		assertThrows(IllegalArgumentException.class, () -> sheet.convertObjectToValue("qty", "not a number",
				fsm.getColumnConverterManager(), fsm.getColumnValidatorManager(), null));
	}

	@Test
	void storedValuesAreConvertedBackWithoutAConverter() throws Exception {
		assertEquals("bolt", sheet.convertValueToObject("bolt", 1, fsm.getColumnConverterManager()));
		assertEquals(Integer.valueOf(3),
				sheet.convertValueToObject(Integer.valueOf(3), 2, fsm.getColumnConverterManager()));
		assertEquals("unchanged", sheet.convertValueToObject("unchanged", -1, fsm.getColumnConverterManager()),
				"no column: not converted");
		assertNull(sheet.getColumnConverterInfo("name"));
		assertNull(sheet.getColumnConverterInfo(1));
		assertNull(sheet.getColumnValidatorInfo(1));
	}

	@Test
	void aSheetWithoutCalculationsOrAggregatesKnowsNone() throws Exception {
		Table table = (Table) fsm.getTable("mem:items");
		assertFalse(table.getColumn("pk").isDBIdentity(), "the in memory pk is not an identity column");
		assertEquals(0, sheet.getAllCalculationNames().size());
		assertFalse(sheet.containsCalculation("label"));
		assertEquals(0, sheet.getAggregateNames().length);
		assertFalse(sheet.containsAggregate("total"));
		assertFalse(sheet.isUsedByAggregate("qty"));
		assertNull(sheet.getAggregates());
	}
}
