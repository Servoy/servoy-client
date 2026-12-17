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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * The properties of the components a solution model script makes on a form: the
 * field properties (format, editable, tab sequence, texts, alignment, value
 * list and events), the label and button properties, and the properties every
 * component has (position, size, colors, style class, visibility, attributes
 * and design time properties).
 */
@SuppressWarnings("nls")
class JSComponentPropertiesTest {
	private Solution solution;
	private IApplication application;
	private JSForm jsForm;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		FlattenedSolution flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		solution.createNewForm(DummyValidator.INSTANCE, null, "orders", "db:/crm/orders", false,
				new Dimension(400, 300));
		// a proxy: Mockito cannot mock this interface, it extends JDK interfaces
		IFormManagerInternal formManager = (IFormManagerInternal) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { IFormManagerInternal.class }, (proxy, method, args) -> {
					if (method.getReturnType() == List.class)
						return List.of();
					return method.getReturnType() == boolean.class ? Boolean.TRUE : null;
				});
		application = mock(IApplication.class);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		when(application.getFormManager()).thenReturn(formManager);
		com.servoy.j2db.scripting.IExecutingEnviroment engine = mock(
				com.servoy.j2db.scripting.IExecutingEnviroment.class);
		when(engine.getSolutionModifier()).thenReturn(new JSSolutionModel(application));
		when(application.getScriptEngine()).thenReturn(engine);
		jsForm = new JSForm(application, flattened.getForm("orders"), false);
	}

	@Test
	void aFieldKeepsItsProperties() {
		JSField field = jsForm.newTextField("name", 0, 0, 100, 20);
		field.setFormat("#.00");
		field.setEditable(false);
		field.setTabSeq(3);
		field.setTitleText("Name");
		field.setToolTipText("the name");
		field.setPlaceholderText("type a name");
		field.setHorizontalAlignment(2);
		field.js_setVerticalAlignment(1);
		field.setMargin("1,2,3,4");
		field.setScrollbars(5);
		field.setSelectOnEnter(true);
		field.setDisplaysTags(true);
		field.setDataProviderID("other");

		assertEquals("#.00", field.getFormat());
		assertFalse(field.getEditable());
		assertEquals(3, field.getTabSeq());
		assertEquals("Name", field.getTitleText());
		assertEquals("Name", field.js_getText(), "the deprecated text is the title text");
		assertEquals("the name", field.getToolTipText());
		assertEquals("type a name", field.getPlaceholderText());
		assertEquals(2, field.getHorizontalAlignment());
		assertEquals(1, field.js_getVerticalAlignment());
		assertEquals("1,2,3,4", field.getMargin());
		assertEquals(5, field.getScrollbars());
		assertTrue(field.getSelectOnEnter());
		assertTrue(field.getDisplaysTags());
		assertEquals("other", field.getDataProviderID());
		field.js_setText("Other");
		assertEquals("Other", field.getTitleText());
	}

	@Test
	void aFieldGetsItsValueListAndEventMethods() throws Exception {
		JSField field = jsForm.newComboBox("status", 0, 0, 100, 20);
		JSValueList valueList = new JSSolutionModel(application).newValueList("statuses", JSValueList.CUSTOM_VALUES);
		field.setValuelist(valueList);
		assertEquals("statuses", field.getValuelist().getName());

		JSMethod method = jsForm.newMethod("function handle() {}");
		field.setOnAction(method);
		field.setOnDataChange(method);
		field.setOnFocusGained(method);
		field.setOnFocusLost(method);
		field.setOnRightClick(method);
		field.setOnRender(method);
		for (JSMethod m : new JSMethod[] { field.getOnAction(), field.getOnDataChange(), field.getOnFocusGained(),
				field.getOnFocusLost(), field.getOnRightClick(), field.getOnRender() }) {
			assertEquals("handle", m.getName());
		}
		field.setOnAction(null);
		assertNull(field.getOnAction(), "an event can be cleared");
	}

	@Test
	void aLabelKeepsItsProperties() {
		JSLabel label = jsForm.newLabel("Name", 0, 0, 50, 20);
		label.setLabelFor("nameField");
		label.setMnemonic("N");
		label.setRotation(90);
		label.setShowClick(false);
		label.setShowFocus(false);
		label.setRolloverCursor(12);
		label.setMediaOptions(2);
		label.setVerticalAlignment(3);
		label.setFormat("upper");
		label.setDataProviderID("title");
		label.setDisplaysTags(true);

		assertEquals("nameField", label.getLabelFor());
		assertEquals("N", label.getMnemonic());
		assertEquals(90, label.getRotation());
		assertFalse(label.getShowClick());
		assertFalse(label.getShowFocus());
		assertEquals(12, label.getRolloverCursor());
		assertEquals(2, label.getMediaOptions());
		assertEquals(3, label.getVerticalAlignment());
		assertEquals("upper", label.getFormat());
		assertEquals("title", label.getDataProviderID());
		assertTrue(label.getDisplaysTags());
		assertNull(label.getImageMedia());
	}

	@Test
	void aButtonGetsItsEventMethods() throws Exception {
		JSMethod method = jsForm.newMethod("function click() {}");
		JSButton button = jsForm.newButton("Go", 0, 0, 50, 20, method);
		button.setOnDoubleClick(method);
		button.setOnRightClick(method);
		button.setOnRender(method);
		assertEquals("click", button.getOnDoubleClick().getName());
		assertEquals("click", button.getOnRightClick().getName());
		assertEquals("click", button.getOnRender().getName());
	}

	@Test
	void everyComponentKeepsItsLookAndPlace() {
		JSField field = jsForm.newTextField("name", 1, 2, 3, 4);
		field.setX(10);
		field.setY(20);
		field.setWidth(30);
		field.setHeight(40);
		field.setBackground("#ff0000");
		field.setForeground("#00ff00");
		field.setBorderType("EmptyBorder,1,1,1,1");
		field.setFontType("Arial,1,12");
		field.setStyleClass("big");
		field.setTransparent(true);
		field.setAnchors(15);
		field.setFormIndex(7);
		field.setName("nameField");
		field.setEnabled(false);
		field.setVisible(false);
		field.setPrintable(false);
		field.setGroupID("group1");

		assertEquals(10, field.getX());
		assertEquals(20, field.getY());
		assertEquals(30, field.getWidth());
		assertEquals(40, field.getHeight());
		assertEquals("#ff0000", field.getBackground());
		assertEquals("#00ff00", field.getForeground());
		assertEquals("EmptyBorder,1,1,1,1", field.getBorderType());
		assertEquals("Arial,1,12", field.getFontType());
		assertEquals("big", field.getStyleClass());
		assertTrue(field.getTransparent());
		assertEquals(15, field.getAnchors());
		assertEquals(7, field.getFormIndex());
		assertEquals("nameField", field.getName());
		assertFalse(field.getEnabled());
		assertFalse(field.getVisible());
		assertFalse(field.getPrintable());
		assertEquals("group1", field.getGroupID());
		assertEquals("orders", field.getFormName());
	}

	@Test
	void attributesAndDesignTimePropertiesAreKeptByName() {
		JSField field = jsForm.newTextField("name", 0, 0, 10, 10);
		field.setAttribute("data-test", "x");
		assertArrayEquals(new String[] { "data-test" }, field.getAttributes());
		assertEquals("x", field.getAttribute("data-test"));
		assertEquals("x", field.removeAttribute("data-test"));
		assertEquals(0, field.getAttributes().length);

		assertNull(field.putDesignTimeProperty("note", "keep"));
		assertEquals("keep", field.getDesignTimeProperty("note"));
		assertArrayEquals(new String[] { "note" }, field.getDesignTimePropertyNames());
		assertEquals("keep", field.removeDesignTimeProperty("note"));
		assertNull(field.getDesignTimeProperty("note"));
	}
}
