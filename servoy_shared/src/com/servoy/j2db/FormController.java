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
package com.servoy.j2db;

import java.awt.Component;
import java.awt.Container;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.Window;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.JavaMembers;
import org.mozilla.javascript.NativeJavaObject;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;

import com.servoy.base.persistence.constants.IFormConstants;
import com.servoy.base.util.ITagResolver;
import com.servoy.j2db.cmd.ICmdManagerInternal;
import com.servoy.j2db.component.ComponentFactory;
import com.servoy.j2db.dataprocessing.IFoundSet;
import com.servoy.j2db.dataprocessing.IRecordInternal;
import com.servoy.j2db.dataprocessing.ISaveConstants;
import com.servoy.j2db.dataprocessing.PrototypeState;
import com.servoy.j2db.dataprocessing.TagResolver;
import com.servoy.j2db.persistence.FlattenedForm;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IScriptProvider;
import com.servoy.j2db.persistence.ISupportScriptProviders;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.RepositoryHelper;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.ScriptVariable;
import com.servoy.j2db.persistence.StaticContentSpecLoader;
import com.servoy.j2db.scripting.ElementScope;
import com.servoy.j2db.scripting.IScriptSupport;
import com.servoy.j2db.scripting.IScriptable;
import com.servoy.j2db.scripting.IScriptableProvider;
import com.servoy.j2db.scripting.JSApplication.FormAndComponent;
import com.servoy.j2db.scripting.JSEvent;
import com.servoy.j2db.scripting.ScriptObjectRegistry;
import com.servoy.j2db.ui.IComponent;
import com.servoy.j2db.util.Debug;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.UUID;
import com.servoy.j2db.util.Utils;

/**
 * Representation of a form
 *
 * @author jblok, jcompagner
 */
public class FormController extends BasicFormController
{
	/**
	 * @author Ovidiu
	 *  this class is an implementations of ISupportSCriptProviders Which always resolves methods and variables based on the Runtime cached FlattenedForm
	 */
	public static class RuntimeSupportScriptProviders implements ISupportScriptProviders
	{
		private IApplication application = null;
		private Form form = null;

		public RuntimeSupportScriptProviders(IApplication application, Form form)
		{
			this.application = application;
			this.form = form;
		}

		public Iterator<ScriptVariable> getScriptVariables(boolean b)
		{
			return form.getScriptVariables(b);
		}

		public Iterator< ? extends IScriptProvider> getScriptMethods(boolean sort)
		{
			return form.getScriptMethods(sort);
		}

		public ScriptMethod getScriptMethod(UUID uuid)
		{
			return form.getScriptMethod(uuid);
		}

		/**
		 * When a JSform changed it first creates a copy before changing . It then uses that copy throughout it's life for any new modifications
		 * This method is used for updating the scriptLookup with the correct copy .
		 * For example calling getScriptVariables will return the correct variable list.
		 */
		public void updateProviderwithCopy(Form originalForm, Form copyForm)
		{
			if (this.form.getName().equals(originalForm.getName()))
			{
				if (this.form instanceof FlattenedForm)
				{
					this.form = application.getFlattenedSolution().getFlattenedForm(copyForm, false);
				}
				else
				{
					this.form = copyForm;
				}
			}
			else if (this.form instanceof FlattenedForm)
			{
				this.form = application.getFlattenedSolution().getFlattenedForm(this.form, false);
			}
		}


		/*
		 * (non-Javadoc)
		 *
		 * @see java.lang.Object#toString()
		 */
		@Override
		public String toString()
		{
			return "RSSP[" + form.getName() + "]";
		}

	}


	/*
	 * _____________________________________________________________ Declaration of attributes
	 */

	//see IFormConstants for more
	public static final int TABLE_VIEW = IFormConstants.VIEW_TYPE_TABLE;
	public static final int LOCKED_TABLE_VIEW = IFormConstants.VIEW_TYPE_TABLE_LOCKED;
	public static final int LOCKED_LIST_VIEW = IFormConstants.VIEW_TYPE_LIST_LOCKED;

	public static final int FORM_EDITOR = Part.BODY;
	public static final int FORM_RENDERER = 0;

	private int currentViewType = -1;
	private IView view; //shows data (trough renderer(s))

	/**
	 * Some JavaScript related instances
	 */
	private FormManager fm;
	private final IFormUIInternal containerImpl;

	private DesignModeCallbacks designMode;

