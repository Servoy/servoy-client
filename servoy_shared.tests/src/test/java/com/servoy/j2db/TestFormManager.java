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

import java.awt.print.PrinterJob;
import java.lang.reflect.Proxy;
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
		return (IMainContainer) Proxy.newProxyInstance(TestFormManager.class.getClassLoader(),
				new Class<?>[] { IMainContainer.class }, (proxy, method, args) -> switch (method.getName()) {
				case "getController" -> controller[0];
				case "setController" -> {
					controller[0] = (IFormController) args[0];
					yield null;
				}
				case "getContainerName" -> name;
				case "getHistory" -> {
					if (history[0] == null)
						history[0] = new IBasicFormManager.History(app, (IBasicMainContainer) proxy);
					yield history[0];
				}
				case "setComponentVisible" -> {
					visible[0] = ((Boolean) args[0]).booleanValue();
					yield null;
				}
				case "isVisible" -> Boolean.valueOf(visible[0]);
				case "hashCode" -> Integer.valueOf(System.identityHashCode(proxy));
				case "equals" -> Boolean.valueOf(proxy == args[0]);
				case "toString" -> "container " + name;
				default -> method.getReturnType() == boolean.class ? Boolean.FALSE : null;
				});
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
	public IFormUIInternal getFormUI(FormController formController) {
		IView view = (IView) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { IView.class },
				(proxy, method, args) -> method.getReturnType() == boolean.class
						? Boolean.valueOf("stopUIEditing".equals(method.getName()))
						: null);
		boolean[] readOnly = new boolean[1];
		return (IFormUIInternal) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { IFormUIInternal.class }, (proxy, method, args) -> switch (method.getName()) {
				case "initView" -> view;
				case "makeElementsScriptObject" -> new ElementScope((org.mozilla.javascript.Scriptable) args[0]);
				case "getController" -> formController;
				case "setReadOnly" -> {
					readOnly[0] = ((Boolean) args[0]).booleanValue();
					yield null;
				}
				case "isReadOnly" -> Boolean.valueOf(readOnly[0]);
				case "showYesNoQuestionDialog", "executePreHideSteps" -> Boolean.TRUE;
				case "getContainerName" -> null;
				case "hashCode" -> Integer.valueOf(System.identityHashCode(proxy));
				case "equals" -> Boolean.valueOf(proxy == args[0]);
				case "toString" -> "ui of " + formController.getName();
				default -> {
					Class<?> type = method.getReturnType();
					if (type == boolean.class)
						yield Boolean.FALSE;
					if (type == int.class)
						yield Integer.valueOf(0);
					yield null;
				}
				});
	}
}
