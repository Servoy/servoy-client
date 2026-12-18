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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.TableNode;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The validation of a record by the foundset manager
 * ({@link FoundSetManager#validateRecord}): the onValidate, onRecordInsert and
 * onRecordUpdate methods of the table run with the record and its markers, a
 * method that returns false marks the insert or update as failed, a method that
 * throws becomes a generic exception, a valid record gives no markers, and a
 * global method can be a trigger too.
 */
@SuppressWarnings("nls")
class FoundSetManagerValidationTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;
	private TableNode node;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		orders.addRow(new Object[] { Integer.valueOf(1), "first" });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		node = solution.getOrCreateTableNode("mem:orders");
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private String method(String name, String body) throws Exception {
		ScriptMethod method = node.createNewFoundsetMethod(DummyValidator.INSTANCE, name, null);
		method.setDeclaration("function " + name + "(record, markers, state) { " + body + " }");
		return method.getUUID().toString();
	}

	private FoundSet orders() throws Exception {
		fixture.useRealScriptEngine();
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:orders"));
		foundSet.loadAllRecords();
		return foundSet;
	}

	@Test
	void aValidRecordGivesNoMarkers() throws Exception {
		node.setOnValidateMethodID(
				method("validate", "if (record.name == 'bad') markers.report('a bad name', 'name');"));
		FoundSet foundSet = orders();
		assertNull(fsm.validateRecord(foundSet.getRecord(0), null));
		assertNull(fsm.validateRecord(null, null));
	}

	@Test
	void theValidateMethodReportsAMarkerForTheColumn() throws Exception {
		node.setOnValidateMethodID(
				method("validate", "if (record.name == 'bad') markers.report('a bad name', 'name');"));
		FoundSet foundSet = orders();
		IRecordInternal record = foundSet.getRecord(0);
		record.startEditing();
		record.setValue("name", "bad");
		JSRecordMarkers markers = fsm.validateRecord(record, "custom state");
		assertTrue(markers.isHasErrors());
		assertEquals("name", markers.getMarkers()[0].getDataprovider());
		assertEquals("a bad name", markers.getMarkers()[0].getMessage());
		assertEquals("custom state", markers.getMarkers()[0].getCustomObject());
		assertEquals(markers, record.getRecordMarkers(), "the markers are kept on the record");
	}

	@Test
	void anUpdateMethodThatReturnsFalseMarksTheUpdateAsFailed() throws Exception {
		node.setOnUpdateMethodID(method("beforeUpdate", "return record.name != 'refused';"));
		FoundSet foundSet = orders();
		IRecordInternal record = foundSet.getRecord(0);
		record.startEditing();
		record.setValue("name", "refused");
		JSRecordMarkers markers = fsm.validateRecord(record, null);
		assertTrue(markers.isOnBeforeUpdateFailed());
		assertFalse(markers.isOnBeforeInsertFailed());
		record.setValue("name", "fine");
		assertNull(fsm.validateRecord(record, null));
	}

	@Test
	void anInsertMethodThatReturnsFalseMarksTheInsertAsFailed() throws Exception {
		node.setOnInsertMethodID(method("beforeInsert", "return false;"));
		FoundSet foundSet = orders();
		IRecordInternal record = foundSet.getRecord(foundSet.newRecord(0, true));
		record.setValue("pk", Integer.valueOf(9));
		JSRecordMarkers markers = fsm.validateRecord(record, null);
		assertTrue(markers.isOnBeforeInsertFailed());
		assertFalse(markers.isOnBeforeUpdateFailed());
	}

	@Test
	void aMethodThatThrowsBecomesAGenericException() throws Exception {
		node.setOnValidateMethodID(method("validate", "throw 'not valid';"));
		FoundSet foundSet = orders();
		JSRecordMarkers markers = fsm.validateRecord(foundSet.getRecord(0), null);
		assertEquals(1, markers.getGenericExceptions().length);
		ServoyException exception = assertInstanceOf(ServoyException.class, markers.getGenericExceptions()[0]);
		assertEquals(ServoyException.RECORD_VALIDATION_FAILED, exception.getErrorCode());
	}

	@Test
	void aGlobalMethodIsATriggerToo() throws Exception {
		ScriptMethod global = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", "beforeUpdate");
		global.setDeclaration("function beforeUpdate(record) { return false; }");
		node.setOnUpdateMethodID(global.getUUID().toString());
		FoundSet foundSet = orders();
		IRecordInternal record = foundSet.getRecord(0);
		record.startEditing();
		record.setValue("name", "changed");
		assertTrue(fsm.validateRecord(record, null).isOnBeforeUpdateFailed());
		assertTrue(fsm.hasFoundsetTrigger("mem:orders",
				com.servoy.j2db.persistence.StaticContentSpecLoader.PROPERTY_ONUPDATEMETHODID));
		assertFalse(fsm.hasFoundsetTrigger("mem:orders",
				com.servoy.j2db.persistence.StaticContentSpecLoader.PROPERTY_ONDELETEMETHODID));
	}

	@Test
	void aDeletedRecordRunsTheDeleteMethod() throws Exception {
		node.setOnDeleteMethodID(method("beforeDelete", "return false;"));
		FoundSet foundSet = orders();
		IRecordInternal record = foundSet.getRecord(0);
		record.getRawData().flagExistInDB();
		record.getRawData().flagForDeletion();
		assertTrue(fsm.validateRecord(record, null).isOnBeforeUpdateFailed(),
				"a refused delete is reported as a failed update");
	}
}
