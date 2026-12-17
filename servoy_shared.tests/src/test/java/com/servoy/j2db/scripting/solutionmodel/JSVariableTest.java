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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IFormManagerInternal;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IScriptProvider;
import com.servoy.j2db.persistence.ScriptVariable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.GlobalScope;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.ScopesScope;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * A variable of the solution model ({@link JSVariable}): a global variable is
 * copied on its first change and the copy goes to its scope, a form variable is
 * changed on the copy of its form, an inherited one cannot be changed, and two
 * are equal when they wrap the same variable.
 */
@SuppressWarnings("nls")
class JSVariableTest {
	private Context cx;
	private Solution solution;
	private FlattenedSolution flattened;
	private IApplication application;
	private ScopesScope scopes;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemRepository.newSolution("crm");
		flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		IFormManagerInternal formManager = (IFormManagerInternal) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { IFormManagerInternal.class }, (proxy, method, args) -> {
					if (method.getReturnType() == List.class)
						return List.of();
					return method.getReturnType() == boolean.class ? Boolean.TRUE : null;
				});
		application = mock(IApplication.class);
		IExecutingEnviroment engine = mock(IExecutingEnviroment.class);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		when(application.getFormManager()).thenReturn(formManager);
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

	@Test
	void aGlobalIsCopiedOnItsFirstChangeAndPutInItsScope() throws Exception {
		ScriptVariable original = solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "counter",
				IColumnTypes.INTEGER);
		original.setDefaultValue("1");
		GlobalScope globals = scopes.getGlobalScope("globals");
		JSVariable variable = new JSVariable(application, original, false);
		assertEquals("counter", variable.getName());
		assertEquals("globals", variable.getScopeName());
		assertEquals(IColumnTypes.INTEGER, variable.getVariableType());
		assertEquals(original.getUUID(), variable.getUUID());

		variable.setDefaultValue("5");
		assertEquals("5", variable.getDefaultValue());
		assertEquals("1", original.getDefaultValue(), "the original is not changed");
		assertNotSame(original, variable.getScriptVariable());
		assertEquals(Integer.valueOf(5), ((org.mozilla.javascript.Wrapper) globals.get("counter", globals)).unwrap(),
				"the scope has the new value");

		variable.setVariableType(IColumnTypes.TEXT);
		assertEquals(IColumnTypes.TEXT, variable.getVariableType());
		variable.setName("total");
		assertEquals("total", variable.getName());
		variable.setName("total");
		assertEquals("total", variable.getScriptVariable().getName(), "the same name changes nothing");
	}

	@Test
	void aFormVariableIsChangedOnTheCopyOfItsForm() throws Exception {
		Form form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(10, 10));
		form.createNewScriptVariable(DummyValidator.INSTANCE, "selection", IColumnTypes.TEXT);
		JSForm jsForm = new JSForm(application, flattened.getForm("orders"), false);
		JSVariable variable = jsForm.getVariable("selection");
		variable.setDefaultValue("'x'");
		assertEquals("'x'", variable.getDefaultValue());
		assertSame(jsForm.getSupportChild(), variable.getScriptVariable().getParent(),
				"the variable of the copy of the form");
	}

	@Test
	void anInheritedFormVariableCannotBeChanged() throws Exception {
		Form parent = solution.createNewForm(DummyValidator.INSTANCE, null, "base", null, false, new Dimension(10, 10));
		ScriptVariable inherited = parent.createNewScriptVariable(DummyValidator.INSTANCE, "shared", IColumnTypes.TEXT);
		Form child = solution.createNewForm(DummyValidator.INSTANCE, null, "child", null, false, new Dimension(10, 10));
		child.setExtendsID(parent.getUUID().toString());
		JSForm jsChild = new JSForm(application, flattened.getForm("child"), false);
		JSVariable variable = new JSVariable(application, jsChild, inherited, false);
		RuntimeException e = assertThrows(RuntimeException.class, () -> variable.setDefaultValue("'y'"));
		assertTrue(e.getMessage().contains("Modifying inherited variables is not allowed"), e.getMessage());
	}

	@Test
	void variablesAreEqualWhenTheyWrapTheSameVariable() throws Exception {
		ScriptVariable a = solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "a",
				IColumnTypes.INTEGER);
		ScriptVariable b = solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "b",
				IColumnTypes.INTEGER);
		assertEquals(new JSVariable(application, a, false), new JSVariable(application, a, false));
		assertEquals(new JSVariable(application, a, false).hashCode(),
				new JSVariable(application, a, false).hashCode());
		assertNotEquals(new JSVariable(application, a, false), new JSVariable(application, b, false));
		assertNotEquals(new JSVariable(application, a, false), null);
		assertNotEquals(new JSVariable(application, a, false), "a");
		assertEquals(new JSVariable(application, null, false), new JSVariable(application, null, false));
		assertNotEquals(new JSVariable(application, null, false), new JSVariable(application, a, false));
	}
}
