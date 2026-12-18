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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.TableNode;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The parts of a save around the statements
 * ({@link EditRecordList#stopEditing}): a failed autosave runs the
 * onAutoSaveFailed method of the solution with the markers of the failed
 * records, a missing one is reported, a save from a script does not run it; a
 * save outside the event thread is handed to the event thread; and an after
 * update trigger that saves again goes into a nested save that sends the new
 * change.
 */
@SuppressWarnings("nls")
class EditRecordListAutoSaveFailedTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;
	private EditRecordList editRecordList;
	private final List<ISQLStatement> sent = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "failedCount", IColumnTypes.INTEGER)
				.setDefaultValue("-1");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name", "updates" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.INTEGER });
		items.addRow(new Object[] { Integer.valueOf(1), "bolt", Integer.valueOf(0) });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		editRecordList = fsm.getEditRecordList();
		fixture.answerUpdatesWith(statements -> {
			sent.addAll(List.of(statements));
			return statements;
		});
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private IRecordInternal changed(String name) throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		IRecordInternal record = foundSet.getRecord(0);
		assertTrue(editRecordList.startEditing(record, false));
		record.setValue("name", name);
		return record;
	}

	private int failedCount() {
		Scriptable globals = fsm.getApplication().getScriptEngine().getScopesScope().getGlobalScope("globals");
		return ((Number) Context.jsToJava(globals.get("failedCount", globals), Number.class)).intValue();
	}

	private void rejectAll() {
		fixture.answerUpdatesWith(
				statements -> new Object[] { new ServoyException(ServoyException.DATA_INTEGRITY_VIOLATION) });
	}

	@Test
	void aFailedAutoSaveRunsTheOnAutoSaveFailedMethodWithTheFailedMarkers() throws Exception {
		ScriptMethod onFailed = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals",
				"onAutoSaveFailed");
		onFailed.setDeclaration("function onAutoSaveFailed(markers) { scopes.globals.failedCount = markers.length; }");
		solution.setOnAutoSaveFailedMethodID(onFailed.getUUID().toString());
		fixture.useRealScriptEngine();
		changed("rejected");
		rejectAll();
		assertEquals(ISaveConstants.SAVE_FAILED, editRecordList.stopEditing(false));
		assertEquals(1, failedCount(), "one failed record");
	}

	@Test
	void aSaveFromAScriptDoesNotRunTheOnAutoSaveFailedMethod() throws Exception {
		ScriptMethod onFailed = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals",
				"onAutoSaveFailed");
		onFailed.setDeclaration("function onAutoSaveFailed(markers) { scopes.globals.failedCount = markers.length; }");
		solution.setOnAutoSaveFailedMethodID(onFailed.getUUID().toString());
		fixture.useRealScriptEngine();
		changed("rejected");
		rejectAll();
		assertEquals(ISaveConstants.SAVE_FAILED, editRecordList.stopEditing(true));
		assertEquals(-1, failedCount());
	}

	@Test
	void aMissingOnAutoSaveFailedMethodIsReported() throws Exception {
		solution.setOnAutoSaveFailedMethodID(java.util.UUID.randomUUID().toString());
		changed("rejected");
		rejectAll();
		assertEquals(ISaveConstants.SAVE_FAILED, editRecordList.stopEditing(false));
		verify(fsm.getApplication()).reportJSWarning(contains("onautosavefailed method not found for uuid"));
	}

	@Test
	void aSaveOutsideTheEventThreadIsPostponedToTheEventThread() throws Exception {
		changed("later");
		when(Boolean.valueOf(fsm.getApplication().isEventDispatchThread())).thenReturn(Boolean.FALSE);
		List<Runnable> later = new ArrayList<>();
		org.mockito.Mockito.doAnswer(invocation -> later.add(invocation.getArgument(0))).when(fsm.getApplication())
				.invokeLater(any(Runnable.class));
		assertEquals(ISaveConstants.AUTO_SAVE_BLOCKED, editRecordList.stopEditing(false));
		assertTrue(sent.isEmpty(), "nothing is sent from this thread");
		assertEquals(1, later.size(), "the save is handed to the event thread");
	}

	@Test
	void anAfterUpdateTriggerThatChangesTheRecordAgainIsSavedInANestedSave() throws Exception {
		TableNode node = solution.getOrCreateTableNode("mem:items");
		ScriptMethod afterUpdate = node.createNewFoundsetMethod(DummyValidator.INSTANCE, "afterUpdate", null);
		afterUpdate.setDeclaration(
				"function afterUpdate(record) { if (record.updates < 1) { record.updates = record.updates + 1; databaseManager.saveData(record); } }");
		node.setOnAfterUpdateMethodID(afterUpdate.getUUID().toString());
		fixture.useRealScriptEngine();
		IRecordInternal record = changed("changed");
		assertEquals(ISaveConstants.STOPPED, editRecordList.stopEditing(true));
		assertEquals(2, sent.size(), "the change and the change of the trigger: " + sent);
		assertEquals(1, ((Number) record.getValue("updates")).intValue());
	}
}
