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
import static org.junit.jupiter.api.Assertions.assertNull;

import java.awt.Dimension;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.StaticContentSpecLoader;
import com.servoy.j2db.scripting.CreationalPrototype;
import com.servoy.j2db.scripting.ScriptEngine;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Where a form controller finds the method of a form event and when it runs it
 * ({@link BasicFormController#executeFormMethod} and
 * {@link BasicFormController#executeFunction}): a form event may name a global
 * method or a foundset method, a foundset method is found by its uuid, a method
 * does not run in find mode unless it allows that, and a method does not run
 * after a field failed validation.
 */
@SuppressWarnings("nls")
class BasicFormControllerMethodLookupTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;
	private Form form;
	private ScriptMethod globalCounter;
	private ScriptMethod foundsetMethod;
	private HeadlessTestFormController controller;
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
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);

		solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "calls", IColumnTypes.INTEGER)
				.setDefaultValue("0");
		globalCounter = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", "count");
		globalCounter.setDeclaration("function count() { scopes.globals.calls++; return scopes.globals.calls; }");
		foundsetMethod = solution.getOrCreateTableNode("mem:items").createNewFoundsetMethod(DummyValidator.INSTANCE,
				"sizeTimesTen", null);
		foundsetMethod.setDeclaration("function sizeTimesTen() { return this.getSize() * 10; }");

		form = solution.createNewForm(DummyValidator.INSTANCE, null, "items", "mem:items", false,
				new Dimension(300, 200));
		form.createNewPart(Part.BODY, 200);
		form.createNewScriptMethod(DummyValidator.INSTANCE, "inFind")
				.setDeclaration("/** @AllowToRunInFind */ function inFind() { return 'ran'; }");
		form.createNewScriptMethod(DummyValidator.INSTANCE, "notInFind")
				.setDeclaration("function notInFind() { return 'ran'; }");

		ScriptEngine engine = fixture.useRealScriptEngine();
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

	private int calls() {
		Scriptable globals = application.getScriptEngine().getScopesScope().getGlobalScope("globals");
		return ((Number) Context.jsToJava(globals.get("calls", globals), Number.class)).intValue();
	}

	@Test
	void aFormEventMayNameAGlobalMethod() {
		form.setOnShowMethodID(globalCounter.getUUID().toString());
		Object result = controller.executeFormMethod(StaticContentSpecLoader.PROPERTY_ONSHOWMETHODID, null,
				Boolean.FALSE, false, false);
		assertEquals(1, ((Number) Context.jsToJava(result, Number.class)).intValue());
		assertEquals(1, calls());
	}

	@Test
	void aFormEventMayNameAFoundSetMethodWhenThatIsAllowed() {
		form.setOnShowMethodID(foundsetMethod.getUUID().toString());
		assertNull(controller.executeFormMethod(StaticContentSpecLoader.PROPERTY_ONSHOWMETHODID, null, Boolean.FALSE,
				false, false), "foundset methods not allowed: not found");
		Object result = controller.executeFormMethod(StaticContentSpecLoader.PROPERTY_ONSHOWMETHODID, null,
				Boolean.FALSE, false, true);
		assertEquals(20, ((Number) Context.jsToJava(result, Number.class)).intValue());
	}

	@Test
	void aFoundSetMethodIsFoundByItsUuid() {
		Object result = controller.executeFunction(foundsetMethod.getUUID().toString(), null, false, null, false, null);
		assertEquals(20, ((Number) Context.jsToJava(result, Number.class)).intValue());
	}

	@Test
	void inFindModeOnlyAMethodThatAllowsItRuns() throws Exception {
		((FoundSet) controller.getFormModel()).setFindMode();
		assertEquals("ran", controller.executeFunction("inFind", null, false, null, false, null));
		assertNull(controller.executeFunction("notInFind", null, false, null, false, null));
	}

	@Test
	void aMethodDoesNotRunAfterAFieldFailedValidationUnlessAsked() throws Exception {
		application.getRuntimeProperties().put(IServiceProvider.RT_LASTFIELDVALIDATIONFAILED_FLAG, Boolean.TRUE);
		assertNull(controller.executeFunction("scopes.globals.count", null, false, null, false, null));
		assertEquals(0, calls());
		controller.executeFunction("scopes.globals.count", null, false, null, false, null, true, true);
		assertEquals(1, calls(), "executeWhenFieldValidationFailed");
	}
}
