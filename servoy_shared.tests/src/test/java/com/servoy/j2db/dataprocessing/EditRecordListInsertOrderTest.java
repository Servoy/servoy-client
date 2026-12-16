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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.query.Placeholder;
import com.servoy.j2db.query.QueryInsert;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The order and the batching of the statements a save sends: a new main record
 * is inserted before a new detail record that points to it, also when the
 * detail record was created first, unless servoy.disable.record.insert.reorder
 * is set; with servoy.foundset.statementBatching the inserts on the same table
 * go in one statement.
 */
@SuppressWarnings("nls")
class EditRecordListInsertOrderTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private final List<ISQLStatement[]> sent = new ArrayList<>();

	private void start(Properties settings) throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects(), settings);
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "customer" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		orders.addRow(new Object[] { Integer.valueOf(1), "acme" });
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
		fixture.answerUpdatesWith(statements -> {
			sent.add(statements);
			return statements;
		});
	}

	@AfterEach
	void tearDown() {
		if (fixture != null)
			fixture.close();
		Context.exit();
	}

	private IRecordInternal newRecord(String dataSource, Object... namesAndValues) throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet(dataSource));
		foundSet.loadAllRecords();
		IRecordInternal record = foundSet.getRecord(foundSet.newRecord(0, false));
		for (int i = 0; i < namesAndValues.length; i += 2) {
			record.setValue((String) namesAndValues[i], namesAndValues[i + 1]);
		}
		return record;
	}

	private String tableName(String dataSource) throws Exception {
		return fsm.getTable(dataSource).getName();
	}

	private void saveADetailCreatedBeforeItsMain() throws Exception {
		newRecord("mem:lines", "linepk", Integer.valueOf(20), "orderpk", Integer.valueOf(3), "product", "washer");
		newRecord("mem:orders", "pk", Integer.valueOf(3), "customer", "initech");
		assertEquals(ISaveConstants.STOPPED, fsm.getEditRecordList().stopEditing(true));
	}

	@Test
	void aNewMainRecordIsInsertedBeforeTheNewDetailThatPointsToIt() throws Exception {
		start(new Properties());
		saveADetailCreatedBeforeItsMain();
		assertEquals(1, sent.size());
		ISQLStatement[] statements = sent.get(0);
		assertEquals(2, statements.length);
		assertEquals(tableName("mem:orders"), statements[0].getTableName(), "the main record first");
		assertEquals(tableName("mem:lines"), statements[1].getTableName());
	}

	@Test
	void theInsertsKeepTheirOrderWhenReorderingIsDisabled() throws Exception {
		Properties settings = new Properties();
		settings.setProperty("servoy.disable.record.insert.reorder", "true");
		start(settings);
		saveADetailCreatedBeforeItsMain();
		ISQLStatement[] statements = sent.get(0);
		assertEquals(2, statements.length);
		assertEquals(tableName("mem:lines"), statements[0].getTableName(), "the order in which they were edited");
		assertEquals(tableName("mem:orders"), statements[1].getTableName());
	}

	@Test
	void insertsOnTheSameTableAreBatchedInOneStatement() throws Exception {
		Properties settings = new Properties();
		settings.setProperty("servoy.foundset.statementBatching", "true");
		start(settings);
		newRecord("mem:orders", "pk", Integer.valueOf(3), "customer", "initech");
		newRecord("mem:orders", "pk", Integer.valueOf(4), "customer", "hooli");
		assertEquals(ISaveConstants.STOPPED, fsm.getEditRecordList().stopEditing(true));

		ISQLStatement[] statements = sent.get(0);
		assertEquals(1, statements.length, "one statement for both inserts");
		assertEquals(ISQLActionTypes.INSERT_ACTION, statements[0].getAction());
		assertEquals(2, statements[0].getPKs().getRowCount(), "the pks of both rows");
		Object[][] values = (Object[][]) ((Placeholder) ((QueryInsert) statements[0].getUpdate()).getValues())
				.getValue();
		for (Object[] columnValues : values) {
			assertEquals(2, columnValues.length, "a value per row for each column");
		}
	}

	@Test
	void insertsOnDifferentTablesAreNotBatched() throws Exception {
		Properties settings = new Properties();
		settings.setProperty("servoy.foundset.statementBatching", "true");
		start(settings);
		newRecord("mem:orders", "pk", Integer.valueOf(3), "customer", "initech");
		newRecord("mem:lines", "linepk", Integer.valueOf(20), "orderpk", Integer.valueOf(1), "product", "washer");
		assertEquals(ISaveConstants.STOPPED, fsm.getEditRecordList().stopEditing(true));
		assertEquals(2, sent.get(0).length);
	}
}
