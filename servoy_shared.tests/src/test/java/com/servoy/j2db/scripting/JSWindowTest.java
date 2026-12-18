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

package com.servoy.j2db.scripting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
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

import com.servoy.j2db.IApplication;
import com.servoy.j2db.ModeManager;
import com.servoy.j2db.RuntimeWindowManager;
import com.servoy.j2db.TestFormManager;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.Utils;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The windows of scripting ({@link JSWindow} on a {@link RuntimeWindow}, made
 * by a {@link RuntimeWindowManager}): a window of a known type is made, kept by
 * its name and replaced by a new one with the same name, its properties are
 * kept, a form is shown in it, an abstract form is refused, a destroyed window
 * cannot show a form and is forgotten.
 */
@SuppressWarnings("nls")
class JSWindowTest {
	/**
	 * a window without user interface: it keeps its bounds and remembers the form
	 * it shows
	 */
	static final class TestWindow extends RuntimeWindow {
		int x, y, width, height;
		boolean visible;
		final List<String> shown = new ArrayList<>();
		String cssClass;
		int toFront, toBack;

		TestWindow(IApplication application, String name, int type, RuntimeWindow parent) {
			super(application, name, type, parent);
		}

		@Override
		public void resetBounds() {
			x = y = width = height = 0;
		}

		@Override
		public void setLocation(int x, int y) {
			this.x = x;
			this.y = y;
		}

		@Override
		public int getX() {
			return x;
		}

		@Override
		public int getY() {
			return y;
		}

		@Override
		public void setSize(int width, int height) {
			this.width = width;
			this.height = height;
		}

		@Override
		public int getWidth() {
			return width;
		}

		@Override
		public int getHeight() {
			return height;
		}

		@Override
		public void setTitle(String title, boolean delayed) {
			setTitle(title);
		}

		@Override
		public boolean isVisible() {
			return visible;
		}

		@Override
		public void toFront() {
			toFront++;
		}

		@Override
		public void toBack() {
			toBack++;
		}

		@Override
		public Object getWrappedObject() {
			return this;
		}

		@Override
		public void hideUI() {
			visible = false;
		}

		@Override
		protected void doOldShow(String formName, boolean closeAll, boolean legacyV3Behavior) {
			shown.add(formName);
			visible = true;
			getApplication().getFormManager().showFormInContainer(formName,
					((TestFormManager) getApplication().getFormManager()).getOrCreateMainContainer(getName()),
					getTitle(), closeAll, getName());
		}

		@Override
		public void setCSSClass(String cssClassName) {
			cssClass = cssClassName;
		}

		@Override
		public void requestFullscreen() {
		}
	}

