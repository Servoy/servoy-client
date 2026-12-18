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

package com.servoy.j2db.dataprocessing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.persistence.IColumnTypes;

/**
 * A dataset as html and as a script object ({@link JSDataSet}): the html table
 * has a header of the column names unless asked not to, the default border and
 * class or the properties a script added per table, row, column or cell,
 * escaped values, kept or marked up new lines and indent; a script sets a
 * column of the current row by its name, and a column without a name is named
 * by its number.
 */
@SuppressWarnings("nls")
class JSDataSetHtmlTest {
	private Context cx;

	@BeforeEach
	void setUp() {
		cx = Context.enter();
	}

	@AfterEach
	void tearDown() {
		Context.exit();
	}

	private static JSDataSet dataSet(String[] names) {
		BufferedDataSet set = new BufferedDataSet(names, new int[] { IColumnTypes.TEXT, IColumnTypes.TEXT });
		set.addRow(new Object[] { "a<b", "x\ny" });
		set.addRow(new Object[] { "c", "d" });
		return new JSDataSet(set);
	}

	@Test
	void theHtmlHasAHeaderTheDefaultPropertiesAndTheRows() {
		String html = dataSet(new String[] { "name", "note" }).js_getAsHTML();
		assertTrue(html.startsWith("<TABLE "), html);
		assertTrue(html.contains("BORDER=\"1\""), html);
		assertTrue(html.contains("<TR class=\"text\"><TD><B>name</B></TD><TD><B>note</B></TD></TR>"), html);
		assertTrue(html.contains("<TD>a<b</TD>"), "not escaped by default: " + html);
		assertTrue(html.endsWith("</TABLE>"), html);
		assertFalse(html.contains("\n\t"), "no indent");
	}

	@Test
	void valuesAreEscapedAndNewLinesMarkedUpWhenAsked() {
		String html = dataSet(new String[] { "name", "note" }).js_getAsHTML(Boolean.TRUE, Boolean.FALSE, Boolean.TRUE,
				Boolean.TRUE, Boolean.FALSE);
		assertTrue(html.contains("a&lt;b"), html);
		assertTrue(html.contains("<p>x<br/>y</p>"), html);
		assertFalse(html.contains("<B>name</B>"), "no column names");
		assertTrue(html.contains("\n\t<TR"), "indented");
	}

	@Test
	void aScriptAddsPropertiesPerTableRowColumnAndCell() {
		JSDataSet dataSet = dataSet(new String[] { "name", "note" });
		dataSet.js_addHTMLProperty(-1, -1, "BORDER", "0");
		dataSet.js_addHTMLProperty(1, 0, "class", "first");
		dataSet.js_addHTMLProperty(0, 2, "align", "right");
		dataSet.js_addHTMLProperty(2, 2, "bgcolor", "red");
		String html = dataSet.js_getAsHTML(Boolean.FALSE, Boolean.FALSE, Boolean.FALSE, Boolean.FALSE, Boolean.FALSE);
		assertTrue(html.startsWith("<TABLE BORDER=\"0\">"), html);
		assertTrue(html.contains("<TR class=\"first\"><TD>a<b</TD><TD align=\"right\">"), html);
		assertTrue(html.contains("<TD align=\"right\"bgcolor=\"red\">d</TD>"), html);
		assertFalse(html.contains("class=\"text\""), "no defaults once a script added properties");
	}

	@Test
	void aScriptSetsAColumnOfTheCurrentRowByName() {
		JSDataSet dataSet = dataSet(new String[] { "Name", null });
		Scriptable scriptable = dataSet;
		dataSet.js_setRowIndex(2);
		scriptable.put("name", scriptable, "changed");
		scriptable.put("c2", scriptable, "second column");
		scriptable.put("missing", scriptable, "ignored");
		assertEquals("changed", dataSet.getDataSet().getRow(1)[0], "the column name is lower case");
		assertEquals("second column", dataSet.getDataSet().getRow(1)[1], "a column without a name is c and its number");
		scriptable.put("rowIndex", scriptable, Integer.valueOf(1));
		assertEquals(1, dataSet.js_getRowIndex());
		assertEquals("a<b", dataSet.getDataSet().getRow(0)[0]);
	}
}
