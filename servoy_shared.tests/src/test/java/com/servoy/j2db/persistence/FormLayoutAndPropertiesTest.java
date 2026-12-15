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

package com.servoy.j2db.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.testutils.InMemRepository;

/**
 * The layout of a {@link Form} (parts and their positions, responsive, css
 * position, absolute or abstract), its named foundset variants, its
 * encapsulation with the mutually exclusive module scope flags, its height,
 * table name, print scale and form css.
 */
@SuppressWarnings("nls")
class FormLayoutAndPropertiesTest {
	private Solution solution;
	private Form form;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", "db:/crm/orders", false,
				new Dimension(300, 200));
	}

	@Test
	void partsAreFoundByTypeAndByTheirYPosition() throws Exception {
		Part header = form.createNewPart(Part.HEADER, 50);
		Part body = form.createNewPart(Part.BODY, 150);
		Part footer = form.createNewPart(Part.FOOTER, 200);

		assertTrue(form.hasPart(Part.BODY));
		assertFalse(form.hasPart(Part.TITLE_HEADER));
		assertSame(header, form.getPartAt(10));
		assertSame(body, form.getPartAt(100));
		assertSame(footer, form.getPartAt(199));
		assertNull(form.getPartAt(250), "below the last part");

		assertEquals(0, form.getPartStartYPos(header.getUUID().toString()));
		assertEquals(50, form.getPartStartYPos(body.getUUID().toString()), "the end of the part before it");
		assertEquals(150, form.getPartStartYPos(footer.getUUID().toString().toUpperCase()),
				"compared case insensitive");
	}

	@Test
	void theLayoutTypeDependsOnPartsCssPositionAndLayoutContainers() throws Exception {
		assertEquals("abstract form (no layout)", form.getLayoutType());
		form.createNewPart(Part.BODY, 200);
		assertEquals("absolute layout", form.getLayoutType());
		form.setUseCssPosition(Boolean.TRUE);
		assertEquals("css position layout", form.getLayoutType());

		Form responsive = solution.createNewForm(DummyValidator.INSTANCE, null, "responsive", null, false,
				new Dimension(300, 200));
		assertFalse(responsive.isResponsiveLayout());
		responsive.createNewLayoutContainer();
		assertTrue(responsive.isResponsiveLayout(), "a layout container makes an old form responsive");
		assertEquals("responsive layout", responsive.getLayoutType());
		responsive.setResponsiveLayout(false);
		assertFalse(responsive.isResponsiveLayout(), "the explicit setting wins");

		Form child = solution.createNewForm(DummyValidator.INSTANCE, null, "child", null, false,
				new Dimension(300, 200));
		Form explicitResponsive = solution.createNewForm(DummyValidator.INSTANCE, null, "base", null, false,
				new Dimension(300, 200));
		explicitResponsive.setResponsiveLayout(true);
		child.setExtendsForm(explicitResponsive);
		assertTrue(child.isResponsiveLayout(), "inherited from the super form");
	}

	@Test
	void theWebComponentsOfAResponsiveFormIncludeThoseInLayoutContainers() throws Exception {
		form.createNewWebComponent("top", "bootstrapcomponents-label");
		LayoutContainer row = form.createNewLayoutContainer();
		row.createNewWebComponent("nested", "bootstrapcomponents-button");
		form.setResponsiveLayout(false);
		assertEquals(List.of("top"), names(form.getWebComponents()), "only the direct children of an absolute form");
		form.setResponsiveLayout(true);
		assertEquals(List.of("nested", "top"), names(form.getWebComponents()), "all of a responsive form, by name");
	}

	private static List<String> names(java.util.Iterator<WebComponent> components) {
		List<String> names = new ArrayList<>();
		components.forEachRemaining(c -> names.add(c.getName()));
		return names;
	}

	@Test
	void theNamedFoundsetHoldsASharedNameOrAGlobalRelation() {
		assertNull(form.getSharedFoundsetName());
		assertNull(form.getGlobalRelationNamedFoundset());
		form.setNamedFoundSet(Form.NAMED_FOUNDSET_SEPARATE_PREFIX + "orders_list");
		assertEquals("orders_list", form.getSharedFoundsetName());
		assertNull(form.getGlobalRelationNamedFoundset());
		form.setNamedFoundSet(Form.NAMED_FOUNDSET_GLOBAL_RELATION_PREFIX + "by_scope");
		assertEquals("by_scope", form.getGlobalRelationNamedFoundset());
		assertNull(form.getSharedFoundsetName());
		form.setNamedFoundSet(Form.NAMED_FOUNDSET_EMPTY);
		assertNull(form.getSharedFoundsetName());
	}

	@Test
	void moduleScopeAndHideInScriptingModuleScopeExcludeEachOther() {
		int both = PersistEncapsulation.MODULE_SCOPE | PersistEncapsulation.HIDE_IN_SCRIPTING_MODULE_SCOPE;
		form.setEncapsulation(PersistEncapsulation.MODULE_SCOPE);
		form.setEncapsulation(both);
		assertEquals(PersistEncapsulation.HIDE_IN_SCRIPTING_MODULE_SCOPE, form.getEncapsulation(),
				"the newly added flag replaces the old one");
		form.setEncapsulation(both);
		assertEquals(PersistEncapsulation.MODULE_SCOPE, form.getEncapsulation());
		form.setEncapsulation(PersistEncapsulation.HIDE_FOUNDSET | PersistEncapsulation.HIDE_ELEMENTS);
		assertEquals(PersistEncapsulation.HIDE_FOUNDSET | PersistEncapsulation.HIDE_ELEMENTS, form.getEncapsulation());
	}

	@Test
	void theHeightIsAlsoTheHeightOfTheFirstPart() throws Exception {
		form.setHeight(120);
		assertEquals(new Dimension(300, 120), form.getSize(), "without parts only the size");
		Part body = form.createNewPart(Part.BODY, 200);
		form.setHeight(250);
		assertEquals(250, body.getHeight());
		assertEquals(250, form.getSize().height);
	}

	@Test
	void tableNamePrintScaleAndMinimumSizeFlags() {
		assertEquals("orders", form.getTableName());
		form.setDataSource("mem:cache");
		assertEquals("cache", form.getTableName());
		form.setDataSource(null);
		assertNull(form.getTableName());

		assertEquals(100, form.getPaperPrintScale(), "0 means 100%");
		form.setPaperPrintScale(75);
		assertEquals(75, form.getPaperPrintScale());

		assertNull(form.getUseMinWidth());
		form.setUseMinWidth(Boolean.TRUE);
		form.setUseMinHeight(Boolean.FALSE);
		assertEquals(Boolean.TRUE, form.getUseMinWidth());
		assertEquals(Boolean.FALSE, form.getUseMinHeight());
	}

	@Test
	void theFormCssIsARuntimePropertyThatMarksTheFormChanged() {
		assertNull(form.getFormCss());
		form.setFormCss(".a { color: red; }");
		assertEquals(".a { color: red; }", form.getFormCss());
		form.clearChanged();
		form.setFormCss(".a { color: red; }");
		assertFalse(form.isChanged(), "the same css is no change");
		form.setFormCss(null);
		assertTrue(form.isChanged());
		assertNull(form.getFormCss());
	}
}
