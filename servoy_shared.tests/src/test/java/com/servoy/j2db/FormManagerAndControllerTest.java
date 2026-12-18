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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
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
 * The form manager of the clients ({@link FormManager}) with real
 * {@link FormController}s on in-memory data: a form is leased once, shown in
 * the main container or another container, its view is set, records are
 * selected, a form is recreated and destroyed, and the cached controllers are
 * found per form.
 */
@SuppressWarnings("nls")
class FormManagerAndControllerTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private IApplication application;
	private TestFormManager formManager;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		FoundSetManager fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		for (int i = 1; i <= 3; i++) {
			items.addRow(new Object[] { Integer.valueOf(i), "item" + i });
		}
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		for (String name : new String[] { "orders", "customers" }) {
			Form form = solution.createNewForm(DummyValidator.INSTANCE, null, name, "mem:items", false,
					new Dimension(100, 100));
			form.createNewPart(Part.BODY, 100);
		}
		fixture.useRealScriptEngine();
		application = (IApplication) fsm.getApplication();
		formManager = new TestFormManager(application);
		when(application.getFormManager()).thenReturn(formManager);
		when(application.getModeManager()).thenReturn(new ModeManager(application));
		// no commands are registered: the history buttons of the main window are not
		// there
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
	void aFormIsLeasedOnce() {
		FormController orders = formManager.leaseFormPanel("orders");
		assertEquals("orders", orders.getName());
		assertSame(orders, formManager.leaseFormPanel("orders"));
		assertSame(orders, formManager.getCachedFormController("orders"));
		assertNull(formManager.leaseFormPanel("missing"));
		assertNull(formManager.leaseFormPanel(null));
		assertEquals(1, formManager.getCachedFormControllers().size());
		Form ordersForm = application.getFlattenedSolution().getForm("orders");
		assertEquals(1, formManager.getCachedFormControllers(ordersForm).size());
		assertSame(orders, formManager.getForm("orders"));
	}

	@Test
	void aFormShownInTheMainContainerIsTheCurrentForm() {
		FormController orders = formManager.showFormInMainPanel("orders");
		assertNotNull(orders);
		assertSame(orders, formManager.getCurrentMainShowingFormController());
		assertSame(orders, formManager.getCurrentForm());
		assertSame(orders, formManager.getCurrentContainer().getController());
		assertTrue(orders.isFormVisible());
		assertTrue(formManager.isCurrentTheMainContainer());

		FormController customers = formManager.showFormInMainPanel("customers");
		assertSame(customers, formManager.getCurrentMainShowingFormController());
		assertFalse(orders.isFormVisible(), "the previous form is hidden");
		assertEquals(2, formManager.getHistory().getLength());
		assertNull(formManager.showFormInMainPanel("missing"));
	}

	@Test
	void aFormIsShownInAnotherContainer() {
		IMainContainer other = formManager.getOrCreateMainContainer("dialog");
		IFormController shown = formManager.showFormInContainer("customers", other, "Customers", true, "dialog");
		assertEquals("customers", shown.getName());
		assertSame(shown, other.getController());
		assertSame(other, formManager.getMainContainer("dialog"));
		assertTrue(formManager.getCreatedMainContainerKeys().contains("dialog"));
		formManager.removeContainer("dialog");
		assertFalse(formManager.getCreatedMainContainerKeys().contains("dialog"));
	}

	@Test
	void theControllerShowsItsRecordsAndSelectsTheNextAndPrevious() throws Exception {
		FormController orders = formManager.showFormInMainPanel("orders");
		orders.loadAllRecordsImpl(false);
		assertEquals(3, orders.getFoundSet().getSize());
		orders.getFoundSet().setSelectedIndex(0);
		orders.selectNextRecord();
		assertEquals(1, orders.getFoundSet().getSelectedIndex());
		orders.selectNextRecord();
		orders.selectNextRecord();
		assertEquals(2, orders.getFoundSet().getSelectedIndex(), "not past the last record");
		orders.selectPrevRecord();
		assertEquals(1, orders.getFoundSet().getSelectedIndex());
		orders.refreshView();
		assertTrue(orders.toString().contains("orders"), orders.toString());
	}

	@Test
	void theViewOfAControllerIsSetAndTheMenuFollowsForTheMainForm() {
		FormController orders = formManager.showFormInMainPanel("orders");
		orders.setView(IForm.LIST_VIEW);
		assertEquals(IForm.LIST_VIEW, orders.getView());
		assertTrue(formManager.calls.contains("view " + IForm.LIST_VIEW), formManager.calls.toString());
		orders.setView(IForm.LIST_VIEW);
		assertEquals(1, formManager.calls.stream().filter(c -> c.equals("view " + IForm.LIST_VIEW)).count(),
				"no change, no new view");
		orders.setView(IForm.LOCKED_RECORD_VIEW);
		orders.setView(IForm.RECORD_VIEW);
		assertEquals(IForm.LOCKED_RECORD_VIEW, orders.getView(), "a locked view cannot be changed");
	}

	@Test
	void aControllerIsReadOnlyThroughItsFormManager() {
		FormController orders = formManager.leaseFormPanel("orders");
		orders.setReadOnly(true);
		assertTrue(formManager.isFormReadOnly("orders"));
		orders.setReadOnly(false);
		assertFalse(formManager.isFormReadOnly("orders"));
	}

	@Test
	void aRecreatedFormGetsANewUi() {
		FormController orders = formManager.showFormInMainPanel("orders");
		assertTrue(orders.recreateUI());
		// recreateForm recreates the ui of a living controller, but always answers
		// false
		assertFalse(formManager.recreateForm("orders"));
		assertFalse(formManager.recreateForm("missing"));
	}

	@Test
	void aDestroyedControllerIsNoLongerCached() {
		FormController customers = formManager.leaseFormPanel("customers");
		customers.destroy();
		assertNull(formManager.getCachedFormController("customers"));
		FormController again = formManager.leaseFormPanel("customers");
		assertNotSame(customers, again);
		formManager.removeAllFormPanels();
		assertTrue(formManager.getCachedFormControllers().isEmpty());
	}

	@Test
	void aFormControllerOfAContainerIsLeasedAndShown() {
		FormController controller = formManager.getFormController("orders", "parent");
		assertEquals("orders", controller.getName());
		assertNull(formManager.getFormController("missing", "parent"));
		List<IForm> roots = new ArrayList<>(List.of(formManager.getVisibleRootFormsInFind()));
		assertTrue(roots.isEmpty(), "no form is in find mode");
	}

	@Test
	void theFormManagerTellsItsState() {
		assertSame(application, formManager.getApplication());
		assertInstanceOf(IMainContainer.class, formManager.getCurrentContainer());
		assertTrue(formManager.toString().length() > 0);
		formManager.flushCachedItems();
		assertTrue(formManager.getCachedFormControllers().isEmpty());
	}
}