	public FormController(IApplication app, Form form, String namedInstance)
	{
		super(app, form, namedInstance);
		fm = (FormManager)application.getFormManager();
		scriptExecuter = new ScriptExecuter(this);
		containerImpl = fm.getFormUI(this);
		app.getFlattenedSolution().registerLiveForm(form, namedInstance);
	}

	/*
	 * (non-Javadoc)
	 *
	 * @see com.servoy.j2db.BasicFormController#getBasicFormManager()
	 */
	@Override
	public IBasicFormManager getBasicFormManager()
	{
		return fm;
	}

	/**
	 * @return
	 */
	@Override
	public boolean getDesignMode()
	{
		return designMode != null;
	}

	private int previousType = -1;

	/**
	 * @param mode
	 * @param controllerForm
	 */
	@Override
	public void setDesignMode(DesignModeCallbacks callback)
	{
		this.designMode = callback;
		if (callback != null)
		{
			application.getFlattenedSolution().setInDesign(form);
			if (currentViewType == LOCKED_TABLE_VIEW || currentViewType == LIST_VIEW || currentViewType == LOCKED_LIST_VIEW)
			{
				previousType = currentViewType;
				currentViewType = RECORD_VIEW;
				recreateUI();
			}
			else
			{
				getFormUI().setDesignMode(callback);
			}
		}
		else
		{
			application.getFlattenedSolution().setInDesign(null);
			if (previousType != -1)
			{
				currentViewType = previousType;
				recreateUI();
				previousType = -1;
			}
			else
			{
				getFormUI().setDesignMode(callback);
			}
		}
	}

	@Override
	public void init()
	{
		try
		{
			super.init();
		}
		catch (Exception ex)
		{
			application.reportError(application.getI18NMessage("servoy.formPanel.error.setupForm") + ": " + getName(), ex); //$NON-NLS-1$ //$NON-NLS-2$
		}
	}

	@Override
	public boolean recreateUI()
	{
		// should return false if executing from the form's execute function but
		// can happen if it is a none component thing
		// so no onfocus/ondatachange/onaction
		// of a component on the form but
		// onshow/onload that should be allowed
		//if (isFormExecutingFunction()) return false;

		getFormUI().touch();
		Rectangle scrollPosition = null;
		if (view != null) scrollPosition = view.getVisibleRect();
		getFormUI().setDesignMode(null);
		Form f = application.getFlattenedSolution().getForm(form.getName());
		form = application.getFlattenedSolution().getFlattenedForm(f, false); // don't use case, make sure it updates the cache
		int v = currentViewType;
		currentViewType = -1;
		setView(v);
		if (isFormVisible)
		{
			// first push the latest data in the regenerated ui.
			valueChanged(null);
		}
		if (designMode != null)
		{
			application.invokeLater(new Runnable()
			{
				public void run()
				{
					getFormUI().setDesignMode(designMode);
				}
			});
		}
		getFormUI().uiRecreated();
		// make sure this form is seen as new.
		application.getFlattenedSolution().deregisterLiveForm(form, namedInstance);
		application.getFlattenedSolution().registerLiveForm(form, namedInstance);
		if (view != null && scrollPosition != null) view.setVisibleRect(scrollPosition);
		return true;
	}


	public ITagResolver getTagResolver()
	{
		IRecordInternal state = null;
		if (formModel != null)
		{
			int index = formModel.getSelectedIndex();
			if (index != -1)
			{
				state = formModel.getRecord(index);
			}
			if (state == null)
			{
				state = formModel.getPrototypeState();
			}
		}
		else
		{
			state = new PrototypeState(null);
		}
		return TagResolver.createResolver(state);
	}

	/*
	 * _____________________________________________________________ The methods below belong to interface IDataManipulator
	 */
	@Override
	public ControllerUndoManager getUndoManager()
	{
		return containerImpl.getUndoManager();
	}

	@Override
	public void destroy()
	{
		try
		{
			if (this.designMode != null)
			{
				setDesignMode(null);
			}
			containerImpl.destroy();

			if (fm != null) fm.removeFormController(this);
			fm = null;

			unload();

			if (view != null) //it may not yet exist
			{
				try
				{
					view.destroy();
					view = null;
				}
				catch (Exception e)
				{
					Debug.error(e);
				}
			}

			if (scriptExecuter != null)
			{
				scriptExecuter.destroy();
			}
			scriptExecuter = null;
			super.destroy();
		}
		catch (Exception e)
		{
			Debug.error("Destroy error", e); //$NON-NLS-1$
		}
		finally
		{
			application.getFlattenedSolution().deregisterLiveForm(form, namedInstance);
		}
	}

