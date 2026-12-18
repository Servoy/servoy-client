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
import com.servoy.j2db.scripting.JSWindow;
import com.servoy.j2db.scripting.RuntimeWindow;
import com.servoy.j2db.scripting.TestRuntimeWindow;
import com.servoy.j2db.util.Utils;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Showing forms in windows and closing them
 * ({@link BasicFormController#showForm}, {@link FormManager#showFormInDialog},
 * {@link FormManager#showFormInFrame}, {@link RuntimeWindow#showObject} and
 * {@link RuntimeWindowManager#closeFormInWindow}): a form shown in a named
 * window makes a dialog or a window of that name, a window of the other type is
 * replaced, a window shows a controller, a form scope, a script form or a name,
 * closing a window with more forms goes back one form, closing all windows
 * closes every window but the main one, and a navigator is hidden with its
 * form.
 */
@SuppressWarnings("nls")
class RuntimeWindowManagerTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private IApplication application;
	private TestFormManager formManager;
	private ModeManager modeManager;
	private RuntimeWindowManager windows;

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
		windows = new RuntimeWindowManager(application) {
			@Override
			protected com.servoy.j2db.scripting.RuntimeWindow getMainApplicationWindow() {
				return null;
			}

			@Override
			protected com.servoy.j2db.scripting.RuntimeWindow createWindowInternal(String windowName, int type,
					com.servoy.j2db.scripting.RuntimeWindow parent) {
				return new TestRuntimeWindow(application, windowName, type, parent);
			}

			@Override
			protected List<String> getOrderedContainers() {
				return new ArrayList<>(formManager.getCreatedMainContainerKeys());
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

	private TestRuntimeWindow window(String name) {
		return (TestRuntimeWindow) windows.getWindow(name);
	}

	@Test
	void aFormShownInANamedWindowMakesADialogOrAWindow() throws Exception {
		FormController orders = formManager.leaseFormPanel("orders");
		orders.showForm("dlg", null);
		assertEquals(JSWindow.DIALOG, windows.getWindow("dlg").getType(), "no arguments: a dialog");
		assertEquals(List.of("orders"), window("dlg").shown);
		assertSame(orders, formManager.getMainContainer("dlg").getController());

		orders.showForm("modal", new Object[] { Boolean.TRUE });
		assertEquals(JSWindow.MODAL_DIALOG, windows.getWindow("modal").getType());

		orders.showForm("frame", new Object[] { null });
		assertEquals(JSWindow.WINDOW, windows.getWindow("frame").getType(), "a null first argument: a window");
	}

	@Test
	void aWindowOfTheOtherTypeIsReplaced() throws Exception {
		FormController orders = formManager.leaseFormPanel("orders");
		orders.showForm("shared", new Object[] { null });
		RuntimeWindow frame = windows.getWindow("shared");
		orders.showForm("shared", null);
		assertNotSame(frame, windows.getWindow("shared"), "a dialog replaces the window");
		assertEquals(JSWindow.DIALOG, windows.getWindow("shared").getType());
		RuntimeWindow dialog = windows.getWindow("shared");
		orders.showForm("shared", new Object[] { null });
		assertNotSame(dialog, windows.getWindow("shared"), "and a window replaces the dialog");
	}

	@Test
	void aFormIsShownInAScriptWindowOrTheMainContainer() throws Exception {
		FormController orders = formManager.leaseFormPanel("orders");
		JSWindow js = windows.createWindow("js", JSWindow.DIALOG, null).getJSWindow();
		orders.showForm(js, null);
		assertSame(orders, formManager.getMainContainer("js").getController());
		orders.showForm(Boolean.TRUE, null);
		assertSame(orders, formManager.getCurrentMainShowingFormController(), "any other window: the main container");
	}

	@Test
	void aWindowShowsAControllerAFormScopeAScriptFormOrAName() throws Exception {
		RuntimeWindow dialog = windows.createWindow("dlg", JSWindow.DIALOG, null);
		FormController orders = formManager.leaseFormPanel("orders");
		dialog.showObject(orders);
		dialog.showObject(orders.getFormScope());
		dialog.showObject(orders.initForJSUsage());
		dialog.showObject("customers");
		dialog.showObject(Integer.valueOf(3));
		assertEquals(List.of("orders", "orders", "orders", "customers"), ((TestRuntimeWindow) dialog).shown,
				"a number is not a form");
	}

	@Test
	void closingAWindowWithMoreFormsGoesBackOneForm() throws Exception {
		RuntimeWindow dialog = windows.createWindow("dlg", JSWindow.DIALOG, null);
		dialog.show("orders");
		dialog.show("customers");
		assertEquals("customers", formManager.getMainContainer("dlg").getController().getName());
		assertTrue(windows.closeFormInWindow("dlg", false));
		assertEquals("orders", formManager.getMainContainer("dlg").getController().getName(), "back one form");
		assertTrue(window("dlg").visible);
		assertTrue(windows.closeFormInWindow("dlg", false));
		assertFalse(window("dlg").visible, "the last form: the window closes");
		assertEquals(0, formManager.getHistory(formManager.getMainContainer("dlg")).getLength());
	}

	@Test
	void closingAllWindowsClosesEveryWindowButTheMainOne() throws Exception {
		FormController customers = formManager.showFormInMainPanel("customers");
		windows.createWindow("one", JSWindow.DIALOG, null).show("orders");
		windows.createWindow("two", JSWindow.WINDOW, null).show("navigator");
		assertTrue(windows.closeFormInWindow(null, true));
		assertFalse(window("one").visible);
		assertFalse(window("two").visible);
		assertSame(customers, formManager.getMainContainer(null).getController(), "the main container keeps its form");
		assertTrue(customers.isFormVisible(), "and it stays visible");
		assertTrue(windows.closeFormInWindow("unknown", true), "no such window: nothing to close");
	}

	@Test
	void theNavigatorOfAFormIsHiddenWithIt() throws Exception {
		Form navigator = application.getFlattenedSolution().getForm("navigator");
		application.getFlattenedSolution().getForm("orders").setNavigatorID(navigator.getUUID().toString());
		FormController navigatorController = formManager.leaseFormPanel("navigator");
		navigatorController.notifyVisible(true, new ArrayList<>(), true);
		windows.createWindow("dlg", JSWindow.DIALOG, null).show("orders");
		assertTrue(windows.closeFormInWindow("dlg", true));
		assertFalse(navigatorController.isFormVisible(), "hidden with the form");
	}

	@Test
	void scriptsMayChangeTheBoundsUnlessTheSettingSaysNo() {
		TestRuntimeWindow dialog = (TestRuntimeWindow) windows.createWindow("dlg", JSWindow.DIALOG, null);
		assertTrue(dialog.boundsChangeableByScripts());
		application.getSettings().setProperty("window.resize.location.enabled", "false");
		assertFalse(dialog.boundsChangeableByScripts());
		assertNull(dialog.getParent());
	}
}
