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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.Wrapper;

import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.CreationalPrototype;
import com.servoy.j2db.scripting.FormScope;
import com.servoy.j2db.scripting.GlobalScope;
import com.servoy.j2db.scripting.ScriptEngine;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The part of the form manager that every client shares
 * ({@link BasicFormManager}), through the forms scope of a real script engine:
 * the possible forms and form instances, a form that is made when a script asks
 * for it, read only and enabled flags, and destroying a form instance, which is
 * refused while it is visible or a global variable refers to it, and the lease
 * history that destroys the oldest form.
 */
@SuppressWarnings("nls")
class BasicFormManagerTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private IApplication application;
	private ScriptEngine engine;
	private HeadlessTestFormManager formManager;
	private CreationalPrototype forms;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		items.addRow(new Object[] { Integer.valueOf(1), "bolt" });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		for (String name : new String[] { "orders", "customers", "reports" }) {
			Form form = solution.createNewForm(DummyValidator.INSTANCE, null, name, "mem:items", false,
					new Dimension(100, 100));
			form.createNewPart(Part.BODY, 100);
		}
		solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "kept", IColumnTypes.MEDIA);

		engine = fixture.useRealScriptEngine();
		application = (IApplication) fsm.getApplication();
		formManager = new HeadlessTestFormManager(application);
		when(application.getFormManager()).thenReturn(formManager);
		for (Form form : com.servoy.j2db.util.Utils.iterate(application.getFlattenedSolution().getForms(false))) {
			formManager.addForm(form, false);
		}
		forms = (CreationalPrototype) engine.getSolutionScope().get("forms", engine.getSolutionScope());
		when(Boolean.valueOf(application.isEventDispatchThread())).thenReturn(Boolean.TRUE);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private FormScope form(String name) {
		return (FormScope) forms.get(name, forms);
	}

	@Test
	void thePossibleForms() {
		assertTrue(formManager.isPossibleForm("orders"));
		assertFalse(formManager.isPossibleForm("unknown"));
		assertEquals("orders", formManager.getPossibleForm("orders").getName());
		List<String> names = new ArrayList<>();
		formManager.getPossibleFormNames().forEachRemaining(names::add);
		assertEquals(Set.of("orders", "customers", "reports"), Set.copyOf(names));
	}

	@Test
	void aFormIsMadeWhenAScriptAsksForIt() {
		assertNull(formManager.getCachedFormController("orders"));
		FormScope orders = form("orders");
		assertEquals("orders", orders.getScopeName());
		assertSame(orders, form("orders"), "made once");
		IFormController controller = formManager.getCachedFormController("orders");
		assertSame(controller, orders.getFormController());
		assertTrue(controller.isShowingData(), "its records are loaded");
		assertTrue(java.util.Arrays.asList(forms.getInitializedIds()).contains("orders"));
	}

	@Test
	void aNewInstanceOfAFormHasItsOwnScope() {
		assertTrue(formManager.createNewFormInstance("orders", "orders2"));
		assertFalse(formManager.createNewFormInstance("orders", "orders2"), "the name is taken");
		assertFalse(formManager.createNewFormInstance("unknown", "x"));
		FormScope copy = form("orders2");
		assertNotSame(form("orders"), copy);
		assertEquals("orders", copy.getFormController().getForm().getName());
		assertTrue(formManager.destroyFormInstance("orders2"));
		assertFalse(formManager.isPossibleForm("orders2"), "an instance name is removed");
		assertTrue(formManager.isPossibleForm("orders"));
	}

	@Test
	void readOnlyAndEnabledFlags() {
		assertFalse(formManager.isFormReadOnly("orders"));
		formManager.setFormReadOnly("orders", true);
		formManager.setFormReadOnly("orders", true);
		assertTrue(formManager.isFormReadOnly("orders"));
		formManager.setFormReadOnly("orders", false);
		assertFalse(formManager.isFormReadOnly("orders"));
		assertTrue(formManager.isFormEnabled("orders"));
		formManager.setFormEnabled("orders", false);
		assertFalse(formManager.isFormEnabled("orders"));
		formManager.setFormEnabled("orders", true);
		assertTrue(formManager.isFormEnabled("orders"));
	}

	@Test
	void aVisibleFormOrOneAGlobalRefersToIsNotDestroyed() {
		FormScope orders = form("orders");
		IFormController controller = orders.getFormController();
		controller.notifyVisible(true, new ArrayList<>(), true);
		assertFalse(formManager.destroyFormInstance("orders"), "visible");
		controller.notifyVisible(false, new ArrayList<>(), false);

		GlobalScope globals = engine.getScopesScope().getGlobalScope("globals");
		globals.put("kept", globals, orders);
		assertFalse(formManager.destroyFormInstance("orders"), "a global refers to it");
		globals.put("kept", globals, null);
		assertTrue(formManager.destroyFormInstance("orders"));
		assertTrue(controller.isDestroyed());
		assertFalse(formManager.destroyFormInstance("unknown"));
	}

	@Test
	void theOldestFormIsDestroyedWhenTooManyAreLoaded() {
		formManager.setMaxFormsLoaded(1);
		IFormController orders = form("orders").getFormController();
		form("customers");
		assertFalse(orders.isDestroyed());
		form("reports");
		assertTrue(orders.isDestroyed(), "the oldest loaded form is destroyed");
	}

	@Test
	void showingAFormMakesItTheCurrentOne() {
		engine.getJSApplication().js_showForm("customers");
		assertEquals("customers", formManager.getCurrentForm().getName());
		assertSame(formManager.getCurrentForm(), formManager.getCurrentMainShowingFormController());
	}

	@Test
	void removingAFormDestroysItsInstance() {
		IFormController reports = form("reports").getFormController();
		assertTrue(formManager.removeForm(formManager.getPossibleForm("reports")));
		assertTrue(reports.isDestroyed());
		assertFalse(formManager.isPossibleForm("reports"));
	}

	@Test
	void theFormsAreListedForAScript() {
		Object names = ((Scriptable) forms).get("allnames", forms);
		assertEquals(Set.of("orders", "customers", "reports"),
				Set.copyOf(java.util.Arrays.asList((Object[]) ((Wrapper) names).unwrap())));
	}
}