	@Override
	protected boolean focusFirstField()
	{
		return focusField(null, true);
	}

	@Override
	protected boolean focusField(String fieldName, final boolean skipReadonly)
	{
		// no UI in a headless client, so no field that can get the focus
		return false;
	}

	/*
	 * @see com.servoy.j2db.IForm#refreshView()
	 */
	public void refreshView()
	{
		if (formModel != null)
		{
			int selected[] = null;
			if (getView() == RECORD_VIEW || getView() == LOCKED_RECORD_VIEW)
			{
				int selIdx = formModel.getSelectedIndex();
				if (selIdx != -1) selected = new int[] { selIdx };
			}
			else
			{
				selected = formModel.getSelectedIndexes();
			}
			if (selected != null && selected.length > 0)
			{
				IRecordInternal[] row = new IRecordInternal[selected.length];
				for (int i = 0; i < selected.length; i++)
					row[i] = formModel.getRecord(selected[i]);
				refreshAllPartRenderers(row);
			}
			else
			{
				refreshAllPartRenderers(null);
			}
			if (view != null && view.isDisplayingMoreThanOneRecord())
			{
				formModel.fireFoundSetChanged();
			}
		}
	}

	@Override
	protected void refreshAllPartRenderers(IRecordInternal[] records)
	{
		if (!isFormVisible || application.isShutDown()) return;
		// don't do anything yet when there are records but the selection is invalid
		if (formModel.getSize() > 0 && (formModel.getSelectedIndex() < 0 || formModel.getSelectedIndex() >= formModel.getSize())) return;

		// let the ui know that it will be touched, so that locks can be taken if needed.
		getFormUI().touch();
		boolean executeOnRecordSelect = false;
		IRecordInternal[] state = records;
		if (state == null)
		{
			if (formModel != null)
			{
				state = new IRecordInternal[] { formModel.getPrototypeState() };
			}
			else
			{
				state = new IRecordInternal[] { new PrototypeState(null) };
			}
		}
		if (hasBodyPart() && !(records == null && formModel != null && formModel.getRawSize() > 0) && isStateChanged(state))
		{
			lastState = state;
			executeOnRecordSelect = true;
		}

		if (executeOnRecordSelect)
		{
			executeOnRecordSelect();
		}
	}

	/**
	 * The form has a body part: only then the record selection is of interest (onRecordSelection).
	 * This also holds for a LOCKED_TABLE_VIEW form: the old web client had no body renderer for it (the table view was the body) and so did
	 * not fire onRecordSelection here, now it fires just like in the NG client, where any form with a body part gets onRecordSelection.
	 */
	private boolean hasBodyPart()
	{
		Iterator<Part> parts = form.getParts();
		while (parts.hasNext())
		{
			if (parts.next().getPartType() == Part.BODY) return true;
		}
		return false;
	}

	/*
	 * (non-Javadoc)
	 *
	 * @see javax.swing.JComponent#requestFocus()
	 */
	public void requestFocus()
	{
		if (view != null)
		{
			view.requestFocus();
		}
	}

	@Override
	public boolean stopUIEditing(boolean looseFocus)
	{
		if (view != null && !view.stopUIEditing(looseFocus)) return false; //controller stops editor

		if (looseFocus && form.getOnRecordEditStopMethodID() != null)
		{
			//allow beans to store there data via method
			IRecordInternal[] records = getApplication().getFoundSetManager().getEditRecordList().getUnmarkedEditedRecords(formModel, this);
			for (IRecordInternal element : records)
			{
				boolean b = executeOnRecordEditStop(element);
				if (!b) return false;
			}
		}
		return true;
	}


	/*
	/*
	 * _____________________________________________________________ The methods below belong to this class
	 */

	@Override
	public void propagateFindMode(boolean findMode)
	{
		if (!findMode)
		{
			application.getFoundSetManager().getEditRecordList().prepareForSave(true);
		}
		if (isReadOnly())
		{
			if (view != null)
			{
				view.setEditable(findMode);
			}
		}
	}

	@Override
	public int getView()
	{
		return currentViewType;
	}

	@Override
	public IView getViewComponent()
	{
		return view;
	}

