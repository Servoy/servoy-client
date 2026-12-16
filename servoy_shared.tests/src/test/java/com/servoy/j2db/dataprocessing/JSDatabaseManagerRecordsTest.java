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

import static com.servoy.base.query.IQueryConstants.INNER_JOIN;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The {@link JSDatabaseManager} (databaseManager in scripting) on in memory
 * datasources: converting foundsets and values to datasets, empty datasets, the
 * values of a column, records with changes or new records, related records,
 * copying matching fields, saving and reverting, transactions and the
 * datasource names.
 */
@SuppressWarnings("nls")
class JSDatabaseManagerRecordsTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private JSDatabaseManager databaseManager;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "customer", "amount" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.INTEGER });
		orders.addRow(new Object[] { Integer.valueOf(1), "acme", Integer.valueOf(10) });
		orders.addRow(new Object[] { Integer.valueOf(2), "globex", Integer.valueOf(20) });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		BufferedDataSet lines = new BufferedDataSet(new String[] { "linepk", "orderpk", "product" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.TEXT });
		lines.addRow(new Object[] { Integer.valueOf(10), Integer.valueOf(1), "bolt" });
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "mem:orders",
				"mem:lines", INNER_JOIN);
		relation.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:orders")).getColumn("pk"),
				IBaseSQLCondition.EQUALS_OPERATOR, ((Table) fsm.getTable("mem:lines")).getColumn("orderpk"));
		databaseManager = new JSDatabaseManager((IApplication) fsm.getApplication());
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private FoundSet orders() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:orders"));
		foundSet.loadAllRecords();
		return foundSet;
	}

	@Test
	void aFoundSetIsConvertedToADatasetOfItsPksOrTheGivenColumns() throws Exception {
		FoundSet foundSet = orders();
		JSDataSet pks = databaseManager.js_convertToDataSet(foundSet);
		assertArrayEquals(new String[] { "pk" }, pks.js_getColumnNames());
		assertEquals(2, pks.js_getMaxRowIndex());
		assertEquals(Integer.valueOf(2), pks.js_getValue(2, 1));

		JSDataSet columns = databaseManager.js_convertToDataSet(foundSet, new String[] { "customer", "amount" });
		assertEquals("globex", columns.js_getValue(2, 1));
		assertEquals(Integer.valueOf(20), columns.js_getValue(2, 2));
		assertNull(databaseManager.js_convertToDataSet((IFoundSetInternal) null));
	}

	@Test
	void valuesAreConvertedToADatasetWithOneValuePerRow() {
		JSDataSet fromString = databaseManager.js_convertToDataSet("1,2;3 4");
		assertEquals(4, fromString.js_getMaxRowIndex());
		assertEquals("3", fromString.js_getValue(3, 1));
		assertNull(databaseManager.js_convertToDataSet((String) null));

		JSDataSet fromArray = databaseManager.js_convertToDataSet(new Object[] { Double.valueOf(5), "x" });
		assertEquals(Integer.valueOf(5), fromArray.js_getValue(1, 1), "a whole double becomes an integer");
		assertEquals("x", fromArray.js_getValue(2, 1));
		assertNull(databaseManager.js_convertToDataSet((Object[]) null));
	}

	@Test
	void javaObjectsAreConvertedThroughTheirGetters() {
		record Item(String name, int size) {
			public String getName() {
				return name;
			}

			public int getSize() {
				return size;
			}
		}
		JSDataSet dataset = databaseManager.js_convertToDataSet(new Object[] { new Item("a", 1), new Item("b", 2) },
				new String[] { "name", "size" });
		assertEquals("b", dataset.js_getValue(2, 1));
		assertEquals(Integer.valueOf(2), dataset.js_getValue(2, 2));
	}

	@Test
	void emptyDatasetsHaveTheGivenSize() {
		JSDataSet named = databaseManager.js_createEmptyDataSet(2, new String[] { "a", "b" });
		assertEquals(2, named.js_getMaxRowIndex());
		assertArrayEquals(new String[] { "a", "b" }, named.js_getColumnNames());
		assertEquals(3, databaseManager.js_createEmptyDataSet(1, 3).js_getMaxColumnIndex());
		assertEquals(0, databaseManager.js_createEmptyDataSet().js_getMaxRowIndex());
	}

	@Test
	void theValuesOfAColumnAreGivenAsAnArray() throws Exception {
		FoundSet foundSet = orders();
		assertArrayEquals(new Object[] { "acme", "globex" },
				databaseManager.js_getFoundSetDataProviderAsArray(foundSet, "customer"));
		assertArrayEquals(new Object[] { Integer.valueOf(1), Integer.valueOf(2) },
				databaseManager.js_getFoundSetDataProviderAsArray(foundSet, "pk"), "the pks from the foundset");
		assertEquals(0, databaseManager.js_getFoundSetDataProviderAsArray("not a foundset", "pk").length);
	}

	@Test
	void changedAndNewRecordsAreReported() throws Exception {
		FoundSet foundSet = orders();
		assertFalse(databaseManager.js_hasRecordChanges(foundSet));
		assertFalse(databaseManager.js_hasNewRecords(foundSet));
		IRecordInternal record = foundSet.getRecord(0);
		fsm.getEditRecordList().startEditing(record, false);
		record.setValue("customer", "changed");
		assertTrue(databaseManager.js_hasRecordChanges(foundSet));
		assertTrue(databaseManager.js_hasRecordChanges(foundSet, Integer.valueOf(1)));
		assertFalse(databaseManager.js_hasRecordChanges(foundSet, Integer.valueOf(2)));
		assertEquals(1, databaseManager.js_getEditedRecords(foundSet).length);
		assertEquals(1, databaseManager.js_getEditedRecords("mem:orders").length);

		foundSet.newRecord(false);
		assertTrue(databaseManager.js_hasNewRecords(foundSet));
		assertTrue(databaseManager.js_hasNewRecords(foundSet, Integer.valueOf(3)));
		assertFalse(databaseManager.js_hasNewRecords((IFoundSetInternal) null));
	}

	@Test
	void savingAndRevertingEndTheEdits() throws Exception {
		FoundSet foundSet = orders();
		IRecordInternal first = foundSet.getRecord(0);
		fsm.getEditRecordList().startEditing(first, false);
		first.setValue("customer", "saved");
		assertTrue(databaseManager.saveData());
		assertFalse(databaseManager.js_hasRecordChanges(foundSet));
		assertEquals(0, databaseManager.js_getFailedRecords().length);

		IRecordInternal second = foundSet.getRecord(1);
		fsm.getEditRecordList().startEditing(second, false);
		second.setValue("customer", "reverted");
		databaseManager.js_revertEditedRecords(foundSet);
		assertEquals("globex", second.getValue("customer"));
		assertFalse(databaseManager.saveData((com.servoy.base.scripting.api.IJSFoundSet) null));
		assertFalse(databaseManager.saveData(new IRecordInternal[0]));
	}

	@Test
	void relatedRecordsAreFoundThroughTheRelation() throws Exception {
		FoundSet foundSet = orders();
		assertTrue(JSDatabaseManager.hasRecords(foundSet.getRecord(0), "orders_to_lines"));
		assertFalse(JSDatabaseManager.hasRecords(foundSet.getRecord(1), "orders_to_lines"), "no lines");
		assertFalse(JSDatabaseManager.hasRecords((IRecordInternal) null, "orders_to_lines"));
		assertTrue(databaseManager.hasRecords((com.servoy.base.scripting.api.IJSFoundSet) foundSet));
		assertFalse(databaseManager.hasRecords((com.servoy.base.scripting.api.IJSFoundSet) null));
	}

	@Test
	void matchingFieldsAreCopiedFromAnotherRecord() throws Exception {
		FoundSet foundSet = orders();
		IRecordInternal source = foundSet.getRecord(0);
		IRecordInternal destination = foundSet.getRecord(foundSet.newRecord(false));
		assertTrue(databaseManager.copyMatchingFields(source, destination, false, null));
		assertEquals("acme", destination.getValue("customer"));
		assertEquals(Integer.valueOf(10), destination.getValue("amount"));

		destination.setValue("customer", "kept");
		assertTrue(databaseManager.copyMatchingFields(foundSet.getRecord(1), destination, false, null));
		assertEquals("kept", destination.getValue("customer"), "a value is not overwritten without overwrite");
		assertTrue(databaseManager.copyMatchingFields(foundSet.getRecord(1), destination, true, null));
		assertEquals("globex", destination.getValue("customer"));
		assertTrue(databaseManager.copyMatchingFields(source, destination, true, new Object[] { "amount" }));
		assertEquals(Integer.valueOf(20), destination.getValue("amount"), "a name in the list is not copied");
	}

	@Test
	void aTransactionIsStartedAndRolledBackThroughTheManager() throws Exception {
		assertFalse(databaseManager.js_hasTransaction());
		databaseManager.js_startTransaction();
		assertTrue(databaseManager.js_hasTransaction());
		databaseManager.js_rollbackTransaction();
		assertFalse(databaseManager.js_hasTransaction());
		databaseManager.js_startTransaction();
		assertTrue(databaseManager.js_commitTransaction());
		assertFalse(databaseManager.js_hasTransaction());
	}

	@Test
	void datasourcesAreSplitIntoServerAndTable() throws Exception {
		assertEquals("db:/crm/orders", databaseManager.getDataSource("crm", "orders"));
		assertEquals("crm", databaseManager.getDataSourceServerName("db:/crm/orders"));
		assertEquals("orders", databaseManager.getDataSourceTableName("db:/crm/orders"));
		assertTrue(databaseManager.js_dataSourceExists("mem:orders"));
		assertFalse(databaseManager.js_dataSourceExists("mem:missing"));
		assertTrue(databaseManager.js_removeDataSource("mem:lines"));
		assertFalse(databaseManager.js_dataSourceExists("mem:lines"));
	}
}
