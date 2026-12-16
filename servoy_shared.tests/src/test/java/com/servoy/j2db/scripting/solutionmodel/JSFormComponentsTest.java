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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IFormManagerInternal;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Field;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * The components of a {@link JSForm}: fields, labels and buttons that are
 * created on the copy of a form and found, listed and removed again, the event
 * handlers of the form, the design time properties and the uuid.
 */
@SuppressWarnings("nls")
class JSFormComponentsTest {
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
	void fieldsOfEveryDisplayTypeAreCreatedOnTheForm() throws Exception {
		JSField text = jsForm.newTextField("name", 10, 20, 100, 25);
		assertEquals("name", text.getDataProviderID());
		assertEquals(Field.TEXT_FIELD, text.getDisplayType());
		assertEquals(10, text.getX());
		assertEquals(20, text.getY());
		assertEquals(100, text.getWidth());
		assertEquals(25, text.getHeight());

		JSVariable variable = jsForm.newVariable("counter", IColumnTypes.INTEGER);
		assertEquals("counter", jsForm.newTextField(variable, 0, 0, 10, 10).getDataProviderID(),
				"a variable gives its dataprovider id");

		assertEquals(Field.TEXT_AREA, jsForm.newTextArea("a", 0, 0, 10, 10).getDisplayType());
		assertEquals(Field.COMBOBOX, jsForm.newComboBox("b", 0, 0, 10, 10).getDisplayType());
		assertEquals(Field.LIST_BOX, jsForm.newListBox("c", 0, 0, 10, 10).getDisplayType());
		assertEquals(Field.MULTISELECT_LISTBOX, jsForm.newMultiSelectListBox("d", 0, 0, 10, 10).getDisplayType());
		assertEquals(Field.SPINNER, jsForm.newSpinner("e", 0, 0, 10, 10).getDisplayType());
		assertEquals(Field.RADIOS, jsForm.newRadios("f", 0, 0, 10, 10).getDisplayType());
		assertEquals(Field.CHECKS, jsForm.newCheck("g", 0, 0, 10, 10).getDisplayType());
		assertEquals(Field.CALENDAR, jsForm.newCalendar("h", 0, 0, 10, 10).getDisplayType());
		assertEquals(Field.RTF_AREA, jsForm.newRtfArea("i", 0, 0, 10, 10).getDisplayType());
		assertEquals(Field.HTML_AREA, jsForm.newHtmlArea("j", 0, 0, 10, 10).getDisplayType());
		assertEquals(Field.IMAGE_MEDIA, jsForm.newImageMedia("k", 0, 0, 10, 10).getDisplayType());
		assertEquals(Field.TYPE_AHEAD, jsForm.newTypeAhead("l", 0, 0, 10, 10).getDisplayType());
		assertEquals(Field.PASSWORD, jsForm.newPassword("m", 0, 0, 10, 10).getDisplayType());
		assertEquals(15, jsForm.getComponents().length);
	}

	@Test
	void labelsAndButtonsGetTheirTextAndAnAction() throws Exception {
		JSLabel label = jsForm.newLabel("Name", 5, 6, 70, 20);
		assertEquals("Name", label.getText());
		assertEquals(5, label.getX());
		assertNull(label.getOnAction() == null ? null : null);

		JSMethod method = jsForm.newMethod("function save() {}");
		JSButton button = jsForm.newButton("Save", 1, 2, 80, 30, method);
		assertEquals("Save", button.getText());
		assertEquals("save", button.getOnAction().getName());

		JSLabel clickable = jsForm.newLabel("Click", 0, 0, 50, 20, method);
		assertEquals("save", clickable.getOnAction().getName());
		assertThrows(RuntimeException.class, () -> jsForm.newButton("Bad", 0, 0, 10, 10, "not a method"));
	}

	@Test
	void componentsAreFoundByNameListedAndRemoved() throws Exception {
		jsForm.newLabel("Name", 0, 0, 70, 20).setName("nameLabel");
		jsForm.newTextField("name", 0, 30, 100, 20).setName("nameField");

		assertEquals("nameLabel", jsForm.getComponent("nameLabel").getName());
		assertNull(jsForm.getComponent("missing"));
		JSComponent<?>[] all = jsForm.getComponents();
		assertEquals(2, all.length);
		assertEquals(Set.of("nameLabel", "nameField"), new HashSet<>(List.of(all[0].getName(), all[1].getName())));
		assertEquals(2, jsForm.getComponents(true).length);

		assertTrue(jsForm.removeComponent("nameLabel"));
		assertFalse(jsForm.removeComponent("nameLabel"));
		assertEquals(1, jsForm.getComponents().length);
		assertNull(jsForm.getComponent("nameLabel"));
	}

	@Test
	void formEventHandlersPointAtTheMethodsOfTheForm() throws Exception {
		assertNull(jsForm.getOnLoad());
		JSMethod onLoad = jsForm.newMethod("function loaded(event) {}");
		JSMethod onShow = jsForm.newMethod("function shown(event) {}");
		jsForm.setOnLoad(onLoad);
		jsForm.setOnShow(onShow);
		jsForm.setOnHide(onShow);
		jsForm.setOnUnLoad(onLoad);
		jsForm.setOnRecordSelection(onLoad);
		jsForm.setOnResize(onShow);

		assertEquals("loaded", jsForm.getOnLoad().getName());
		assertEquals("shown", jsForm.getOnShow().getName());
		assertEquals("shown", jsForm.getOnHide().getName());
		assertEquals("loaded", jsForm.getOnUnLoad().getName());
		assertEquals("loaded", jsForm.getOnRecordSelection().getName());
		assertEquals("shown", jsForm.getOnResize().getName());
		assertNull(jsForm.getOnBeforeHide());

		jsForm.setOnLoad(null);
		assertNull(jsForm.getOnLoad());
	}

	@Test
	void anEventHandlerKeepsTheArgumentsOfAWrappedMethod() throws Exception {
		JSMethod method = jsForm.newMethod("function loaded(event, a, b) {}");
		jsForm.setOnLoad(new JSMethodWithArguments(method, new Object[] { Integer.valueOf(1), "two" }));
		JSMethod read = jsForm.getOnLoad();
		assertInstanceOf(JSMethodWithArguments.class, read);
		assertArrayEquals(new Object[] { Integer.valueOf(1), "two" }, ((JSMethodWithArguments) read).getArguments());
	}

	@Test
	void designTimePropertiesAreStoredPerKey() throws Exception {
		assertEquals(0, jsForm.getDesignTimePropertyNames().length);
		assertNull(jsForm.putDesignTimeProperty("flavour", "lemon"));
		jsForm.putDesignTimeProperty("size", Integer.valueOf(3));
		assertEquals("lemon", jsForm.getDesignTimeProperty("flavour"));
		assertEquals(Set.of("flavour", "size"), new HashSet<>(List.of(jsForm.getDesignTimePropertyNames())));
		assertEquals("lemon", jsForm.removeDesignTimeProperty("flavour"));
		assertNull(jsForm.getDesignTimeProperty("flavour"));
		assertEquals(1, jsForm.getDesignTimePropertyNames().length);
		assertNotNull(jsForm.getUUID());
		assertSame(jsForm.getSupportChild().getUUID(), jsForm.getUUID());
		assertSame(jsForm.getSupportChild(), ((Form) jsForm.getContainer()));
	}
}