	//set the view (record,list,table)
	@Override
	public void setView(int v)
	{
		int viewType = v;
		if (viewType == -1)
		{
			viewType = getForm().getView();
		}

		if (viewType == currentViewType)
		{
			return;//no change
		}

		if (currentViewType == LOCKED_TABLE_VIEW || currentViewType == LOCKED_LIST_VIEW || currentViewType == LOCKED_RECORD_VIEW)
		{
			return; // don't let user change
		}

		currentViewType = viewType;

		// always synch the view menu with this call
		if (application.getFormManager() instanceof IFormManagerInternal)
		{
			IBasicFormManager sfm = application.getFormManager();
			if (sfm.getCurrentMainShowingFormController() == this)
			{
				((IFormManagerInternal)sfm).synchViewMenu(viewType);
			}
		}

		boolean formReadOnly = ((FormManager)application.getFormManager()).isFormReadOnly(getName());

		//uninstall old view
		if (view != null)
		{
			// if the form manager says this is readonly or the container is currently in readonly
			// do revert it here else the readonly flag from the form manager and the containre itself are out of sync
			// with the elements that are now created again.
			if (formReadOnly || containerImpl.isReadOnly())
			{
				containerImpl.setReadOnly(false);
			}
			view.stop();
			view.destroy();
			view = null;
		}

		view = containerImpl.initView(application, this, viewType);

		view.start(application);
		// make sure that the formscope is created to insert the elements in it.
		getFormScope();
		if (formScope != null)
		{
			Scriptable scope = getFormUI().makeElementsScriptObject(formScope);
			formScope.putWithoutFireChange("elements", scope); //$NON-NLS-1$
		}
		if (isFormVisible)
		{
			view.setModel(formModel);
		}
		view.setRowBGColorScript(form.getRowBGColorCalculation(), form.getFlattenedMethodArguments("rowBGColorCalculation")); //$NON-NLS-1$

		if (formReadOnly)
		{
			containerImpl.setReadOnly(true);
		}

	}

	@Override
	public void showNavigator(List<Runnable> invokeLaterRunnables)
	{
		if (fm != null && fm.getCurrentMainShowingFormController() == this)//safety for tabpanels (those cannot have a custom controller)
		{
			ISupportNavigator navigatorSupport = fm.getCurrentContainer();
			if (navigatorSupport != null)
			{
				String formNavigatorUUID = form.getNavigatorID();
				if (formNavigatorUUID != null && !Form.NAVIGATOR_IGNORE.equals(formNavigatorUUID) && !Form.NAVIGATOR_NONE.equals(formNavigatorUUID))
				{
					FormController currentFC = navigatorSupport.getNavigator();
					if (currentFC == null || !Utils.equalObjects(currentFC.getForm().getUUID().toString(), formNavigatorUUID))//is already there
					{
						try
						{
							Form sliderDef = application.getFlattenedSolution().getForm(formNavigatorUUID);
							if (sliderDef != null)
							{
								if (!sliderDef.getUUID().toString().equals(formNavigatorUUID) &&
									(sliderDef.getNavigatorID() == null || Utils.getAsUUID(sliderDef.getNavigatorID(), false) != null)) return;//safety a slider Form CANNOT HAVE A SLIDER

								FormController nav = fm.getFormController(sliderDef.getName(), navigatorSupport);
								ControllerUndoManager cum = null;
								if (nav != null)
								{
									nav.notifyVisible(true, invokeLaterRunnables, true);
									cum = nav.getUndoManager();
								}
								if (application.getCmdManager() instanceof ICmdManagerInternal)
								{
									((ICmdManagerInternal)application.getCmdManager()).setControllerUndoManager(cum);
								}
								FormController old_nav = navigatorSupport.setNavigator(nav);
								if (old_nav != null) old_nav.notifyVisible(false, invokeLaterRunnables, true);
							}
							else
							{
								// Form deleted??
								FormController old_nav = navigatorSupport.setNavigator(null);
								if (old_nav != null) old_nav.notifyVisible(false, invokeLaterRunnables, true);
							}
						}
						catch (Exception ex)
						{
							Debug.error(ex);
						}
					}
					else
					{
						// Try to lease it extra so it will be added to last used screens.
						Form sliderDef = application.getFlattenedSolution().getForm(formNavigatorUUID);
						if (sliderDef != null)
						{
							fm.leaseFormPanel(sliderDef.getName());
							currentFC.notifyVisible(true, invokeLaterRunnables, true);
						}
					}
				}
				else if (!Form.NAVIGATOR_IGNORE.equals(formNavigatorUUID))//if is ignore leave previous,if not remove
				{
					FormController old_nav = navigatorSupport.setNavigator(null);
					if (old_nav != null) old_nav.notifyVisible(false, invokeLaterRunnables, true);
				}
			}
		}
	}


	private ScriptExecuter scriptExecuter;

