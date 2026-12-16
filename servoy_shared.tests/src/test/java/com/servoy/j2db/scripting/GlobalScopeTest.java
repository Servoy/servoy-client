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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Date;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.Wrapper;

import com.servoy.j2db.ExitScriptException;
import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IServiceProvider;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IScriptProvider;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.ScriptVariable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * The {@link GlobalScope} of a scope of a solution in memory: the variables
 * that are created from the solution with their types and default values, the
 * conversion of what a script assigns to them, the methods that are compiled
 * when they are first used, the lists of names it answers for a script, and
 * what happens after it is destroyed.
 */
@SuppressWarnings("nls")
class GlobalScopeTest {
	private Context cx;
	private Solution solution;
	private ScriptVariable counter;
	private ScriptVariable label;
	private ScriptMethod hello;
	private IExecutingEnviroment engine;
	private Function compiled;
	private GlobalScope scope;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemRepository.newSolution("crm");
		counter = solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "counter", IColumnTypes.INTEGER);
		counter.setDefaultValue("5");
		label = solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "label", IColumnTypes.TEXT);
		label.setDefaultValue("'abc'");
		solution.createNewScriptVariable(DummyValidator.INSTANCE, "other", "elsewhere", IColumnTypes.TEXT);
		hello = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", "hello");
		hello.setDeclaration("function hello() { return 1; }");
		FlattenedSolution flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		IServiceProvider application = mock(IServiceProvider.class);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		compiled = mock(Function.class);
		engine = mock(IExecutingEnviroment.class);
		when(engine.compileFunction(any(IScriptProvider.class), any(Scriptable.class))).thenReturn(compiled);
		scope = new GlobalScope(cx.initStandardObjects(), "globals", engine, application);
	}

	@AfterEach
	void tearDown() {
		Context.exit();
	}

	@Test
	void theVariablesOfTheScopeAreCreatedWithTheirDefaultValues() throws Exception {
		assertFalse(scope.isInitialized());
		scope.createVars();
		assertTrue(scope.isInitialized());
		assertEquals("globals", scope.getScopeName());
		assertEquals("Scope_globals", scope.getClassName());
		assertEquals(Integer.valueOf(5), ((Number) scope.get("counter")).intValue());
		assertEquals("abc", scope.get("label"));
		assertEquals(Scriptable.NOT_FOUND, scope.get("missing"));
		assertTrue(scope.toString().contains("globals"));
		assertEquals(3, scope.getIds().length, "two variables and a method, nothing of the other scope");
	}

	@Test
	void aVariableOfAnotherScopeIsRefused() throws Exception {
		ScriptVariable other = solution.createNewScriptVariable(DummyValidator.INSTANCE, "other", "foreign",
				IColumnTypes.TEXT);
		assertThrows(RuntimeException.class, () -> scope.put(other, true));
	}

	@Test
	void whatAScriptAssignsIsConvertedToTheTypeOfTheVariable() throws Exception {
		scope.createVars();
		scope.put("counter", scope, "12");
		assertEquals(12, ((Number) scope.get("counter")).intValue(), "text to the integer variable");
		scope.put("counter", scope, Double.valueOf(7.9));
		assertEquals(7, ((Number) scope.get("counter")).intValue(), "a number is cut to the integer variable");
		scope.put("label", scope, Integer.valueOf(42));
		assertEquals("42", scope.get("label"), "a number to the text variable");
		scope.put("label", scope, null);
		assertNull(scope.get("label"));
		assertThrows(RuntimeException.class, () -> scope.put("counter", scope, "not a number"));
	}

	@Test
	void anUnknownNameBecomesADynamicVariable() throws Exception {
		scope.createVars();
		Date now = new Date();
		scope.put("dynamic", scope, now);
		Object stored = scope.get("dynamic");
		assertEquals(now, stored);
		assertNotNull(stored);
		scope.put("dynamic", scope, "text");
		assertEquals("text", scope.get("dynamic"));
	}

	@Test
	void aDateIsCopiedWhenItIsStored() throws Exception {
		scope.createVars();
		Date date = new Date(1000);
		scope.put("moment", scope, date);
		date.setTime(5000);
		assertEquals(new Date(1000), scope.get("moment"), "the script cannot change the stored date");
	}

	@Test
	void aMethodIsCompiledOnFirstUseAndKept() throws Exception {
		Object first = scope.get("hello", scope);
		assertSame(compiled, first);
		assertSame(compiled, scope.get("hello", scope));
		assertSame(compiled, scope.getFunctionByName("hello"));
		assertNull(scope.getFunctionByName("missing"));
		assertNull(scope.getFunctionByName(null));
		assertEquals("hello", scope.getFunctionName(hello.getUUID()));
	}

	@Test
	void theScopeAnswersTheNamesOfItsVariablesMethodsAndRelations() throws Exception {
		assertArrayEquals(new String[] { "counter", "label" }, sorted(unwrap(scope.get("allvariables", scope))));
		assertArrayEquals(new String[] { "hello" }, sorted(unwrap(scope.get("allmethods", scope))));
		assertEquals(0, unwrap(scope.get("allrelations", scope)).length);
	}

	@Test
	void callingAMissingMethodFailsWithTheNameOfTheMethod() throws Exception {
		Object noSuchMethod = scope.get("__noSuchMethod__", scope);
		assertTrue(noSuchMethod instanceof org.mozilla.javascript.Callable);
		RuntimeException e = assertThrows(RuntimeException.class,
				() -> ((org.mozilla.javascript.Callable) noSuchMethod).call(cx, scope, scope, new Object[] { "gone" }));
		assertTrue(e.getMessage().contains("gone"), e.getMessage());
		assertTrue(e.getMessage().contains("globals"), e.getMessage());
	}

	@Test
	void aVariableCanBeRemoved() throws Exception {
		scope.createVars();
		scope.remove(label);
		assertEquals(Scriptable.NOT_FOUND, scope.get("label"));
		assertEquals(2, scope.getIds().length);
		assertEquals(5, ((Number) scope.get("counter")).intValue());
	}

	@Test
	void aDestroyedScopeStopsTheScript() throws Exception {
		scope.createVars();
		scope.destroy();
		assertEquals("DestroyedScope_globals", scope.getClassName());
		assertThrows(ExitScriptException.class, () -> scope.get("counter", scope));
		assertThrows(ExitScriptException.class, () -> scope.has("counter", scope));
		assertTrue(scope.toString().contains("destroyed:true"));
	}

	@Test
	void unwrapOpensWrappersAndArraysInIt() throws Exception {
		assertEquals("text", ScriptVariableScope.unwrap(wrapperOf("text")));
		assertEquals("plain", ScriptVariableScope.unwrap("plain"));
		assertNull(ScriptVariableScope.unwrap(null));
		Object[] array = (Object[]) ScriptVariableScope.unwrap(wrapperOf(new Object[] { wrapperOf("inner") }));
		assertArrayEquals(new Object[] { "inner" }, array);
	}

	private static Wrapper wrapperOf(Object value) {
		return () -> value;
	}

	private static String[] unwrap(Object nativeArray) {
		Object value = nativeArray instanceof Wrapper ? ((Wrapper) nativeArray).unwrap() : nativeArray;
		return (String[]) value;
	}

	private static String[] sorted(String[] names) {
		String[] copy = names.clone();
		java.util.Arrays.sort(copy);
		return copy;
	}
}
