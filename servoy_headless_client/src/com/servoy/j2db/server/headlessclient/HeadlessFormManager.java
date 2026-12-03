/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2010 Servoy BV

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

import java.awt.Rectangle;
import java.awt.print.PrinterJob;
import java.util.ArrayList;
import java.util.List;

import com.servoy.j2db.BasicFormController;
import com.servoy.j2db.FormController;
import com.servoy.j2db.FormManager;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IFormUIInternal;
import com.servoy.j2db.IMainContainer;
import com.servoy.j2db.dataprocessing.IFoundSetInternal;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.util.Debug;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.Settings;
import com.servoy.j2db.util.Utils;

/**
 * A {@link FormManager} implementation for the headless clients (SessionClient/HeadlessClient). It has no UI: the forms get a {@link HeadlessFormUI}
 * and all main containers are {@link DummyMainContainer}s.
 *
 * @author jcompagner
 */
public class HeadlessFormManager extends FormManager
{
	private final int maxForms;

	@SuppressWarnings("nls")
	public HeadlessFormManager(IApplication app, IMainContainer mainp)
	{
		super(app, mainp);
		int max = Utils.getAsInteger(Settings.getInstance().getProperty("servoy.max.webforms.loaded", "128"), false);
		maxForms = max == 0 ? 128 : max;
	}

	@Override
	protected int getMaxFormsLoaded()
	{
		return maxForms;
	}

	@Override
	public IFormUIInternal getFormUI(FormController formController)
	{
		return new HeadlessFormUI(formController);
	}

	protected void addIPersistListenerHook()
	{
	}

	@Override
	protected boolean checkAndUpdateFormUser(FormController fp, Object parentContainer)
	{
		// there is no UI to add the form to
		return true;
	}

	@Override
	protected void enableCmds(boolean enable)
	{
	}

	@Override
	public void fillScriptMenu()
	{
	}

	public void synchViewMenu(int viewType)
	{
	}

	protected void removeIPersistListenerHook()
	{
	}

	@Override
	protected void selectFormMenuItem(Form form)
	{
	}

	@Override
	protected boolean isShowingPrintPreview()
	{
		// printing is not supported in headless clients
		return false;
	}

	@Override
	protected FormController removePreview()
	{
		return null;
	}

	@Override
	public void showPreview(FormController afp, IFoundSetInternal foundset, int zoomFactor, PrinterJob printJob)
	{
		// printing is not supported in headless clients
	}

	@Override
	protected void removeFormUser(BasicFormController fp)
	{
	}

	/**
	 * Destroys the given form controllers and shows/creates them again (with the same foundset) if they were visible. Used by the developer when form
	 * definitions have changed.
	 */
	public void reload(FormController[] fcontrollers)
	{
		IMainContainer originalCurrentContainer = getCurrentContainer();
		boolean containerSwitched = false;
		for (FormController fp : fcontrollers)
		{
			if (fp == null) continue;
			String formName = fp.getName();
			boolean formVisible = fp.isFormVisible();
			IFoundSetInternal foundset = fp.getFormModel();

			// the main containers (main window, dialogs, windows) that have this form as their main form; they must show the new controller
			List<IMainContainer> showingContainers = new ArrayList<IMainContainer>();
			for (IMainContainer container : containers.values())
			{
				if (container != null && container.getController() == fp) showingContainers.add(container);
			}

			boolean refresh = false;
			// datasource has changed, but foundset has not
			if (foundset != null && !Utils.equalObjects(foundset.getDataSource(), fp.getDataSource()))
			{
				try
				{
					foundset = getApplication().getFoundSetManager().getSharedFoundSet(fp.getDataSource());
					foundset.loadAllRecords();
					refresh = true;
				}
				catch (ServoyException e)
				{
					Debug.error("Failed to reload foundset.", e); //$NON-NLS-1$
				}
			}

			fp.destroy();

			if (showingContainers.size() > 0)
			{
				for (IMainContainer container : showingContainers)
				{
					// same order as the old WebFormManager: after the destroy clear the controller of the container, otherwise showFormInMainPanel
					// sees the (destroyed) controller with the same name and only leases the form without setting it on the container and showing it
					container.setController(null);
					String dialogName = container == getMainContainer(null) ? null : container.getContainerName();
					showFormInMainPanel(formName, container, null, true, dialogName);
					if (container != originalCurrentContainer) containerSwitched = true;
				}
			}
			else if (formVisible)
			{
				// visible inside another form (tab panel and such)
				FormController fc = leaseFormPanel(formName);
				if (fc != null) // form was deleted in developer?
				{
					fc.loadData(foundset, null);
					if (refresh) fc.recreateUI();
					List<Runnable> runnables = new ArrayList<Runnable>();
					fc.notifyVisible(true, runnables, true);
					Utils.invokeLater(getApplication(), runnables);
				}
			}
		}
		// showing a reloaded form in a dialog/window makes that the current container; restore the one that was current before the reload
		if (containerSwitched && originalCurrentContainer != null && getCurrentContainer() != originalCurrentContainer)
		{
			setCurrentContainer(originalCurrentContainer, originalCurrentContainer.getContainerName());
		}
	}

	public void reload()
	{
		FormController[] array = createdFormControllers.values().toArray(new FormController[0]);
		createdFormControllers.clear();
		clearLeaseHistory();

		reload(array);
	}

	@Override
	public void showFormInDialog(String formName, Rectangle bounds, String title, boolean resizeble, boolean showTextToolbar, boolean closeAll, boolean modal,
		String windowName)
	{
		// non-modal dialogs were separate browser windows in the old web client; keep that behavior (as frame)
		if (modal)
		{
			super.showFormInDialog(formName, bounds, title, resizeble, showTextToolbar, closeAll, modal, windowName);
		}
		else
		{
			super.showFormInFrame(formName, bounds, title, resizeble, showTextToolbar, windowName);
		}
	}

	/**
	 * @see com.servoy.j2db.FormManager#getOrCreateMainContainer(java.lang.String)
	 */
	@Override
	public IMainContainer getOrCreateMainContainer(String nm)
	{
		String name = nm;
		if (name != null && name.trim().length() == 0)
		{
			name = "blank_name"; //$NON-NLS-1$
		}
		IMainContainer container = getMainContainer(name);
		if (container == null)
		{
			container = new DummyMainContainer(getApplication(), name);
			containers.put(name, container);
		}
		return container;
	}
}
