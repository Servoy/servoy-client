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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.verify;

import java.awt.Dimension;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Wrapper;

import com.servoy.j2db.BasicFormController.JSForm;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.IFoundSetInternal;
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
 * The part of a form controller that every client shares
 * ({@link BasicFormController}), on a real script engine with an in memory
 * datasource: the form scope with its variables, methods and the foundset, form
 * and global methods run by name, the onLoad method run once, the record
 * commands of the controller and its properties.
 */
@SuppressWarnings("nls")
class BasicFormControllerTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private IApplication application;
	private ScriptEngine engine;
	private Form form;
	private HeadlessTestFormController controller;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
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

		form = solution.createNewForm(DummyValidator.INSTANCE, null, "items", "mem:items", false,
				new Dimension(300, 200));
		form.createNewPart(Part.HEADER, 40);
		form.createNewPart(Part.BODY, 200);
		form.createNewScriptVariable(DummyValidator.INSTANCE, "loads", IColumnTypes.INTEGER).setDefaultValue("0");
		formMethod("describe", "function describe(prefix) { return prefix + foundset.getSize() + ':' + name; }");
		formMethod("onLoad", "function onLoad(event) { loads = loads + 1; }");
		form.setOnLoadMethodID(form.getScriptMethod("onLoad").getUUID().toString());
		formMethod("fail", "function fail() { throw new Error('broken'); }");
		ScriptMethod global = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", "twice");
		global.setDeclaration("function twice(x) { return x * 2; }");

		engine = fixture.useRealScriptEngine();
		application = (IApplication) fsm.getApplication();
		org.mockito.Mockito.when(application.getFormManager()).thenReturn(HeadlessTestFormController.FORM_MANAGER);
		controller = new HeadlessTestFormController(application, application.getFlattenedSolution().getForm("items"),
				"items");
		controller.init();
		controller.initForJSUsage(
				(CreationalPrototype) engine.getSolutionScope().get("forms", engine.getSolutionScope()));
		controller.loadAllRecordsImpl(false);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private void formMethod(String name, String code) throws Exception {
		form.createNewScriptMethod(DummyValidator.INSTANCE, name).setDeclaration(code);
	}

	private static Object unwrap(Object value) {
		return value instanceof Wrapper wrapper ? wrapper.unwrap() : value;
	}

	@Test
	void theFormScopeHasItsFoundSetVariablesAndController() throws Exception {
		FormScope scope = controller.getFormScope();
		assertSame(controller.getFormModel(), unwrap(scope.get("foundset", scope)));
		assertEquals(Integer.valueOf(0), unwrap(scope.get("loads", scope)));
		assertTrue(unwrap(scope.get("controller", scope)) instanceof JSForm);
		CreationalPrototype forms = (CreationalPrototype) engine.getSolutionScope().get("forms",
				engine.getSolutionScope());
		assertSame(scope, forms.get("items", forms), "registered under its name");
		assertEquals(3, controller.getFormModel().getSize());
		assertTrue(controller.isShowingData());
		assertEquals("mem:items", controller.getDataSource());
		assertEquals("items", controller.getName());
		assertSame(form.getUUID(), controller.getForm().getUUID());
	}

	@Test
	void aFormMethodRunsInTheFormScopeOnTheSelectedRecord() {
		controller.getFormModel().setSelectedIndex(1);
		assertEquals("n=3:nut",
				controller.executeFunction("describe", new Object[] { "n=" }, false, null, false, null));
		assertEquals(Double.valueOf(10), controller.executeFunction("scopes.globals.twice",
				new Object[] { Integer.valueOf(5) }, false, null, false, null), "a global method by its scope");
		assertEquals(Double.valueOf(4),
				controller.executeFunction(
						application.getFlattenedSolution().getScriptMethod(null, "twice").getUUID().toString(),
						new Object[] { Integer.valueOf(2) }, false, null, false, null),
				"a global method by its uuid");
	}

	@Test
	void anUnknownOrFailingMethodIsReported() throws Exception {
		assertNull(controller.executeFunction("missing", null, false, "button", false, null));
		verify(application).reportJSError(contains("Could not find function 'missing' for form items"), any());
		assertThrows(IllegalArgumentException.class,
				() -> controller.executeFunction("missing", null, false, null, false, null, true, false, true));
		assertNull(controller.executeFunction("fail", null, false, null, false, null));
		verify(application).handleException(contains("broken"), any());
	}

	@Test
	void onLoadRunsOnce() {
		controller.executeOnLoadMethod();
		controller.executeOnLoadMethod();
		FormScope scope = controller.getFormScope();
		assertEquals(1, ((Number) unwrap(scope.get("loads", scope))).intValue());
	}

	@Test
	void theRecordCommandsOfTheController() throws Exception {
		JSForm js = controller.initForJSUsage();
		assertEquals(3, js.js_getMaxRecordIndex());
		js.js_setRecordIndex(2);
		assertEquals(2, js.js_getRecordIndex());
		assertEquals(2, js.getSelectedIndex(), "one based too");
		assertEquals(1, controller.getFormModel().getSelectedIndex(), "the foundset is zero based");
		assertTrue(js.js_newRecord());
		assertEquals(4, controller.getFormModel().getSize());
		assertEquals(0, controller.getFormModel().getSelectedIndex(), "a new record on top");
		assertTrue(js.js_deleteRecord());
		assertEquals(3, controller.getFormModel().getSize());
		js.js_sort("name asc");
		assertEquals("name asc", controller.getFormModel().getSort());
		assertTrue(js.js_loadAllRecords());
	}

	@Test
	void findModeSearchesTheFoundSet() throws Exception {
		JSForm js = controller.initForJSUsage();
		assertTrue(js.js_find());
		assertTrue(controller.isInFindMode());
		controller.getFormModel().getRecord(0).setValue("name", "nut");
		assertTrue(js.js_search() > 0);
		assertFalse(controller.isInFindMode());
		assertNotNull(
				((com.servoy.j2db.query.QuerySelect) controller.getFormModel().getQuerySelectForReading())
						.getCondition(com.servoy.j2db.dataprocessing.SQLGenerator.CONDITION_SEARCH),
				"the find is a search condition of the query");
	}

	@Test
	void thePropertiesOfTheController() {
		JSForm js = controller.initForJSUsage();
		assertEquals("items", js.getName());
		assertEquals("mem:items", js.getDataSource());
		assertTrue(js.getEnabled());
		assertFalse(js.js_getReadOnly());
		js.js_setView(1);
		assertEquals(1, js.js_getView());
		js.js_setView(2);
		assertEquals(1, js.js_getView(), "only record (0) and list (1) views can be set");
		assertTrue(js.toString().contains("items"), js.toString());
		assertEquals("bolt", unwrap(js.jsFunction_getDataProviderValue("name")), "of the selected record");
	}

	@Test
	void aDestroyedControllerHasNoScope() {
		IFoundSetInternal model = controller.getFormModel();
		assertNotNull(model);
		controller.destroy();
		assertTrue(controller.isDestroyed());
		CreationalPrototype forms = (CreationalPrototype) engine.getSolutionScope().get("forms",
				engine.getSolutionScope());
		assertFalse(java.util.Arrays.asList(forms.getInitializedIds()).contains("items"));
	}
}
