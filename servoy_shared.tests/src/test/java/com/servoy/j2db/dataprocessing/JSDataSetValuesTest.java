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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.util.ServoyException;

/**
 * A {@link JSDataSet} as scripting sees it: 1-based rows and columns, adding
 * and removing them, values, column names and types, sorting on a column, the
 * text and html output with html properties, and the exception of a failed
 * query.
 */
@SuppressWarnings("nls")
class JSDataSetValuesTest {
	private JSDataSet dataset;

	@BeforeEach
	void setUp() {
		List<Object[]> rows = new ArrayList<>();
		rows.add(new Object[] { Integer.valueOf(2), "b" });
		rows.add(new Object[] { Integer.valueOf(1), "a" });
		rows.add(new Object[] { Integer.valueOf(3), null });
		dataset = new JSDataSet(new BufferedDataSet(new String[] { "id", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT }, rows));
	}

	@Test
	void rowsAndColumnsAreCountedAndReadOneBased() {
		assertEquals(3, dataset.js_getMaxRowIndex());
		assertEquals(2, dataset.js_getMaxColumnIndex());
		assertEquals("b", dataset.js_getValue(1, 2));
		assertNull(dataset.js_getValue(0, 1), "row 0 does not exist");
		assertNull(dataset.js_getValue(1, 3), "column 3 does not exist");
		assertEquals("id", dataset.js_getColumnName(1));
		assertNull(dataset.js_getColumnName(3));
		assertArrayEquals(new String[] { "id", "name" }, dataset.js_getColumnNames());
		assertEquals(Integer.valueOf(IColumnTypes.INTEGER), dataset.js_getColumnType(1));
		assertNull(dataset.js_getColumnType(9));
		assertArrayEquals(new Object[] { Integer.valueOf(2), Integer.valueOf(1), Integer.valueOf(3) },
				dataset.js_getColumnAsArray(1));
		assertNull(dataset.js_getColumnAsArray(5));
		assertArrayEquals(new Object[] { Integer.valueOf(1), "a" }, dataset.js_getRowAsArray(2));
		assertNull(dataset.js_getRowAsArray(4));
		assertFalse(dataset.js_hadMoreData());
	}

	@Test
	void theRowIndexStaysWithinTheRows() {
		dataset.js_setRowIndex(2);
		assertEquals(2, dataset.js_getRowIndex());
		dataset.js_setRowIndex(9);
		assertEquals(2, dataset.js_getRowIndex(), "an index past the rows is ignored");
		dataset.js_setRowIndex(0);
		assertEquals(2, dataset.js_getRowIndex());
	}

	@Test
	void rowsAreAddedPaddedAndRemoved() {
		dataset.js_addRow(new Object[] { Integer.valueOf(4) });
		assertEquals(4, dataset.js_getMaxRowIndex());
		assertArrayEquals(new Object[] { Integer.valueOf(4), null }, dataset.js_getRowAsArray(4),
				"padded to the column count");
		dataset.js_addRow(1, new Object[] { Integer.valueOf(0), "first" });
		assertEquals("first", dataset.js_getValue(1, 2));
		dataset.js_addRow(null);
		assertEquals(5, dataset.js_getMaxRowIndex(), "a null row is not added");

		dataset.js_removeRow(1);
		assertEquals("b", dataset.js_getValue(1, 2));
		dataset.js_removeRow(9);
		assertEquals(4, dataset.js_getMaxRowIndex(), "an unknown row is not removed");
		dataset.js_removeRow(-1);
		assertEquals(0, dataset.js_getMaxRowIndex(), "-1 removes all rows");
	}

	@Test
	void columnsAreAddedAndRemoved() {
		assertTrue(dataset.js_addColumn("price"));
		assertEquals(3, dataset.js_getMaxColumnIndex());
		assertEquals("price", dataset.js_getColumnName(3), "added at the end");
		assertTrue(dataset.js_addColumn("code", Integer.valueOf(1), Integer.valueOf(IColumnTypes.TEXT)));
		assertEquals("code", dataset.js_getColumnName(1));
		assertEquals(Integer.valueOf(IColumnTypes.TEXT), dataset.js_getColumnType(1));

		assertTrue(dataset.js_removeColumn(1));
		assertEquals("id", dataset.js_getColumnName(1));
		dataset.js_setColumnName(1, "key");
		assertEquals("key", dataset.js_getColumnName(1));
		dataset.js_setColumnName(7, "ignored");
		assertArrayEquals(new String[] { "key", "name", "price" }, dataset.js_getColumnNames());
	}

	@Test
	void valuesAreSetPerCellOrAsColumnName() {
		dataset.js_setValue(1, 2, "changed");
		assertEquals("changed", dataset.js_getValue(1, 2));
		dataset.js_setValue(0, 1, "number");
		assertEquals("number", dataset.js_getColumnName(1), "row 0 sets the column name");
		dataset.js_setValue(0, 2, null);
		assertEquals("", dataset.js_getColumnName(2), "a null column name becomes empty");
		dataset.js_setValue(9, 1, "ignored");
		assertEquals(3, dataset.js_getMaxRowIndex());
	}

