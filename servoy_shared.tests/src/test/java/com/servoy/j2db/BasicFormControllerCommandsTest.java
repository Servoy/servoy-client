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

package com.servoy.j2db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Wrapper;

import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.CreationalPrototype;
import com.servoy.j2db.scripting.FormScope;
import com.servoy.j2db.scripting.ScriptEngine;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The record commands of a form controller ({@link BasicFormController}) as the
 * menu or keyboard calls them: without a command method of the form they work
 * on the foundset (new, duplicate, delete, omit, show omitted, invert, show
 * all, find, sort), with a command method the form method runs instead and the
 * foundset is not touched.
 */
@SuppressWarnings("nls")
class BasicFormControllerCommandsTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private IApplication application;
	private ScriptEngine engine;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		FoundSetManager fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		items.addRow(new Object[] { Integer.valueOf(1), "bolt" });
		items.addRow(new Object[] { Integer.valueOf(2), "nut" });
		items.addRow(new Object[] { Integer.valueOf(3), "axle" });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);

		Form plain = solution.createNewForm(DummyValidator.INSTANCE, null, "plain", "mem:items", false,
				new Dimension(300, 200));
		plain.createNewPart(Part.BODY, 200);
		Form handled = solution.createNewForm(DummyValidator.INSTANCE, null, "handled", "mem:items", false,
				new Dimension(300, 200));
		handled.createNewPart(Part.BODY, 200);
		handled.createNewScriptVariable(DummyValidator.INSTANCE, "calls", IColumnTypes.TEXT).setDefaultValue("''");
		handled.setOnNewRecordCmdMethodID(method(handled, "OnNewRecordCmd").getUUID().toString());
		handled.setOnDuplicateRecordCmdMethodID(method(handled, "OnDuplicateRecordCmd").getUUID().toString());
		handled.setOnDeleteRecordCmdMethodID(method(handled, "OnDeleteRecordCmd").getUUID().toString());
		handled.setOnDeleteAllRecordsCmdMethodID(method(handled, "OnDeleteAllRecordsCmd").getUUID().toString());
		handled.setOnFindCmdMethodID(method(handled, "OnFindCmd").getUUID().toString());
		handled.setOnShowAllRecordsCmdMethodID(method(handled, "OnShowAllRecordsCmd").getUUID().toString());
		handled.setOnOmitRecordCmdMethodID(method(handled, "OnOmitRecordCmd").getUUID().toString());
		handled.setOnShowOmittedRecordsCmdMethodID(method(handled, "OnShowOmittedRecordsCmd").getUUID().toString());
		handled.setOnInvertRecordsCmdMethodID(method(handled, "OnInvertRecordsCmd").getUUID().toString());
		handled.setOnSortCmdMethodID(method(handled, "OnSortCmd").getUUID().toString());
		handled.setOnPrintPreviewCmdMethodID(method(handled, "OnPrintPreviewCmd").getUUID().toString());
		handled.setOnNextRecordCmdMethodID(method(handled, "OnNextRecordCmd").getUUID().toString());
		handled.setOnPreviousRecordCmdMethodID(method(handled, "OnPreviousRecordCmd").getUUID().toString());

		engine = fixture.useRealScriptEngine();
		application = (IApplication) fsm.getApplication();
		org.mockito.Mockito.when(application.getFormManager()).thenReturn(HeadlessTestFormController.FORM_MANAGER);
	}

	private static ScriptMethod method(Form form, String name) throws Exception {
		ScriptMethod method = form.createNewScriptMethod(DummyValidator.INSTANCE, name);
		method.setDeclaration("function " + name + "() { calls += '" + name + ";'; }");
		return method;
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private HeadlessTestFormController controller(String name) throws Exception {
		HeadlessTestFormController controller = new HeadlessTestFormController(application,
				application.getFlattenedSolution().getForm(name), name);
		controller.init();
		controller.initForJSUsage(
				(CreationalPrototype) engine.getSolutionScope().get("forms", engine.getSolutionScope()));
		controller.loadAllRecordsImpl(false);
		return controller;
	}

	private static Object searchCondition(BasicFormController controller) {
		return ((com.servoy.j2db.query.QuerySelect) ((com.servoy.j2db.dataprocessing.FoundSet) controller
				.getFormModel()).getQuerySelectForReading())
				.getCondition(com.servoy.j2db.dataprocessing.SQLGenerator.CONDITION_SEARCH);
	}

	private static String calls(BasicFormController controller) {
		FormScope scope = controller.getFormScope();
		Object value = scope.get("calls", scope);
		return String.valueOf(value instanceof Wrapper wrapper ? wrapper.unwrap() : value);
	}

	@Test
	void withoutCommandMethodsTheCommandsWorkOnTheFoundSet() throws Exception {
		HeadlessTestFormController controller = controller("plain");
		assertEquals(3, controller.getFormModel().getSize());
		controller.newRecord();
		assertEquals(4, controller.getFormModel().getSize());
		controller.duplicateRecord();
		assertEquals(5, controller.getFormModel().getSize());
		assertTrue(controller.deleteRecord());
		assertEquals(4, controller.getFormModel().getSize());
		application.getFoundSetManager().getEditRecordList().stopEditing(true);

		controller.loadAllRecords();
		int all = controller.getFormModel().getSize();
		controller.getFormModel().setSelectedIndex(0);
		controller.omitRecord();
		assertEquals(all - 1, controller.getFormModel().getSize());
		controller.showOmittedRecords();
		assertEquals(1, controller.getFormModel().getSize(), "only the omitted record");
		controller.loadAllRecords();
		assertEquals(all, controller.getFormModel().getSize());

		controller.sort("name desc", false);
		assertEquals("name desc", controller.getFormModel().getSort());
		controller.find();
		assertTrue(controller.isInFindMode());
		controller.getFormModel().getRecord(0).setValue("name", "nut");
		controller.performFind(false, false, true);
		assertFalse(controller.isInFindMode());
		// the in memory server does not run the search condition, so only the query is
		// checked
		assertTrue(searchCondition(controller) != null, "the find is a search condition of the query");
		controller.removeLastFound();
		assertTrue(searchCondition(controller) == null, "the last find is removed");
	}

	@Test
	void withCommandMethodsTheFormMethodsRunInstead() throws Exception {
		HeadlessTestFormController controller = controller("handled");
		controller.newRecord();
		controller.duplicateRecord();
		assertTrue(controller.deleteRecord(), "a command method that returns nothing does not stop the delete");
		assertFalse(controller.deleteAllRecords());
		controller.find();
		controller.loadAllRecords();
		controller.omitRecord();
		controller.showOmittedRecords();
		controller.invertRecords();
		controller.showSortDialog();
		controller.printPreview();
		assertEquals(
				"OnNewRecordCmd;OnDuplicateRecordCmd;OnDeleteRecordCmd;OnDeleteAllRecordsCmd;OnFindCmd;OnShowAllRecordsCmd;"
						+ "OnOmitRecordCmd;OnShowOmittedRecordsCmd;OnInvertRecordsCmd;OnSortCmd;OnPrintPreviewCmd;",
				calls(controller));
		assertEquals(3, controller.getFormModel().getSize(), "the foundset is not touched");
		assertFalse(controller.isInFindMode());
	}

	@Test
	void theMaxLengthOfADataProviderComesFromItsColumn() throws Exception {
		HeadlessTestFormController controller = controller("plain");
		BasicFormController.JSForm js = controller.initForJSUsage();
		assertTrue(js.js_getDataProviderMaxLength("name") >= 0);
		assertEquals(0, js.js_getDataProviderMaxLength("missing"));
		assertEquals(0, js.js_getDataProviderMaxLength(null));
	}
}
