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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * What the data server answers on a save as {@link EditRecordList#stopEditing}
 * handles it: new row data read back after an update replaces the values of the
 * row, a rollback error fails the record, and the delete of all records of a
 * foundset without autosave is one delete statement.
 */
@SuppressWarnings("nls")
class EditRecordListDataServerAnswersTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private EditRecordList editRecordList;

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
		editRecordList = fsm.getEditRecordList();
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

	private IRecordInternal changed(int index, Object name) throws Exception {
		IRecordInternal record = items().getRecord(index);
		assertTrue(editRecordList.startEditing(record, false));
		record.setValue("name", name);
		return record;
	}

	@Test
	void rowDataReadBackAfterTheUpdateReplacesTheValues() throws Exception {
		IRecordInternal record = changed(0, "typed");
		fixture.answerUpdatesWith(
				statements -> new Object[] { new Object[] { Integer.valueOf(1), "TYPED BY TRIGGER" } });
		assertEquals(ISaveConstants.STOPPED, editRecordList.stopEditing(true));
		assertEquals("TYPED BY TRIGGER", record.getValue("name"), "the value the database made of it");
	}

	@Test
	void aMustRollbackErrorFailsTheRecord() throws Exception {
		IRecordInternal record = changed(0, "rolled back");
		ServoyException mustRollback = new ServoyException(ServoyException.MUST_ROLLBACK);
		fixture.answerUpdatesWith(statements -> new Object[] { mustRollback });
		assertEquals(ISaveConstants.SAVE_FAILED, editRecordList.stopEditing(true));
		assertEquals(1, editRecordList.getFailedRecords().length);
		assertEquals(mustRollback, record.getRawData().getLastException());
	}

	@Test
	void deletingAllRecordsWithoutAutoSaveIsOneDeleteStatementOnSave() throws Exception {
		FoundSet foundSet = items();
		List<Integer> statementCounts = new ArrayList<>();
		fixture.answerUpdatesWith(statements -> {
			statementCounts.add(Integer.valueOf(statements.length));
			return statements;
		});
		editRecordList.setAutoSave(false);
		foundSet.deleteAllRecords();
		assertEquals(0, foundSet.getSize());
		assertTrue(editRecordList.hasEditedRecords(foundSet) || statementCounts.isEmpty(),
				"nothing is sent before the save");
		editRecordList.setAutoSave(true);
		assertEquals(List.of(Integer.valueOf(1)), statementCounts, "one delete for the whole foundset");
	}
}
