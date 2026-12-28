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

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.mockito.Answers;
import org.mozilla.javascript.Function;

import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.scripting.JSApplication.FormAndComponent;
import com.servoy.j2db.scripting.JSEvent;

/**
 * A form controller without a user interface for unit tests: the part of
 * {@link BasicFormController} that every client shares (the form scope, the
 * foundset, running the form methods and the record commands) on top of a real
 * script engine, with the user interface parts doing nothing.
 */
public class HeadlessTestFormController extends BasicFormController {
	private int viewType;

	/**
	 * a form ui that is not drawn: every yes/no question is yes (it may hide),
	 * sizes are 0
	 */
	private final IBasicFormUI formUI = mock(IBasicFormUI.class, invocation -> {
		if (invocation.getMethod().getReturnType() == boolean.class)
			return Boolean.TRUE;
		return Answers.RETURNS_DEFAULTS.answer(invocation);
	});

	/**
	 * a view without ui: the form counts as constructed, nothing is shown or edited
	 */
	private final IView view = mock(IView.class);

	/**
	 * a form manager that shows no form and knows no form names, while every form
	 * is enabled; shared by all test controllers
	 */
	public static final IBasicFormManager FORM_MANAGER = formManager();

	/**
	 * Gives the application the shared form manager. The manager is read before the
	 * stubbing starts: its first use creates and stubs it, which must not happen
	 * inside the thenReturn of another stubbing.
	 */
	public static void useFormManager(IApplication application) {
		IBasicFormManager manager = FORM_MANAGER;
		when(application.getFormManager()).thenReturn(manager);
	}

	private static IBasicFormManager formManager() {
		IBasicFormManager manager = mock(IBasicFormManager.class);
		when(manager.isFormEnabled(anyString())).thenReturn(Boolean.TRUE);
		when(manager.getPossibleFormNames()).thenAnswer(invocation -> java.util.Collections.emptyIterator());
		return manager;
	}

	public HeadlessTestFormController(IApplication application, Form form, String namedInstance) {
		super(application, form, namedInstance);
		when(formUI.getController()).thenReturn(this);
	}

	@Override
	protected boolean focusFirstField() {
		return false;
	}

	@Override
	protected boolean focusField(String fieldName, boolean skipReadonly) {
		return false;
	}

	@Override
	public void propagateFindMode(boolean findMode) {
	}

	@Override
	public void setReadOnly(boolean b) {
	}

	@Override
	public void setComponentEnabled(boolean b) {
	}

	@Override
	public boolean recreateUI() {
		return false;
	}

	@Override
	public boolean getDesignMode() {
		return false;
	}

	@Override
	public void setDesignMode(DesignModeCallbacks callback) {
	}

	@Override
	public void setTabSequence(Object[] arrayOfElements) {
	}

	@Override
	public String[] getTabSequence() {
		return new String[0];
	}

	@Override
	public int getPartYOffset(int partType) {
		return 0;
	}

	@Override
	public void setView(int v) {
		viewType = v;
	}

	@Override
	public int getView() {
		return viewType;
	}

	@Override
	public IBasicFormManager getBasicFormManager() {
		return FORM_MANAGER;
	}

	@Override
	protected void refreshAllPartRenderers(com.servoy.j2db.dataprocessing.IRecordInternal[] records) {
	}

	@Override
	protected FormAndComponent getJSApplicationNames(Object source, Function function,
			boolean useFormAsEventSourceEventually) {
		return new FormAndComponent(source, getName());
	}

	@Override
	protected JSEvent getJSEvent(Object src, String eventName) {
		JSEvent event = new JSEvent();
		event.setType(eventName);
		event.setFormName(getName());
		event.setSource(src);
		return event;
	}

	@Override
	public void showNavigator(List<Runnable> invokeLaterRunnables) {
	}

	@Override
	protected IView getViewComponent() {
		return view;
	}

	@Override
	public boolean stopUIEditing(boolean looseFocus) {
		return true;
	}

	@Override
	public void refreshView() {
	}

	@Override
	public IBasicFormUI getFormUI() {
		return formUI;
	}
}
