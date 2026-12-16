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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.IPrepareForSave;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The {@link EditRecordList} of a foundset manager on an in memory datasource:
 * which records are being edited, per foundset, saving them, rolling them back,
 * the prepare for save listeners, the auto save switch, the records a form has
 * already tested and the deleted records.
 */
@SuppressWarnings("nls")
class EditRecordListEditingTest {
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

	private static IPrepareForSave prepareForSave(java.util.function.BooleanSupplier allow) {
		return new IPrepareForSave() {
			public boolean prepareForSave(boolean looseFocus) {
				return allow.getAsBoolean();
			}

			public boolean recordEditStart(IRecordInternal record) {
				return true;
			}
		};
	}

	private IRecordInternal changed(FoundSet foundSet, int index, String name) {
		IRecordInternal record = foundSet.getRecord(index);
		assertTrue(editRecordList.startEditing(record, false));
		record.setValue("name", name);
		return record;
	}

	@Test
	void aRecordInEditIsListedForItsFoundSet() throws Exception {
		FoundSet foundSet = items();
		FoundSet other = items();
		assertFalse(editRecordList.isEditing());
		IRecordInternal record = changed(foundSet, 0, "changed");

		assertTrue(editRecordList.isEditing());
		assertTrue(editRecordList.isEditing(record));
		assertFalse(editRecordList.isEditing(foundSet.getRecord(1)));
		assertArrayEquals(new IRecordInternal[] { record }, editRecordList.getEditedRecords(foundSet));
		assertEquals(0, editRecordList.getEditedRecords(other).length, "another foundset");
		assertArrayEquals(new IRecordInternal[] { record },
				editRecordList.getEditedRecords((com.servoy.j2db.dataprocessing.IFoundSet) null), "all foundsets");
		assertTrue(editRecordList.hasEditedRecords(foundSet));
		assertFalse(editRecordList.hasEditedRecords(other));
		assertArrayEquals(new IRecordInternal[] { record }, editRecordList.getEditedRecords());
	}

	@Test
	void anUnchangedRecordIsNoLongerInEditOnceTested() throws Exception {
		FoundSet foundSet = items();
		IRecordInternal record = foundSet.getRecord(0);
		editRecordList.startEditing(record, false);
		assertTrue(editRecordList.isEditing(record));
		assertFalse(editRecordList.hasEditedRecords(foundSet), "nothing changed, it is stopped");
		assertFalse(editRecordList.isEditing(record));
	}

	@Test
	void savingStopsTheEditAndKeepsTheValue() throws Exception {
		FoundSet foundSet = items();
		IRecordInternal record = changed(foundSet, 1, "saved");
		assertEquals(ISaveConstants.STOPPED, editRecordList.stopEditing(true));
		assertFalse(editRecordList.isEditing());
		assertEquals("saved", record.getValue("name"));
		assertEquals(0, editRecordList.getFailedRecords().length);
		assertEquals(ISaveConstants.STOPPED, editRecordList.stopIfEditing(foundSet), "nothing to stop");
	}

	@Test
	void onlyTheGivenRecordIsSaved() throws Exception {
		FoundSet foundSet = items();
		IRecordInternal first = changed(foundSet, 0, "first");
		IRecordInternal second = changed(foundSet, 1, "second");
		assertEquals(ISaveConstants.STOPPED, editRecordList.stopEditing(true, first));
		assertFalse(editRecordList.isEditing(first));
		assertTrue(editRecordList.isEditing(second));
	}

	@Test
	void aRollbackRestoresTheOldValues() throws Exception {
		FoundSet foundSet = items();
		IRecordInternal record = changed(foundSet, 0, "rolled back");
		editRecordList.rollbackRecords();
		assertFalse(editRecordList.isEditing());
		assertEquals("bolt", record.getValue("name"));
	}

	@Test
	void aRollbackOfSomeRecordsKeepsTheOthersInEdit() throws Exception {
		FoundSet foundSet = items();
		IRecordInternal first = changed(foundSet, 0, "first");
		IRecordInternal second = changed(foundSet, 1, "second");
		editRecordList.rollbackRecords(List.of(first), false, null);
		assertEquals("bolt", first.getValue("name"));
		assertEquals("second", second.getValue("name"));
		assertTrue(editRecordList.isEditing(second));
	}

