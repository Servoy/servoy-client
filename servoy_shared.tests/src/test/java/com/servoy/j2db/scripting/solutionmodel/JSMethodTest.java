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

package com.servoy.j2db.scripting.solutionmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IScriptProvider;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.GlobalScope;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.ScopesScope;
import com.servoy.j2db.solutionmodel.ISMDefaults;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * A method of the solution model ({@link JSMethod}): new code is parsed for the
 * name of its one function, a global method is copied on its first change and
 * put in its scope again, the default command has no method, and two are equal
 * when they wrap the same method.
 */
@SuppressWarnings("nls")
class JSMethodTest {
	private Context cx;
	private Solution solution;
	private IApplication application;
	private ScopesScope scopes;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemRepository.newSolution("crm");
		FlattenedSolution flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		application = mock(IApplication.class);
		IExecutingEnviroment engine = mock(IExecutingEnviroment.class);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		when(application.getScriptEngine()).thenReturn(engine);
		when(application.getSettings()).thenReturn(new java.util.Properties());
		when(engine.compileFunction(any(IScriptProvider.class), any(Scriptable.class)))
				.thenReturn(mock(Function.class));
		scopes = new ScopesScope(cx.initStandardObjects(), engine, application);
		when(engine.getScopesScope()).thenReturn(scopes);
	}

	@AfterEach
	void tearDown() {
		Context.exit();
	}

	private ScriptMethod global(String name) throws Exception {
		ScriptMethod method = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", name);
		method.setDeclaration("function " + name + "() {}");
		return method;
	}

	@Test
	void theNameIsTheNameOfTheOneFunction() {
		assertEquals("hello", JSMethod.parseName("function hello(a) { return a; }"));
		assertThrows(RuntimeException.class, () -> JSMethod.parseName("function a() {} function b() {}"),
				"only one function");
		assertThrows(RuntimeException.class, () -> JSMethod.parseName("var x = 1;"), "no function");
		assertThrows(RuntimeException.class, () -> JSMethod.parseName("function ( {"), "does not parse");
	}

	@Test
	void aGlobalIsCopiedOnItsFirstChangeAndPutInItsScope() throws Exception {
		ScriptMethod original = global("hello");
		GlobalScope globals = scopes.getGlobalScope("globals");
		JSMethod method = new JSMethod(original, application, false);
		assertEquals("hello", method.getName());
		assertEquals("globals", method.getScopeName());
		assertEquals(original.getUUID(), method.getUUID());
		assertNull(method.getArguments());
		assertTrue(method.toString().startsWith("JSMethod[name:hello,global, solution:crm"), method.toString());

		method.setCode("function hello() { return 2; }");
		assertEquals("function hello() { return 2; }", method.getCode());
		assertEquals("function hello() {}", original.getDeclaration(), "the original is not changed");
		assertNotSame(original, method.getScriptMethod());
		assertTrue(globals.has("hello", globals));

		method.setCode("function renamed() {}");
		assertEquals("renamed", method.getName(), "the name follows the code");
		method.setShowInMenu(true);
		assertTrue(method.getShowInMenu());
	}

	@Test
	void theDefaultCommandHasNoMethod() {
		JSMethod dummy = (JSMethod) ISMDefaults.COMMAND_DEFAULT;
		assertNull(dummy.getCode());
		assertNull(dummy.getName());
		assertNull(dummy.getScopeName());
		assertFalse(dummy.getShowInMenu());
		dummy.setCode("function x() {}");
		dummy.setShowInMenu(true);
		assertNull(dummy.getScriptMethod(), "nothing to change");
		assertEquals("JSMethod[DEFAULT]", dummy.toString());
		assertEquals("JSMethod", JSMethod.createDummy().toString());
	}

	@Test
	void methodsAreEqualWhenTheyWrapTheSameMethod() throws Exception {
		ScriptMethod a = global("a");
		ScriptMethod b = global("b");
		assertEquals(new JSMethod(a, application, false), new JSMethod(a, application, false));
		assertEquals(new JSMethod(a, application, false).hashCode(), new JSMethod(a, application, false).hashCode());
		assertNotEquals(new JSMethod(a, application, false), new JSMethod(b, application, false));
		assertNotEquals(new JSMethod(a, application, false), "a");
		assertNotEquals(new JSMethod(a, application, false), null);
		assertEquals(JSMethod.createDummy(), JSMethod.createDummy());
		assertNotEquals(JSMethod.createDummy(), new JSMethod(a, application, false));
	}
}
