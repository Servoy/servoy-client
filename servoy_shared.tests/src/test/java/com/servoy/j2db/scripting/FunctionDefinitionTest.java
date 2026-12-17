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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Proxy;
import java.util.Properties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IBasicFormManager;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IScriptProvider;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.plugins.ClientPluginAccessProvider;
import com.servoy.j2db.plugins.IClientPluginAccess;
import com.servoy.j2db.scripting.FunctionDefinition.Exist;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * A {@link FunctionDefinition}, how a plugin keeps a reference to a solution
 * method: from a method string, a context and name, or a function, whether it
 * still exists in a global scope or form, and how it is executed through the
 * plugin access.
 */
@SuppressWarnings("nls")
class FunctionDefinitionTest {
	private IApplication application;
	private IExecutingEnviroment scriptEngine;
	private ClientPluginAccessProvider access;

	@BeforeEach
	void setUp() {
		application = mock(IApplication.class);
		scriptEngine = mock(IExecutingEnviroment.class);
		when(application.getSettings()).thenReturn(new Properties());
		when(application.getScriptEngine()).thenReturn(scriptEngine);
		doAnswer(invocation -> {
			((Runnable) invocation.getArgument(0)).run();
			return null;
		}).when(application).invokeAndWait(any(Runnable.class));
		doAnswer(invocation -> {
			((Runnable) invocation.getArgument(0)).run();
			return null;
		}).when(application).invokeLater(any(Runnable.class));
		access = new ClientPluginAccessProvider(application);
	}

	@Test
	void aMethodStringGivesTheContextAndName() {
		FunctionDefinition plain = new FunctionDefinition("doIt");
		assertEquals("scopes.globals", plain.getContextName());
		assertEquals("doIt", plain.getMethodName());
		assertEquals("globals", plain.getScopeName());
		assertNull(plain.getFormName());
		assertEquals("scopes.globals", new FunctionDefinition("globals.doIt").getContextName());
		assertEquals("scopes.util", new FunctionDefinition("scopes.util.doIt").getContextName());
		FunctionDefinition form = new FunctionDefinition("orders.doIt");
		assertEquals("orders", form.getContextName());
		assertEquals("orders", form.getFormName());
		assertNull(form.getScopeName());
		assertEquals("orders", new FunctionDefinition("forms.orders.doIt").getContextName());
		assertNull(new FunctionDefinition("a.b.c.d").getMethodName(), "too many parts");
		assertEquals("orders.doIt", form.toMethodString());
		assertEquals("Function(orders.doIt)", form.toString());
	}

	@SuppressWarnings("deprecation")
	@Test
	void theContextCanBeGivenOrChanged() {
		FunctionDefinition definition = new FunctionDefinition(null, "doIt");
		assertEquals("scopes.globals", definition.getContextName());
		definition.setFormName("orders");
		assertEquals("orders", definition.getContextName());
		definition.setFormName(null);
		assertEquals("scopes.globals", definition.getContextName());
		definition.setContextName("scopes.util");
		definition.setMethodName("other");
		assertEquals(new FunctionDefinition("scopes.util", "other"), definition);
		assertEquals(new FunctionDefinition("scopes.util", "other").hashCode(), definition.hashCode());
		assertNotEquals(new FunctionDefinition("scopes.util", "doIt"), definition);
		assertNotEquals(definition, "scopes.util.other");
	}

	@Test
	void aFunctionGivesItsScopeOrForm() {
		Function global = mock(Function.class);
		when(global.get("_scopename_", global)).thenReturn("util");
		when(global.get("_methodname_", global)).thenReturn("doIt");
		assertEquals(new FunctionDefinition("scopes.util", "doIt"), new FunctionDefinition(global));

		Function formMethod = mock(Function.class);
		Scriptable formScope = mock(Scriptable.class);
		when(formMethod.get(anyString(), eq(formMethod))).thenReturn(Scriptable.NOT_FOUND);
		when(formMethod.get("_methodname_", formMethod)).thenReturn("onShow");
		when(formMethod.getParentScope()).thenReturn(formScope);
		when(formScope.get("_formname_", formScope)).thenReturn("orders");
		assertEquals(new FunctionDefinition("orders", "onShow"), new FunctionDefinition(formMethod));

		Function anonymous = mock(Function.class);
		Scriptable top = mock(Scriptable.class);
		when(anonymous.get(anyString(), eq(anonymous))).thenReturn(Scriptable.NOT_FOUND);
		when(anonymous.getParentScope()).thenReturn(top);
		when(top.get("_formname_", top)).thenReturn(Scriptable.NOT_FOUND);
		FunctionDefinition definition = new FunctionDefinition(anonymous);
		assertEquals("", definition.getMethodName(), "an anonymous function is kept itself");
		assertEquals("", definition.getContextName());

		assertThrows(IllegalArgumentException.class, () -> new FunctionDefinition((Function) null));
	}

