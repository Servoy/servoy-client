/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2010 Servoy BV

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

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Jan Blok
 *
 */
public class JSDataSetTests
{
	@Test
	public void testModifyGridWithHTMLAttribute()
	{
		String[] colnames = new String[] { "c1", "c2", "c3" };
		List<Object[]> rows = new ArrayList<Object[]>();
		rows.add(new Object[] { 0, 0, 0 });
		rows.add(new Object[] { 0, 1, 0 });
		rows.add(new Object[] { 0, 0, 0 });
		IDataSet ds = new BufferedDataSet(colnames, rows);
		JSDataSet jsds = new JSDataSet(ds);
		jsds.addHTMLProperty(1, 1, "background", "green");
		String html = jsds.js_getAsHTML();
//		System.out.println(html);
		assertTrue(html.contains("<TD background=\"green\">1</TD>"));

		jsds.js_addRow(1, new Object[] { 0, 0, 0 });
		assertTrue(html.contains("<TD background=\"green\">1</TD>"));
		jsds.js_addRow(new Object[] { 0, 0, 0 });
		assertTrue(html.contains("<TD background=\"green\">1</TD>"));
		jsds.js_removeRow(1);
		assertTrue(html.contains("<TD background=\"green\">1</TD>"));
		jsds.js_removeRow(3);
		assertTrue(html.contains("<TD background=\"green\">1</TD>"));

		jsds.js_addColumn("ci1", 1);
		assertTrue(html.contains("<TD background=\"green\">1</TD>"));
		jsds.js_addColumn("ci2", 3);
		assertTrue(html.contains("<TD background=\"green\">1</TD>"));
		jsds.js_removeColumn(1);
		assertTrue(html.contains("<TD background=\"green\">1</TD>"));
		jsds.js_removeColumn(3);
		assertTrue(html.contains("<TD background=\"green\">1</TD>"));
	}
}
