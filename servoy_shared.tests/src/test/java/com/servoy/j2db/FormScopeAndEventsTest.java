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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;

import java.awt.Dimension;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.NativeJavaArray;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.Wrapper;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.base.query.IQueryConstants;
import com.servoy.j2db.BasicFormController.JSForm;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.QueryAggregate;
import com.servoy.j2db.scripting.CreationalPrototype;
import com.servoy.j2db.scripting.FormScope;
import com.servoy.j2db.scripting.ScriptEngine;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The scope of a form ({@link FormScope}) and the events of its controller: the
 * names it lists for a script (data providers with aggregates, methods,
 * relations, variables), its context for the debugger, onHide and onUnload, the
 * search command method, the commands that run the method of the form or their
 * default, loading records by the arguments of a script, and
 * application.showForm.
 */
@SuppressWarnings("nls")
class FormScopeAndEventsTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private IApplication application;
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
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		BufferedDataSet parts = new BufferedDataSet(new String[] { "partpk", "itempk" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER });
		fsm.insertToDataSource("parts", parts, null, new WrappedObjectReference<String[]>(new String[] { "partpk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, "items_to_parts", "mem:items",
				"mem:parts", IQueryConstants.INNER_JOIN);
		relation.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:items")).getColumn("pk"),
				IBaseSQLCondition.EQUALS_OPERATOR, ((Table) fsm.getTable("mem:parts")).getColumn("itempk"));
		solution.createNewAggregateVariable(DummyValidator.INSTANCE, fsm.getTable("mem:items"), "item_count",
				QueryAggregate.COUNT, "pk");

		form = solution.createNewForm(DummyValidator.INSTANCE, null, "items", "mem:items", false,
				new Dimension(300, 200));
		form.createNewPart(Part.BODY, 200);
		form.createNewScriptVariable(DummyValidator.INSTANCE, "events", IColumnTypes.TEXT).setDefaultValue("''");
		method("onHide", "function onHide(event) { events += 'hide;'; return true; }");
		method("onUnLoad", "function onUnLoad(event) { events += 'unload;'; }");
		method("onSearch", "function onSearch(clear, reduce) { events += 'search;'; return 42; }");
		method("onNew", "function onNew(event) { events += 'new;'; }");
		method("onFind", "function onFind(event) { events += 'find;'; }");
		form.setOnHideMethodID(form.getScriptMethod("onHide").getUUID().toString());
		form.setOnUnLoadMethodID(form.getScriptMethod("onUnLoad").getUUID().toString());

		engine = fixture.useRealScriptEngine();
		application = (IApplication) fsm.getApplication();
		org.mockito.Mockito.when(application.getFormManager()).thenReturn(HeadlessTestFormController.FORM_MANAGER);
		controller = newController();
		js = controller.initForJSUsage();
		controller.loadAllRecordsImpl(false);
	}

	private HeadlessTestFormController newController() {
		HeadlessTestFormController formController = new HeadlessTestFormController(application,
				application.getFlattenedSolution().getForm("items"), "items");
		formController.init();
		formController.initForJSUsage(
				(CreationalPrototype) engine.getSolutionScope().get("forms", engine.getSolutionScope()));
		return formController;
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private void method(String name, String code) throws Exception {
		form.createNewScriptMethod(DummyValidator.INSTANCE, name).setDeclaration(code);
	}

	private String events() {
		FormScope scope = controller.getFormScope();
		Object value = scope.get("events", scope);
		return String.valueOf(value instanceof Wrapper wrapper ? wrapper.unwrap() : value);
	}

	private static Set<Object> names(Object array) {
		return Set.copyOf(Arrays.asList((Object[]) assertInstanceOf(NativeJavaArray.class, array).unwrap()));
	}

	@Test
	void theNamesAScriptCanAskFor() {
		FormScope scope = controller.getFormScope();
		assertEquals(Set.of("pk", "name", "item_count"), names(scope.get("alldataproviders", scope)),
				"columns and aggregates");
		assertEquals(Set.of("onHide", "onUnLoad", "onSearch", "onNew", "onFind"),
				names(scope.get("allmethods", scope)));
		assertEquals(Set.of("items_to_parts"), names(scope.get("allrelations", scope)));
		assertEquals(Set.of("events"), names(scope.get("allvariables", scope)));
		assertEquals("items", scope.getScopeName());
		assertSame(controller, scope.getFormController());
		assertTrue(scope.toString().contains("items"), scope.toString());
	}

	@Test
	void theContextForTheDebugger() {
		Scriptable context = controller.getFormScope().getContextScriptable();
		List<Object> ids = Arrays.asList(context.getIds());
		assertTrue(ids.contains("controller") && ids.contains("foundset") && ids.contains("events")
				&& ids.contains("name"), ids.toString());
		assertEquals("LocalFormContext", context.getClassName());
	}

	@Test
	void aFormIsAnInstanceOfItsOwnScope() {
		FormScope scope = controller.getFormScope();
		assertTrue(scope.hasInstance(scope));
		assertFalse(scope.hasInstance(engine.getSolutionScope()));
	}

	@Test
	void hidingAShownFormRunsOnHide() {
		List<Runnable> later = new ArrayList<>();
		controller.notifyVisible(true, later, true);
		later.forEach(Runnable::run);
		assertTrue(controller.notifyVisible(false, new ArrayList<>(), false));
		assertFalse(controller.isFormVisible());
		assertEquals("hide;", events());
	}

	@Test
	void unloadingRunsOnUnloadAndDropsTheFoundSet() {
		controller.unload();
		assertEquals("unload;", events());
		assertTrue(controller.getFormModel() == null);
	}

	@Test
	void theSearchCommandMethodGivesTheCount() throws Exception {
		form.setOnSearchCmdMethodID(form.getScriptMethod("onSearch").getUUID().toString());
		js.js_find();
		assertEquals(42, controller.performFind(true, false, false));
		assertEquals("search;", events());
		controller.setMode(com.servoy.j2db.IModeManager.EDIT_MODE);
		assertEquals(2, controller.performFind(true, false, false), "not in find mode: the size");
	}

	@Test
	void aCommandRunsTheMethodOfTheFormOrItsDefault() throws Exception {
		controller.newRecord();
		assertEquals(3, controller.getFormModel().getSize(), "no method: a new record");
		form.setOnNewRecordCmdMethodID(form.getScriptMethod("onNew").getUUID().toString());
		controller.newRecord();
		assertEquals(3, controller.getFormModel().getSize());
		assertEquals("new;", events());

		controller.find();
		assertTrue(controller.isInFindMode(), "no method: find mode");
		controller.setMode(com.servoy.j2db.IModeManager.EDIT_MODE);
		form.setOnFindCmdMethodID(form.getScriptMethod("onFind").getUUID().toString());
		controller.find();
		assertEquals("new;find;", events());
	}

	@Test
	void recordsAreLoadedByTheArgumentsOfAScript() throws Exception {
		assertTrue(js.js_loadRecords(new Object[] { Integer.valueOf(2) }));
		assertEquals(1, controller.getFormModel().getSize());
		assertThrows(IllegalArgumentException.class, () -> js.js_loadRecords(new Object[0]));
		assertThrows(IllegalArgumentException.class, () -> js.js_loadRecords(new Object[] { Boolean.TRUE }));
	}

	@Test
	void anErrorInAFormMethodIsReported() throws Exception {
		method("broken", "function broken(event) { throw new Error('x'); }");
		form.setOnShowMethodID(form.getScriptMethod("broken").getUUID().toString());
		HeadlessTestFormController other = newController();
		other.executeFormMethod(com.servoy.j2db.persistence.StaticContentSpecLoader.PROPERTY_ONSHOWMETHODID, null,
				Boolean.FALSE, false, false);
		verify(application, org.mockito.Mockito.atLeastOnce()).handleException(anyString(), any());
	}

	@Test
	void applicationShowsAFormByItsControllerScopeOrName() {
		List<String> shown = new ArrayList<>();
		IBasicFormManager formManager = (IBasicFormManager) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { IBasicFormManager.class }, (proxy, method, args) -> {
					if ("showFormInCurrentContainer".equals(method.getName()))
						shown.add((String) args[0]);
					if ("leaseFormPanel".equals(method.getName()))
						return "items".equals(args[0]) ? controller : null;
					return method.getReturnType() == boolean.class ? Boolean.FALSE : null;
				});
		org.mockito.Mockito.when(application.getFormManager()).thenReturn(formManager);
		com.servoy.j2db.scripting.JSApplication jsApplication = engine.getJSApplication();
		jsApplication.js_showForm(controller);
		jsApplication.js_showForm(controller.getFormScope());
		jsApplication.js_showForm(js);
		jsApplication.js_showForm("items");
		jsApplication.js_showForm(Integer.valueOf(1));
		assertEquals(List.of("items", "items", "items", "items"), shown, "anything else shows nothing");
		assertFalse(jsApplication.js_isFormInWindow("items"), "a form ui that is no window");
		assertFalse(jsApplication.js_isFormInDialog("unknown"));
	}
}
