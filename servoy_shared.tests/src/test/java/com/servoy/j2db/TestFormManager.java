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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.print.PrinterJob;
import java.util.ArrayList;
import java.util.List;

import com.servoy.j2db.dataprocessing.IFoundSetInternal;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.scripting.ElementScope;

/**
 * A {@link FormManager} without user interface for unit tests: the real form
 * manager of the clients, with {@link FormController}s whose form ui and view
 * are proxies that draw nothing, and main containers that only keep their
 * controller.
 */
@SuppressWarnings("nls")
public class TestFormManager extends FormManager {
	public final List<String> calls = new ArrayList<>();

	public TestFormManager(IApplication app) {
		super(app, mainContainer(app, "main"));
	}

	/**
	 * a main container that only keeps the controller that it shows, and its
	 * history
	 */
	public static IMainContainer mainContainer(IApplication app, String name) {
		IFormController[] controller = new IFormController[1];
		boolean[] visible = new boolean[1];
		IBasicFormManager.History[] history = new IBasicFormManager.History[1];
		IMainContainer container = mock(IMainContainer.class);
		when(container.getController()).thenAnswer(invocation -> controller[0]);
		doAnswer(invocation -> {
			controller[0] = invocation.getArgument(0);
			return null;
		}).when(container).setController(any());
		doAnswer(invocation -> {
			controller[0] = invocation.getArgument(0);
			return null;
		}).when(container).setController(any(), any());
		when(container.getContainerName()).thenReturn(name);
		when(container.getHistory()).thenAnswer(invocation -> {
			if (history[0] == null)
				history[0] = new IBasicFormManager.History(app, container);
			return history[0];
		});
		doAnswer(invocation -> {
			visible[0] = invocation.<Boolean> getArgument(0).booleanValue();
			return null;
		}).when(container).setComponentVisible(anyBoolean());
		when(container.isVisible()).thenAnswer(invocation -> Boolean.valueOf(visible[0]));
		when(container.toString()).thenReturn("container " + name);
		return container;
	}

	@Override
	protected void selectFormMenuItem(Form form) {
	}

	@Override
	public void fillScriptMenu() {
	}

	@Override
	protected void enableCmds(boolean enable) {
	}

	@Override
	public IMainContainer getOrCreateMainContainer(String name) {
		IMainContainer container = containers.get(name);
		if (container == null) {
			container = mainContainer(application, name);
			containers.put(name, container);
		}
		return container;
	}

	@Override
	protected boolean checkAndUpdateFormUser(FormController fp, Object parentContainer) {
		return true;
	}

	@Override
	protected void removeFormUser(BasicFormController fp) {
	}

	@Override
	public void showPreview(FormController afp, IFoundSetInternal foundset, int zoomFactor, PrinterJob printJob) {
		calls.add("preview " + afp.getName());
	}

	@Override
	protected FormController removePreview() {
		return null;
	}

	@Override
	protected boolean isShowingPrintPreview() {
		return false;
	}

	@Override
	public void synchViewMenu(int viewType) {
		calls.add("view " + viewType);
	}

	@Override
	protected int getMaxFormsLoaded() {
		return 128;
	}

	@Override
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public IFormUIInternal getFormUI(FormController formController) {
		IView view = mock(IView.class);
		when(Boolean.valueOf(view.stopUIEditing(anyBoolean()))).thenReturn(Boolean.TRUE);
		boolean[] readOnly = new boolean[1];
		IFormUIInternal ui = mock(IFormUIInternal.class);
		when(ui.initView(any(), any(), anyInt())).thenReturn(view);
		when(ui.makeElementsScriptObject(any())).thenAnswer(invocation -> new ElementScope(invocation.getArgument(0)));
		when(ui.getController()).thenReturn(formController);
		doAnswer(invocation -> {
			readOnly[0] = invocation.<Boolean> getArgument(0).booleanValue();
			return null;
		}).when(ui).setReadOnly(anyBoolean());
		when(ui.isReadOnly()).thenAnswer(invocation -> Boolean.valueOf(readOnly[0]));
		when(ui.showYesNoQuestionDialog(any(), any(), any())).thenReturn(Boolean.TRUE);
		when(ui.executePreHideSteps()).thenReturn(Boolean.TRUE);
		when(ui.toString()).thenReturn("ui of " + formController.getName());
		return ui;
	}
}
