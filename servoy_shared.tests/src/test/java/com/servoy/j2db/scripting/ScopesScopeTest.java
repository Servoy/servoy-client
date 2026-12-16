/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2024 Servoy BV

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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IScriptProvider;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.ScriptVariable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * The {@link ScopesScope} that holds the global scopes of a solution: a scope
 * is created when it is first asked for, the values of a scope are reached by
 * scope and name, a method of a scope is executed through the script engine,
 * deeplinks are only executed when they are allowed, and what happens when the
 * scopes are reloaded or destroyed.
 */
@SuppressWarnings("nls")
class ScopesScopeTest {
	private Context cx;
	private Solution solution;
	private IApplication application;
	private IExecutingEnviroment engine;
	private Function compiled;
	private ScopesScope scopes;
	private final Properties settings = new Properties();
	private ScriptMethod hello;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemRepository.newSolution("crm");
		ScriptVariable counter = solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "counter",
				IColumnTypes.INTEGER);
		counter.setDefaultValue("5");
		solution.createNewScriptVariable(DummyValidator.INSTANCE, "reports", "title", IColumnTypes.TEXT)
				.setDefaultValue("'Annual'");
		hello = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", "hello");
		hello.setDeclaration("function hello() { return 1; }");
		FlattenedSolution flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		// like a client after it loaded the solution: persists created later reach the
		// persist index
		com.servoy.j2db.IPersistIndex index = com.servoy.j2db.PersistIndexCache.getPersistIndex(solution, null);
		solution.getChangeHandler().addIPersistListener(
				(com.servoy.j2db.persistence.IItemChangeListener<com.servoy.j2db.persistence.IPersist>) index);
		application = mock(IApplication.class);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		when(application.getSettings()).thenReturn(settings);
		compiled = mock(Function.class);
		engine = mock(IExecutingEnviroment.class);
		when(engine.compileFunction(any(IScriptProvider.class), any(Scriptable.class))).thenReturn(compiled);
		scopes = new ScopesScope(cx.initStandardObjects(), engine, application);
	}

	@AfterEach
	void tearDown() {
		Context.exit();
	}

	@Test
	void aScopeIsCreatedWhenItIsFirstAskedFor() throws Exception {
		assertEquals(0, scopes.getIds().length);
		GlobalScope globals = scopes.getGlobalScope("globals");
		assertEquals("globals", globals.getScopeName());
		assertTrue(globals.isInitialized());
		assertSame(globals, scopes.getGlobalScope("globals"), "kept");
		assertSame(globals, scopes.getGlobalScope(null), "no name is the globals scope");
		assertEquals(1, scopes.getIds().length);

		assertSame(scopes.getGlobalScope("reports"), scopes.get("reports", scopes), "found by name through the scope");
		assertEquals(2, scopes.getIds().length);
		assertEquals(Scriptable.NOT_FOUND, scopes.get("nothing", scopes));
		assertTrue(scopes.toString().contains("globals"));
		assertNotNull(scopes.getModificationSubject());
	}

	@Test
	void theGlobalsScopeCanBeCreatedUpFront() throws Exception {
		scopes.createGlobalsScope();
		assertEquals(1, scopes.getIds().length);
		assertEquals("globals", scopes.getIds()[0]);
	}

	@Test
	void theValueOfAVariableIsFoundByScopeAndName() throws Exception {
		assertEquals(5, ((Number) scopes.get("globals", "counter")).intValue());
		assertEquals("Annual", scopes.get("reports", "title"));
		assertEquals("Annual", scopes.get(null, "scopes.reports.title"), "a full name carries its scope");
		assertEquals("Annual", scopes.get("reports", "scopes.reports.title"));
		assertEquals(Scriptable.NOT_FOUND, scopes.get("globals", "missing"));
	}

	@Test
	void aMethodOfAScopeIsExecutedThroughTheScriptEngine() throws Exception {
		when(engine.executeFunction(eq(compiled), any(), any(), any(Object[].class), anyBoolean(), anyBoolean()))
				.thenReturn("result");
		assertEquals("result", scopes.executeGlobalFunction("globals", "hello", new Object[] { "a" }, true, false));
		verify(engine).executeFunction(eq(compiled), any(), any(), any(Object[].class), eq(true), eq(false));
		assertNull(scopes.executeGlobalFunction("globals", "counter", null, false, false),
				"a variable is not a function");
		assertNull(scopes.executeGlobalFunction("globals", "missing", null, false, false));
	}

	@Test
	void aDeeplinkIsOnlyExecutedWhenItIsAllowed() throws Exception {
		List<Object[]> calls = new ArrayList<>();
		when(engine.executeFunction(eq(compiled), any(), any(), any(Object[].class), anyBoolean(), anyBoolean()))
				.thenAnswer(invocation -> {
					calls.add(invocation.getArgument(3));
					return "done";
				});
		when(application.getApplicationType()).thenReturn(IApplication.NG_CLIENT);

		assertNull(scopes.executeDeeplink("scopes.globals.hello", new Object[] { "x" }), "not annotated as a deeplink");
		assertEquals(0, calls.size());

		settings.setProperty("servoy.legacy.deeplinks", "true");
		assertEquals("done", scopes.executeDeeplink("scopes.globals.hello", new Object[] { "x" }),
				"legacy deeplinks run any method");
		assertEquals(1, calls.size());
		settings.remove("servoy.legacy.deeplinks");

		when(application.getApplicationType()).thenReturn(IApplication.HEADLESS_CLIENT);
		assertEquals("done", scopes.executeDeeplink("scopes.globals.hello", new Object[] { "y" }),
				"a headless client runs any method");
		assertEquals(2, calls.size());
		assertNull(scopes.executeDeeplink("scopes.globals.missing", null));
	}

	@Test
	void reloadingTheScopesPicksUpNewVariablesAndMethods() throws Exception {
		GlobalScope globals = scopes.getGlobalScope("globals");
		solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "later", IColumnTypes.TEXT)
				.setDefaultValue("'new'");
		assertEquals(Scriptable.NOT_FOUND, globals.get("later", globals), "the scope does not know it yet");
		scopes.reloadVariablesAndScripts();
		assertEquals("new", globals.get("later"));
		assertEquals(5, ((Number) globals.get("counter")).intValue(), "an existing value is kept");
	}

	@Test
	void destroyingTheScopesDestroysTheGlobalScopes() throws Exception {
		GlobalScope globals = scopes.getGlobalScope("globals");
		scopes.destroy();
		assertTrue(globals.getClassName().startsWith("DestroyedScope"));
		assertFalse(globals.getModificationSubject().hasListeners());
	}
}
