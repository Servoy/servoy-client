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

package com.servoy.j2db.dataprocessing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.persistence.constants.IValueListConstants;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.scripting.ScopesScope;

/**
 * A value list that gets its values from a global method
 * ({@link GlobalMethodValueList}): the method gets the display filter or the
 * real value it looks for, a dataset of one column gives display values that
 * are also real values, two columns give display and real values, duplicates
 * are left out, an empty value is added on top when asked, and an unknown or
 * wrong method makes no value list.
 */
@SuppressWarnings("nls")
class GlobalMethodValueListTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private IApplication application;
	private Solution solution;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		ScriptMethod method = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", "colors");
		method.setDeclaration("function colors(display, real, record, name, findMode, rawDisplay) {"
				+ " calls.push([display, real, name, findMode]);"
				+ " if (real == 2) return (function() { var ds = databaseManager.createEmptyDataSet(0, ['d', 'r']); ds.addRow(['Green', 2]); return ds; })();"
				+ " if (display) return (function() { var ds = databaseManager.createEmptyDataSet(0, ['d', 'r']); ds.addRow(['Red', 1]); return ds; })();"
				+ " return (function() { var ds = databaseManager.createEmptyDataSet(0, ['d', 'r']); ds.addRow(['Red', 1]); ds.addRow(['Blue', 3]); ds.addRow(['Red', 1]); return ds; })(); }");
		ScriptMethod plain = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", "names");
		plain.setDeclaration(
				"function names() { return (function() { var ds = databaseManager.createEmptyDataSet(0, ['n']); ds.addRow(['anna']); ds.addRow(['bob']); ds.addRow(['anna']); return ds; })(); }");
		solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "calls",
				com.servoy.j2db.persistence.IColumnTypes.MEDIA).setDefaultValue("[]");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fixture.useRealScriptEngine();
		application = (IApplication) fixture.getFoundSetManager().getApplication();
		doAnswer(invocation -> {
			((Runnable) invocation.getArgument(0)).run();
			return null;
		}).when(application).invokeAndWait(any(Runnable.class));
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private ValueList valueList(String name, String method, int addEmpty) throws Exception {
		ValueList vl = solution.createNewValueList(DummyValidator.INSTANCE, name);
		vl.setValueListType(IValueListConstants.GLOBAL_METHOD_VALUES);
		vl.setCustomValues(solution.getScriptMethod("globals", method) == null ? method
				: solution.getScriptMethod("globals", method).getUUID().toString());
		vl.setAddEmptyValue(addEmpty);
		return vl;
	}

	private int calls() {
		ScopesScope scopes = application.getScriptEngine().getScopesScope();
		Object calls = scopes.getGlobalScope("globals").get("calls", scopes.getGlobalScope("globals"));
		return (int) ((org.mozilla.javascript.NativeArray) calls).getLength();
	}

	@Test
	void twoColumnsGiveDisplayAndRealValuesWithoutDuplicates() throws Exception {
		GlobalMethodValueList list = new GlobalMethodValueList(application,
				valueList("colors", "colors", IValueListConstants.EMPTY_VALUE_NEVER));
		list.fill(true);
		assertTrue(list.hasRealValues());
		assertEquals(2, list.getSize(), "the duplicate is left out");
		assertEquals("Red", list.getElementAt(0));
		assertEquals(1, ((Number) list.getRealElementAt(0)).intValue());
		assertEquals("Blue", list.getElementAt(1));
		assertEquals(0, list.getDependedDataProviders().length);
	}

	@Test
	void anUnknownRealValueIsAskedFromTheMethod() throws Exception {
		GlobalMethodValueList list = new GlobalMethodValueList(application,
				valueList("colors", "colors", IValueListConstants.EMPTY_VALUE_NEVER));
		list.fill(true);
		int before = calls();
		int index = list.realValueIndexOf(Integer.valueOf(2));
		assertTrue(index >= 0, "the method was asked for the real value 2");
		assertEquals("Green", list.getElementAt(index));
		assertEquals(before + 1, calls());
	}

	@Test
	void aDisplayFilterIsGivenToTheMethod() throws Exception {
		GlobalMethodValueList list = new GlobalMethodValueList(application,
				valueList("colors", "colors", IValueListConstants.EMPTY_VALUE_NEVER));
		list.fill(null, "R", null);
		assertEquals(1, list.getSize());
		assertEquals("Red", list.getElementAt(0));
		int before = calls();
		list.fill(null, "R", null);
		assertEquals(before, calls(), "the same filter again does not ask the method");
		list.fill(true);
		assertEquals(before + 1, calls(), "a forced fill asks again");
	}

	@Test
	void oneColumnGivesValuesThatAreAlsoTheRealValuesAndAnEmptyValueOnTop() throws Exception {
		GlobalMethodValueList list = new GlobalMethodValueList(application,
				valueList("names", "names", IValueListConstants.EMPTY_VALUE_ALWAYS));
		list.fill(true);
		assertEquals("bob", list.getRealElementAt(2), "the display value is the real value");
		assertEquals(3, list.getSize(), "the empty value and two names");
		assertEquals("", list.getElementAt(0));
		assertEquals("anna", list.getElementAt(1));
		assertEquals("bob", list.getElementAt(2));
		assertTrue(list.getAllowEmptySelection());
		list.deregister();
		assertEquals(0, list.getSize(), "deregistered: emptied");
	}

	@Test
	void anUnknownOrWrongMethodMakesNoValueList() throws Exception {
		ValueList unknown = valueList("unknown", "missing", IValueListConstants.EMPTY_VALUE_NEVER);
		RuntimeException e = assertThrows(RuntimeException.class,
				() -> new GlobalMethodValueList(application, unknown));
		assertTrue(e.getMessage().startsWith("GlobalMethodValueList couldnt be made"), e.getMessage());
		ValueList custom = valueList("custom", "colors", IValueListConstants.EMPTY_VALUE_NEVER);
		custom.setValueListType(IValueListConstants.CUSTOM_VALUES);
		assertThrows(RuntimeException.class, () -> new GlobalMethodValueList(application, custom),
				"not a global method value list");
	}
}
