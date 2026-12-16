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

package com.servoy.j2db.scripting.solutionmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IFormManagerInternal;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Field;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * The {@link JSPortal} that a {@link JSForm} creates: the fields, buttons and
 * labels in it, found by name and listed, the properties of the portal, and the
 * move of its content when the portal moves.
 */
@SuppressWarnings("nls")
class JSPortalTest {
	private JSForm form;
	private JSPortal portal;

	@BeforeEach
	void setUp() throws Exception {
		Solution solution = InMemRepository.newSolution("crm");
		solution.createNewForm(DummyValidator.INSTANCE, null, "orders", "db:/crm/orders", false,
				new Dimension(400, 300));
		FlattenedSolution flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		// a proxy: Mockito cannot mock this interface, it extends JDK interfaces
		IFormManagerInternal formManager = (IFormManagerInternal) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { IFormManagerInternal.class }, (proxy, method, args) -> {
					if (method.getReturnType() == List.class)
						return List.of();
					return method.getReturnType() == boolean.class ? Boolean.TRUE : null;
				});
		IApplication application = mock(IApplication.class);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		when(application.getFormManager()).thenReturn(formManager);
		IExecutingEnviroment engine = mock(IExecutingEnviroment.class);
		when(engine.getSolutionModifier()).thenReturn(new JSSolutionModel(application));
		when(application.getScriptEngine()).thenReturn(engine);
		form = new JSForm(application, flattened.getForm("orders"), false);
		portal = form.newPortal("lines", "orders_to_lines", 10, 20, 300, 200);
	}

	@Test
	void aPortalIsCreatedWithItsRelationAndPosition() throws Exception {
		assertEquals("lines", portal.getName());
		assertEquals("orders_to_lines", portal.getRelationName());
		assertEquals(10, portal.getX());
		assertEquals(20, portal.getY());
		assertNotNull(form.getPortal("lines"));
		assertNull(form.getPortal("missing"));
		assertEquals(1, form.getPortals().length);
		assertNull(form.newPortal("other", null, 0, 0, 10, 10).getRelationName(), "no relation");
	}

	@Test
	void fieldsAreCreatedAtAnOffsetOfThePortal() throws Exception {
		JSField text = portal.newTextField("item", 5, 100, 20);
		text.setName("itemField");
		assertEquals(Field.TEXT_FIELD, text.getDisplayType());
		assertEquals(15, text.getX(), "the x is relative to the portal");
		assertEquals(20, text.getY());
		assertEquals(100, text.getWidth());
		JSVariable variable = form.newVariable("counter", 4);
		assertEquals("counter", portal.newField(variable, Field.TEXT_FIELD, 0, 50, 20).getDataProviderID());
		assertEquals(Field.TEXT_AREA, portal.newTextArea("a", 0, 10, 10).getDisplayType());
		assertEquals(Field.COMBOBOX, portal.newComboBox("b", 0, 10, 10).getDisplayType());
		assertEquals(Field.RADIOS, portal.newRadios("c", 0, 10, 10).getDisplayType());
		assertEquals(Field.CHECKS, portal.newCheck("d", 0, 10, 10).getDisplayType());
		assertEquals(Field.CALENDAR, portal.newCalendar("e", 0, 10, 10).getDisplayType());
		assertEquals(Field.RTF_AREA, portal.newRtfArea("f", 0, 10, 10).getDisplayType());
		assertEquals(Field.HTML_AREA, portal.newHtmlArea("g", 0, 10, 10).getDisplayType());
		assertEquals(Field.IMAGE_MEDIA, portal.newImageMedia("h", 0, 10, 10).getDisplayType());
		assertEquals(Field.TYPE_AHEAD, portal.newTypeAhead("i", 0, 10, 10).getDisplayType());
		assertEquals(Field.PASSWORD, portal.newPassword("j", 0, 10, 10).getDisplayType());

		assertEquals("itemField", portal.getField("itemField").getName());
		assertNull(portal.getField("missing"));
		assertNull(portal.getField(null));
		assertEquals(12, portal.getFields().length);
		assertEquals(12, portal.getComponents().length);
	}

	@Test
	void aButtonIsCreatedWithItsActionAndFoundByName() throws Exception {
		JSMethod click = form.newMethod("function clickMe() {}");
		JSButton button = portal.newButton("Click", 0, 80, 20, click);
		button.setName("clickButton");

		assertEquals("clickButton", portal.getButton("clickButton").getName());
		assertEquals("Click", portal.getButton("clickButton").getText());
		assertEquals("clickMe", portal.getButton("clickButton").getOnAction().getName());
		assertNull(portal.getButton("missing"));
		assertNull(portal.getButton(null));
		assertNull(portal.getLabel(null));
		assertNull(portal.getLabel("clickButton"), "a button is not a label");
		assertEquals(1, portal.getButtons().length);
		assertEquals(1, portal.getComponents().length);
	}

	@Test
	void thePropertiesOfThePortalAreWritten() throws Exception {
		portal.setInitialSort("item asc");
		portal.setMultiLine(true);
		portal.setReorderable(true);
		portal.setResizable(true);
		portal.setRowHeight(30);
		portal.setScrollbars(3);
		portal.setShowHorizontalLines(true);
		portal.setShowVerticalLines(true);
		portal.setSortable(true);
		portal.setTabSeq(4);
		portal.setIntercellSpacing(2, 3);
		portal.setRelationName("other");

		assertEquals("item asc", portal.getInitialSort());
		assertTrue(portal.getMultiLine());
		assertTrue(portal.getReorderable());
		assertTrue(portal.getResizable());
		assertEquals(30, portal.getRowHeight());
		assertEquals(3, portal.getScrollbars());
		assertTrue(portal.getShowHorizontalLines());
		assertTrue(portal.getShowVerticalLines());
		assertTrue(portal.getSortable());
		assertEquals(4, portal.getTabSeq());
		assertEquals(new Dimension(2, 3), portal.getIntercellSpacing());
		assertEquals("other", portal.getRelationName());
		portal.setResizable(false);
		assertFalse(portal.getResizable());
		assertNotNull(portal.getSupportChild());
	}

	@Test
	void movingThePortalMovesItsContent() throws Exception {
		JSField field = portal.newTextField("item", 0, 50, 20);
		field.setName("itemField");
		int fieldX = portal.getField("itemField").getX();
		int fieldY = portal.getField("itemField").getY();

		portal.setX(110);
		portal.setY(70);
		assertEquals(110, portal.getX());
		assertEquals(70, portal.getY());
		assertEquals(fieldX + 100, portal.getField("itemField").getX());
		assertEquals(fieldY + 50, portal.getField("itemField").getY());
	}

	@Test
	void theRenderHandlerOfThePortalIsAFormMethod() throws Exception {
		assertNull(portal.getOnRender());
		JSMethod render = form.newMethod("function render(event) {}");
		portal.setOnRender(render);
		assertEquals("render", portal.getOnRender().getName());
		portal.setOnDrag(render);
		portal.setOnDragEnd(render);
		portal.setOnDragOver(render);
		portal.setOnDrop(render);
		assertEquals("render", portal.getOnDrag().getName());
		assertEquals("render", portal.getOnDragEnd().getName());
		assertEquals("render", portal.getOnDragOver().getName());
		assertEquals("render", portal.getOnDrop().getName());
	}
}
