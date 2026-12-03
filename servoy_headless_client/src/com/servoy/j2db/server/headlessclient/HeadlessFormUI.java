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

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Point;
import java.awt.print.PrinterJob;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

import javax.swing.border.Border;

import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.ControllerUndoManager;
import com.servoy.j2db.DesignModeCallbacks;
import com.servoy.j2db.FormController;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IFormUIInternal;
import com.servoy.j2db.IView;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.IDataSet;
import com.servoy.j2db.dataprocessing.JSDataSet;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.scripting.ElementScope;

/**
 * The (fake) form UI of the headless clients. There is no UI at all, this only keeps the few things that {@link FormController}, BasicFormController and
 * the {@link HeadlessFormManager} really need: the state flags (readonly/enabled/visible) and the sizes of the form model.
 * Everything else is a no-op, the reason is documented per method.
 *
 * @author jcompagner
 */
public class HeadlessFormUI implements IFormUIInternal<Object>
{
	private final FormController formController;
	private boolean readOnly;
	private boolean enabled = true;
	private boolean visible;
	private String name;
	private Color background;
	private Color foreground;
	private Font font;
	private Border border;
	private boolean opaque;
	private String toolTip;
	private Point location = new Point(0, 0);
	private Dimension size = new Dimension(0, 0);

	public HeadlessFormUI(FormController formController)
	{
		this.formController = formController;
	}

	@Override
	public FormController getController()
	{
		return formController;
	}

	/**
	 * The view is the only thing FormController really needs from the UI: it must be non null (executeFunction ignores everything while it is null).
	 */
	@Override
	public IView initView(IApplication app, FormController fp, int viewType)
	{
		return new HeadlessView();
	}

	/**
	 * Decision: the 'elements' scope of a headless form is empty, there are no UI elements.
	 */
	@Override
	public ElementScope makeElementsScriptObject(Scriptable fs)
	{
		ElementScope es = new ElementScope(fs);
		es.setLocked(true);
		return es;
	}

	/** No undo in headless, was null in the WebForm also. */
	@Override
	public ControllerUndoManager getUndoManager()
	{
		return null;
	}

	/** Nothing to clean up, there are no UI resources. */
	@Override
	public void destroy()
	{
	}

	/**
	 * Only a flag. FormController uses it to sync the form manager's readonly state with the ui after a recreate (setView).
	 */
	@Override
	public void setReadOnly(boolean b)
	{
		readOnly = b;
	}

	@Override
	public boolean isReadOnly()
	{
		return readOnly;
	}

	/** Called by nobody in headless (only the smart client needed it); no-op like in WebForm. */
	@Override
	public void updateFormUI()
	{
	}

	/** Headless clients do not show dialogs. */
	@Override
	public void showSortDialog(IApplication application, String options)
	{
	}

	/** Printing is not supported by headless clients (see SVY-19321, print was already disabled for WebForm). */
	@Override
	public void print(boolean showDialogs, boolean printCurrentRecordOnly, boolean showPrinterSelectDialog, PrinterJob printerJob)
	{
	}

	@Override
	public void printPreview(boolean showDialogs, boolean printCurrentRecordOnly, int zoomfactor, PrinterJob printerJob)
	{
	}

	@Override
	public String printXML(boolean printCurrentRecordOnly)
	{
		return null;
	}

	/**
	 * Used by controller.isFormInWindow / application.isFormInWindow(form). There are no real windows in headless: false.
	 */
	@Override
	public boolean isFormInWindow()
	{
		return false;
	}

	/**
	 * Used by controller.getContainerName(). No real windows/containers in headless, same as the old WebForm without a MainPage: null.
	 */
	@Override
	public String getContainerName()
	{
		return null;
	}

	/** Never used (was marked NOT USED in WebForm); false = 'user did not confirm'. */
	@Override
	public boolean showYesNoQuestionDialog(IApplication application, String dlgMessage, String string)
	{
		return false;
	}

	@Override
	public void focusField(Object field)
	{
		// no focus in headless
	}