	private static class ScriptExecuter implements IScriptExecuter//this class is made only when swing has a mem leak we don't have one
	{
		private FormController delegate;

		ScriptExecuter(FormController fp)
		{
			delegate = fp;
		}

		public Object executeFunction(String cmd, Object[] args, boolean saveData, Object src, boolean focusEvent, String methodKey,
			boolean executeWhenFieldValidationFailed)
		{
			if (delegate != null) return delegate.executeFunction(cmd, args, saveData, src, focusEvent, methodKey, true, executeWhenFieldValidationFailed);
			return null;
		}

		public void setLastKeyModifiers(int modifiers)
		{
			if (delegate != null)
			{
				delegate.setLastKeyModifiers(modifiers);
			}
		}

		public FormController getFormController()
		{
			return delegate;
		}

		public void destroy()
		{
			delegate = null;
		}
	}

	/*
	 * _____________________________________________________________ Java script methods/implementation
	 */

	public void setLastKeyModifiers(int modifiers)
	{
		((IScriptSupport)application.getScriptEngine()).setLastKeyModifiers(modifiers);
	}

	@Override
	public void setReadOnly(boolean b)
	{
		if (b) stopUIEditing(true);
		containerImpl.setReadOnly(b);
		application.getFormManager().setFormReadOnly(getName(), b);
		if (b && containerImpl.getUndoManager() != null) containerImpl.getUndoManager().discardAllEdits();
	}

	@Override
	public void setComponentEnabled(boolean b)
	{
		containerImpl.setComponentEnabled(b);
		application.getFormManager().setFormEnabled(getName(), b);
	}

	@Override
	public int getPartYOffset(int partType)
	{
		// there are no rendered parts in a headless client
		return 0;
	}

	@Override
	protected JSEvent getJSEvent(Object src, String eventName)
	{
		JSEvent event = new JSEvent();
		event.setType(JSEvent.EventType.form);
		if (eventName != null) event.setName(RepositoryHelper.getDisplayName(eventName, Form.class));
		event.setFormName(getName());
		event.setSource(src);
		event.setElementName(src instanceof IComponent ? ((IComponent)src).getName() : null);
		return event;
	}

	/**
	 * @param src
	 * @param function
	 * @param useFormAsEventSourceEventually
	 */
	@Override
	protected FormAndComponent getJSApplicationNames(Object source, Function function, boolean useFormAsEventSourceEventually)
	{
		Object src = source;
		if (src == null)
		{
			Object window = application.getRuntimeWindowManager().getCurrentWindowWrappedObject();
//			if (!(window instanceof Window) || !((Window)window).isVisible())
//			{
//				window = application.getMainApplicationFrame();
//			}

			if (window != null)
			{
				src = ((Window)window).getFocusOwner();
				while (src != null && !(src instanceof IComponent))
				{
					src = ((Component)src).getParent();
				}
				// Test if this component really comes from the the controllers UI.
				if (src instanceof Component)
				{
					Container container = ((Component)src).getParent();
					while (container != null && !(container instanceof IFormUIInternal< ? >))
					{
						container = container.getParent();
					}
					if (container != getFormUI())
					{
						// if not then this is not the trigger element for this form.
						src = null;
					}
				}
			}
		}

		Scriptable thisObject = null;
		if (src instanceof IComponent && src instanceof IScriptableProvider)
		{
			Object esObj = formScope.get("elements", formScope); //$NON-NLS-1$
			if (esObj != Scriptable.NOT_FOUND)
			{
				ElementScope es = (ElementScope)esObj;
				String name = ((IComponent)src).getName();
				if (name != null && name.length() != 0)
				{
					Object o = es.get(name, es);
					if (o instanceof Scriptable)
					{
						thisObject = (Scriptable)o;
					}
				}

				if (thisObject == null)
				{
					if (name == null || name.length() == 0)
					{
						name = ComponentFactory.WEB_ID_PREFIX + System.currentTimeMillis();
						// Check Web components always have a name! Because name can't be set
						((IComponent)src).setName(name);
					}
					IScriptable scriptObject = ((IScriptableProvider)src).getScriptObject();
					if (scriptObject != null)
					{
						Context.enter();
						try
						{
							JavaMembers jm = ScriptObjectRegistry.getJavaMembers(scriptObject.getClass(), ScriptableObject.getTopLevelScope(formScope));
							thisObject = new NativeJavaObject(formScope, scriptObject, jm);

							es.setLocked(false);
							es.put(name, es, thisObject);
							es.setLocked(true);
						}
						finally
						{
							Context.exit();
						}
					}
				}
			}
		}
		if (src == null && useFormAsEventSourceEventually) src = formScope;
		return new FormAndComponent(src, getName());
	}

