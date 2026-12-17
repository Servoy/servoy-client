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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * A transaction of a {@link FoundSetManager}: a rollback reads the rows that
 * were saved in the transaction back from the database, or keeps the saved
 * values in edit when they must not be reverted, and drops the records still in
 * edit; a commit saves the edited records first.
 */
@SuppressWarnings("nls")
class FoundSetManagerTransactionTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private FoundSet foundSet;
	private BufferedDataSet items;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		items.addRow(new Object[] { Integer.valueOf(1), "bolt" });
		items.addRow(new Object[] { Integer.valueOf(2), "nut" });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private IRecordInternal saved(int index, String name) {
		IRecordInternal record = foundSet.getRecord(index);
		assertTrue(record.startEditing());
		record.setValue("name", name);
		assertEquals(ISaveConstants.STOPPED, fsm.getEditRecordList().stopEditing(true));
		return record;
	}

	@Test
	void aRollbackReadsTheSavedRowsBackFromTheDatabase() {
		fsm.startTransaction();
		assertTrue(fsm.hasTransaction());
		IRecordInternal record = saved(0, "saved in transaction");
		// the transaction is rolled back in the database: it has the old value again
		items.setRow(0, new Object[] { Integer.valueOf(1), "bolt" });

		fsm.rollbackTransaction();
		assertFalse(fsm.hasTransaction());
		assertEquals("bolt", record.getValue("name"), "the value from the database");
		assertFalse(record.isEditing());
	}

	@Test
	void aRollbackThatKeepsTheSavedValuesPutsThemInEdit() {
		fsm.startTransaction();
		IRecordInternal record = saved(0, "keep me");

		fsm.rollbackTransaction(true, true, false);
		assertEquals("keep me", record.getValue("name"));
		assertTrue(record.isEditing(), "the saved change is in edit again, it can be saved later");
	}

	@Test
	void aRollbackDropsTheRecordsInEdit() {
		fsm.startTransaction();
		IRecordInternal record = foundSet.getRecord(1);
		assertTrue(record.startEditing());
		record.setValue("name", "not saved");

		fsm.rollbackTransaction();
		assertEquals("nut", record.getValue("name"));
		assertFalse(fsm.getEditRecordList().isEditing());
	}

	@Test
	void aCommitSavesTheEditedRecordsFirst() {
		fsm.startTransaction();
		IRecordInternal record = foundSet.getRecord(1);
		assertTrue(record.startEditing());
		record.setValue("name", "committed");

		assertTrue(fsm.commitTransaction());
		assertFalse(fsm.hasTransaction());
		assertFalse(record.isEditing());
		assertEquals("committed", record.getValue("name"));
		assertFalse(fsm.commitTransaction(), "no transaction to commit");
	}
}
