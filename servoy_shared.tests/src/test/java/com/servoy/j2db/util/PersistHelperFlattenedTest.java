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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.persistence.CSSPositionLayoutContainer;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.FlattenedCSSPositionLayoutContainer;
import com.servoy.j2db.persistence.FlattenedLayoutContainer;
import com.servoy.j2db.persistence.FlattenedWebComponent;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.GraphicalComponent;
import com.servoy.j2db.persistence.LayoutContainer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.WebComponent;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * The flattened view of persists in {@link PersistHelper}: a form, layout
 * container, responsive container or web component is given as its flattened
 * variant that includes what it inherits, anything else as it is, and the
 * properties of an element and the one it overrides are combined with those of
 * the child winning.
 */
@SuppressWarnings("nls")
class PersistHelperFlattenedTest {
	private Solution solution;
	private FlattenedSolution flattened;
	private Form form;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(400, 300));
	}

	@Test
	void containersAndComponentsAreFlattened() throws Exception {
		LayoutContainer layout = form.createNewLayoutContainer();
		CSSPositionLayoutContainer responsive = form.createNewCSSPositionLayoutContainer();
		WebComponent component = form.createNewWebComponent("button", "bootstrapcomponents-button");
		assertInstanceOf(FlattenedLayoutContainer.class, PersistHelper.getFlattenedPersist(flattened, form, layout));
		assertInstanceOf(FlattenedCSSPositionLayoutContainer.class,
				PersistHelper.getFlattenedPersist(flattened, form, responsive));
		assertInstanceOf(FlattenedWebComponent.class, PersistHelper.getFlattenedPersist(flattened, form, component));
		FlattenedWebComponent already = new FlattenedWebComponent(component);
		assertSame(already, PersistHelper.getFlattenedPersist(flattened, form, already), "already flattened");
		assertSame(flattened.getFlattenedForm(form), PersistHelper.getFlattenedPersist(flattened, form, form));
	}

	@Test
	void theChildPropertiesWinOverThoseItInherits() throws Exception {
		GraphicalComponent parentLabel = form.createNewGraphicalComponent(new java.awt.Point(0, 0));
		parentLabel.setName("title");
		parentLabel.setText("Parent");
		parentLabel.setStyleClass("big");
		Form child = solution.createNewForm(DummyValidator.INSTANCE, null, "child", null, false,
				new Dimension(400, 300));
		child.setExtendsID(form.getUUID().toString());
		GraphicalComponent childLabel = child.createNewGraphicalComponent(new java.awt.Point(0, 0));
		childLabel.setExtendsID(parentLabel.getUUID().toString());
		childLabel.setText("Child");

		Map<String, Object> properties = PersistHelper.getFlattenedPropertiesMap(childLabel);
		assertEquals("Child", properties.get("text"));
		assertEquals("big", properties.get("styleClass"), "inherited");
		assertEquals("title", properties.get("name"));
		assertTrue(PersistHelper.getOverrideHierarchy(childLabel).contains(parentLabel));
	}
}
