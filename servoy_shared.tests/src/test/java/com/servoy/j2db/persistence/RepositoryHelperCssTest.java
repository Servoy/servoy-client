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

package com.servoy.j2db.persistence;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.testutils.InMemRepository;
import com.servoy.j2db.util.ComponentFactoryHelper;

/**
 * The css {@link RepositoryHelper#generateCSSText} makes from the style
 * properties of an old repository, for the borders and alignments the field and
 * portal test does not reach: labels and buttons, tabs, bevel, etched, matte
 * and special matte borders, vertical alignment, italic fonts and a transparent
 * background.
 */
@SuppressWarnings({ "nls", "deprecation" })
class RepositoryHelperCssTest {
	private static Integer contentId(int typeId, String name) {
		return Integer.valueOf(
				StaticContentSpecLoader.getContentSpec().getPropertyForObjectTypeByName(typeId, name).getContentID());
	}

	private static String css(int typeId, String... namesAndValues) throws Exception {
		HashMap<Integer, String> values = new HashMap<>();
		for (int i = 0; i < namesAndValues.length; i += 2) {
			values.put(contentId(typeId, namesAndValues[i]), namesAndValues[i + 1]);
		}
		Map<Integer, HashMap<Integer, String>> properties = new LinkedHashMap<>();
		properties.put(Integer.valueOf(typeId), values);
		return RepositoryHelper.generateCSSText(new InMemRepository(), properties);
	}

	private static void assertContains(String css, String... rules) {
		for (String rule : List.of(rules)) {
			assertTrue(css.contains(rule), rule + " in " + css);
		}
	}

	@Test
	void aLabelStyleIsAlsoTheButtonStyle() throws Exception {
		String css = css(IRepository.GRAPHICALCOMPONENTS, "verticalAlignment", "1", "horizontalAlignment", "0",
				"fontType", "Arial,2,10", "background", "#ffffff", "transparent", "true");
		assertContains(css, "label\n{", "button\n{", "vertical-align: text-top;", "text-align: center;",
				"font: italic 10pt;", "background-color: transparent;");
	}

	@Test
	void otherVerticalAlignments() throws Exception {
		assertContains(css(IRepository.GRAPHICALCOMPONENTS, "verticalAlignment", "3"), "vertical-align: text-bottom;");
		assertContains(css(IRepository.GRAPHICALCOMPONENTS, "verticalAlignment", "0", "horizontalAlignment", "2"),
				"vertical-align: middle;", "text-align: left;");
	}

	@Test
	void bevelAndEtchedBorders() throws Exception {
		assertContains(css(IRepository.FIELDS, "borderType", ComponentFactoryHelper.BEVEL_BORDER + ",1,#a,#b,#c,#d"),
				"border-style: inset;", "border-color: #a #b #c #d;");
		assertContains(css(IRepository.FIELDS, "borderType", ComponentFactoryHelper.BEVEL_BORDER + ",0"),
				"border-style: outset;");
		assertContains(css(IRepository.FIELDS, "borderType", ComponentFactoryHelper.ETCHED_BORDER + ",0,#x,#y"),
				"border-style: groove;");
	}

	@Test
	void matteBorders() throws Exception {
		assertContains(css(IRepository.FIELDS, "borderType", ComponentFactoryHelper.MATTE_BORDER + ",1,2,3,4,#f00"),
				"border-color: #f00;", "border-width: 1px 2px 3px 4px;");
		assertContains(
				css(IRepository.FIELDS, "borderType",
						ComponentFactoryHelper.SPECIAL_MATTE_BORDER + ",1.0,2.0,3.0,4.0,#1,#2,#3,#4"),
				"border-color: #1 #2 #3 #4;", "border-width: 1px 2px 3px 4px;");
	}

	@Test
	void aTabGetsTheFieldStyle() throws Exception {
		assertContains(css(IRepository.TABS, "foreground", "#123456"), "field\n{", "color: #123456;");
	}
}
