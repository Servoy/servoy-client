package com.servoy.j2db.dataui;

import java.awt.Color;
import java.awt.Font;

import javax.swing.text.Style;
import javax.swing.text.html.CSS;
import javax.swing.text.html.StyleSheet;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import com.servoy.j2db.util.PersistHelper;

/**
 * Simple test class
 * @author jblok
 */
public class StyleSheetTest
{
	@Test
	public void testStyleSheet()
	{
		StyleSheet ss = new StyleSheet();
		ss.addRule("button\n" +
			"{\n" +
			"	font-family: sans-serif;\n" +
			"	color: #242424;\n" +
			"   font-size: 12px;\n" +
			"	line-height: 1.5em;\n" +
			"	padding: 10px;\n" +
			"	margin: 0px;\n background-color: #FFFFFF;\n" +
			"	border-color: #EEEEEE #CCCCCC #CCCCCC #EEEEEE;\n" +
			"	border-width: 1px;\n" +
			"	border-style: solid;\n" +
			"}\n" +
			"label.first\n" +
			"{\n" +
			"	background-color: #646643;\n" +
			"	border-width: 12px;\n" +
			"}\n" +
			"label.myview\n" +
			"{\n" +
			"	background-color: #CC6643;\n" +
			"	border-width: 12px;\n" +
			"}\n");

		ss.addRule("button.default\n" +
			"{\n" +
			"	color: #343343;\n" +
			"	border-width: 2px;\n" +
			"}\n");

		Style s = ss.getStyle("button");//a.first
		if (s != null)
		{
//			Enumeration e = s.getAttributeNames();
//			while (e.hasMoreElements())
//			{
//				Object key = e.nextElement();
//				System.out.print(key);
//				System.out.print(" = ");
//				Object val = s.getAttribute(key);
//				System.out.println(val);
//			}

			if (s.getAttribute(CSS.Attribute.COLOR) != null)
			{
				Color cf = ss.getForeground(s);
				assertEquals("#242424", PersistHelper.createColorString(cf));
			}
			if (s.getAttribute(CSS.Attribute.BACKGROUND_COLOR) != null)
			{
				Color cb = ss.getBackground(s);
				assertEquals("#ffffff", PersistHelper.createColorString(cb));
			}
			if (s.getAttribute(CSS.Attribute.FONT_FAMILY) != null)
			{
				Font f = ss.getFont(s);
				assertEquals("sansserif", f.getName().toLowerCase());
			}

			//see BoxPainter for getBorder/getInsets/getLength examples
		}
	}
}
