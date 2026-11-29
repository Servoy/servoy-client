/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2013 Servoy BV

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

package com.servoy.j2db.plugins;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import com.servoy.j2db.util.Pair;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * This tests if some constants from solution model have been removed/moved or changed their type and breaking backwards compatibility
 * @author obuligan
 *
 */
public class TestSolutionModelConstants
{
	public int myInt = 0;
	public long myLong = 1;
	public float myFloat = 2;
	public double myDouble = 3;

	List<Pair<String, List<Pair<String, String>>>> solModelInterfaces = new ArrayList<Pair<String, List<Pair<String, String>>>>();

	@Test
	public void testSolutionModelConstants() throws Exception
	{
		Pair<String, List<Pair<String, String>>> clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.base.solutionmodel.IBaseSMDefaults", null);
		List<Pair<String, String>> constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("String", "DEFAULT"));
		constants.add(new Pair<String, String>("String", "NONE"));
		constants.add(new Pair<String, String>("String", "IGNORE"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);


		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.j2db.solutionmodel.ISMDefaults", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("com.servoy.j2db.solutionmodel.ISMMethod", "COMMAND_DEFAULT"));
		constants.add(new Pair<String, String>("com.servoy.j2db.solutionmodel.ISMMethod", "COMMAND_NONE"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);

		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.j2db.solutionmodel.ISMAlignment", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "DEFAULT"));
		constants.add(new Pair<String, String>("int", "CENTER"));
		constants.add(new Pair<String, String>("int", "TOP"));
		constants.add(new Pair<String, String>("int", "LEFT"));
		constants.add(new Pair<String, String>("int", "BOTTOM"));
		constants.add(new Pair<String, String>("int", "RIGHT"));
		constants.add(new Pair<String, String>("int", "SPLIT_HORIZONTAL"));
		constants.add(new Pair<String, String>("int", "SPLIT_VERTICAL"));
		constants.add(new Pair<String, String>("int", "ACCORDION_PANEL"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);


		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.j2db.solutionmodel.ISMAnchor", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "NORTH"));
		constants.add(new Pair<String, String>("int", "EAST"));
		constants.add(new Pair<String, String>("int", "SOUTH"));
		constants.add(new Pair<String, String>("int", "WEST"));
		constants.add(new Pair<String, String>("int", "DEFAULT"));
		constants.add(new Pair<String, String>("int", "ALL"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);

		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.j2db.solutionmodel.ISMBevelType", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "RAISED"));
		constants.add(new Pair<String, String>("int", "LOWERED"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);

		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.j2db.solutionmodel.ISMCursor", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "DEFAULT_CURSOR"));
		constants.add(new Pair<String, String>("int", "HAND_CURSOR"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);

		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.j2db.solutionmodel.ISMFontStyle", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "PLAIN"));
		constants.add(new Pair<String, String>("int", "BOLD"));
		constants.add(new Pair<String, String>("int", "ITALIC"));
		constants.add(new Pair<String, String>("int", "BOLD_ITALIC"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);

		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.j2db.solutionmodel.ISMPageOrientation", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "PORTRAIT"));
		constants.add(new Pair<String, String>("int", "LANDSCAPE"));
		constants.add(new Pair<String, String>("int", "REVERSE_LANDSCAPE"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);

		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.j2db.solutionmodel.ISMMediaOption", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "CROP"));
		constants.add(new Pair<String, String>("int", "REDUCE"));
		constants.add(new Pair<String, String>("int", "ENLARGE"));
		constants.add(new Pair<String, String>("int", "KEEPASPECT"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);


		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.j2db.solutionmodel.ISMPrintSliding", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "NO_SLIDING"));
		constants.add(new Pair<String, String>("int", "ALLOW_MOVE_PLUS_X"));
		constants.add(new Pair<String, String>("int", "ALLOW_MOVE_MIN_X"));
		constants.add(new Pair<String, String>("int", "ALLOW_MOVE_X"));
		constants.add(new Pair<String, String>("int", "ALLOW_MOVE_PLUS_Y"));
		constants.add(new Pair<String, String>("int", "ALLOW_MOVE_MIN_Y"));
		constants.add(new Pair<String, String>("int", "ALLOW_MOVE_Y"));
		constants.add(new Pair<String, String>("int", "GROW_WIDTH"));
		constants.add(new Pair<String, String>("int", "SHRINK_WIDTH"));
		constants.add(new Pair<String, String>("int", "GROW_HEIGHT"));
		constants.add(new Pair<String, String>("int", "SHRINK_HEIGHT"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);

		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.j2db.solutionmodel.ISMScrollbar", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "SCROLLBARS_WHEN_NEEDED"));
		constants.add(new Pair<String, String>("int", "VERTICAL_SCROLLBAR_AS_NEEDED"));
		constants.add(new Pair<String, String>("int", "VERTICAL_SCROLLBAR_ALWAYS"));
		constants.add(new Pair<String, String>("int", "VERTICAL_SCROLLBAR_NEVER"));
		constants.add(new Pair<String, String>("int", "HORIZONTAL_SCROLLBAR_AS_NEEDED"));
		constants.add(new Pair<String, String>("int", "HORIZONTAL_SCROLLBAR_ALWAYS"));
		constants.add(new Pair<String, String>("int", "HORIZONTAL_SCROLLBAR_NEVER"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);

		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.j2db.solutionmodel.ISMTitleJustification", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "DEFAULT"));
		constants.add(new Pair<String, String>("int", "LEFT"));
		constants.add(new Pair<String, String>("int", "CENTER"));
		constants.add(new Pair<String, String>("int", "RIGHT"));
		constants.add(new Pair<String, String>("int", "LEADING"));
		constants.add(new Pair<String, String>("int", "TRAILING"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);

		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.j2db.solutionmodel.ISMTitlePosition", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "DEFAULT"));
		constants.add(new Pair<String, String>("int", "ABOVE_TOP"));
		constants.add(new Pair<String, String>("int", "TOP"));
		constants.add(new Pair<String, String>("int", "BELOW_TOP"));
		constants.add(new Pair<String, String>("int", "ABOVE_BOTTOM"));
		constants.add(new Pair<String, String>("int", "BELOW_BOTTOM"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);

		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.j2db.solutionmodel.ISMUnits", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "MM"));
		constants.add(new Pair<String, String>("int", "INCH"));
		constants.add(new Pair<String, String>("int", "PIXELS"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);


		// <-------- Component Constants ------>
		//JSField
		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.base.solutionmodel.IBaseSMField", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "TEXT_FIELD"));
		constants.add(new Pair<String, String>("int", "TEXT_AREA"));
		constants.add(new Pair<String, String>("int", "COMBOBOX"));
		constants.add(new Pair<String, String>("int", "RADIOS"));
		constants.add(new Pair<String, String>("int", "CHECKS"));
		constants.add(new Pair<String, String>("int", "PASSWORD"));
		constants.add(new Pair<String, String>("int", "RTF_AREA"));
		constants.add(new Pair<String, String>("int", "HTML_AREA"));
		constants.add(new Pair<String, String>("int", "IMAGE_MEDIA"));
		constants.add(new Pair<String, String>("int", "TYPE_AHEAD"));
		constants.add(new Pair<String, String>("int", "LIST_BOX"));
		constants.add(new Pair<String, String>("int", "LISTBOX"));
		constants.add(new Pair<String, String>("int", "MULTISELECT_LISTBOX"));
		constants.add(new Pair<String, String>("int", "SPINNER"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);

		//JSPart
		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.base.solutionmodel.IBaseSMPart", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "BODY"));
		constants.add(new Pair<String, String>("int", "FOOTER"));
		constants.add(new Pair<String, String>("int", "HEADER"));
		constants.add(new Pair<String, String>("int", "LEADING_GRAND_SUMMARY"));
		constants.add(new Pair<String, String>("int", "LEADING_SUBSUMMARY"));
		constants.add(new Pair<String, String>("int", "TITLE_FOOTER"));
		constants.add(new Pair<String, String>("int", "TITLE_HEADER"));
		constants.add(new Pair<String, String>("int", "TRAILING_GRAND_SUMMARY"));
		constants.add(new Pair<String, String>("int", "TRAILING_SUBSUMMARY"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);

		//JSForm normal clients
		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.base.solutionmodel.IBaseSMForm", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "LIST_VIEW"));
		constants.add(new Pair<String, String>("int", "LOCKED_TABLE_VIEW"));
		constants.add(new Pair<String, String>("int", "RECORD_VIEW"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);

		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.j2db.solutionmodel.ISMForm", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "LOCKED_LIST_VIEW"));
		constants.add(new Pair<String, String>("int", "LOCKED_RECORD_VIEW"));
		constants.add(new Pair<String, String>("int", "DEFAULT_ENCAPSULATION"));
		constants.add(new Pair<String, String>("int", "PRIVATE_ENCAPSULATION"));
		constants.add(new Pair<String, String>("int", "MODULE_PRIVATE_ENCAPSULATION"));
		constants.add(new Pair<String, String>("int", "HIDE_DATAPROVIDERS_ENCAPSULATION"));
		constants.add(new Pair<String, String>("int", "HIDE_FOUNDSET_ENCAPSULATION"));
		constants.add(new Pair<String, String>("int", "HIDE_CONTROLLER_ENCAPSULATION"));
		constants.add(new Pair<String, String>("int", "HIDE_ELEMENTS_ENCAPSULATION"));
		constants.add(new Pair<String, String>("String", "EMPTY_FOUNDSET"));
		constants.add(new Pair<String, String>("String", "SEPARATE_FOUNDSET"));
		constants.add(new Pair<String, String>("int", "SELECTION_MODE_DEFAULT"));
		constants.add(new Pair<String, String>("int", "SELECTION_MODE_SINGLE"));
		constants.add(new Pair<String, String>("int", "SELECTION_MODE_MULTI"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);

		//JSRelation
		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.j2db.solutionmodel.ISMRelation", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "INNER_JOIN"));
		constants.add(new Pair<String, String>("int", "LEFT_OUTER_JOIN"));
		constants.add(new Pair<String, String>("int", "RIGHT_OUTER_JOIN"));
		constants.add(new Pair<String, String>("int", "FULL_JOIN"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);

		//JSRelationItem
		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.j2db.solutionmodel.ISMRelationItem", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("String", "LITERAL_PREFIX"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);

		//JSTabPanel
		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.j2db.solutionmodel.ISMTabPanel", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "DEFAULT_ORIENTATION"));
		constants.add(new Pair<String, String>("int", "HIDE"));
		constants.add(new Pair<String, String>("int", "SPLIT_HORIZONTAL"));
		constants.add(new Pair<String, String>("int", "SPLIT_VERTICAL"));
		constants.add(new Pair<String, String>("int", "ACCORDION_PANEL"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);

		//JSValueList
		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.j2db.solutionmodel.ISMValueList", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "CUSTOM_VALUES"));
		constants.add(new Pair<String, String>("int", "DATABASE_VALUES"));
		constants.add(new Pair<String, String>("int", "EMPTY_VALUE_ALWAYS"));
		constants.add(new Pair<String, String>("int", "EMPTY_VALUE_NEVER"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);

		//JSVariable
		clazz = new Pair<String, List<Pair<String, String>>>("com.servoy.base.solutionmodel.IBaseSMVariable", null);
		constants = new ArrayList<Pair<String, String>>();
		constants.add(new Pair<String, String>("int", "DATETIME"));
		constants.add(new Pair<String, String>("int", "TEXT"));
		constants.add(new Pair<String, String>("int", "NUMBER"));
		constants.add(new Pair<String, String>("int", "INTEGER"));
		constants.add(new Pair<String, String>("int", "MEDIA"));
		clazz.setRight(constants);
		solModelInterfaces.add(clazz);
		// for each class
		for (Pair<String, List<Pair<String, String>>> classPair : solModelInterfaces)
		{
			Class< ? > c = Class.forName(classPair.getLeft());
			// for each field
			for (Pair<String, String> fieldPair : classPair.getRight())
			{
				Field field = c.getField(fieldPair.getRight());
				int.class.isAssignableFrom(c);
				assertTrue(field.getType().toString().contains(fieldPair.getLeft().toString()));
			}
		}
	}
}
