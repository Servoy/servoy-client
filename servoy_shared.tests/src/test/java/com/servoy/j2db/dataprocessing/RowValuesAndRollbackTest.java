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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.dataprocessing.Row.ROLLBACK_MODE;
import com.servoy.j2db.dataprocessing.ValueFactory.DbIdentValue;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The {@link Row} under the records of an in memory foundset: its values and
 * old values while changed, its pk and hash key, the rollback data the database
 * sends (overwrite, update or keep the local changes), a rollback to the old
 * values, the flags and a db ident pk.
 */
@SuppressWarnings("nls")
class RowValuesAndRollbackTest {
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
		ds.addRow(new Object[] { Integer.valueOf(1), "bolt", Integer.valueOf(10) });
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

	private IRecordInternal record() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		return foundSet.getRecord(0);
	}

	private Row changedRow(IRecordInternal record, String name) {
		fsm.getEditRecordList().startEditing(record, false);
		record.setValue("name", name);
		return record.getRawData();
	}

	private int column(String name) throws Exception {
		return fsm.getRowManager("mem:items").getSQLSheet().getColumnIndex(name);
	}

	@Test
	void anUnchangedRowHasItsValuesAndNoOldValues() throws Exception {
		Row row = record().getRawData();
		assertEquals("bolt", row.getValue("name"));
		assertEquals("bolt", row.getRawValue("name"));
		assertEquals("bolt", row.getOldRawValue("name"), "without old values the old value is the current value");
		assertNull(row.getRawOldColumnData());
		assertTrue(row.existInDB());
		assertFalse(row.isChanged());
		assertTrue(row.containsDataprovider("qty"));
		assertFalse(row.containsDataprovider("missing"));
		assertNull(row.getValue("missing"));
		assertArrayEquals(new Object[] { Integer.valueOf(1) }, row.getPK());
		assertEquals("1.1;", row.getPKHashKey());
		assertTrue(row.hasListeners(), "the record listens to its row");
		assertTrue(row.toString().contains("bolt"), row.toString());
	}

	@Test
	void aChangedRowKeepsTheOldValuesUntilItIsRolledBack() throws Exception {
		IRecordInternal record = record();
		Row row = changedRow(record, "nut");
		assertTrue(row.isChanged());
		assertEquals("nut", row.getRawValue("name"));
		assertEquals("bolt", row.getOldRawValue("name"));
		assertEquals("bolt", row.getRawOldColumnData()[column("name")]);

		row.setLastException(new IllegalStateException("failed before"));
		row.rollbackFromOldValues();
		assertEquals("bolt", row.getRawValue("name"));
		assertNull(row.getRawOldColumnData());
		assertFalse(row.isChanged());
		assertNull(row.getLastException(), "the rollback clears the last exception");
		assertEquals("bolt", record.getValue("name"));
	}

	@Test
	void settingTheSameValueAgainLeavesTheRowUnchanged() throws Exception {
		Row row = changedRow(record(), "bolt");
		assertFalse(row.isChanged());
		assertNull(row.getRawOldColumnData(), "the old values are dropped once they equal the values");
	}

	@Test
	void overwritingRollbackDataReplacesTheLocalChanges() throws Exception {
		Row row = changedRow(record(), "local");
		row.setRollbackData(new Object[] { Integer.valueOf(1), "from db", Integer.valueOf(20) },
				ROLLBACK_MODE.OVERWRITE_CHANGES);
		assertEquals("from db", row.getRawValue("name"));
		assertEquals(Integer.valueOf(20), row.getRawValue("qty"));
		assertNull(row.getRawOldColumnData());
		assertFalse(row.isChanged());
	}

	@Test
	void updatingRollbackDataTakesOnlyTheColumnsTheDatabaseChanged() throws Exception {
		Row row = changedRow(record(), "local");
		row.setRollbackData(new Object[] { Integer.valueOf(1), "bolt", Integer.valueOf(20) },
				ROLLBACK_MODE.UPDATE_CHANGES);
		assertEquals("local", row.getRawValue("name"), "the database did not change the name, the local change stays");
		assertEquals(Integer.valueOf(20), row.getRawValue("qty"), "the database changed the quantity");
		assertEquals("bolt", row.getOldRawValue("name"), "the database values are the new old values");
		assertTrue(row.isChanged());
	}

	@Test
	void keepingRollbackDataKeepsTheLocalValuesAndUsesTheDatabaseValuesAsOld() throws Exception {
		Row row = changedRow(record(), "local");
		row.setRollbackData(new Object[] { Integer.valueOf(1), "other client", Integer.valueOf(20) },
				ROLLBACK_MODE.KEEP_CHANGES);
		assertEquals("local", row.getRawValue("name"));
		assertEquals(Integer.valueOf(10), row.getRawValue("qty"), "nothing is taken from the database");
		assertEquals("other client", row.getOldRawValue("name"));
	}

	@Test
	void rollbackDataOfAnotherWidthIsRefused() throws Exception {
		Row row = record().getRawData();
		assertThrows(IllegalArgumentException.class,
				() -> row.setRollbackData(new Object[] { Integer.valueOf(1) }, ROLLBACK_MODE.OVERWRITE_CHANGES));
	}

	@Test
	void theDeletionFlagIsSetAndCleared() throws Exception {
		Row row = record().getRawData();
		assertFalse(row.isFlaggedForDeletion());
		row.flagForDeletion();
		assertTrue(row.isFlaggedForDeletion());
		row.clearFlagForDeletion();
		assertFalse(row.isFlaggedForDeletion());
	}

	@Test
	void aRowThatIsNotInTheDatabaseIsAlwaysChanged() throws Exception {
		Row row = record().getRawData();
		row.clearExistInDB();
		assertFalse(row.existInDB());
		assertTrue(row.isChanged());
		row.flagExistInDB();
		assertTrue(row.existInDB());
		assertFalse(row.isChanged());
	}

	@Test
	void aDbIdentPkIsReplacedByItsValueOnceKnown() throws Exception {
		Row row = record().getRawData();
		DbIdentValue ident = ValueFactory.createDbIdentValue();
		row.getRawColumnData()[column("pk")] = ident;
		String identKey = row.recalcPKHashKey();
		assertNotEquals("1.1;", identKey);
		assertSame(ident, row.getPK()[0], "not known yet");
		ident.setPkValue(Integer.valueOf(7));
		assertEquals(Integer.valueOf(7), row.getPK()[0]);
		assertEquals("1.7;", row.recalcPKHashKey());
	}
}
