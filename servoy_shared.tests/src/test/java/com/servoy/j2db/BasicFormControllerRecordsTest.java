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
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Wrapper;

import com.servoy.j2db.BasicFormController.JSForm;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.IFoundSetInternal;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.CreationalPrototype;
import com.servoy.j2db.scripting.FormScope;
import com.servoy.j2db.scripting.ScriptEngine;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * More record commands of a form controller ({@link BasicFormController}):
 * duplicating, omitting, inverting and loading the omitted records, loading
 * records by pks, a foundset, a query or nothing, copying records as text, a
 * copy of the foundset, setting a value through the controller, a foundset
 * filter, saving, and showing the form, which loads its records and runs
 * onShow.
 */
@SuppressWarnings("nls")
class BasicFormControllerRecordsTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private ScriptEngine engine;
	private Form form;
	private HeadlessTestFormController controller;
	private JSForm js;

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
		form.createNewPart(Part.BODY, 200);
		form.createNewScriptVariable(DummyValidator.INSTANCE, "shows", IColumnTypes.INTEGER).setDefaultValue("0");
		form.createNewScriptVariable(DummyValidator.INSTANCE, "label", IColumnTypes.TEXT);
		form.createNewScriptMethod(DummyValidator.INSTANCE, "onShow")
				.setDeclaration("function onShow(first, event) { shows = shows + 1; }");
		form.setOnShowMethodID(form.getScriptMethod("onShow").getUUID().toString());

		engine = fixture.useRealScriptEngine();
		IApplication application = (IApplication) fsm.getApplication();
		org.mockito.Mockito.when(application.getFormManager()).thenReturn(HeadlessTestFormController.FORM_MANAGER);
		controller = new HeadlessTestFormController(application, application.getFlattenedSolution().getForm("items"),
				"items");
		controller.init();
		js = controller.initForJSUsage(
				(CreationalPrototype) engine.getSolutionScope().get("forms", engine.getSolutionScope()));
		controller.loadAllRecordsImpl(false);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private List<Object> names() {
		List<Object> names = new ArrayList<>();
		IFoundSetInternal model = controller.getFormModel();
		for (int i = 0; i < model.getSize(); i++) {
			names.add(model.getRecord(i).getValue("name"));
		}
		return names;
	}

	@Test
	void aRecordIsDuplicatedAtAPosition() throws Exception {
		js.js_setRecordIndex(2);
		assertTrue(js.js_duplicateRecord(1));
		assertEquals(4, controller.getFormModel().getSize());
		assertEquals("nut", controller.getFormModel().getRecord(0).getValue("name"), "the copy is on top");
		assertEquals(1, js.js_getRecordIndex(), "and selected");
		assertFalse(js.js_duplicateRecord(0), "positions start at 1");
	}

	@Test
	void omittedRecordsAreLeftOutAndLoadedAgain() throws Exception {
		js.js_setRecordIndex(1);
		assertTrue(js.js_omitRecord());
		assertEquals(List.of("nut", "axle"), names());
		assertTrue(js.js_loadOmittedRecords());
		assertEquals(List.of("bolt"), names(), "only the omitted ones");
	}

	@Test
	void theRecordsAreInverted() throws Exception {
		js.js_setRecordIndex(1);
		js.js_omitRecord();
		assertTrue(js.js_invertRecords());
		assertEquals(List.of(), names(), "an omit is no search condition: the inverse of all records is none");
	}

	@Test
	void recordsAreLoadedByPksAQueryOrAnotherFoundSet() throws Exception {
		BufferedDataSet pks = new BufferedDataSet(new String[] { "pk" }, new int[] { IColumnTypes.INTEGER });
		pks.addRow(new Object[] { Integer.valueOf(3) });
		assertTrue(js.js_loadRecords(pks));
		assertEquals(List.of("axle"), names());

		assertTrue(js.js_loadRecords(Integer.valueOf(2)));
		assertEquals(List.of("nut"), names());

		FoundSet other = (FoundSet) fsm.getNewFoundSet("mem:items");
		other.loadAllRecords();
		assertTrue(js.js_loadRecords(other));
		assertSame(other, controller.getFormModel(), "a separate foundset is taken over");

		assertTrue(controller.loadData(null, null));
		assertTrue(controller.getFormModel() != null);
	}

	@Test
	void recordsAreCopiedAsText() throws Exception {
		js.js_setRecordIndex(2);
		assertTrue(js.js_copyRecord().contains("nut"), js.js_copyRecord());
		String all = js.js_copyAllRecords();
		assertTrue(all.contains("bolt") && all.contains("nut") && all.contains("axle"), all);
	}

	@Test
	void aCopyOfTheFoundSetHasTheSameRecords() throws Exception {
		Object copy = js.js_duplicateFoundSet();
		assertNotSame(controller.getFormModel(), copy);
		assertEquals(3, ((IFoundSetInternal) copy).getSize());
	}

	@Test
	void aValueIsSetOnAVariableOrTheSelectedRecord() throws Exception {
		js.jsFunction_setDataProviderValue("label", "x");
		FormScope scope = controller.getFormScope();
		assertEquals("x", unwrap(scope.get("label", scope)));
		js.jsFunction_setDataProviderValue("name", "renamed");
		assertEquals("renamed", controller.getFormModel().getRecord(0).getValue("name"));
		assertTrue(js.js_saveData());
	}

	@Test
	void aFilterIsAddedToTheFoundSet() throws Exception {
		assertTrue(js.js_addFoundSetFilterParam("name", "=", "nut"));
		assertEquals(1, ((FoundSet) controller.getFormModel()).js_getFoundSetFilterParams().length);
	}

	@Test
	void allRecordsAreDeleted() throws Exception {
		fixture.answerUpdatesWith(statements -> statements);
		assertTrue(js.js_deleteAllRecords());
		assertEquals(0, controller.getFormModel().getSize());
	}

	@Test
	void showingTheFormRunsOnShow() {
		List<Runnable> later = new ArrayList<>();
		assertTrue(controller.notifyVisible(true, later, true));
		assertTrue(controller.isFormVisible());
		later.forEach(Runnable::run);
		FormScope scope = controller.getFormScope();
		assertEquals(1, ((Number) unwrap(scope.get("shows", scope))).intValue());
		assertTrue(controller.notifyVisible(true, new ArrayList<>(), true), "already visible");
	}

	private static Object unwrap(Object value) {
		return value instanceof Wrapper wrapper ? wrapper.unwrap() : value;
	}
}
