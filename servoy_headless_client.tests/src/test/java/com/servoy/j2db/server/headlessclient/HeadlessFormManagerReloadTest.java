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
package com.servoy.j2db.server.headlessclient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.Timeout.ThreadMode;
import org.mozilla.javascript.Context;

import com.servoy.j2db.FormController;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IMainContainer;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.SolutionScope;

/**
 * Regression test for {@link HeadlessFormManager#reload(FormController[])}: a
 * reloaded form that was the main form of a container must be shown again
 * in that container as a new controller (not stay on the destroyed one).
 * <p>
 * A real {@link FormController} needs a fully started client, so the
 * controllers are Mockito mocks handed out by {@link #leaseFormPanel(String)};
 * the container handling
 * ({@link com.servoy.j2db.FormManager#showFormInMainPanel},
 * {@link DummyMainContainer}) is the real code.
 */
@Timeout(value = 30, threadMode = ThreadMode.SEPARATE_THREAD)
class HeadlessFormManagerReloadTest {
	private IApplication application;
	private TestFormManager formManager;
	private IMainContainer mainContainer;

	/**
	 * HeadlessFormManager that leases mocked controllers instead of creating real
	 * ones.
	 */
	private static class TestFormManager extends HeadlessFormManager {
		final Map<String, FormController> leasable = new HashMap<>();

		TestFormManager(IApplication app, IMainContainer mainp) {
			super(app, mainp);
		}

		@Override
		public synchronized FormController leaseFormPanel(String formName) {
			return leasable.get(formName);
		}
	}

	@BeforeEach
	void setUp() {
		application = mock(IApplication.class, RETURNS_DEEP_STUBS);
		// -1: no security settings for the form, so it is viewable
		when(application.getFlattenedSolution().getFormSecurityAccess(any(Form.class), anyInt()))
				.thenReturn(Integer.valueOf(-1));
		when(application.getSolution()).thenReturn(mock(Solution.class));
		// a real solution scope on a standard Rhino top level scope: FormManager wraps
		// the new controller as 'currentcontroller' in it
		Context cx = Context.enter();
		try {
			when(application.getScriptEngine().getSolutionScope())
					.thenReturn(new SolutionScope(cx.initStandardObjects()));
		} finally {
			Context.exit();
		}
		mainContainer = new DummyMainContainer(application);
		formManager = new TestFormManager(application, mainContainer);
		formManager.addForm(form("f1"), false);
		formManager.addForm(form("tabform"), false);
	}

	private static Form form(String name) {
		Form form = mock(Form.class);
		when(form.getName()).thenReturn(name);
		return form;
	}

	private static FormController controller(String name, boolean visible) {
		FormController fc = mock(FormController.class);
		when(fc.getName()).thenReturn(name);
		when(Boolean.valueOf(fc.isFormVisible())).thenReturn(Boolean.valueOf(visible));
		return fc;
	}

	@Test
	void reloadOfMainFormShowsTheNewControllerInTheMainContainer() {
		FormController oldController = controller("f1", true);
		mainContainer.setController(oldController);
		FormController newController = controller("f1", false);
		formManager.leasable.put("f1", newController);

		formManager.reload(new FormController[] { oldController });

		verify(oldController).destroy();
		assertSame(newController, mainContainer.getController(), "the main container must hold the new controller");
		assertNotSame(oldController, formManager.getCurrentMainShowingFormController());
		assertSame(newController, formManager.getCurrentMainShowingFormController());
		verify(newController).executeOnLoadMethod();
		verify(newController).notifyVisible(eq(true), any(), eq(true));
		assertEquals(1, mainContainer.getHistory().getLength(), "the reloaded form is added to the history again");
	}

	@Test
	void reloadOfDialogMainFormShowsTheNewControllerInTheDialogAndKeepsTheCurrentContainer() {
		FormController mainController = controller("tabform", true);
		mainContainer.setController(mainController);
		IMainContainer dialog = formManager.getOrCreateMainContainer("dlg");
		FormController oldController = controller("f1", true);
		dialog.setController(oldController);
		FormController newController = controller("f1", false);
		formManager.leasable.put("f1", newController);

		formManager.reload(new FormController[] { oldController });

		assertSame(newController, dialog.getController(), "the dialog must hold the new controller");
		verify(newController).notifyVisible(eq(true), any(), eq(true));
		assertSame(mainContainer, formManager.getCurrentContainer(),
				"the current container is restored after the reload");
		assertSame(mainController, formManager.getCurrentMainShowingFormController());
	}

	@Test
	void reloadOfFormVisibleInsideAnotherFormOnlyNotifiesVisible() {
		FormController mainController = controller("f1", true);
		mainContainer.setController(mainController);
		FormController oldTab = controller("tabform", true);
		FormController newTab = controller("tabform", false);
		formManager.leasable.put("tabform", newTab);

		formManager.reload(new FormController[] { oldTab });

		assertSame(mainController, mainContainer.getController(), "the main form is not touched");
		verify(newTab).loadData(any(), any());
		verify(newTab).notifyVisible(eq(true), any(), eq(true));
		verify(newTab, never()).executeOnLoadMethod();
	}

	@Test
	void reloadOfInvisibleFormDoesNotLeaseANewController() {
		FormController oldController = controller("tabform", false);
		FormController newController = controller("tabform", false);
		formManager.leasable.put("tabform", newController);

		formManager.reload(new FormController[] { oldController });

		verify(oldController).destroy();
		verify(newController, never()).notifyVisible(anyBoolean(), any(), anyBoolean());
	}
}
