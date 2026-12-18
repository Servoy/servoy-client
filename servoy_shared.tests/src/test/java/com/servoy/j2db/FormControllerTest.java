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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.util.ITagResolver;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.Utils;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The form controller of the headless client ({@link FormController}) as the
 * form manager makes it: design mode marks the form as in design in the
 * flattened solution, a tag resolver gives the values of the selected record, a
 * form shown as external component is loaded and visible, the navigator form of
 * a form is shown next to it, and the script providers follow a copy of the
 * form.
 */
@SuppressWarnings("nls")
class FormControllerTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private IApplication application;
	private TestFormManager formManager;
	private ModeManager modeManager;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		FoundSetManager fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		items.addRow(new Object[] { Integer.valueOf(1), "bolt" });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		for (String name : new String[] { "orders", "customers", "navigator" }) {
			Form form = solution.createNewForm(DummyValidator.INSTANCE, null, name, "mem:items", false,
					new Dimension(100, 100));
			form.createNewPart(Part.BODY, 100);
		}
		fixture.useRealScriptEngine();
		application = (IApplication) fsm.getApplication();
		formManager = new TestFormManager(application);
		when(application.getFormManager()).thenReturn(formManager);
		modeManager = new ModeManager(application);
		when(application.getModeManager()).thenReturn(modeManager);
		com.servoy.j2db.cmd.ICmdManager commands = (com.servoy.j2db.cmd.ICmdManager) java.lang.reflect.Proxy
				.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { com.servoy.j2db.cmd.ICmdManager.class },
						(proxy, method, args) -> null);
		when(application.getCmdManager()).thenReturn(commands);
		RuntimeWindowManager windows = new RuntimeWindowManager(application) {
			@Override
			protected com.servoy.j2db.scripting.RuntimeWindow getMainApplicationWindow() {
				return null;
			}

			@Override
			protected com.servoy.j2db.scripting.RuntimeWindow createWindowInternal(String windowName, int type,
					com.servoy.j2db.scripting.RuntimeWindow parent) {
				return null;
			}

			@Override
			protected List<String> getOrderedContainers() {
				return List.of();
			}
		};
		when(application.getRuntimeWindowManager()).thenReturn(windows);
		for (Form form : Utils.iterate(application.getFlattenedSolution().getForms(false))) {
			formManager.addForm(form, false);
		}
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void designModeMarksTheFormAsInDesign() {
		FormController orders = formManager.showFormInMainPanel("orders");
		DesignModeCallbacks callbacks = new DesignModeCallbacks(new org.mozilla.javascript.Function[6], application);
		orders.setDesignMode(callbacks);
		assertTrue(orders.getDesignMode());
		assertTrue(application.getFlattenedSolution().isInDesign(orders.getForm()));
		orders.setDesignMode(null);
		assertFalse(orders.getDesignMode());
		assertFalse(application.getFlattenedSolution().isInDesign(orders.getForm()));
	}

	@Test
	void aFormInListViewIsShownAsRecordViewInDesignMode() {
		FormController orders = formManager.showFormInMainPanel("orders");
		orders.setView(IForm.LIST_VIEW);
		orders.setDesignMode(new DesignModeCallbacks(new org.mozilla.javascript.Function[6], application));
		assertEquals(IForm.RECORD_VIEW, orders.getView());
		orders.setDesignMode(null);
		assertEquals(IForm.LIST_VIEW, orders.getView(), "the view of before the design mode");
	}

	@Test
	void theTagResolverGivesTheValuesOfTheSelectedRecord() throws Exception {
		FormController orders = formManager.showFormInMainPanel("orders");
		orders.loadAllRecordsImpl(false);
		orders.getFoundSet().setSelectedIndex(0);
		ITagResolver resolver = orders.getTagResolver();
		assertEquals("bolt", resolver.getStringValue("name"));
	}

	@Test
	void aFormShownAsExternalComponentIsLoadedAndVisible() throws Exception {
		FormController customers = formManager.leaseFormPanel("customers");
		Object ui = customers.setUsingAsExternalComponent(true);
		assertSame(customers.getFormUI(), ui);
		assertTrue(customers.isFormVisible());
		assertNull(customers.setUsingAsExternalComponent(false));
		assertFalse(customers.isFormVisible());
	}

	@Test
	void theNavigatorFormOfAFormIsShownNextToIt() {
		Form navigator = application.getFlattenedSolution().getForm("navigator");
		application.getFlattenedSolution().getForm("orders").setNavigatorID(navigator.getUUID().toString());
		formManager.showFormInMainPanel("orders");
		FormController shown = formManager.getCachedFormController("navigator");
		assertTrue(shown != null && shown.isFormVisible(), "the navigator is leased and visible");
	}

	@Test
	void theScriptProvidersFollowACopyOfTheForm() throws Exception {
		Form orders = application.getFlattenedSolution().getForm("orders");
		FormController.RuntimeSupportScriptProviders providers = new FormController.RuntimeSupportScriptProviders(
				application, orders);
		Form copy = application.getFlattenedSolution().getFlattenedForm(orders);
		copy.createNewScriptVariable(DummyValidator.INSTANCE, "added", IColumnTypes.TEXT);
		providers.updateProviderwithCopy(orders, copy);
		List<String> names = new ArrayList<>();
		providers.getScriptVariables(false).forEachRemaining(variable -> names.add(variable.getName()));
		assertEquals(List.of("added"), names);
		providers.updateProviderwithCopy(application.getFlattenedSolution().getForm("customers"), orders);
		names.clear();
		providers.getScriptVariables(false).forEachRemaining(variable -> names.add(variable.getName()));
		assertEquals(List.of("added"), names, "a copy of another form changes nothing");
	}
}
