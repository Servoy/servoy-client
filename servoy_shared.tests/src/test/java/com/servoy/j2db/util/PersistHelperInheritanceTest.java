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

package com.servoy.j2db.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.Point;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.GraphicalComponent;
import com.servoy.j2db.persistence.IPersist;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Tab;
import com.servoy.j2db.persistence.TabPanel;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * How {@link PersistHelper} follows form inheritance: the super persist of an
 * element that overrides one of a super form, the base of the chain, the
 * override hierarchy, orphaned overrides, extra children of an override and the
 * inherited elements of a form.
 */
@SuppressWarnings("nls")
class PersistHelperInheritanceTest {
	private Solution solution;
	private Form base;
	private Form middle;
	private Form child;
	private GraphicalComponent baseLabel;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		base = form("base", null);
		middle = form("middle", base);
		child = form("child", middle);
		baseLabel = base.createNewGraphicalComponent(new Point(10, 10));
		baseLabel.setName("title");
	}

	private Form form(String name, Form superForm) throws Exception {
		Form form = solution.createNewForm(DummyValidator.INSTANCE, null, name, null, false, new Dimension(300, 200));
		if (superForm != null) {
			form.setExtendsID(superForm.getUUID().toString());
			form.setExtendsForm(superForm);
		}
		return form;
	}

	/** an element of the form that overrides the given element of a super form */
	private static GraphicalComponent override(Form form, IPersist overridden) throws Exception {
		GraphicalComponent override = form.createNewGraphicalComponent(new Point(0, 0));
		override.setExtendsID(overridden.getUUID().toString());
		return override;
	}

	@Test
	void theSuperPersistOfAnOverrideIsTheElementOfTheNearestSuperFormThatHasIt() throws Exception {
		GraphicalComponent childLabel = override(child, baseLabel);

		assertSame(baseLabel, PersistHelper.getSuperPersist(childLabel),
				"found through the middle form, which does not override it");
		assertSame(middle, PersistHelper.getSuperPersist(child), "the super persist of a form is the form it extends");
		assertNull(PersistHelper.getSuperPersist(baseLabel), "not an override");
		assertNull(PersistHelper.getSuperPersist(base));
	}

	@Test
	void theBaseAndTheHierarchyOfAnOverrideGoThroughEveryLevel() throws Exception {
		GraphicalComponent middleLabel = override(middle, baseLabel);
		GraphicalComponent childLabel = override(child, middleLabel);

		assertSame(baseLabel, PersistHelper.getBasePersist(childLabel));
		assertSame(base, PersistHelper.getBasePersist(child));
		assertEquals(List.of(childLabel, middleLabel, baseLabel), PersistHelper.getOverrideHierarchy(childLabel));
		assertEquals(List.of(baseLabel), PersistHelper.getOverrideHierarchy(baseLabel));
	}

	@Test
	void anOverrideOfAnElementThatIsGoneIsAnOrphan() throws Exception {
		GraphicalComponent childLabel = override(child, baseLabel);
		GraphicalComponent orphan = child.createNewGraphicalComponent(new Point(0, 0));
		orphan.setExtendsID(com.servoy.j2db.util.UUID.randomUUID().toString());

		assertTrue(PersistHelper.isOverrideElement(childLabel));
		assertFalse(PersistHelper.isOverrideElement(baseLabel));
		assertFalse(PersistHelper.isOverrideElement("not a persist"));
		assertFalse(PersistHelper.isOverrideOrphanElement(childLabel));
		assertTrue(PersistHelper.isOverrideOrphanElement(orphan));
		assertFalse(PersistHelper.isOverrideOrphanElement(baseLabel));
	}

	@Test
	void theChildrenOfAFormHierarchyAreItsOwnAndTheInheritedOnesWithoutOrphans() throws Exception {
		GraphicalComponent childLabel = override(child, baseLabel);
		GraphicalComponent extra = child.createNewGraphicalComponent(new Point(5, 5));
		GraphicalComponent orphan = child.createNewGraphicalComponent(new Point(0, 0));
		orphan.setExtendsID(com.servoy.j2db.util.UUID.randomUUID().toString());
		GraphicalComponent middleOnly = middle.createNewGraphicalComponent(new Point(7, 7));

		List<IPersist> children = PersistHelper.getHierarchyChildren(child);

		assertTrue(children.contains(childLabel), "the override instead of the overridden element");
		assertFalse(children.contains(baseLabel));
		assertTrue(children.contains(extra));
		assertTrue(children.contains(middleOnly), "an element inherited from the middle form");
		assertFalse(children.contains(orphan), "an override of a deleted element");
	}

	@Test
	void anOverrideWithAnExtraChildHasOverrideChildren() throws Exception {
		TabPanel baseTabs = base.createNewTabPanel("tabs");
		Form tabForm = form("orders", null);
		baseTabs.createNewTab("first", null, tabForm);
		TabPanel childTabs = child.createNewTabPanel("tabs");
		childTabs.setExtendsID(baseTabs.getUUID().toString());

		assertFalse(PersistHelper.hasOverrideChildren(childTabs), "nothing added or changed");

		Tab extraTab = childTabs.createNewTab("second", null, tabForm);
		assertTrue(PersistHelper.hasOverrideChildren(childTabs),
				"a tab the super tab panel does not have: " + extraTab.getText());
		assertFalse(PersistHelper.hasOverrideChildren(baseTabs), "not an override");
		assertFalse(PersistHelper.hasOverrideChildren(baseLabel));
	}

	@Test
	void anElementOfASuperFormIsInheritedInTheContextOfTheChildForm() throws Exception {
		GraphicalComponent childLabel = override(child, baseLabel);
		GraphicalComponent own = child.createNewGraphicalComponent(new Point(1, 1));

		assertTrue(Utils.isInheritedFormElement(baseLabel, child));
		assertTrue(Utils.isInheritedFormElement(childLabel, child), "an override is inherited too");
		assertFalse(Utils.isInheritedFormElement(own, child));
		assertFalse(Utils.isInheritedFormElement(child, child), "a form itself is never inherited");
		assertFalse(Utils.isInheritedFormElement(baseLabel, base));
	}
}