	@Test
	void aPrepareForSaveListenerCanStopTheSave() throws Exception {
		boolean[] allow = { false };
		IPrepareForSave listener = prepareForSave(() -> allow[0]);
		editRecordList.addPrepareForSave(listener);
		assertEquals(ISaveConstants.VALIDATION_FAILED, editRecordList.prepareForSave(true));
		allow[0] = true;
		assertEquals(ISaveConstants.STOPPED, editRecordList.prepareForSave(true));
		allow[0] = false;
		editRecordList.removePrepareForSave(listener);
		assertEquals(ISaveConstants.STOPPED, editRecordList.prepareForSave(true), "the listener is removed");
	}

	@Test
	void switchingAutoSaveOnSavesTheEditedRecords() throws Exception {
		assertTrue(editRecordList.getAutoSave());
		assertTrue(editRecordList.setAutoSave(false));
		assertFalse(editRecordList.getAutoSave());
		IRecordInternal record = changed(items(), 0, "kept");
		assertTrue(editRecordList.isEditing(record));
		assertTrue(editRecordList.setAutoSave(true));
		assertTrue(editRecordList.getAutoSave());
		assertFalse(editRecordList.isEditing(record), "saved when auto save goes on");
	}

	@Test
	void aRecordTestedByAFormIsNoLongerUnmarkedForThatForm() throws Exception {
		FoundSet foundSet = items();
		IRecordInternal record = changed(foundSet, 0, "tested");
		IPrepareForSave form = prepareForSave(() -> true);
		IPrepareForSave otherForm = prepareForSave(() -> true);
		assertArrayEquals(new IRecordInternal[] { record }, editRecordList.getUnmarkedEditedRecords(foundSet, form));
		editRecordList.markRecordTested(record, form);
		editRecordList.markRecordTested(record, form);
		assertEquals(0, editRecordList.getUnmarkedEditedRecords(foundSet, form).length);
		assertArrayEquals(new IRecordInternal[] { record },
				editRecordList.getUnmarkedEditedRecords(foundSet, otherForm));
		editRecordList.removeAllMarkRecords(form);
		assertArrayEquals(new IRecordInternal[] { record }, editRecordList.getUnmarkedEditedRecords(foundSet, form),
				"the marks are removed");
	}

	@Test
	void aDeletedRecordIsInTheEditedRecordsUntilRolledBack() throws Exception {
		FoundSet foundSet = items();
		IRecordInternal record = foundSet.getRecord(0);
		assertTrue(editRecordList.addDeletedRecord(record, null));
		assertTrue(editRecordList.addDeletedRecord(record, null), "already deleted");
		assertTrue(record.getRawData().isFlaggedForDeletion());
		assertTrue(java.util.Arrays.asList(editRecordList.getEditedRecords(foundSet)).contains(record));
		editRecordList.rollbackRecords();
		assertFalse(record.getRawData().isFlaggedForDeletion());
	}

	@Test
	void aNullRecordCannotBeEditedOrDeleted() {
		assertThrows(IllegalArgumentException.class, () -> editRecordList.startEditing(null, false));
		assertThrows(IllegalArgumentException.class, () -> editRecordList.addDeletedRecord(null, null));
	}

	@Test
	void theRecordsOfADatasourceAreRemoved() throws Exception {
		IRecordInternal record = changed(items(), 0, "removed");
		assertTrue(editRecordList.removeRecords("mem:items"));
		assertFalse(editRecordList.isEditing(record));
		assertFalse(editRecordList.removeRecords("mem:items"), "nothing left");
	}

	@Test
	void initClearsTheEditsAndSwitchesAutoSaveOn() throws Exception {
		editRecordList.setAutoSave(false);
		IRecordInternal record = changed(items(), 0, "cleared");
		editRecordList.init();
		assertFalse(editRecordList.isEditing(record));
		assertTrue(editRecordList.getAutoSave());
		assertSame(editRecordList, fsm.getEditRecordList());
	}
}
