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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.BasicFormController.JSForm;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.IFoundSetInternal;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.dataprocessing.JSDataSet;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.CreationalPrototype;
import com.servoy.j2db.scripting.ScriptEngine;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The data a form controller loads and what it gives to scripts
 * ({@link BasicFormController#loadData}): a shared foundset is used as it is, a
 * form with a separate foundset copies it, a number, a dataset or a query loads
 * the records, a dataset with an error is refused; the controller evaluates
 * script in its scope except in find mode, gives its design time properties
 * parsed, its tab sequence, part sizes and selected index through the script
 * form, and its onBeforeHide decides whether it may hide.
 */
@SuppressWarnings("nls")
class BasicFormControllerLoadDataTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;
	private ScriptEngine engine;
	private IApplication application;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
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
		application = (IApplication) fsm.getApplication();
		org.mockito.Mockito.when(application.getFormManager()).thenReturn(HeadlessTestFormController.FORM_MANAGER);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private Form form(String name, boolean separate) throws Exception {
		Form form = solution.createNewForm(DummyValidator.INSTANCE, null, name, "mem:items", false,
				new Dimension(300, 200));
		form.createNewPart(Part.BODY, 200);
		form.setUseSeparateFoundSet(separate);
		return form;
	}

	private HeadlessTestFormController controller(String name) {
		if (engine == null)
			engine = fixture.useRealScriptEngine();
		HeadlessTestFormController controller = new HeadlessTestFormController(application,
				application.getFlattenedSolution().getForm(name), name);
		controller.init();
		controller.initForJSUsage(
				(CreationalPrototype) engine.getSolutionScope().get("forms", engine.getSolutionScope()));
		return controller;
	}

	private static List<Object> names(IFoundSetInternal model) {
		List<Object> names = new ArrayList<>();
		for (int i = 0; i < model.getSize(); i++) {
			names.add(model.getRecord(i).getValue("name"));
		}
		return names;
	}

	private FoundSet loaded() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		return foundSet;
	}

	@Test
	void aSharedFormUsesAFoundSetAsItIsAndASeparateFormCopiesIt() throws Exception {
		form("shared", false);
		form("separate", true);
		HeadlessTestFormController shared = controller("shared");
		HeadlessTestFormController separate = controller("separate");
		FoundSet other = loaded();

		assertTrue(shared.loadData(other, null));
		assertSame(other, shared.getFormModel(), "a separate foundset given to a shared form is used as it is");
		assertTrue(shared.loadData(other, null), "the same foundset again");

		assertTrue(separate.loadData(other, null));
		assertNotSame(other, separate.getFormModel(), "a separate form gets a copy");
		assertEquals(List.of("bolt", "nut", "axle"), names(separate.getFormModel()));
	}

	@Test
	void aNumberADatasetOrAQueryLoadsTheRecords() throws Exception {
		form("items", false);
		HeadlessTestFormController controller = controller("items");
		assertTrue(controller.loadData(Integer.valueOf(2), null));
		assertEquals(List.of("nut"), names(controller.getFormModel()), "a pk");

		BufferedDataSet pks = new BufferedDataSet(new String[] { "pk" }, new int[] { IColumnTypes.INTEGER });
		pks.addRow(new Object[] { Integer.valueOf(1) });
		pks.addRow(new Object[] { Integer.valueOf(3) });
		assertTrue(controller.loadData(new JSDataSet(pks), null));
		assertEquals(List.of("bolt", "axle"), names(controller.getFormModel()), "a script dataset of pks");

		String table = fsm.getTable("mem:items").getSQLName();
		assertTrue(controller.loadData("select " + table + ".pk from " + table + " where " + table + ".pk > ?",
				new Object[] { Integer.valueOf(2) }));
		assertTrue(((FoundSet) controller.getFormModel()).js_hasConditions(),
				"a sql query with arguments is the search condition of the foundset");

		com.servoy.j2db.querybuilder.impl.QBSelect query = (com.servoy.j2db.querybuilder.impl.QBSelect) fsm
				.getQueryFactory().createSelect("mem:items");
		query.result().addPk();
		assertTrue(controller.loadData(query, null));
		assertEquals(3, controller.getFormModel().getSize(), "a query builder query");

		assertTrue(controller.loadData(null, null), "nothing: the form keeps a model");
	}

	@Test
	void aDatasetWithAnErrorOrABadQueryIsRefused() throws Exception {
		form("items", false);
		HeadlessTestFormController controller = controller("items");
		JSDataSet failed = new JSDataSet(new ServoyException(ServoyException.BAD_SQL_SYNTAX));
		RuntimeException refused = assertThrows(RuntimeException.class, () -> controller.loadData(failed, null));
		assertInstanceOf(ServoyException.class, refused.getCause());
		assertFalse(controller.loadData("delete from items", null), "not a select: reported and false");
	}

	@Test
	void aScriptIsEvaluatedInTheFormScopeExceptInFindMode() throws Exception {
		Form form = form("items", false);
		form.createNewScriptVariable(DummyValidator.INSTANCE, "label", IColumnTypes.TEXT).setDefaultValue("'hello'");
		HeadlessTestFormController controller = controller("items");
		controller.loadAllRecordsImpl(false);
		assertEquals("hello!", Context.jsToJava(controller.eval("label + '!'"), String.class));
		((FoundSet) controller.getFormModel()).setFindMode();
		assertNull(controller.eval("label"), "nothing is evaluated in find mode");
		assertEquals(0, controller.getElements().length, "no elements without ui");
	}

	@Test
	void theDesignTimePropertiesAreParsed() throws Exception {
		Form form = form("items", false);
		form.putCustomDesignTimeProperty("count", "3");
		form.putCustomDesignTimeProperty("title", "'orders'");
		HeadlessTestFormController controller = controller("items");
		assertEquals(3.0, ((Number) controller.getDesignTimeProperty("count")).doubleValue(),
				"a number of the script expression");
		assertEquals("orders", controller.getDesignTimeProperty("title"));
		Map<String, Object> all = controller.getDesignProperties();
		assertEquals(2, all.size());
		assertEquals("orders", all.get("title"));
		JSForm js = controller.getFormScope().getFormController().initForJSUsage(null);
		assertEquals("orders", js.js_getDesignTimeProperty("title"));
	}

	@Test
	void theScriptFormGivesTheControllerStateAndSelectsByOneBasedIndex() throws Exception {
		form("items", false);
		HeadlessTestFormController controller = controller("items");
		controller.loadAllRecordsImpl(false);
		JSForm js = controller.initForJSUsage(null);
		js.setSelectedIndex(3);
		assertEquals(2, controller.getFormModel().getSelectedIndex());
		js.setSelectedIndex(9);
		assertEquals(2, controller.getFormModel().getSelectedIndex(), "outside the records: not changed");
		assertEquals(0, js.js_getFormWidth());
		assertEquals(0, js.js_getPartHeight(Part.BODY));
		assertEquals(0, js.js_getPartYOffset(Part.BODY));
		assertEquals(0, js.jsFunction_getTabSequence().length);
		assertFalse(js.jsFunction_getDesignMode());
		assertFalse(js.js_recreateUI());
		assertFalse(js.js_focusField("name", false));
		assertNull(js.js_getFormContext());
		js.js_setReadOnly(true);
		js.setEnabled(false);
		js.js_setTabSequence(new Object[0]);
	}

	@Test
	void onBeforeHideDecidesWhetherTheFormMayHide() throws Exception {
		Form form = form("items", false);
		form.createNewScriptVariable(DummyValidator.INSTANCE, "mayHide", IColumnTypes.TEXT).setDefaultValue("'no'");
		form.createNewScriptMethod(DummyValidator.INSTANCE, "onBeforeHide")
				.setDeclaration("function onBeforeHide(event) { return mayHide == 'yes'; }");
		form.setOnBeforeHideMethodID(form.getScriptMethod("onBeforeHide").getUUID().toString());
		HeadlessTestFormController controller = controller("items");
		controller.loadAllRecordsImpl(false);
		assertFalse(controller.executePreHideSteps());
		controller.getFormScope().put("mayHide", controller.getFormScope(), "yes");
		assertTrue(controller.executePreHideSteps());
	}
}
