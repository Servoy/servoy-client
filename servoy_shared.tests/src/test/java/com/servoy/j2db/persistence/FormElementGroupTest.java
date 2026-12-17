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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.testutils.InMemRepository;
import com.servoy.j2db.util.UUID;

/**
 * A {@link FormElementGroup}, the elements of a form that share a group id: its
 * elements, their bounds, visible and enabled when one element is, the name
 * only for a group id that is no uuid, and equality by group id and form.
 */
@SuppressWarnings("nls")
class FormElementGroupTest {
	private FlattenedSolution flattened;
	private Form form;
	private GraphicalComponent first;
	private GraphicalComponent second;

	@BeforeEach
	void setUp() throws Exception {
		Solution solution = InMemRepository.newSolution("crm");
		flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(400, 300));
		first = form.createNewGraphicalComponent(new Point(10, 20));
		first.setSize(new Dimension(50, 10));
		first.setGroupID("header");
		second = form.createNewGraphicalComponent(new Point(100, 40));
		second.setSize(new Dimension(20, 30));
		second.setGroupID("header");
		form.createNewGraphicalComponent(new Point(0, 0)).setGroupID("other");
	}

	@Test
	void theElementsOfTheGroupAndTheirBounds() {
		FormElementGroup group = new FormElementGroup("header", flattened, form);
		assertSame(first, group.getElement(0));
		assertSame(second, group.getElement(1));
		assertNull(group.getElement(2));
		assertEquals(new Rectangle(10, 20, 110, 50), group.getBounds());
		assertEquals(new Point(10, 20), group.getLocation());
		assertEquals(new Dimension(110, 50), group.getSize());
		group.setLocation(new Point(0, 0));
		group.setSize(new Dimension(1, 1));
		assertEquals(new Point(10, 20), group.getLocation(), "the group itself cannot be moved");
		assertSame(form, group.getParent());
	}

	@Test
	void visibleAndEnabledWhenOneElementIs() {
		FormElementGroup group = new FormElementGroup("header", flattened, form);
		assertTrue(group.getVisible());
		assertTrue(group.getEnabled());
		first.setVisible(false);
		first.setEnabled(false);
		assertTrue(group.getVisible());
		second.setVisible(false);
		second.setEnabled(false);
		assertFalse(group.getVisible());
		assertFalse(group.getEnabled());
		group.setVisible(true);
		group.setEnabled(true);
		assertFalse(group.getVisible(), "the group itself has no state");
		assertFalse(new FormElementGroup("nothing", flattened, form).getEnabled());
	}

	@Test
	void onlyAGroupIdThatIsNoUuidIsAName() {
		assertEquals("header", new FormElementGroup("header", flattened, form).getName());
		assertNull(FormElementGroup.getName(UUID.randomUUID().toString()));
		assertNull(FormElementGroup.getName(null));
		FormElementGroup group = new FormElementGroup("a", flattened, form);
		group.setGroupID("b");
		assertEquals("b", group.getGroupID());
	}

	@Test
	void groupsAreEqualByGroupIdAndForm() throws Exception {
		FormElementGroup group = new FormElementGroup("header", flattened, form);
		assertEquals(group, new FormElementGroup("header", flattened, form));
		assertEquals(group.hashCode(), new FormElementGroup("header", flattened, form).hashCode());
		assertEquals(group, group);
		assertNotEquals(group, new FormElementGroup("other", flattened, form));
		assertNotEquals(group, new FormElementGroup("header", flattened, null));
		assertNotEquals(new FormElementGroup(null, flattened, form), group);
		assertEquals(new FormElementGroup(null, flattened, null), new FormElementGroup(null, flattened, null));
		assertNotEquals(group, null);
		assertNotEquals(group, "header");
	}
}
