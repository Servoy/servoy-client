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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IFormManagerInternal;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * The {@link JSSolutionModel} on a solution in memory: creating, finding,
 * listing and removing media, value lists and forms, the names of the scopes
 * and the global variables and methods it finds, with a mocked application that
 * has a real flattened solution.
 */
@SuppressWarnings("nls")
class JSSolutionModelObjectsTest {
	private Solution solution;
	private FlattenedSolution flattened;
	private IFormManagerInternal formManager;
	private boolean formManagerRemoves = true;
	private final List<String> removedForms = new java.util.ArrayList<>();
	private JSSolutionModel solutionModel;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		// a proxy: Mockito cannot mock this interface, it extends JDK interfaces
		formManager = (IFormManagerInternal) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { IFormManagerInternal.class }, (proxy, method, args) -> {
					if ("removeForm".equals(method.getName())) {
						removedForms.add(((Form) args[0]).getName());
						return Boolean.valueOf(formManagerRemoves);
					}
					return method.getReturnType() == boolean.class ? Boolean.FALSE : null;
				});
		IApplication application = mock(IApplication.class);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		when(application.getFormManager()).thenReturn(formManager);
		solutionModel = new JSSolutionModel(application);
	}

	@Test
	void mediaIsCreatedFromBytesOrAStringAndListed() throws Exception {
		JSMedia text = solutionModel.newMedia("style.css", "body { color: red }");
		assertEquals("style.css", text.getName());
		assertArrayEquals("body { color: red }".getBytes(StandardCharsets.UTF_8), text.getBytes());
		JSMedia binary = solutionModel.newMedia("data.bin", new byte[] { 1, 2, 3 });
		assertEquals("data.bin", binary.getName());

		assertEquals(2, solutionModel.getMediaList().length);
		assertThrows(RuntimeException.class, () -> solutionModel.newMedia("style.css", "duplicate name"));

		assertTrue(solutionModel.removeMedia("style.css"));
		assertFalse(solutionModel.removeMedia("style.css"), "already removed");
		assertEquals(1, solutionModel.getMediaList().length);
	}

	@Test
	void aValueListIsCreatedFoundListedAndRemoved() throws Exception {
		JSValueList created = solutionModel.newValueList("colors", ValueList.CUSTOM_VALUES);
		assertNotNull(created);
		assertEquals("colors", created.getName());
		assertNotNull(solutionModel.getValueList("colors"));
		assertNull(solutionModel.getValueList("missing"));
		assertEquals(1, solutionModel.getValueLists().length);
		assertThrows(RuntimeException.class, () -> solutionModel.newValueList("colors", ValueList.CUSTOM_VALUES),
				"the name is used");

		assertTrue(solutionModel.removeValueList("colors"));
		assertFalse(solutionModel.removeValueList("colors"));
		assertEquals(0, solutionModel.getValueLists().length);
	}

	@Test
	void formsAreFoundByNameDatasourceOrAll() throws Exception {
		solution.createNewForm(com.servoy.j2db.persistence.DummyValidator.INSTANCE, null, "orders", "db:/crm/orders",
				false, new java.awt.Dimension(10, 10));
		solution.createNewForm(com.servoy.j2db.persistence.DummyValidator.INSTANCE, null, "Lines", "db:/crm/lines",
				false, new java.awt.Dimension(10, 10));

		assertEquals("orders", solutionModel.getForm("orders").getName());
		assertEquals("Lines", solutionModel.getForm("lines").getName(), "found ignoring the case");
		assertNull(solutionModel.getForm("missing"));
		assertNull(solutionModel.getForm(null));
		assertEquals(2, solutionModel.getForms().length);
		assertEquals(1, solutionModel.getForms("db:/crm/orders").length);
		assertEquals(1, solutionModel.getForms("crm", "lines").length);
		assertThrows(IllegalArgumentException.class, () -> solutionModel.getForms((String) null));
	}

	@Test
	void aFormIsRemovedFromTheSolutionWhenTheFormManagerAllowsIt() throws Exception {
		solution.createNewForm(com.servoy.j2db.persistence.DummyValidator.INSTANCE, null, "orders", "db:/crm/orders",
				false, new java.awt.Dimension(10, 10));
		assertTrue(solutionModel.removeForm("orders"));
		assertEquals(List.of("orders"), removedForms);
		assertNull(flattened.getForm("orders"));
		assertFalse(solutionModel.removeForm("orders"), "no longer there");

	}

	@Test
	void relationsAreFoundByNameAndListedPerDatasource() throws Exception {
		solution.createNewRelation(com.servoy.j2db.persistence.DummyValidator.INSTANCE, "orders_to_lines",
				"db:/crm/orders", "db:/crm/lines", com.servoy.base.query.IQueryConstants.INNER_JOIN);
		assertEquals("orders_to_lines", solutionModel.getRelation("orders_to_lines").getName());
		assertNull(solutionModel.getRelation("missing"));
		assertEquals(1, solutionModel.getAllRelations().length);
	}

	@Test
	void theBorderAndFontFactoriesGiveStringsThatTheClientParses() throws Exception {
		assertEquals("EmptyBorder,1,2,3,4", solutionModel.createEmptyBorder(1, 2, 3, 4));
		assertTrue(solutionModel.createLineBorder(2, "#ff0000").startsWith("LineBorder,2,"),
				solutionModel.createLineBorder(2, "#ff0000"));
		// name,style,size[,family]: the name is the installed font's (ArialMT on macOS), the family is only
		// added when it differs from the name (Linux build machines have no Arial, the family is then Dialog)
		assertTrue(solutionModel.createFont("Arial", 1, 12).matches("Arial[A-Za-z]*,1,12(,[^,]+)?"),
				solutionModel.createFont("Arial", 1, 12));
	}

	@Test
	void globalVariablesAreFoundListedAndRemovedPerScope() throws Exception {
		solution.createNewScriptVariable(com.servoy.j2db.persistence.DummyValidator.INSTANCE, "globals", "counter",
				IColumnTypes.INTEGER);
		solution.createNewScriptVariable(com.servoy.j2db.persistence.DummyValidator.INSTANCE, "other", "label",
				IColumnTypes.TEXT);

		assertEquals("counter", solutionModel.getGlobalVariable("globals", "counter").getName());
		assertNull(solutionModel.getGlobalVariable("globals", "label"), "that one is in another scope");
		assertNull(solutionModel.js_getGlobalVariable("label"), "the legacy call looks in the globals scope only");
		assertEquals("counter", solutionModel.js_getGlobalVariable("counter").getName());
		assertEquals(2, solutionModel.getGlobalVariables().length);
		assertEquals(1, solutionModel.getGlobalVariables("other").length);
		assertEquals(java.util.Set.of("globals", "other"),
				new java.util.HashSet<>(java.util.Arrays.asList(solutionModel.getScopeNames())));

		assertFalse(solutionModel.removeGlobalVariable("globals", "missing"));
		assertTrue(solutionModel.removeGlobalVariable("other", "label"));
		assertEquals(0, solutionModel.getGlobalVariables("other").length);
		assertTrue(solutionModel.js_removeGlobalVariable("counter"));
		assertNull(solutionModel.getGlobalVariable("globals", "counter"));
	}

	@Test
	void globalMethodsAreFoundListedAndRemovedPerScope() throws Exception {
		ScriptMethod hello = solution.createNewGlobalScriptMethod(com.servoy.j2db.persistence.DummyValidator.INSTANCE,
				"globals", "hello");
		hello.setDeclaration("function hello() { return 1; }");
		solution.createNewGlobalScriptMethod(com.servoy.j2db.persistence.DummyValidator.INSTANCE, "other", "bye")
				.setDeclaration("function bye() {}");

		assertEquals("hello", solutionModel.getGlobalMethod("globals", "hello").getName());
		assertEquals("hello", solutionModel.js_getGlobalMethod("hello").getName());
		assertNull(solutionModel.getGlobalMethod("globals", "bye"));
		assertEquals(2, solutionModel.getGlobalMethods().length);
		assertEquals(1, solutionModel.getGlobalMethods("other").length);

		assertFalse(solutionModel.removeGlobalMethod("globals", "missing"));
		assertTrue(solutionModel.removeGlobalMethod("other", "bye"));
		assertTrue(solutionModel.js_removeGlobalMethod("hello"));
		assertEquals(0, solutionModel.getGlobalMethods().length);
	}

	@Test
	void aMethodIsOnlyWrappedWhenThereAreArguments() throws Exception {
		solution.createNewGlobalScriptMethod(com.servoy.j2db.persistence.DummyValidator.INSTANCE, "globals", "doit")
				.setDeclaration("function doit(a) {}");
		JSMethod method = solutionModel.getGlobalMethod("globals", "doit");
		assertSame(method, solutionModel.wrapMethodWithArguments(method));
		assertSame(method, solutionModel.wrapMethodWithArguments(method, (Object[]) null));
		assertNull(solutionModel.wrapMethodWithArguments(null, 1));
		JSMethod wrapped = solutionModel.wrapMethodWithArguments(method, 42, "x");
		assertTrue(wrapped instanceof JSMethodWithArguments);
		assertNotSame(method, wrapped);
	}
}
