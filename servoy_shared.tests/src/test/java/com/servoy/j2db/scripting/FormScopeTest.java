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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Dimension;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.Wrapper;

import com.servoy.j2db.ExitScriptException;
import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IFormController;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IScriptProvider;
import com.servoy.j2db.persistence.ISupportScriptProviders;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.ScriptVariable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * The {@link FormScope} of a form of a solution in memory: the variables of the
 * form with their default values, the name lists that a script can ask for,
 * methods that are compiled on first use, assigning a form scope to a variable,
 * the refusal to set the foundset, and what happens when the form is destroyed.
 */
@SuppressWarnings("nls")
class FormScopeTest {
	private Context cx;
	private Solution solution;
	private Form form;
	private ScriptVariable counter;
	private ScriptMethod show;
	private IFormController controller;
	private IExecutingEnviroment engine;
	private Function compiled;
	private FormScope scope;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemRepository.newSolution("crm");
		form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(400, 300));
		counter = form.createNewScriptVariable(DummyValidator.INSTANCE, "counter", IColumnTypes.INTEGER);
		counter.setDefaultValue("7");
		form.createNewScriptVariable(DummyValidator.INSTANCE, "label", IColumnTypes.TEXT).setDefaultValue("'abc'");
		show = form.createNewScriptMethod(DummyValidator.INSTANCE, "showIt");
		show.setDeclaration("function showIt() { return 1; }");
		FlattenedSolution flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		compiled = mock(Function.class);
		engine = mock(IExecutingEnviroment.class);
		when(engine.getSolutionScope()).thenReturn(new SolutionScope(cx.initStandardObjects()));
		when(engine.compileFunction(any(IScriptProvider.class), any(Scriptable.class))).thenReturn(compiled);
		IApplication application = mock(IApplication.class);
		when(application.getFoundSetManager())
				.thenReturn(mock(com.servoy.j2db.dataprocessing.IFoundSetManagerInternal.class));
		when(application.getScriptEngine()).thenReturn(engine);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		controller = mock(IFormController.class);
		when(controller.getApplication()).thenReturn(application);
		when(controller.getName()).thenReturn("orders");
		when(controller.getForm()).thenReturn(form);
		scope = new FormScope(controller, new ISupportScriptProviders[] { form });
		scope.createVars();
	}

	@AfterEach
	void tearDown() {
		Context.exit();
	}

	@Test
	void theVariablesOfTheFormAreCreatedWithTheirDefaultValues() throws Exception {
		assertEquals("orders", scope.getScopeName());
		assertEquals("FormScope_orders", scope.getClassName());
		assertEquals("orders", scope.get("_formname_"));
		assertEquals(7, ((Number) scope.get("counter")).intValue());
		assertEquals("abc", scope.get("label"));
		assertSame(controller, scope.getFormController());
		assertSame(controller, scope.unwrap());
		assertTrue(scope.toString().contains("orders"));
		scope.get("counter", scope);
		verify(controller, org.mockito.Mockito.atLeastOnce()).touch();
	}

	@Test
	void whatAScriptAssignsIsConvertedToTheVariableType() throws Exception {
		scope.put("counter", scope, "12");
		assertEquals(12, ((Number) scope.get("counter")).intValue());
		scope.put("label", scope, Integer.valueOf(5));
		assertEquals("5", scope.get("label"));
	}

	@Test
	void theScopeAnswersTheNamesOfTheFormForScripts() throws Exception {
		assertTrue(scope.has("allnames", scope));
		assertTrue(scope.has("alldataproviders", scope));
		assertTrue(scope.has("allrelations", scope));
		assertTrue(scope.has("allmethods", scope));
		assertTrue(scope.has("allvariables", scope));
		assertTrue(scope.has("counter", scope));
		assertFalse(scope.has("missing", scope));

		assertArrayEquals(new String[] { "counter", "label" }, sorted(names(scope.get("allvariables", scope))));
		assertArrayEquals(new String[] { "showIt" }, sorted(names(scope.get("allmethods", scope))));
		assertEquals(0, names(scope.get("alldataproviders", scope)).length, "the form has no table");
		assertEquals(2, scope.getAllVariablesIdList(form).size());
	}

	@Test
	void aMethodIsCompiledOnFirstUseAndFoundByItsUuid() throws Exception {
		assertSame(compiled, scope.get("showIt", scope));
		assertSame(compiled, scope.getFunctionByName("showIt"));
		assertEquals("showIt", scope.getFunctionName(show.getUUID()));
		assertNull(scope.getFunctionName(new com.servoy.j2db.util.UUID()));
	}

	@Test
	void theFoundsetOfAFormCannotBeSetByAScript() throws Exception {
		assertThrows(RuntimeException.class, () -> scope.put("foundset", scope, "anything"));
	}

	@Test
	void aVariableCanBeRemovedFromTheScope() throws Exception {
		form.removeChild(counter);
		scope.remove(counter);
		assertEquals(Scriptable.NOT_FOUND, scope.get("counter"));
		assertEquals("abc", scope.get("label"));
	}

	@Test
	void theContextOfAFormListsItsVariables() throws Exception {
		Scriptable context = scope.getContextScriptable();
		assertEquals("LocalFormContext", context.getClassName());
		assertEquals(7, ((Number) ScriptVariableScope.unwrap(context.get("counter", context))).intValue());
		assertEquals("abc", ScriptVariableScope.unwrap(context.get("label", context)));
	}

	@Test
	void aDestroyedFormScopeStopsTheScript() throws Exception {
		scope.destroy();
		assertEquals("DestroyedFormScope_orders", scope.getClassName());
		assertThrows(ExitScriptException.class, () -> scope.get("counter"));
		assertThrows(ExitScriptException.class, () -> scope.has("counter", scope));
		assertTrue(scope.toString().contains("<destroyed>"));
		assertNull(scope.unwrap());
	}

	private static String[] names(Object nativeArray) {
		Object value = nativeArray instanceof Wrapper ? ((Wrapper) nativeArray).unwrap() : nativeArray;
		return (String[]) value;
	}

	private static String[] sorted(String[] names) {
		String[] copy = names.clone();
		java.util.Arrays.sort(copy);
		return copy;
	}
}