	private Context cx;
	private InMemFoundSetFixture fixture;
	private IApplication application;
	private TestFormManager formManager;
	private RuntimeWindowManager windows;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		FoundSetManager fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		items.addRow(new Object[] { Integer.valueOf(1), "item1" });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Form orders = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", "mem:items", false,
				new Dimension(100, 100));
		orders.createNewPart(Part.BODY, 100);
		solution.createNewForm(DummyValidator.INSTANCE, null, "abstract", "mem:items", false, new Dimension(100, 100));
		fixture.useRealScriptEngine();
		application = (IApplication) fsm.getApplication();
		formManager = new TestFormManager(application);
		when(application.getFormManager()).thenReturn(formManager);
		when(application.getModeManager()).thenReturn(new ModeManager(application));
		com.servoy.j2db.cmd.ICmdManager commands = (com.servoy.j2db.cmd.ICmdManager) java.lang.reflect.Proxy
				.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { com.servoy.j2db.cmd.ICmdManager.class },
						(proxy, method, args) -> null);
		when(application.getCmdManager()).thenReturn(commands);
		windows = new RuntimeWindowManager(application) {
			@Override
			protected RuntimeWindow getMainApplicationWindow() {
				return null;
			}

			@Override
			protected RuntimeWindow createWindowInternal(String windowName, int type, RuntimeWindow parent) {
				return new TestWindow(application, windowName, type, parent);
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

	@Test
	void aWindowOfAKnownTypeIsMadeAndKeptByItsName() {
		RuntimeWindow dialog = windows.createWindow("dlg", JSWindow.MODAL_DIALOG, null);
		assertSame(dialog, windows.getWindow("dlg"));
		JSWindow js = dialog.getJSWindow();
		assertSame(dialog, js.getImpl());
		assertEquals("dlg", js.js_getName());
		assertEquals(JSWindow.MODAL_DIALOG, js.js_getType());
		assertNull(js.js_getParent());

		RuntimeWindow child = windows.createWindow("child", JSWindow.DIALOG, js);
		assertSame(js, child.getJSWindow().js_getParent());
		assertSame(dialog, child.getRuntimeParent());

		RuntimeWindow replaced = windows.createWindow("dlg", JSWindow.WINDOW, null);
		assertNotSame(dialog, replaced, "a window with the same name replaces the old one");
		assertSame(replaced, windows.getWindow("dlg"));
		assertThrows(IllegalArgumentException.class, () -> new TestWindow(application, "bad", 99, null));
	}

	@Test
	void theWindowKeepsItsProperties() {
		JSWindow js = windows.createWindow("dlg", JSWindow.DIALOG, null).getJSWindow();
		js.js_setTitle("Orders");
		assertEquals("Orders", js.js_getTitle());
		js.js_setResizable(false);
		assertFalse(js.js_isResizable());
		js.js_setStoreBounds(true);
		assertTrue(js.js_getStoreBounds());
		js.js_setCloseOnEscape(false);
		assertFalse(js.js_getCloseOnEscape());
		js.js_setUndecorated(true);
		assertTrue(js.js_isUndecorated());
		js.setOpacity(0.5f);
		assertEquals(0.5f, js.getOpacity());
		js.setTransparent(true);
		assertTrue(js.getTransparent());
		js.js_setLocation(10, 20);
		js.js_setSize(300, 200);
		assertEquals(10, js.js_getX());
		assertEquals(20, js.js_getY());
		assertEquals(300, js.js_getWidth());
		assertEquals(200, js.js_getHeight());
		js.js_resetBounds();
		assertEquals(0, js.js_getWidth());
		js.js_setInitialBounds(1, 2, 3, 4);
		js.js_setCSSClass("big");
		assertEquals("big", ((TestWindow) js.getImpl()).cssClass);
		js.js_toFront();
		js.js_toBack();
		assertEquals(1, ((TestWindow) js.getImpl()).toFront);
		assertEquals(1, ((TestWindow) js.getImpl()).toBack);
		assertTrue(js.toString().startsWith("JSWindow[name:dlg,visible:false,destroyed:false"), js.toString());
	}

	@Test
	void aFormIsShownInTheWindowAndIsItsController() throws ServoyException {
		JSWindow js = windows.createWindow("dlg", JSWindow.DIALOG, null).getJSWindow();
		assertNull(js.getController(), "nothing shown yet");
		js.js_show("orders");
		assertEquals(List.of("orders"), ((TestWindow) js.getImpl()).shown);
		assertTrue(js.js_isVisible());
		assertEquals("orders", js.getController().getName());
		js.js_show(null);
		assertEquals(1, ((TestWindow) js.getImpl()).shown.size(), "nothing to show");
	}

	@Test
	void anAbstractFormIsNotShown() {
		JSWindow js = windows.createWindow("dlg", JSWindow.DIALOG, null).getJSWindow();
		ServoyException e = assertThrows(ServoyException.class, () -> js.js_show("abstract"));
		assertEquals(ServoyException.ABSTRACT_FORM, e.getErrorCode());
	}

	@Test
	void aDestroyedWindowIsForgottenAndCannotShowAForm() {
		RuntimeWindow window = windows.createWindow("dlg", JSWindow.DIALOG, null);
		JSWindow js = window.getJSWindow();
		assertTrue(js.js_destroy());
		assertNull(windows.getWindow("dlg"));
		assertThrows(RuntimeException.class, () -> window.show("orders"));
		assertThrows(RuntimeException.class, () -> window.oldShow("orders", true, false));
	}

	@Test
	void hidingAWindowClosesItsForm() throws ServoyException {
		JSWindow js = windows.createWindow("dlg", JSWindow.DIALOG, null).getJSWindow();
		js.js_show("orders");
		assertTrue(js.js_hide());
		assertTrue(formManager.getHistory(formManager.getMainContainer("dlg")).getLength() == 0,
				"the history of the window is cleared");
	}

	@Test
	void theCurrentWindowIsMadeWhenItIsNotKnownYet() {
		assertNull(windows.getCurrentWindow(), "no current window name: the main window, which this test has not");
		windows.setCurrentWindowName("tab2");
		assertEquals("tab2", windows.getCurrentWindowName());
		RuntimeWindow current = windows.getCurrentWindow();
		assertEquals("tab2", current.getName());
		assertSame(current, windows.getWindow("tab2"));
		assertSame(current, windows.getCurrentWindowWrappedObject());
		assertSame(current, windows.getWindowWrappedObject("tab2"));
		assertNull(windows.getWindowWrappedObject("missing"));
	}
}