	/**
	 * controller.getFormContext(): without containers/tabpanels the context is just the form itself in the main window (one row).
	 */
	@Override
	public JSDataSet getFormContext()
	{
		IDataSet set = new BufferedDataSet(
			new String[] { "containername", "formname", "tabpanel/splitpane/accordion/beanname", "tabname", "tabindex", "tabindex1based" }, //$NON-NLS-1$//$NON-NLS-2$//$NON-NLS-3$//$NON-NLS-4$//$NON-NLS-5$//$NON-NLS-6$
			new ArrayList<Object[]>());
		set.addRow(new Object[] { getContainerName(), formController.getName(), null, null, null, null });
		return new JSDataSet(formController.getApplication(), set);
	}

	/** No design mode in headless. */
	@Override
	public void setDesignMode(DesignModeCallbacks callback)
	{
	}

	@Override
	public boolean isDesignMode()
	{
		return false;
	}

	@Override
	public void uiRecreated()
	{
	}

	/**
	 * controller.getFormWidth(): there is no rendered width, use the width of the form model (design width).
	 */
	@Override
	public int getFormWidth()
	{
		return formController.getForm().getWidth();
	}

	/**
	 * controller.getPartHeight(type): there are no rendered parts, use the design height of the part from the form model, 0 if the part does not exist.
	 */
	@Override
	public int getPartHeight(int partType)
	{
		Form form = formController.getForm();
		Iterator<Part> parts = form.getParts();
		while (parts.hasNext())
		{
			Part part = parts.next();
			if (part.getPartType() == partType)
			{
				return Math.max(0, part.getHeight() - form.getPartStartYPos(part.getUUID().toString()));
			}
		}
		return 0;
	}

	/** Only needed for UI editors that must be committed (smart client). */
	@Override
	public void prepareForSave(boolean looseFocus)
	{
	}

	/** Only needed for the web client to take locks on the UI. */
	@Override
	public void touch()
	{
	}

	@Override
	public void changeFocusIfInvalid(List<Runnable> invokeLaterRunnables)
	{
	}

	// IFocusCycleRoot: no tab sequence UI
	@Override
	public void setTabSeqComponents(List<Object> tabSequence)
	{
	}

	@Override
	public List<Object> getTabSeqComponents()
	{
		return Collections.emptyList();
	}

	@Override
	public Object getFirstFocusableField()
	{
		return null;
	}

	@Override
	public Object getLastFocusableField()
	{
		return null;
	}

	@Override
	public boolean isTraversalPolicyEnabled()
	{
		return false;
	}

	// IComponent: plain state holders, FormManager/FormController set them (visible/enabled/background/border)
	@Override
	public void setComponentEnabled(boolean enabled)
	{
		this.enabled = enabled;
	}

	@Override
	public boolean isEnabled()
	{
		return enabled;
	}

	@Override
	public void setComponentVisible(boolean visible)
	{
		this.visible = visible;
	}

	@Override
	public boolean isVisible()
	{
		return visible;
	}

	@Override
	public void setLocation(Point location)
	{
		this.location = location;
	}

	@Override
	public Point getLocation()
	{
		return location;
	}

	@Override
	public void setSize(Dimension size)
	{
		this.size = size;
	}

	@Override
	public Dimension getSize()
	{
		return size;
	}

	@Override
	public void setForeground(Color foreground)
	{
		this.foreground = foreground;
	}

	@Override
	public Color getForeground()
	{
		return foreground;
	}

	@Override
	public void setBackground(Color background)
	{
		this.background = background;
	}

	@Override
	public Color getBackground()
	{
		return background;
	}

	@Override
	public void setFont(Font font)
	{
		this.font = font;
	}

	@Override
	public Font getFont()
	{
		return font;
	}

	@Override
	public void setBorder(Border border)
	{
		this.border = border;
	}

	@Override
	public Border getBorder()
	{
		return border;
	}

	@Override
	public void setName(String name)
	{
		this.name = name;
	}

	@Override
	public String getName()
	{
		return name;
	}

	@Override
	public void setOpaque(boolean opaque)
	{
		this.opaque = opaque;
	}

	@Override
	public boolean isOpaque()
	{
		return opaque;
	}

	@Override
	public void setCursor(Cursor cursor)
	{
	}

	@Override
	public void setToolTipText(String tooltip)
	{
		this.toolTip = tooltip;
	}

	@Override
	public String getToolTipText()
	{
		return toolTip;
	}

	@Override
	public String getId()
	{
		return null;
	}

	@Override
	public String toString()
	{
		return "HeadlessFormUI[" + formController.getName() + "]"; //$NON-NLS-1$ //$NON-NLS-2$
	}
}