	//	private static int isExecuting = 0;
	//	private static LinkedList executeStack = new LinkedList();

	@Override
	public Object setUsingAsExternalComponent(boolean visibleExternal) throws ServoyException
	{
		super.setUsingAsExternalComponent(visibleExternal);
		if (visibleExternal)
		{
			initForJSUsage();
			setView(getView());
			executeOnLoadMethod();
		}
		else
		{
			// make sure that the ui will have pushed all changes
			stopUIEditing(true);
		}

		List<Runnable> invokeLaterRunnables = new ArrayList<Runnable>();
		boolean ok = notifyVisible(visibleExternal, invokeLaterRunnables, true);
		Utils.invokeLater(application, invokeLaterRunnables);
		if (!ok)
		{
			//TODO cannot hide...what todo?
		}
		// and make sure it is visible when we return it. (FixedCardLayout will set it to none visible when remove)
		getFormUI().setComponentVisible(true);
		return (visibleExternal ? getFormUI() : null);
	}

	public void selectNextRecord()
	{
		if (form.getOnNextRecordCmdMethodID() == null)
		{
			if ((application.getFoundSetManager().getEditRecordList().stopEditing(false) & (ISaveConstants.STOPPED + ISaveConstants.AUTO_SAVE_BLOCKED)) == 0)
			{
				return;
			}

			IFoundSet fs = getFoundSet();
			int nextIndex = fs.getSelectedIndex() + 1;
			if (nextIndex >= 0 && nextIndex < fs.getSize())
			{
				final Component comp = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
				fs.setSelectedIndex(nextIndex);
				application.invokeLater(new Runnable()
				{
					public void run()
					{
						if (getView() == IForm.LOCKED_RECORD_VIEW || getView() == IForm.RECORD_VIEW)
						{
							if (comp != null) comp.requestFocus();
						}
						else
						{
							requestFocus();
						}
					}
				});
			}
		}
		else
		{
			executeFormMethod(StaticContentSpecLoader.PROPERTY_ONNEXTRECORDCMDMETHODID, null, Boolean.TRUE, true, true);
		}
	}

	public void selectPrevRecord()
	{
		if (form.getOnPreviousRecordCmdMethodID() == null)
		{
			int editingStoppedFlag = application.getFoundSetManager().getEditRecordList().stopEditing(false);
			if (ISaveConstants.STOPPED != editingStoppedFlag && ISaveConstants.AUTO_SAVE_BLOCKED != editingStoppedFlag)
			{
				return;
			}

			IFoundSet fs = getFoundSet();
			int nextIndex = fs.getSelectedIndex() - 1;
			if (nextIndex >= 0)
			{
				final Component comp = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
				fs.setSelectedIndex(nextIndex);
				application.invokeLater(new Runnable()
				{
					public void run()
					{
						if (getView() == IForm.LOCKED_RECORD_VIEW || getView() == IForm.RECORD_VIEW)
						{
							if (comp != null) comp.requestFocus();
						}
						else
						{
							requestFocus();
						}
					}
				});
			}
		}
		else
		{
			executeFormMethod(StaticContentSpecLoader.PROPERTY_ONPREVIOUSRECORDCMDMETHODID, null, Boolean.TRUE, true, true);
		}
	}

	public IScriptExecuter getScriptExecuter()
	{
		return scriptExecuter;
	}

	@Override
	public IFormUIInternal getFormUI()
	{
		return containerImpl;
	}

	@Override
	public String toString()
	{
		if (formModel != null)
		{
			return "FormController[form: " + getName() + ", fs size:" + Integer.toString(formModel.getSize()) + ", selected record: " + //$NON-NLS-1$//$NON-NLS-2$//$NON-NLS-3$
				formModel.getRecord(formModel.getSelectedIndex()) + ",destroyed:" + isDestroyed() + "]"; //$NON-NLS-1$
		}
		else
		{
			return "FormController[form: " + getName() + ",destroyed:" + isDestroyed() + "]"; //$NON-NLS-1$//$NON-NLS-2$
		}
	}

	@Override
	public void setTabSequence(Object[] arrayOfElements)
	{
		// there is no UI, so no tab sequence to set
	}

	@Override
	public String[] getTabSequence()
	{
		// there is no UI, so no tab sequence
		return new String[0];
	}

}
