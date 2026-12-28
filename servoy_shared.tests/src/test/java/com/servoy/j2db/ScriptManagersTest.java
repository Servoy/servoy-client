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

package com.servoy.j2db;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.NativeJavaObject;
import org.mozilla.javascript.Scriptable;
import org.sablo.InMemPackageReader;
import org.sablo.specification.Package.IPackageReader;
import org.sablo.specification.WebComponentSpecProvider;

import com.servoy.base.persistence.constants.IValueListConstants;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.Media;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.scripting.info.JSPermission;
import com.servoy.j2db.scripting.solutionmodel.JSForm;
import com.servoy.j2db.scripting.solutionmodel.JSValueList;
import com.servoy.j2db.server.shared.IUserManager;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * The managers that scripts see as top level names ({@link JSFormManager},
 * {@link ValueListManager}, {@link PermissionManager},
 * {@link JSComponentManager}) and the style variants of a solution
 * ({@link VariantsHandler}): constants and names of the solution are found, an
 * unknown name is not, and an instance check knows the solution model objects.
 */
@SuppressWarnings("nls")
class ScriptManagersTest {
	private Context cx;
	private Scriptable scope;
	private Solution solution;
	private FlattenedSolution flattened;
	private IApplication application;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		scope = cx.initStandardObjects();
		solution = InMemRepository.newSolution("crm");
		solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(10, 10));
		solution.createNewForm(DummyValidator.INSTANCE, null, "customers", null, false, new Dimension(10, 10));
		ValueList colors = solution.createNewValueList(DummyValidator.INSTANCE, "colors");
		colors.setValueListType(IValueListConstants.CUSTOM_VALUES);
		flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		application = mock(IApplication.class);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		when(application.getSolution()).thenReturn(solution);
		when(application.getClientID()).thenReturn("client-1");
	}

	@AfterEach
	void tearDown() {
		Context.exit();
	}

	@Test
	void theFormManagerGivesConstantsNamesAndForms() {
		JSFormManager forms = new JSFormManager(application, scope);
		assertEquals(Integer.valueOf(IForm.RECORD_VIEW), forms.get("RECORD_VIEW", forms));
		assertEquals(Integer.valueOf(IForm.LIST_VIEW), forms.get("LIST_VIEW", forms));
		assertEquals(Integer.valueOf(IForm.SELECTION_MODE_MULTI), forms.get("SELECTION_MODE_MULTI", forms));
		assertEquals(Form.NAMED_FOUNDSET_SEPARATE, forms.get("SEPARATE_FOUNDSET", forms));
		assertEquals(Form.NAMED_FOUNDSET_EMPTY, forms.get("EMPTY_FOUNDSET", forms));
		assertTrue(forms.has("HIDE_ELEMENTS_ENCAPSULATION", forms));
		assertTrue(forms.has("orders", forms));
		assertFalse(forms.has("missing", forms));

		JSForm orders = assertInstanceOf(JSForm.class, forms.get("orders", forms));
		assertEquals("orders", orders.getName());
		assertNull(forms.get("missing", forms));
		assertEquals(List.of("customers", "orders"),
				Arrays.stream(forms.getIds()).map(String::valueOf).sorted().toList());

		Scriptable names = (Scriptable) forms.get("NAMES", forms);
		assertEquals("orders", names.get("orders", names));
		Scriptable instances = (Scriptable) forms.get("INSTANCES", forms);
		assertEquals("customers", ((JSForm) instances.get("customers", instances)).getName());
		assertSame(instances.get("customers", instances), instances.get("customers", instances), "made once");
		assertSame(Scriptable.NOT_FOUND, instances.get("missing", instances));
		assertEquals(2, instances.getIds().length);
		assertTrue(instances.toString().contains("orders"), instances.toString());

		assertTrue(forms.hasInstance((NativeJavaObject) cx.getWrapFactory().wrap(cx, scope, orders, (Class<?>) null)));
		assertFalse(forms.hasInstance((NativeJavaObject) cx.getWrapFactory().wrap(cx, scope, "text", (Class<?>) null)));
	}

	@Test
	void theValueListManagerGivesConstantsAndNames() {
		ValueListManager valueLists = new ValueListManager(application, scope);
		assertEquals(Integer.valueOf(IValueListConstants.CUSTOM_VALUES), valueLists.get("CUSTOM_VALUES", valueLists));
		assertEquals(Integer.valueOf(IValueListConstants.DATABASE_VALUES),
				valueLists.get("DATABASE_VALUES", valueLists));
		assertEquals(Integer.valueOf(IValueListConstants.EMPTY_VALUE_ALWAYS),
				valueLists.get("EMPTY_VALUE_ALWAYS", valueLists));
		assertEquals(Integer.valueOf(IValueListConstants.EMPTY_VALUE_NEVER),
				valueLists.get("EMPTY_VALUE_NEVER", valueLists));
		assertEquals("colors", valueLists.get("colors", valueLists));
		assertNull(valueLists.get("missing", valueLists));
		assertTrue(valueLists.has("colors", valueLists));
		assertTrue(valueLists.has("NAMES", valueLists));
		assertFalse(valueLists.has("missing", valueLists));
		assertArrayEquals(new Object[] { "colors" }, valueLists.getIds());

		Scriptable names = (Scriptable) valueLists.get("NAMES", valueLists);
		assertEquals("colors", org.mozilla.javascript.Context.jsToJava(names.get("colors", names), String.class));
		assertArrayEquals(new Object[] { "colors" }, names.getIds());
		// the text of NAMES shows the wrapped value object and misses its opening brace
		// (new StringBuilder('{') sets a capacity)
		assertTrue(names.toString().startsWith("colors: ") && names.toString().endsWith("}"), names.toString());

		JSValueList jsValueList = new JSValueList(flattened.getValueList("colors"), application, false);
		assertTrue(valueLists
				.hasInstance((NativeJavaObject) cx.getWrapFactory().wrap(cx, scope, jsValueList, (Class<?>) null)));
	}

	@Test
	void thePermissionManagerGivesTheGroupsOfTheClient() throws Exception {
		BufferedDataSet groups = new BufferedDataSet(new String[] { "id", "name" }, new int[] { 4, 12 });
		groups.addRow(new Object[] { Integer.valueOf(1), "sales" });
		groups.addRow(new Object[] { Integer.valueOf(2), "support" });
		IUserManager userManager = mock(IUserManager.class);
		when(userManager.getGroups("client-1")).thenReturn(groups);
		when(Integer.valueOf(userManager.getGroupId(any(), any()))).thenReturn(Integer.valueOf(-1));
		when(Integer.valueOf(userManager.getGroupId(any(), eq("sales")))).thenReturn(Integer.valueOf(1));
		when(application.getUserManager()).thenReturn(userManager);
		PermissionManager permissions = new PermissionManager(application, scope);
		assertSame(JSPermission.Administrators, permissions.get(IRepository.ADMIN_GROUP, permissions));
		assertEquals("sales", ((JSPermission) permissions.get("sales", permissions)).getName());
		assertNull(permissions.get("nobody", permissions));
		assertTrue(permissions.has("sales", permissions));
		assertTrue(permissions.has(IRepository.ADMIN_GROUP, permissions));
		assertFalse(permissions.has("support2", permissions));
		assertEquals(List.of("sales", "support", IRepository.ADMIN_GROUP),
				Arrays.stream(permissions.getIds()).map(String::valueOf).toList(),
				"the administrators are always there");
	}

	@Test
	void theComponentManagerGivesPackagesComponentsAndTheirProperties() {
		Map<String, String> files = new HashMap<>();
		files.put("button.spec",
				"{ name: 'inmem-button', displayName: 'Button', definition: 'button.js', libraries: [], "
						+ "model: { text: 'string', enabled: 'boolean' } }");
		WebComponentSpecProvider.init(new IPackageReader[] {
				new InMemPackageReader("Manifest-Version: 1.0\n\nName: button.spec\nWeb-Component: True\n", files) },
				null);
		try {
			JSComponentManager components = new JSComponentManager(scope);
			assertTrue(components.has("inmem", components));
			assertFalse(components.has("other", components));
			assertSame(Scriptable.NOT_FOUND, components.get("other", components));
			assertTrue(Arrays.asList(components.getIds()).contains("inmem"));

			Scriptable pkg = (Scriptable) components.get("inmem", components);
			assertTrue(pkg.has("button", pkg));
			assertFalse(pkg.has("label", pkg));
			assertSame(Scriptable.NOT_FOUND, pkg.get("label", pkg));
			assertSame(Scriptable.NOT_FOUND, pkg.get(null, pkg));
			assertArrayEquals(new Object[] { "button" }, pkg.getIds());

			Scriptable button = (Scriptable) pkg.get("button", pkg);
			assertEquals("inmem-button", button.getDefaultValue(String.class));
			assertEquals("text", button.get("text", button), "a property gives its name");
			assertTrue(button.has("enabled", button));
			assertSame(Scriptable.NOT_FOUND, button.get("missing", button));
			assertTrue(Arrays.asList(button.getIds()).containsAll(List.of("text", "enabled")));
		} finally {
			WebComponentSpecProvider.disposeInstance();
		}
	}

	@Test
	void theVariantsOfASolutionAreReadFromItsVariantsMedia() throws Exception {
		Media variants = solution.createNewMedia(DummyValidator.INSTANCE, "variants.json");
		variants.setPermMediaData(("{ primary: { category: 'button', classes: ['btn', 'btn-primary'] }, "
				+ "danger: { category: 'button', classes: ['btn-danger'] }, title: { category: 'label', classes: ['h1'] } }")
				.getBytes(StandardCharsets.UTF_8));
		VariantsHandler handler = new VariantsHandler(flattened);
		assertEquals(2, handler.getVariantsForCategory("button").length());
		assertEquals("title", handler.getVariantsForCategory("label").getJSONObject(0).getString("name"));
		assertEquals(0, handler.getVariantsForCategory("field").length(), "an unknown category");
		assertEquals("[\"btn\",\"btn-primary\"]", handler.getVariantClasses("primary").toString());
		assertEquals(0, handler.getVariantClasses("missing").length());
		assertTrue(handler.variantExists("danger"));
		assertFalse(handler.variantExists("missing"));
	}

	@Test
	void aSolutionWithoutVariantsMediaHasNoVariants() {
		VariantsHandler handler = new VariantsHandler(flattened);
		assertFalse(handler.variantExists("primary"));
		assertEquals(0, handler.getVariantsForCategory("button").length());
	}
}
