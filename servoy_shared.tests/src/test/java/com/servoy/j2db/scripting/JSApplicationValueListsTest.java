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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URL;
import java.util.HashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.NativeArray;
import org.mozilla.javascript.Scriptable;

import com.servoy.base.persistence.constants.IValueListConstants;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.dataprocessing.JSDataSet;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.ValueList;

/**
 * The {@link JSApplication} (application in scripting) methods that work on the
 * solution and the client without a user interface: the value lists of the
 * solution as names, datasets, display values and named arrays, setting value
 * list items, the output of messages, the server url and the user name.
 */
@SuppressWarnings("nls")
class JSApplicationValueListsTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private IApplication application;
	private JSApplication jsApplication;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Scriptable topLevel = cx.initStandardObjects();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		valueList(solution, "colors", "Red|1\nGreen|2\nBlue|3");
		valueList(solution, "numbers", "10|ten\n11|eleven\n007|bond");
		fixture = new InMemFoundSetFixture(solution, topLevel);
		application = (IApplication) fixture.getFoundSetManager().getApplication();
		when(application.getRuntimeProperties()).thenReturn(new HashMap<>());
		// display values are shown as they are (no i18n keys)
		when(application.getI18NMessageIfPrefixed(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
		jsApplication = new JSApplication(application);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private static void valueList(Solution solution, String name, String values) throws Exception {
		ValueList valueList = solution.createNewValueList(DummyValidator.INSTANCE, name);
		valueList.setValueListType(IValueListConstants.CUSTOM_VALUES);
		valueList.setCustomValues(values);
		valueList.setAddEmptyValue(IValueListConstants.EMPTY_VALUE_NEVER);
	}

	@Test
	void theNamesOfTheValueListsOfTheSolution() {
		assertArrayEquals(new String[] { "colors", "numbers" }, jsApplication.js_getValueListNames());
	}

	@Test
	void theItemsOfAValueListAreADatasetOfDisplayAndRealValues() {
		JSDataSet items = jsApplication.js_getValueListItems("colors");
		assertArrayEquals(new String[] { "displayValue", "realValue" }, items.js_getColumnNames());
		assertEquals(3, items.js_getMaxRowIndex());
		assertEquals("Green", items.js_getValue(2, 1));
		assertEquals("2", items.js_getValue(2, 2));
		assertNull(jsApplication.js_getValueListItems("unknown"));
	}

	@Test
	void theDisplayValueOfARealValue() {
		assertEquals("Blue", jsApplication.js_getValueListDisplayValue("colors", "3"));
		assertEquals("Blue", jsApplication.js_getValuelistDisplayValue("colors", "3"));
		assertNull(jsApplication.js_getValueListDisplayValue("colors", "9"), "not in the list");
		assertNull(jsApplication.js_getValueListDisplayValue("unknown", "3"));
	}

	@Test
	void aValueListArrayMapsDisplayValuesToRealValues() {
		NativeArray array = jsApplication.js_getValueListArray("colors");
		assertEquals("1", array.get("Red", array));
		assertEquals("3", array.get("Blue", array));
		assertNull(jsApplication.js_getValueListArray("unknown"));
	}

	@Test
	void displayValuesThatAreIndexesBecomeArrayIndexes() {
		NativeArray array = jsApplication.js_getValueListArray("numbers");
		assertEquals("ten", array.get(10, array));
		assertEquals("eleven", array.get(11, array));
		assertEquals("bond", array.get("007", array), "a leading zero is not an index");
		assertEquals(Scriptable.NOT_FOUND, array.get(7, array));
	}

	@Test
	void valueListItemsAreSetFromADatasetOrArrays() {
		BufferedDataSet set = new BufferedDataSet(new String[] { "display", "real" },
				new int[] { IColumnTypes.TEXT, IColumnTypes.INTEGER });
		set.addRow(new Object[] { "One", Integer.valueOf(1) });
		set.addRow(new Object[] { "Two", Integer.valueOf(2) });
		jsApplication.js_setValueListItems("colors", new JSDataSet(set));
		verify(application).setValueListItems("colors", new Object[] { "One", "Two" },
				new Object[] { Integer.valueOf(1), Integer.valueOf(2) }, false);

		BufferedDataSet displayOnly = new BufferedDataSet(new String[] { "display" }, new int[] { IColumnTypes.TEXT });
		displayOnly.addRow(new Object[] { "Only" });
		jsApplication.js_setValueListItems("numbers", new JSDataSet(displayOnly), Boolean.TRUE);
		verify(application).setValueListItems("numbers", new Object[] { "Only" }, null, true);
	}

	@Test
	void anOutputOfAnArrayOrObjectIsShownAsText() {
		jsApplication.js_output(new Object[] { "a", Integer.valueOf(1) }, 2);
		verify(application).output(eq("[a, 1]"), eq(2));
		jsApplication.js_output("plain", 1);
		verify(application).output("plain", 1);
	}

	@Test
	void theServerUrlEndsWithASlash() throws Exception {
		when(application.getServerURL()).thenReturn(new URL("http://localhost:8080/context"));
		assertEquals("http://localhost:8080/context/", jsApplication.getServerURL());
		when(application.getServerURL()).thenReturn(new URL("http://localhost:8080/"));
		assertEquals("http://localhost:8080/", jsApplication.getServerURL());
		when(application.getServerURL()).thenReturn(null);
		assertThrows(IllegalStateException.class, () -> jsApplication.getServerURL());
	}

	@Test
	void anEmptyUserNameIsNoName() {
		when(application.getUserName()).thenReturn("");
		assertNull(jsApplication.js_getUserName());
		when(application.getUserName()).thenReturn("john");
		assertEquals("john", jsApplication.js_getUserName());
	}
}
