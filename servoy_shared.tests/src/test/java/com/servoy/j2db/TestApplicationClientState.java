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

import java.awt.Dimension;
import java.awt.print.PageFormat;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.ResourceBundle;

import javax.swing.ImageIcon;

import com.servoy.j2db.cmd.ICmdManager;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.FoundSetManagerConfig;
import com.servoy.j2db.dataprocessing.IDataServer;
import com.servoy.j2db.dataprocessing.SwingFoundSetFactory;
import com.servoy.j2db.persistence.IActiveSolutionHandler;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.JSBlobLoaderBuilder;
import com.servoy.j2db.scripting.RuntimeWindow;
import com.servoy.j2db.scripting.ScriptEngine;
import com.servoy.j2db.scripting.TestRuntimeWindow;
import com.servoy.j2db.util.RendererParentWrapper;

/**
 * A {@link TestClientState} that is also the {@link IApplication} of its own
 * managers, for tests of the code that needs both: a real script engine, mode
 * manager, foundset manager and {@link TestFormManager}, windows without ui, a
 * data server that answers nothing, and an active solution handler the test
 * gives. What the client is asked to show or report is kept in {@link #calls}
 * and {@link #errors}.
 */
@SuppressWarnings("nls")
public class TestApplicationClientState extends TestClientState implements IApplication {
	/**
	 * the application type the client reports, a client by default (not headless:
	 * forms are shown)
	 */
	public int applicationType = IApplication.NG_CLIENT;
	/** the active solution handler the client loads its solution with */
	public IActiveSolutionHandler solutionHandler;
	private final Map<String, String> userProperties = new HashMap<>();
	private final Map<Object, Object> clientProperties = new HashMap<>();
	private final List<String> outputs = new ArrayList<>();
	private RuntimeWindowManager windowManager;
	private final ICmdManager cmdManager = (ICmdManager) Proxy.newProxyInstance(getClass().getClassLoader(),
			new Class<?>[] { ICmdManager.class },
			(proxy, method, args) -> method.getReturnType() == boolean.class ? Boolean.FALSE : null);

	public TestApplicationClientState() {
		settings = new Properties();
	}

	/** the outputs of scripts, as level:message */
	public List<String> getOutputs() {
		return outputs;
	}

	@Override
	protected IExecutingEnviroment createScriptEngine() {
		return new ScriptEngine(this);
	}

	@Override
	protected IModeManager createModeManager() {
		return new ModeManager(this);
	}

	@Override
	protected IBasicFormManager createFormManager() {
		return new TestFormManager(this);
	}

	@Override
	protected void createFoundSetManager() {
		FoundSetManager manager = new FoundSetManager(this, new FoundSetManagerConfig(getSettings()),
				new SwingFoundSetFactory());
		foundSetManager = manager;
		manager.init();
	}

	@Override
	protected IDataServer createDataServer() {
		return (IDataServer) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { IDataServer.class },
				(proxy, method, args) -> method.getReturnType() == boolean.class ? Boolean.FALSE : null);
	}

	@Override
	protected IActiveSolutionHandler createActiveSolutionHandler() {
		return solutionHandler;
	}

	/**
	 * makes the managers the base class makes when a client starts, and registers
	 * the form manager for solution and mode changes
	 */
	public void startManagers() {
		modeManager = createModeManager();
		formManager = createFormManager();
		registerListeners();
	}

	@Override
	public IFormManagerInternal getFormManager() {
		return (IFormManagerInternal) super.getFormManager();
	}

	@Override
	public RuntimeWindowManager getRuntimeWindowManager() {
		if (windowManager == null) {
			windowManager = new RuntimeWindowManager(this) {
				@Override
				protected RuntimeWindow getMainApplicationWindow() {
					return null;
				}

				@Override
				protected RuntimeWindow createWindowInternal(String windowName, int type, RuntimeWindow parent) {
					return new TestRuntimeWindow(TestApplicationClientState.this, windowName, type, parent);
				}

				@Override
				protected List<String> getOrderedContainers() {
					return new ArrayList<>(((TestFormManager) getFormManager()).getCreatedMainContainerKeys());
				}
			};
		}
		return windowManager;
	}

	@Override
	public void reportWarningInStatus(String s) {
		calls.add("status " + s);
	}

	@Override
	public ImageIcon loadImage(String name) {
		return null;
	}

	@Override
	public int getApplicationType() {
		return applicationType;
	}

	@Override
	public String getClientOSName() {
		return "test";
	}

	@Override
	public int getClientPlatform() {
		return 0;
	}

	@Override
	public void setStatusProgress(int progress) {
	}

	@Override
	public void setStatusText(String text, String tooltip) {
	}

	@Override
	public void showSolutionLoading(boolean loading) {
		calls.add("loading " + loading);
	}

	@Override
	public ICmdManager getCmdManager() {
		return cmdManager;
	}

	@Override
	public String getApplicationName() {
		return "test";
	}

	@Override
	public boolean putClientProperty(Object name, Object val) {
		clientProperties.put(name, val);
		return true;
	}

	@Override
	public Object getClientProperty(Object key) {
		return clientProperties.get(key);
	}

	@Override
	public void setTitle(String title) {
		calls.add("title " + title);
	}

	@Override
	public void output(Object msg, int level) {
		outputs.add(level + ":" + msg);
	}

	@Override
	public RendererParentWrapper getPrintingRendererParent() {
		return null;
	}

	@Override
	public PageFormat getPageFormat() {
		return null;
	}

	@Override
	public void setPageFormat(PageFormat currentPageFormat) {
	}

	@Override
	public String getUserProperty(String name) {
		return userProperties.get(name);
	}

	@Override
	public void setUserProperty(String name, String value) {
		userProperties.put(name, value);
	}

	@Override
	public void removeUserProperty(String name) {
		userProperties.remove(name);
	}

	@Override
	public void removeAllUserProperties() {
		userProperties.clear();
	}

	@Override
	public String[] getUserPropertyNames() {
		return userProperties.keySet().toArray(new String[0]);
	}

	@Override
	public void setI18NMessagesFilter(String columnname, String[] value) {
	}

	@Override
	public ResourceBundle getResourceBundle(Locale locale) {
		return null;
	}

	@Override
	public Dimension getScreenSize() {
		return new Dimension(1024, 768);
	}

	@Override
	public boolean showURL(String url, String target, String target_options, int timeout, boolean onRootFrame) {
		calls.add("url " + url);
		return true;
	}

	@Override
	public void looseFocus() {
	}

	@Override
	public void updateUI(int time) {
	}

	@Override
	public void blockGUII18NMessage(String key, Object... args) {
	}

	@Override
	public Object generateBrowserFunction(String functionString) {
		return functionString;
	}

	@Override
	public JSBlobLoaderBuilder createUrlBlobloaderBuilder(String dataprovider) {
		return null;
	}
}
