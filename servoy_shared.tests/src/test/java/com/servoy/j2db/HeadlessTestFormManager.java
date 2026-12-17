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

import java.awt.Rectangle;
import java.beans.PropertyChangeEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.servoy.j2db.persistence.Form;

/**
 * A form manager without a user interface for unit tests: the part of
 * {@link BasicFormManager} that every client shares (the possible forms, form
 * instances, read only and enabled flags, the lease history and destroying form
 * controllers) on top of {@link HeadlessTestFormController}s that it makes when
 * a form is leased; showing a form only makes it the current one.
 */
public class HeadlessTestFormManager extends BasicFormManager {
	private final Map<String, IFormController> controllers = new ConcurrentHashMap<>();
	private IFormController current;
	private int maxFormsLoaded = 128;

	public HeadlessTestFormManager(IApplication application) {
		super(application);
	}

	/**
	 * the number of loaded forms after which the least used one that can be
	 * destroyed is destroyed
	 */
	public void setMaxFormsLoaded(int max) {
		maxFormsLoaded = max;
	}

	@Override
	protected int getMaxFormsLoaded() {
		return maxFormsLoaded;
	}

	@Override
	public IFormController leaseFormPanel(String name) {
		IFormController controller = controllers.get(name);
		if (controller == null) {
			Form form = getPossibleForm(name);
			if (form == null)
				return null;
			HeadlessTestFormController created = new HeadlessTestFormController(application,
					application.getFlattenedSolution().getFlattenedForm(form), name);
			created.init();
			controllers.put(name, created);
			updateLeaseHistory(created);
			controller = created;
		}
		return controller;
	}

	@Override
	public IFormController getCachedFormController(String formName) {
		return controllers.get(formName);
	}

	@Override
	public List<IFormController> getCachedFormControllers() {
		return new ArrayList<>(controllers.values());
	}

	@Override
	public List<IFormController> getCachedFormControllers(Form form) {
		List<IFormController> list = new ArrayList<>();
		for (IFormController controller : controllers.values()) {
			if (controller.getForm().getName().equals(form.getName()))
				list.add(controller);
		}
		return list;
	}

	@Override
	public void removeFormController(BasicFormController fp) {
		controllers.remove(fp.getName());
		removeFromLeaseHistory(fp);
	}

	@Override
	public IFormController showFormInCurrentContainer(String name) {
		current = leaseFormPanel(name);
		return current;
	}

	@Override
	public IFormController showFormInMainPanel(String name) {
		return showFormInCurrentContainer(name);
	}

	@Override
	public IFormController showFormInContainer(String formName, IBasicMainContainer container, String title,
			boolean closeAll, String dialogName) {
		return showFormInCurrentContainer(formName);
	}

	@Override
	public void showFormInDialog(String name, Rectangle rect, String title, boolean resizeble, boolean showTextToolbar,
			boolean b, boolean modal, String window) {
		showFormInCurrentContainer(name);
	}

	@Override
	public void showFormInFrame(String name, Rectangle rect, String title, boolean resizeble, boolean showTextToolbar,
			String window) {
		showFormInCurrentContainer(name);
	}

	@Override
	public IFormController getCurrentMainShowingFormController() {
		return current;
	}

	@Override
	public IForm getCurrentForm() {
		return current;
	}

	@Override
	public IForm getForm(String name) {
		return leaseFormPanel(name);
	}

	@Override
	public IBasicMainContainer getCurrentContainer() {
		return null;
	}

	@Override
	public IBasicMainContainer getMainContainer(String windowName) {
		return null;
	}

	@Override
	public boolean isCurrentTheMainContainer() {
		return true;
	}

	@Override
	public History getHistory(IBasicMainContainer mContainer) {
		return null;
	}

	@Override
	public void clearLoginForm() {
	}

	@Override
	public void init() {
	}

	@Override
	public void flushCachedItems() {
		controllers.clear();
		clearLeaseHistory();
	}

	@Override
	public void propertyChange(PropertyChangeEvent evt) {
	}
}