	@Test
	void aGlobalMethodExistsInItsScope() throws Exception {
		Context cx = Context.enter();
		try {
			Solution solution = InMemRepository.newSolution("crm");
			solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "util", "doIt")
					.setDeclaration("function doIt() {}");
			FlattenedSolution flattened = new FlattenedSolution() {
				{
					setSolutionAndModules("crm", new Solution[] { solution });
				}
			};
			when(application.getFlattenedSolution()).thenReturn(flattened);
			when(application.getSolution()).thenReturn(solution);
			when(scriptEngine.compileFunction(any(IScriptProvider.class), any(Scriptable.class)))
					.thenReturn(mock(Function.class));
			when(scriptEngine.getScopesScope())
					.thenReturn(new ScopesScope(cx.initStandardObjects(), scriptEngine, application));
			assertEquals(Exist.METHOD_FOUND, new FunctionDefinition("scopes.util.doIt").exists(access));
			assertEquals(Exist.METHOD_NOT_FOUND, new FunctionDefinition("scopes.util.other").exists(access));
			assertEquals(Exist.METHOD_NOT_FOUND, new FunctionDefinition("scopes.none.doIt").exists(access));
			assertEquals(Exist.METHOD_NOT_FOUND, new FunctionDefinition("doIt").exists(mock(IClientPluginAccess.class)),
					"another access");
		} finally {
			Context.exit();
		}
	}

	@Test
	void aFormThatIsNotThereIsReported() throws Exception {
		// Mockito cannot mock the form manager on Java 25: a proxy that knows no forms
		IBasicFormManager formManager = (IBasicFormManager) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { IBasicFormManager.class }, (proxy, method, args) -> null);
		when(application.getSolution()).thenReturn(InMemRepository.newSolution("crm"));
		when(application.getFormManager()).thenReturn(formManager);
		assertEquals(Exist.FORM_NOT_FOUND, new FunctionDefinition("customers.onShow").exists(access));
	}

	@Test
	void withoutASolutionNothingExists() {
		assertEquals(Exist.NO_SOLUTION, new FunctionDefinition("doIt").exists(access));
	}

	@Test
	void aNamedMethodIsExecutedThroughTheAccess() throws Exception {
		IClientPluginAccess pluginAccess = mock(IClientPluginAccess.class);
		Object[] args = { "a" };
		when(pluginAccess.executeMethod("orders", "doIt", args, false)).thenReturn("done");
		FunctionDefinition definition = new FunctionDefinition("orders.doIt");
		assertEquals("done", definition.executeSync(pluginAccess, args));
		definition.executeAsync(pluginAccess, args);
		verify(pluginAccess).executeMethod("orders", "doIt", args, true);

		Exception failure = new IllegalStateException("bad");
		when(pluginAccess.executeMethod("orders", "fail", args, false)).thenThrow(failure);
		when(pluginAccess.getSolutionName()).thenReturn("crm");
		assertNull(new FunctionDefinition("orders.fail").executeSync(pluginAccess, args));
		verify(pluginAccess).handleException(
				"Failed to execute the method of context orders and name fail on the solution crm", failure);
	}

	@Test
	void anAnonymousFunctionIsExecutedByTheScriptEngine() throws Exception {
		Function anonymous = mock(Function.class);
		Scriptable parent = mock(Scriptable.class);
		when(anonymous.get(anyString(), eq(anonymous))).thenReturn(Scriptable.NOT_FOUND);
		when(anonymous.getParentScope()).thenReturn(parent);
		when(parent.get("_formname_", parent)).thenReturn(Scriptable.NOT_FOUND);
		Object[] args = { "a" };
		when(scriptEngine.executeFunction(anonymous, parent, parent, args, false, false)).thenReturn("result");
		FunctionDefinition definition = new FunctionDefinition(anonymous);
		assertEquals("result", definition.executeSync(access, args));
		definition.executeAsync(access, args);
		verify(scriptEngine, org.mockito.Mockito.times(2)).executeFunction(anonymous, parent, parent, args, false,
				false);

		when(scriptEngine.executeFunction(anonymous, parent, parent, args, false, false))
				.thenThrow(new IllegalStateException("bad"));
		assertNull(definition.executeSync(access, args), "the error is logged");
	}
}
