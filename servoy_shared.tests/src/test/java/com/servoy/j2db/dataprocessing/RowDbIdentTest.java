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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.dataprocessing.ValueFactory.DbIdentValue;
import com.servoy.j2db.persistence.ColumnInfo;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * A pk that the database fills (a database identity column): a new record holds
 * a db ident value that a script cannot overwrite, the insert sends it, the
 * value the database answers becomes the pk of the row, and a record that
 * points to the new record gets that value too.
 */
@SuppressWarnings("nls")
class RowDbIdentTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private final List<ISQLStatement> sent = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		ColumnInfo info = new ColumnInfo(true);
		info.setAutoEnterType(ColumnInfo.SEQUENCE_AUTO_ENTER);
		info.setAutoEnterSubType(ColumnInfo.DATABASE_IDENTITY);
		((Table) fsm.getTable("mem:items")).getColumn("pk").setColumnInfo(info);
		// the database answers 42 for the identity of an insert
		fixture.answerUpdatesWith(statements -> {
			sent.addAll(List.of(statements));
			Object[] answers = new Object[statements.length];
			for (int i = 0; i < statements.length; i++) {
				answers[i] = statements[i].getAction() == ISQLActionTypes.INSERT_ACTION ? Integer.valueOf(42)
						: Boolean.TRUE;
			}
			return answers;
		});
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private IRecordInternal newItem() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		IRecordInternal record = foundSet.getRecord(foundSet.newRecord(0, false));
		record.setValue("name", "new");
		return record;
	}

	@Test
	void aNewRecordHoldsADbIdentThatCannotBeSet() throws Exception {
		IRecordInternal record = newItem();
		Object pk = record.getRawData().getRawValue("pk");
		DbIdentValue ident = assertInstanceOf(DbIdentValue.class, pk);
		assertSame(record.getRawData(), ident.getRow());
		assertNull(ident.getPkValue());
		assertSame(ident, record.getRawData().getDbIdentValue());
		assertSame(ident, record.setValue("pk", Integer.valueOf(5)), "the database decides the value");
		assertSame(ident, record.getRawData().getRawValue("pk"));
	}

	@Test
	void thePkTheDatabaseAnswersBecomesThePkOfTheRow() throws Exception {
		IRecordInternal record = newItem();
		DbIdentValue ident = (DbIdentValue) record.getRawData().getRawValue("pk");
		assertEquals(ISaveConstants.STOPPED, fsm.getEditRecordList().stopEditing(true));

		assertEquals(1, sent.size());
		assertEquals(ISQLActionTypes.INSERT_ACTION, sent.get(0).getAction());
		assertEquals(Integer.valueOf(42), record.getValue("pk"));
		assertEquals(Integer.valueOf(42), ident.getPkValue(), "the db ident value knows its value now");
		assertTrue(record.existInDataSource());
		assertEquals(Integer.valueOf(42), record.getPK()[0]);
	}

	@Test
	void aRowThatPointsToTheNewRowGetsItsPkAfterTheSave() throws Exception {
		IRecordInternal record = newItem();
		DbIdentValue ident = (DbIdentValue) record.getRawData().getRawValue("pk");
		IRecordInternal other = newItem();
		other.getRawData().setRawValue("name", ident);
		assertSame(ident, other.getRawData().getRawValue("name"));
		assertEquals(ISaveConstants.STOPPED, fsm.getEditRecordList().stopEditing(true, record));
		assertEquals(Integer.valueOf(42), other.getRawData().getRawValue("name"),
				"the copied db ident is replaced by its value when read");
	}
}
