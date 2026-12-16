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
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * The {@link JSForm} of a form in a solution in memory: the first change makes
 * a copy of the form in the solution, form variables and methods, parts, and
 * the form properties, with a mocked application that has a real flattened
 * solution.
 */
@SuppressWarnings("nls")
class JSFormModelTest {
	private Solution solution;
	private FlattenedSolution flattened;
	private Form form;
	private JSForm jsForm;
	private final List<String> addedForms = new java.util.ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", "db:/crm/orders", false,
				new Dimension(400, 300));
		// a proxy: Mockito cannot mock this interface, it extends JDK interfaces
		IFormManagerInternal formManager = (IFormManagerInternal) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { IFormManagerInternal.class }, (proxy, method, args) -> {
					if ("addForm".equals(method.getName()))
						addedForms.add(((Form) args[0]).getName());
					if (method.getReturnType() == List.class)
						return List.of();
					return method.getReturnType() == boolean.class ? Boolean.TRUE : null;
				});
		IApplication application = mock(IApplication.class);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		when(application.getFormManager()).thenReturn(formManager);
		jsForm = new JSForm(application, flattened.getForm("orders"), false);
	}

	@Test
	void theFirstChangeMakesACopyOfTheFormInTheSolution() throws Exception {
		assertEquals("orders", jsForm.getName());
		assertNotNull(jsForm.getSupportChild());
		assertEquals(List.of(), addedForms);
		jsForm.newVariable("counter", IColumnTypes.INTEGER);
		assertEquals(List.of("orders"), addedForms, "the copy is registered with the form manager");
		jsForm.newVariable("label", IColumnTypes.TEXT);
		assertEquals(List.of("orders"), addedForms, "only once");
		assertTrue(jsForm.getSupportChild().getLastModified() > 0);
	}

	@Test
	void formVariablesAreCreatedFoundListedAndRemoved() throws Exception {
		JSVariable counter = jsForm.newVariable("counter", IColumnTypes.INTEGER, "5");
		assertEquals("counter", counter.getName());
		assertEquals("5", counter.getDefaultValue());
		jsForm.newVariable("label", IColumnTypes.TEXT);

		assertEquals("counter", jsForm.getVariable("counter").getName());
		assertNull(jsForm.getVariable("missing"));
		assertEquals(2, jsForm.getVariables().length);
		assertEquals(2, jsForm.getVariables(true).length);
		assertEquals("label", jsForm.js_getFormVariable("label").getName());
		assertEquals(2, jsForm.js_getFormVariables().length);
		assertThrows(RuntimeException.class, () -> jsForm.newVariable("counter", IColumnTypes.TEXT),
				"the name is used");

		assertTrue(jsForm.removeVariable("counter"));
		assertFalse(jsForm.removeVariable("counter"));
		assertFalse(jsForm.removeVariable(null));
		assertEquals(1, jsForm.getVariables().length);
	}

	@Test
	void formMethodsAreCreatedFoundListedAndRemoved() throws Exception {
		JSMethod hello = jsForm.newMethod("function hello() { return 1; }");
		assertEquals("hello", hello.getName());
		jsForm.js_newFormMethod("function bye() {}");

		assertEquals("hello", jsForm.getMethod("hello").getName());
		assertNull(jsForm.getMethod("missing"));
		assertEquals(2, jsForm.getMethods().length);
		assertEquals(2, jsForm.getMethods(true).length);
		assertEquals("bye", jsForm.js_getFormMethod("bye").getName());
		assertEquals(2, jsForm.js_getFormMethods().length);

		assertTrue(jsForm.removeMethod("hello"));
		assertFalse(jsForm.removeMethod("hello"));
		assertFalse(jsForm.removeMethod(null));
		assertEquals(1, jsForm.getMethods().length);
	}

	@Test
	void partsAreCreatedFoundAndRemovedByType() throws Exception {
		assertEquals(0, jsForm.getParts().length);
		JSPart header = jsForm.newHeaderPart(50);
		JSPart body = jsForm.newPart(Part.BODY, 200);
		JSPart footer = jsForm.newFooterPart(250);
		assertEquals(50, header.getHeight());
		assertEquals(3, jsForm.getParts().length);

		assertEquals(Part.HEADER, jsForm.getHeaderPart().getPartType());
		assertEquals(Part.BODY, jsForm.getBodyPart().getPartType());
		assertEquals(Part.FOOTER, jsForm.getFooterPart().getPartType());
		assertEquals(200, jsForm.getPart(Part.BODY).getHeight());
		assertNull(jsForm.getPart(Part.TITLE_HEADER));
		assertNull(jsForm.getTitleHeaderPart());
		assertEquals(0, jsForm.getPartYOffset(Part.HEADER));
		assertEquals(50, jsForm.getPartYOffset(Part.BODY));
		assertEquals(200, jsForm.getPartYOffset(Part.FOOTER), "a part starts where the previous one ends");

		assertTrue(jsForm.removePart(Part.FOOTER));
		assertFalse(jsForm.removePart(Part.FOOTER));
		assertEquals(2, jsForm.getParts().length);
	}

	@Test
	void theFormPropertiesAreReadAndWrittenOnTheCopy() throws Exception {
		assertEquals("db:/crm/orders", jsForm.getDataSource());
		jsForm.setStyleClass("wide");
		jsForm.setStyleName("corporate");
		jsForm.setTitleText("Orders");
		jsForm.setShowInMenu(true);
		jsForm.setTransparent(true);
		jsForm.setScrollbars(3);
		jsForm.setView(2);
		jsForm.setSelectionMode(1);
		jsForm.setWidth(640);
		jsForm.setMinWidth(100);
		jsForm.setMinHeight(50);
		jsForm.setUseMinWidth(Boolean.TRUE);
		jsForm.setUseMinHeight(Boolean.TRUE);
		jsForm.setPaperPrintScale(80);
		jsForm.setInitialSort("name asc");
		jsForm.setFormCss("body { }");
		jsForm.setDeprecated("use another");
		jsForm.setDefaultPageFormat("210;297;0;0;0;0;0");

		assertEquals("wide", jsForm.getStyleClass());
		assertEquals("corporate", jsForm.getStyleName());
		assertEquals("Orders", jsForm.getTitleText());
		assertTrue(jsForm.getShowInMenu());
		assertTrue(jsForm.getTransparent());
		assertEquals(3, jsForm.getScrollbars());
		assertEquals(2, jsForm.getView());
		assertEquals(1, jsForm.getSelectionMode());
		assertEquals(100, jsForm.getWidth(), "the deprecated width is the min width");
		assertEquals(100, jsForm.getMinWidth());
		assertEquals(50, jsForm.getMinHeight());
		assertTrue(jsForm.getUseMinWidth());
		assertTrue(jsForm.getUseMinHeight());
		assertEquals(80, jsForm.getPaperPrintScale());
		assertEquals("name asc", jsForm.getInitialSort());
		assertEquals("body { }", jsForm.getFormCss());
		assertEquals("use another", jsForm.getDeprecated());
		assertEquals("210;297;0;0;0;0;0", jsForm.getDefaultPageFormat());
		assertEquals("wide", jsForm.getSupportChild().getStyleClass());
		assertNotSame(form, jsForm.getSupportChild(), "the original form is not changed");
		assertNull(form.getStyleClass());
	}
}