	@Test
	void theDatasetIsSortedOnAColumn() {
		dataset.js_sort(Integer.valueOf(1), Boolean.TRUE);
		assertArrayEquals(new Object[] { Integer.valueOf(1), Integer.valueOf(2), Integer.valueOf(3) },
				dataset.js_getColumnAsArray(1));
		dataset.js_sort(Integer.valueOf(1), Boolean.FALSE);
		assertArrayEquals(new Object[] { Integer.valueOf(3), Integer.valueOf(2), Integer.valueOf(1) },
				dataset.js_getColumnAsArray(1));
		dataset.js_sort(Integer.valueOf(7), Boolean.TRUE);
		assertArrayEquals(new Object[] { Integer.valueOf(3), Integer.valueOf(2), Integer.valueOf(1) },
				dataset.js_getColumnAsArray(1), "an unknown column leaves the order");
	}

	@Test
	void theTextHasSeparatorsAndDoubledDelimiters() {
		dataset.js_setValue(1, 2, "say \"hi\"");
		assertEquals("\"id\",\"name\"\n\"2\",\"say \"\"hi\"\"\"\n\"1\",\"a\"\n\"3\",\"\"\n",
				dataset.js_getAsText(",", "\n", "\"", true));
		assertEquals("2;say \"hi\"|1;a|3;|", dataset.js_getAsText(";", "|", null, false));
		assertNull(dataset.js_getAsText(null, "\n", "", true));
	}

	@Test
	void withoutOwnPropertiesTheHtmlGetsTheDefaultTableProperties() {
		String html = dataset.js_getAsHTML();
		assertTrue(html.startsWith("<TABLE BORDER=\"1\" CELLPADDING=\"1\" CELLSPACING=\"0\">"), html);
		assertTrue(html.contains("<TR class=\"text\">"), "the default row class: " + html);
		assertTrue(html.contains("<B>id</B>"), "the column names: " + html);
		assertFalse(dataset.js_getAsHTML(Boolean.FALSE, Boolean.FALSE, Boolean.FALSE, Boolean.FALSE, Boolean.FALSE)
				.contains("<B>id</B>"), "without column names");
	}

	@Test
	void anOwnCellPropertyReplacesTheDefaults() {
		dataset.js_addHTMLProperty(1, 1, "bgcolor", "green");
		String html = dataset.js_getAsHTML();
		assertTrue(html.startsWith("<TABLE >"), "no default table properties once a property is set: " + html);
		assertTrue(html.contains("<TD bgcolor=\"green\">2</TD>"), html);
	}

	@Test
	void theHtmlEscapesValuesWhenAsked() {
		dataset.js_setValue(1, 2, "<b>bold</b>");
		String raw = dataset.js_getAsHTML(Boolean.FALSE, Boolean.FALSE, Boolean.FALSE, Boolean.FALSE, Boolean.TRUE);
		assertTrue(raw.contains("<b>bold</b>"), raw);
		String escaped = dataset.js_getAsHTML(Boolean.TRUE, Boolean.FALSE, Boolean.FALSE, Boolean.FALSE, Boolean.TRUE);
		assertTrue(escaped.contains("&lt;b&gt;bold&lt;/b&gt;"), escaped);
		String pretty = dataset.js_getAsHTML(Boolean.FALSE, Boolean.FALSE, Boolean.FALSE, Boolean.TRUE, Boolean.TRUE);
		assertTrue(pretty.contains("\n\t<TR"), pretty);
	}

	@Test
	void anHtmlPropertyMovesWithAnInsertedRow() {
		dataset.js_addHTMLProperty(2, 2, "class", "marked");
		dataset.js_addRow(1, new Object[] { Integer.valueOf(0), "top" });
		String html = dataset.js_getAsHTML(Boolean.FALSE, Boolean.FALSE, Boolean.FALSE, Boolean.FALSE, Boolean.FALSE);
		assertTrue(html.contains("<TD class=\"marked\">a</TD>"),
				"the property stays on the row that moved down: " + html);
	}

	@Test
	void aFailedQueryGivesAnEmptyDatasetWithTheException() {
		ServoyException exception = new ServoyException(ServoyException.InternalCodes.INTERNAL_ERROR);
		JSDataSet failed = new JSDataSet(exception);
		assertSame(exception, failed.js_getException());
		assertEquals(exception.getMessage(), failed.js_getExceptionMsg());
		assertEquals(0, failed.js_getMaxRowIndex());
		assertNull(dataset.js_getException());
		assertNull(dataset.js_getExceptionMsg());
	}
}
