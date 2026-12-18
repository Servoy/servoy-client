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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.beans.PropertyChangeEvent;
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
 * The form manager of the clients ({@link FormManager}) after forms were shown:
 * the script history moves back and forward through the shown forms and removes
 * them, the visible forms in find mode are listed, a change of the find mode of
 * the client goes to the form that is shown, and closing the solution hides and
 * forgets all forms.
 */
@SuppressWarnings("nls")
class FormManagerHistoryAndModeTest {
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
		for (String name : new String[] { "orders", "customers", "products" }) {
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
	void theScriptHistoryMovesThroughTheShownForms() {
		formManager.showFormInMainPanel("orders");
		formManager.showFormInMainPanel("customers");
		formManager.showFormInMainPanel("products");
		FormManager.HistoryProvider history = new FormManager.HistoryProvider(application);
		assertEquals("History", history.toString());
		assertEquals(3, history.size());
		assertEquals(3, history.getCurrentIndex(), "one based");
		assertEquals("orders", history.getFormName(1));

		history.back();
		assertEquals("customers", formManager.getCurrentMainShowingFormController().getName());
		assertEquals(2, history.getCurrentIndex());
		history.forward();
		assertEquals("products", formManager.getCurrentMainShowingFormController().getName());
		history.go(-2);
		assertEquals("orders", formManager.getCurrentMainShowingFormController().getName());

		assertTrue(history.removeForm("products"));
		assertEquals(2, history.size());
		assertFalse(history.removeForm("missing"));
		history.setButtonsEnabled(false);
		assertFalse(history.getButtonsEnabled());
		history.clear();
		assertEquals(0, history.size());
	}

	@Test
	void theFindModeOfTheClientGoesToTheShownForm() throws Exception {
		FormController orders = formManager.showFormInMainPanel("orders");
		orders.loadAllRecordsImpl(false);
		assertEquals(0, formManager.getVisibleRootFormsInFind().length);

		formManager.propertyChange(new PropertyChangeEvent(modeManager, "mode", Integer.valueOf(IModeManager.EDIT_MODE),
				Integer.valueOf(IModeManager.FIND_MODE)));
		assertTrue(orders.isInFindMode());
		assertArrayEquals(new IForm[] { orders }, formManager.getVisibleRootFormsInFind());

		formManager.propertyChange(new PropertyChangeEvent(modeManager, "mode", Integer.valueOf(IModeManager.FIND_MODE),
				Integer.valueOf(IModeManager.EDIT_MODE)));
		assertFalse(orders.isInFindMode());
		assertEquals(0, formManager.getVisibleRootFormsInFind().length);
	}

	@Test
	void editModeShowsTheCurrentFormAgain() {
		FormController orders = formManager.showFormInMainPanel("orders");
		formManager.propertyChange(new PropertyChangeEvent(modeManager, "mode", Integer.valueOf(IModeManager.EDIT_MODE),
				Integer.valueOf(IModeManager.EDIT_MODE)));
		assertSame(orders, formManager.getCurrentMainShowingFormController());
		assertTrue(orders.isFormVisible());
	}

	@Test
	void closingTheSolutionHidesAndForgetsAllForms() {
		FormController orders = formManager.showFormInMainPanel("orders");
		formManager.getOrCreateMainContainer("dialog");
		formManager.showFormInContainer("customers", formManager.getMainContainer("dialog"), "Customers", true,
				"dialog");
		formManager.propertyChange(new PropertyChangeEvent(application, "solution", application.getSolution(), null));
		assertFalse(orders.isFormVisible(), "hidden");
		assertNull(formManager.getCachedFormController("orders"), "forgotten");
		assertFalse(formManager.getCreatedMainContainerKeys().contains("dialog"), "the other containers are removed");
		assertEquals(0, formManager.getCachedFormControllers().size());
	}
}
