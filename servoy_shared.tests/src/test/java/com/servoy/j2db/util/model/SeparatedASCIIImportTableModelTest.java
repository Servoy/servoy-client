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

package com.servoy.j2db.util.model;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * The table model of the text import: lines split on a separator, values in a
 * text qualifier that hold separators, doubled qualifiers and line breaks, the
 * header row and an incomplete last line.
 */
@SuppressWarnings("nls")
class SeparatedASCIIImportTableModelTest {
	private static SeparatedASCIIImportTableModel model(String separator, String qualifier, boolean header,
			String... lines) {
		SeparatedASCIIImportTableModel model = new SeparatedASCIIImportTableModel();
		model.setSeparator(separator);
		model.setTextQualifier(qualifier);
		model.setList(new ArrayList<>(List.of(lines)), header);
		return model;
	}

	private static List<Object> row(SeparatedASCIIImportTableModel model, int row) {
		List<Object> values = new ArrayList<>();
		for (int col = 0; col < model.getColumnCount(); col++) {
			values.add(model.getValueAt(row, col));
		}
		return values;
	}

	@Test
	void emptyValuesBetweenSeparatorsAreNull() {
		assertArrayEquals(new String[] { "a", "b", null, "c" },
				SeparatedASCIIImportTableModel.parseLine(0, List.of("a,b,,c"), ",", ""));
		assertArrayEquals(new String[] { null, "a", null },
				SeparatedASCIIImportTableModel.parseLine(0, List.of(",a,"), ",", ""));
		assertArrayEquals(new String[] { "" }, SeparatedASCIIImportTableModel.parseLine(0, List.of(""), ",", "\""),
				"an empty line is one empty value");
	}

	@Test
	void aQualifiedValueKeepsItsSeparatorsAndADoubledQualifier() {
		assertArrayEquals(new String[] { "x,y", "z" },
				SeparatedASCIIImportTableModel.parseLine(0, List.of("\"x,y\",z"), ",", "\""));
		assertArrayEquals(new String[] { "a\"b", "c" },
				SeparatedASCIIImportTableModel.parseLine(0, List.of("\"a\"\"b\",c"), ",", "\""));
		assertArrayEquals(new String[] { null, "1" },
				SeparatedASCIIImportTableModel.parseLine(0, List.of("\"\",1"), ",", "\""),
				"an empty qualified value is null");
	}

	@Test
	void aQualifiedValueOverTwoLinesBecomesOneRow() {
		List<String> lines = new ArrayList<>(List.of("\"first", "second\",x", "next,y"));

		String[] values = SeparatedASCIIImportTableModel.parseLine(0, lines, ",", "\"");

		assertEquals("x", values[1]);
		assertEquals(2, lines.size(), "the two lines are joined");
		assertEquals("\"first\nsecond\",x", lines.get(0));
		assertEquals("next,y", lines.get(1));
	}

	@Test
	void theRowsAndColumnsComeFromTheLines() {
		SeparatedASCIIImportTableModel model = model("\t", "\"", false, "\"jan,piet\"\t13", "trude\t40");

		assertEquals(2, model.getRowCount());
		assertEquals(2, model.getColumnCount());
		assertEquals(List.of("jan,piet", "13"), row(model, 0));
		assertEquals(List.of("trude", "40"), row(model, 1));
		assertNull(model.getValueAt(0, 5), "beyond the last column");
		assertNull(model.getValueAt(9, 0), "beyond the last row");
		assertFalse(model.isCellEditable(0, 0));
		model.setValueAt("changed", 0, 0);
		assertEquals("jan,piet", model.getValueAt(0, 0), "the model is read only");
	}

	@Test
	void theHeaderRowNamesTheColumnsAndIsNoDataRow() {
		SeparatedASCIIImportTableModel model = model(";", SeparatedASCIIImportTableModel.NONE_QUALIFIER, true,
				"name;;city", "anna;1;Utrecht");

		assertEquals(1, model.getRowCount());
		assertEquals("name", model.getColumnName(0));
		assertEquals("(2)", model.getColumnName(1), "a column without a name gets its number");
		assertEquals("city", model.getColumnName(2));
		assertEquals("", model.getColumnName(7));
		assertEquals(List.of("anna", "1", "Utrecht"), row(model, 0));
		assertEquals("name;(2);city;\nanna;1;Utrecht;\n", model.toString());

		model.setUseHeaderRow(false);
		assertEquals(2, model.getRowCount());
		assertEquals("name", model.getValueAt(0, 0));
	}

	@Test
	void withoutASeparatorEveryLineIsOneValue() {
		SeparatedASCIIImportTableModel model = model("", "", false, "a,b", "c");

		assertEquals(1, model.getColumnCount());
		assertEquals("a,b", model.getValueAt(0, 0));
		assertEquals("a,b", model.getColumnName(0));
	}

	@Test
	void anIncompleteLastLineIsGivenBackAndLeftOut() {
		SeparatedASCIIImportTableModel model = new SeparatedASCIIImportTableModel();
		model.setSeparator(",");
		model.setTextQualifier("\"");

		String lastLine = model.setList(new ArrayList<>(List.of("a,1", "b,\"open")), false);

		assertEquals("b,\"open", lastLine);
		assertEquals(1, model.getRowCount());
		assertEquals("a", model.getValueAt(0, 0));
	}

	@Test
	void onlyTheFirstCharacterOfAQualifierIsUsed() {
		SeparatedASCIIImportTableModel model = model(",", "'xyz", false, "'a,b',c");

		assertEquals(List.of("a,b", "c"), row(model, 0));
	}

	@Test
	void anEmptyModelHasNoRows() {
		assertEquals(0, new SeparatedASCIIImportTableModel().getRowCount());
	}
}
