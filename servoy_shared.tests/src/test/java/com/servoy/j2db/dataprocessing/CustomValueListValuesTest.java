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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Types;
import java.util.Locale;
import java.util.Properties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.IServiceProvider;
import com.servoy.j2db.persistence.IColumnTypes;

/**
 * A {@link CustomValueList} filled from the design time values: display only
 * values converted to the value type, display and real value pairs, the null
 * real value, an empty selection, i18n display values, values set from arrays,
 * the fallback value list and the {@link CustomValueList.DisplayString} of
 * concatenated display values.
 */
@SuppressWarnings("nls")
class CustomValueListValuesTest {
	private IServiceProvider application;

	@BeforeEach
	void setUp() {
		application = mock(IServiceProvider.class);
		when(application.getI18NMessageIfPrefixed(anyString())).thenAnswer(invocation -> {
			String key = invocation.getArgument(0);
			return key.startsWith("i18n:") ? "translated " + key.substring(5) : key;
		});
		when(application.getSettings()).thenReturn(new Properties());
		when(application.getLocale()).thenReturn(Locale.US);
	}

	private CustomValueList list(String values, boolean addEmpty, int valueType) {
		return new CustomValueList(application, null, values, addEmpty, valueType, null);
	}

	@Test
	void displayOnlyValuesAreAlsoTheRealValues() {
		CustomValueList list = list("red\ngreen\nblue", false, IColumnTypes.TEXT);
		assertEquals(3, list.getSize());
		assertEquals("green", list.getElementAt(1));
		assertEquals("green", list.getRealElementAt(1), "without real values the display value is the real value");
		assertFalse(list.hasRealValues());
		assertEquals(2, list.realValueIndexOf("blue"));
		assertEquals(-1, list.realValueIndexOf("pink"));
		assertNull(list.getRealElementAt(9));
		assertEquals("<unknown>", list.getName(), "a list without a value list persist");
		assertNull(list.getRelationName());
	}

	@Test
	void displayValuesAreConvertedToTheValueType() {
		CustomValueList list = list("1\n2\nnot a number", false, IColumnTypes.INTEGER);
		assertEquals(2, list.getSize(), "a value that cannot be converted is skipped");
		assertEquals(Integer.valueOf(2), list.getElementAt(1));
		assertEquals(IColumnTypes.INTEGER, list.getValueType());
	}

	@Test
	void displayAndRealValuePairsKeepBoth() {
		CustomValueList list = list("Red|1\nGreen|2\nNone|^", false, IColumnTypes.INTEGER);
		assertTrue(list.hasRealValues());
		assertEquals("Green", list.getElementAt(1));
		assertEquals(Integer.valueOf(2), list.getRealElementAt(1), "converted to the value type");
		assertNull(list.getRealElementAt(2), "^ is the null value");
		assertEquals(1, list.realValueIndexOf(Integer.valueOf(2)));
		assertEquals(2, list.realValueIndexOf(null));
	}

	@Test
	void aLineWithoutARealValueMakesAllValuesDisplayOnly() {
		CustomValueList list = list("Red|1\nGreen", false, IColumnTypes.TEXT);
		assertFalse(list.hasRealValues());
		assertEquals(2, list.getSize());
		assertEquals("Red|1", list.getElementAt(0), "the whole line is the value");
	}

	@Test
	void anEmptySelectionIsAddedFirst() {
		CustomValueList list = list("Red|1\nGreen|2", true, IColumnTypes.INTEGER);
		assertTrue(list.getAllowEmptySelection());
		assertEquals(3, list.getSize());
		assertEquals("", list.getElementAt(0));
		assertNull(list.getRealElementAt(0));
		assertEquals(Integer.valueOf(1), list.getRealElementAt(1));
	}

	@Test
	void i18nDisplayValuesAreTranslated() {
		CustomValueList list = list("i18n:color.red|1", false, IColumnTypes.INTEGER);
		assertEquals("translated color.red", list.getElementAt(0));
	}

	@Test
	void arrayValuesReplaceTheDesignValues() {
		CustomValueList list = list("Red|1", true, IColumnTypes.INTEGER);
		list.fillWithArrayValues(new Object[] { "A", "B" }, new Object[] { "10", "20" });
		assertEquals(3, list.getSize(), "with the empty selection");
		assertEquals("A", list.getElementAt(1));
		assertEquals(Integer.valueOf(20), list.getRealElementAt(2), "real values converted to the value type");
		assertNull(list.getRealElementAt(0));

		list.fillWithArrayValues(new Object[] { "7", "8" }, null);
		assertFalse(list.hasRealValues());
		assertEquals(Integer.valueOf(8), list.getElementAt(2),
				"display values converted when there are no real values");

		list.fillWithArrayValues(new Object[] { "-" }, null);
		assertEquals(1, list.getSize(), "only a separator: just the empty selection");
	}

	@Test
	void aValueNotInTheListIsLookedUpInTheFallbackList() {
		CustomValueList list = list("Red|1", false, IColumnTypes.INTEGER);
		CustomValueList fallback = list("Old|9", false, IColumnTypes.INTEGER);
		list.setFallbackValueList(fallback);
		assertSame(fallback, list.getFallbackValueList());

		int index = list.realValueIndexOf(Integer.valueOf(9));
		assertEquals(-2, index, "fallback indexes start at -2");
		assertEquals(Integer.valueOf(9), list.getRealElementAt(index));
		assertEquals("Old", list.getElementAt(index));
		assertEquals(-2, list.indexOf("Old"));
		assertEquals(0, list.indexOf("Red"));
	}

	@Test
	void concatenatedDisplayValuesFormADisplayString() throws Exception {
		com.servoy.j2db.persistence.ValueList valueList = com.servoy.j2db.testutils.InMemRepository.newSolution("vl")
				.createNewValueList(com.servoy.j2db.persistence.DummyValidator.INSTANCE, "names");
		valueList.setSeparator(" - ");
		when(application.getFlattenedSolution()).thenReturn(new com.servoy.j2db.FlattenedSolution()); // no table:
																										// the
																										// values
																										// are not
																										// uuid
																										// columns
		Object[] row = { "Smith", "John", "x" };
		CustomValueList.DisplayString display = CustomValueList.handleDisplayData(valueList, new String[3], true, 3,
				row, application);
		assertEquals("Smith - John", display.toString());
		assertTrue(display.startsWith("john"), "any part, lower case");
		assertFalse(display.startsWith("x"), "the third value is not shown");
		assertEquals(display, CustomValueList.handleDisplayData(valueList, new String[3], true, 3, row, application));
		assertEquals("Smith - John".hashCode(), display.hashCode());
		assertEquals("John",
				CustomValueList.handleDisplayData(valueList, new String[3], false, 3, row, application).toString(),
				"not concatenated: the last shown value");

		assertEquals("Smith - x", CustomValueList.handleRowData(valueList, true, 5, row, application));
		assertEquals("x", CustomValueList.handleRowData(valueList, false, 5, row, application),
				"not concatenated: the last value");
	}

	@Test
	void valuesAreConvertedToStrings() {
		assertEquals("", CustomValueList.convertToString(null, application));
		assertEquals("abc", CustomValueList.convertToString("abc", application));
		assertEquals("1.50", CustomValueList.convertToString(Double.valueOf(1.5), "#0.00", application));
		assertEquals(Types.OTHER == list("a", false, Types.OTHER).getValueType(), true);
	}
}
