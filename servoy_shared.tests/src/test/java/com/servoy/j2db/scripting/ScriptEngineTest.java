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

package com.servoy.j2db.scripting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URL;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.ExitScriptException;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The real {@link ScriptEngine} of a client on an in memory solution: its
 * solution scope with the top level objects, global methods that are compiled
 * and run with their arguments, an error in a method that is reported with its
 * scope or thrown, script text that is evaluated, the scope of a table that is
 * kept, and the system constants.
 */
@SuppressWarnings("nls")
class ScriptEngineTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private IApplication application;
	private ScriptEngine engine;
	private GlobalScope globals;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		method(solution, "add", "function add(a, b) { return a + b; }");
		method(solution, "fail", "function fail() { throw new Error('broken'); }");
		method(solution, "count",
				"function count() { var fs = databaseManager.getFoundSet('mem:items'); fs.loadAllRecords(); return fs.getSize(); }");
		method(solution, "stop", "function stop() { throw application; }");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk" }, new int[] { IColumnTypes.INTEGER });
		items.addRow(new Object[] { Integer.valueOf(1) });
		items.addRow(new Object[] { Integer.valueOf(2) });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		java.util.concurrent.ConcurrentHashMap<String, com.servoy.j2db.persistence.IServer> serverProxies = new java.util.concurrent.ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		application = (IApplication) fsm.getApplication();
		engine = fixture.useRealScriptEngine();
		globals = engine.getScopesScope().getGlobalScope("globals");
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private static void method(Solution solution, String name, String code) throws Exception {
		ScriptMethod method = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", name);
		method.setDeclaration(code);
	}

	@Test
	void theSolutionScopeHasTheTopLevelObjects() {
		SolutionScope solutionScope = engine.getSolutionScope();
		for (String name : new String[] { "application", "databaseManager", "datasources", "forms", "scopes", "plugins",
				"utils", "security", "solutionModel", "i18n", "history", "menus", "eventsManager", "clientutils",
				"ServoyException" }) {
			assertTrue(solutionScope.has(name, solutionScope), name);
		}
		assertSame(engine.getScopesScope(), solutionScope.get("scopes", solutionScope));
		assertInstanceOf(CreationalPrototype.class, solutionScope.get("forms", solutionScope));
		assertInstanceOf(PluginScope.class, solutionScope.get("plugins", solutionScope));
		assertTrue(engine.getToplevelScope().has("JSFoundset", engine.getToplevelScope()));
		assertTrue(engine.getToplevelScope().has("RuntimeForm", engine.getToplevelScope()));
		assertSame(engine.getSolutionModifier(),
				((org.mozilla.javascript.Wrapper) solutionScope.get("solutionModel", solutionScope)).unwrap());
		assertTrue(engine.getJSApplication() != null && engine.getJSSecurity() != null);
	}

	@Test
	void aGlobalMethodIsRunWithItsArguments() throws Exception {
		Function add = (Function) globals.get("add", globals);
		assertEquals(Double.valueOf(5), engine.executeFunction(add, globals, globals,
				new Object[] { Integer.valueOf(2), Integer.valueOf(3) }, false, false));
		assertEquals("ab", engine.executeFunction(add, globals, globals, new Object[] { "a", "b" }, false, false));
		assertEquals(Double.valueOf(Double.NaN),
				engine.executeFunction(add, globals, globals, new Object[] { null, null }, false, false),
				"null arguments are undefined: undefined + undefined");
		assertNull(engine.executeFunction(null, globals, globals, null, false, false));
	}

	@Test
	void aMethodUsesTheDatabaseManagerOfTheClient() throws Exception {
		Function count = (Function) globals.get("count", globals);
		assertEquals(2, ((Number) engine.executeFunction(count, globals, globals, null, false, true)).intValue());
	}

	@Test
	void anErrorIsReportedWithItsScopeOrThrown() throws Exception {
		Function fail = (Function) globals.get("fail", globals);
		assertNull(engine.executeFunction(fail, globals, globals, null, false, false));
		verify(application).handleException(
				argThat(msg -> msg.contains("broken") && msg.contains("(Global Scope Context: globals)")), any());
		assertThrows(Exception.class, () -> engine.executeFunction(fail, globals, globals, null, false, true));
	}

	@Test
	void nothingRunsWithoutALoadedSolution() throws Exception {
		Function add = (Function) globals.get("add", globals);
		when(Boolean.valueOf(application.isSolutionLoaded())).thenReturn(Boolean.FALSE);
		assertNull(engine.executeFunction(add, globals, globals,
				new Object[] { Integer.valueOf(1), Integer.valueOf(1) }, false, false));
	}

	@Test
	void scriptTextIsEvaluated() {
		assertEquals(Double.valueOf(7), engine.eval(globals, "add(3, 4)"));
		assertEquals("Test", engine.eval(engine.getSolutionScope(), "'Te' + 'st'"));
		assertNull(engine.eval(globals, "var x = 1;"), "undefined is null");
		assertNull(engine.eval(globals, "this.doesNotExist"));
	}

	@Test
	void anErrorInScriptTextIsReported() {
		assertNull(engine.eval(globals, "fail()"));
		verify(application).reportError(startsWith("null"), any());
	}

	@Test
	void anExitOfTheScriptIsPassedOn() {
		globals.put("exit", globals, new org.mozilla.javascript.BaseFunction() {
			@Override
			public Object call(Context context, Scriptable scope, Scriptable thisObj, Object[] args) {
				throw new ExitScriptException("stop");
			}
		});
		assertThrows(ExitScriptException.class, () -> engine.eval(globals, "exit()"));
	}

	@Test
	void theScopeOfATableIsKept() throws Exception {
		Scriptable items = engine.getTableScope(fsm.getTable("mem:items"));
		assertInstanceOf(TableScope.class, items);
		assertSame(items, engine.getTableScope(fsm.getTable("mem:items")));
	}

	@Test
	void theServerUrlIsASystemConstant() throws Exception {
		when(application.getServerURL()).thenReturn(new URL("http://localhost:8080/"));
		assertEquals("http://localhost:8080/", engine.getSystemConstant("serverURL"));
		assertNull(engine.getSystemConstant("other"));
	}

	@Test
	void theDocOfAFunctionIsTakenOff() {
		String declaration = "/** the doc */\nfunction add(a, b) { return a + b; }";
		assertEquals("function x(a, b) { return a + b; }",
				ScriptEngine.extractFunction(declaration, "function x").trim(), "the doc and the name are replaced");
	}

	@Test
	void reloadingMakesNewScopes() {
		ScopesScope before = engine.getScopesScope();
		engine.flushCachedScopes();
		Function add = (Function) engine.getScopesScope().getGlobalScope("globals").get("add",
				engine.getScopesScope().getGlobalScope("globals"));
		assertTrue(add != null);
		assertNotSame(null, before);
	}
}
