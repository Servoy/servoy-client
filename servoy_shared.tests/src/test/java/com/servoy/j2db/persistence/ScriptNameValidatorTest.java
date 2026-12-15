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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.Point;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.testutils.InMemRepository;
import com.servoy.j2db.util.UUID;

/**
 * The name checks of {@link ScriptNameValidator} on a real solution: invalid
 * names (empty, keyword, reserved OS word, a space, browser window words in a
 * mobile solution) and the duplicates it finds per kind of object, with the
 * object it reports and the uuid of the element being renamed that is skipped.
 */
@SuppressWarnings("nls")
class ScriptNameValidatorTest {
	private Solution solution;
	private Form orders;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		orders = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(300, 200));
	}

	private ScriptNameValidator validator() throws Exception {
		FlattenedSolution flattened = new FlattenedSolution() {
			{
				setSolutionAndModules(solution.getName(), new Solution[] { solution });
			}
		};
		return new ScriptNameValidator(flattened);
	}

	private static List<String> messages(ScriptNameValidator validator, String name, ValidatorSearchContext context) {
		NamevalidationException e = assertThrows(NamevalidationException.class,
				() -> validator.checkName(name, null, context, false));
		return List.copyOf(e.getMessages());
	}

	@Test
	void anInvalidNameIsRejectedWithAMessagePerProblem() throws Exception {
		ScriptNameValidator validator = validator();
		ValidatorSearchContext forms = new ValidatorSearchContext(IRepository.FORMS);

		assertEquals(List.of("The name is undefined please specify correct name"), messages(validator, "", forms));
		assertEquals(List.of("there is a servoy or javascript keyword with name function"),
				messages(validator, "function", forms));
		assertEquals(List.of("there is a servoy or javascript keyword with name Forms"),
				messages(validator, "Forms", forms), "case insensitive");
		assertEquals(List.of("CON is a reserved word on some operating systems"), messages(validator, "CON", forms));
		assertEquals(List.of("there is a space in the name 'my form' this is not allowed"),
				messages(validator, "my form", forms));
		assertDoesNotThrow(() -> validator.checkName("customers", null, forms, false));
	}

	@Test
	void browserWindowWordsAreOnlyReservedForScriptingNamesInAMobileSolution() throws Exception {
		ValidatorSearchContext methods = new ValidatorSearchContext("globals", IRepository.METHODS);
		assertDoesNotThrow(() -> validator().checkName("alert", null, methods, false), "not a mobile solution");

		solution.setSolutionType(SolutionMetaData.MOBILE);
		ScriptNameValidator mobile = validator();
		assertEquals(List.of("alert is a reserved window object word in the (mobile)browser"),
				messages(mobile, "alert", methods));
		assertDoesNotThrow(() -> mobile.checkName("alert", null, new ValidatorSearchContext(IRepository.FORMS), false),
				"a form is no window member");
		assertDoesNotThrow(() -> mobile.checkName("Alert", null, methods, false), "case sensitive");
	}

	@Test
	void aSecondFormValueListMenuOrMediaWithTheSameNameIsADuplicate() throws Exception {
		ValueList states = solution.createNewValueList(DummyValidator.INSTANCE, "states");
		Menu main = solution.createNewMenu(DummyValidator.INSTANCE, "main");
		Media logo = solution.createNewMedia(DummyValidator.INSTANCE, "logo.png");
		ScriptNameValidator validator = validator();

		assertSame(orders, validator.findDuplicate("orders", null, new ValidatorSearchContext(IRepository.FORMS)));
		assertNull(validator.findDuplicate("orders", orders.getUUID(), new ValidatorSearchContext(IRepository.FORMS)),
				"renaming the form itself");
		assertEquals(List.of("The name 'orders' already exists as another form"),
				messages(validator, "orders", new ValidatorSearchContext(IRepository.FORMS)));

		assertSame(states, validator.findDuplicate("states", null, new ValidatorSearchContext(IRepository.VALUELISTS)));
		assertEquals(List.of("The name 'states' already exists as a valuelist"),
				messages(validator, "states", new ValidatorSearchContext(IRepository.VALUELISTS)));
		assertSame(main, validator.findDuplicate("main", null, new ValidatorSearchContext(IRepository.MENUS)));
		assertEquals(List.of("The name 'main' already exists as a menu"),
				messages(validator, "main", new ValidatorSearchContext(IRepository.MENUS)));
		assertSame(logo, validator.findDuplicate("logo.png", null, new ValidatorSearchContext(IRepository.MEDIA)));
		assertEquals(List.of("The name 'logo.png' already exists as media in crm"),
				messages(validator, "logo.png", new ValidatorSearchContext(IRepository.MEDIA)));

		assertNull(validator.findDuplicate("states", null, new ValidatorSearchContext(IRepository.FORMS)),
				"another kind of object");
		assertNull(validator.findDuplicate(null, null, new ValidatorSearchContext(IRepository.FORMS)));
		assertNull(validator.findDuplicate("orders", null, null));
	}

	@Test
	void scopeVariablesAndMethodsAreDuplicatesWithinTheirScope() throws Exception {
		ScriptVariable counter = solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "counter",
				IColumnTypes.INTEGER);
		ScriptMethod init = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", "init");
		ScriptNameValidator validator = validator();
		ValidatorSearchContext globals = new ValidatorSearchContext("globals", IRepository.SCRIPTVARIABLES);

		assertSame(counter, validator.findDuplicate("counter", null, globals));
		assertSame(init,
				validator.findDuplicate("init", null, new ValidatorSearchContext("globals", IRepository.METHODS)));
		assertEquals(List.of("The name 'counter' already exist as a scope variable"),
				messages(validator, "counter", globals));
		assertEquals(List.of("The name 'init' already exists as a scope method"), messages(validator, "init", globals));
		assertNull(validator.findDuplicate("counter", null,
				new ValidatorSearchContext("scopes2", IRepository.SCRIPTVARIABLES)), "another scope");
		assertNull(validator.findDuplicate("counter", counter.getUUID(), globals));
	}

	@Test
	void formMethodsAndVariablesAreDuplicatesWithinTheForm() throws Exception {
		ScriptMethod onShow = orders.createNewScriptMethod(DummyValidator.INSTANCE, "onShow");
		ScriptVariable selected = orders.createNewScriptVariable(DummyValidator.INSTANCE, "selected",
				IColumnTypes.TEXT);
		ScriptNameValidator validator = validator();
		ValidatorSearchContext inOrders = new ValidatorSearchContext(orders, IRepository.METHODS);

		assertSame(onShow, validator.findDuplicate("onShow", null, inOrders));
		assertSame(selected, validator.findDuplicate("selected", null,
				new ValidatorSearchContext(orders, IRepository.SCRIPTVARIABLES)));
		assertEquals(
				List.of("The method with name 'onShow' already exists for form orders",
						"The name 'onShow' already exists as a scope method"),
				messages(validator, "onShow", inOrders), "a form method also gets the scope method message");
		assertEquals(List.of("The variable with name 'selected' already exists"),
				messages(validator, "selected", inOrders));
	}

	@Test
	void elementsGroupsAndLayoutContainersAreDuplicatesOnTheForm() throws Exception {
		GraphicalComponent title = orders.createNewGraphicalComponent(new Point(0, 0));
		title.setName("title");
		title.setGroupID("header");
		LayoutContainer row = orders.createNewLayoutContainer();
		row.setName("row1");
		ScriptNameValidator validator = validator();
		ValidatorSearchContext elements = new ValidatorSearchContext(orders, IRepository.ELEMENTS);

		assertSame(title, validator.findDuplicate("TITLE", null, elements), "element names are case insensitive");
		assertNull(validator.findDuplicate("title", title.getUUID(), elements));
		assertEquals(List.of("The element 'title' already exists on the form"), messages(validator, "title", elements));
		FormElementGroup group = assertInstanceOf(FormElementGroup.class,
				validator.findDuplicate("header", null, elements));
		assertEquals("header", group.getGroupID());
		assertEquals(List.of("The group 'header' already exists on the form"), messages(validator, "header", elements));

		assertSame(row,
				validator.findDuplicate("ROW1", null, new ValidatorSearchContext(title, IRepository.LAYOUTCONTAINERS)),
				"searched from any persist of the form");
		assertEquals(List.of("The layout container 'row1' already exists on the form"),
				messages(validator, "row1", new ValidatorSearchContext(orders, IRepository.LAYOUTCONTAINERS)));
	}

	@Test
	void tabsAreDuplicatesWithinTheirTabPanel() throws Exception {
		Form detail = solution.createNewForm(DummyValidator.INSTANCE, null, "detail", null, false,
				new Dimension(300, 200));
		TabPanel tabs = orders.createNewTabPanel("tabs");
		Tab first = tabs.createNewTab("First", null, detail);
		first.setName("first");
		ScriptNameValidator validator = validator();
		ValidatorSearchContext inTabs = new ValidatorSearchContext(tabs, IRepository.TABS);

		assertSame(first, validator.findDuplicate("FIRST", null, inTabs));
		assertNull(validator.findDuplicate("first", first.getUUID(), inTabs));
		assertEquals(List.of("The tab 'first' already exists on the tab panel"), messages(validator, "first", inTabs));
	}

	@Test
	void withoutASolutionOnlyTheNameItselfIsChecked() throws Exception {
		ScriptNameValidator validator = new ScriptNameValidator(null);
		assertNull(validator.findDuplicate("orders", null, new ValidatorSearchContext(IRepository.FORMS)));
		assertDoesNotThrow(() -> validator.checkName("orders", UUID.randomUUID(),
				new ValidatorSearchContext(IRepository.FORMS), false));
		assertTrue(messages(validator, "function", new ValidatorSearchContext(IRepository.FORMS)).get(0)
				.contains("keyword"));
	}
}
