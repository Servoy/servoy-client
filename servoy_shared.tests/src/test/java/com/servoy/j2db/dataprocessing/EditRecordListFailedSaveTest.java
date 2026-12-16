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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Saves that do not get through {@link EditRecordList#stopEditing}: a statement
 * the data server rejects, a data server that fails, a record that does not
 * validate (a null in a column that does not allow it, a value longer than the
 * column), and saves that are blocked.
 */
@SuppressWarnings("nls")
class EditRecordListFailedSaveTest {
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

	private IRecordInternal changed(int index, Object name) throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		IRecordInternal record = foundSet.getRecord(index);
		assertTrue(editRecordList.startEditing(record, false));
		record.setValue("name", name);
		return record;
	}

	@Test
	void aRejectedStatementMakesTheRecordFail() throws Exception {
		ServoyException rejected = new ServoyException(ServoyException.DATA_INTEGRITY_VIOLATION);
		fixture.answerUpdatesWith(statements -> new Object[] { rejected });
		IRecordInternal record = changed(0, "rejected");

		assertEquals(ISaveConstants.SAVE_FAILED, editRecordList.stopEditing(true));
		assertArrayEquals(new IRecordInternal[] { record }, editRecordList.getFailedRecords());
		assertArrayEquals(new IRecordInternal[] { record },
				editRecordList.getFailedRecords(record.getParentFoundSet()));
		assertSame(rejected, record.getRawData().getLastException());
		assertEquals(1, record.getRecordMarkers().getGenericExceptions().length);
		assertSame(rejected, record.getRecordMarkers().getGenericExceptions()[0]);
		assertEquals("rejected", record.getValue("name"), "the value stays for another try");
	}

	@Test
	void aFailedRecordIsSavedOnTheNextTryWhenItIsAccepted() throws Exception {
		fixture.answerUpdatesWith(
				statements -> new Object[] { new ServoyException(ServoyException.DATA_INTEGRITY_VIOLATION) });
		IRecordInternal record = changed(0, "second try");
		assertEquals(ISaveConstants.SAVE_FAILED, editRecordList.stopEditing(true));

		fixture.answerUpdatesWith(statements -> statements);
		assertEquals(ISaveConstants.STOPPED, editRecordList.stopEditing(true, record.getParentFoundSet()),
				"the failed records are tried again");
		assertEquals(0, editRecordList.getFailedRecords().length);
		assertNull(record.getRawData().getLastException());
	}

	@Test
	void aFailingDataServerFailsTheSaveWithoutReportingAScriptSave() throws Exception {
		fixture.answerUpdatesWith(statements -> {
			throw new IllegalStateException("database down");
		});
		IRecordInternal record = changed(1, "lost");
		assertEquals(ISaveConstants.SAVE_FAILED, editRecordList.stopEditing(true));
		assertEquals("lost", record.getValue("name"));
		verify(fsm.getApplication(), never()).handleException(anyString(), any(Exception.class));
	}

	@Test
	void aNonScriptSaveReportsTheFailureToTheApplication() throws Exception {
		fixture.answerUpdatesWith(statements -> {
			throw new IllegalStateException("database down");
		});
		changed(1, "reported");
		assertEquals(ISaveConstants.SAVE_FAILED, editRecordList.stopEditing(false));
		verify(fsm.getApplication()).handleException(any(), any(ServoyException.class));
	}

	@Test
	void aNullInAColumnThatDoesNotAllowItFailsValidation() throws Exception {
		((Table) fsm.getTable("mem:items")).getColumn("name").setAllowNull(false);
		IRecordInternal record = changed(0, null);

		assertEquals(ISaveConstants.VALIDATION_FAILED, editRecordList.stopEditing(true));
		assertArrayEquals(new IRecordInternal[] { record }, editRecordList.getFailedRecords());
		JSRecordMarkers markers = record.getRecordMarkers();
		assertTrue(markers.isHasErrors());
		assertEquals("name", markers.getMarkers()[0].getDataprovider());
		assertInstanceOf(DataException.class, record.getRawData().getLastException());

		fsm.setNullColumnValidatorEnabled(false);
		editRecordList.startEditing(record, false);
		assertEquals(ISaveConstants.STOPPED, editRecordList.stopEditing(true), "the null check switched off");
	}

	@Test
	void aValueLongerThanTheColumnIsCutToTheColumnLengthAndSaved() throws Exception {
		int length = ((Table) fsm.getTable("mem:items")).getColumn("name").getLength();
		IRecordInternal record = changed(0, "x".repeat(length + 1));
		assertEquals("x".repeat(length), record.getValue("name"),
				"cut when set, so the length check of the validation is not reached");
		assertNull(fsm.validateRecord(record, null));
		assertEquals(ISaveConstants.STOPPED, editRecordList.stopEditing(true));
	}

	@Test
	void aSaveIsBlockedWhileSavesAreIgnoredOrAutoSaveIsOff() throws Exception {
		IRecordInternal record = changed(0, "blocked");
		editRecordList.ignoreSave(true);
		try {
			assertEquals(ISaveConstants.AUTO_SAVE_BLOCKED, editRecordList.stopEditing(true));
		} finally {
			editRecordList.ignoreSave(false);
		}
		assertTrue(editRecordList.isEditing(record));

		editRecordList.setAutoSave(false);
		assertEquals(ISaveConstants.AUTO_SAVE_BLOCKED, editRecordList.stopEditing(false),
				"only a script may save without auto save");
		assertTrue(editRecordList.isEditing(record));
		assertEquals(ISaveConstants.STOPPED, editRecordList.stopEditing(true));
		assertFalse(editRecordList.isEditing(record));
	}

	@Test
	void saveDataOfTheFoundSetManagerSavesTheGivenRecords() throws Exception {
		IRecordInternal record = changed(0, "via manager");
		assertEquals(ISaveConstants.STOPPED, fsm.saveData(java.util.List.of(record)));
		assertFalse(editRecordList.isEditing(record));
		assertEquals(0, fsm.getFailedRecords().length);
	}
}
