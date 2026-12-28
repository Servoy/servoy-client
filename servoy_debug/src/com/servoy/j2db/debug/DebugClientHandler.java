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
package com.servoy.j2db.debug;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IConfigurationElement;
import org.eclipse.core.runtime.IExtension;
import org.eclipse.core.runtime.IExtensionPoint;
import org.eclipse.core.runtime.IExtensionRegistry;
import org.eclipse.core.runtime.Platform;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.DebugClientType;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IDebugClient;
import com.servoy.j2db.IDebugClientHandler;
import com.servoy.j2db.IDebugNGClient;
import com.servoy.j2db.IDesignerCallback;
import com.servoy.j2db.IFormController;
import com.servoy.j2db.component.ComponentFactory;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.debug.extensions.IDebugClientPovider;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IPersist;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.ISupportChilds;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.RootObjectMetaData;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.SolutionMetaData;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.scripting.SolutionScope;
import com.servoy.j2db.server.headlessclient.SessionClient;
import com.servoy.j2db.server.ngclient.INGClientWebsocketSession;
import com.servoy.j2db.server.shared.ApplicationServerRegistry;
import com.servoy.j2db.server.shared.IApplicationServerSingleton;
import com.servoy.j2db.util.Debug;
import com.servoy.j2db.util.IDeveloperURLStreamHandler;
import com.servoy.j2db.util.Utils;

import jakarta.servlet.ServletRequest;

public class DebugClientHandler implements IDebugClientHandler, IDesignerCallback
{

	public static final String SUPPORTED_DEBUG_CLIENT_TYPE_ID = "debugClientTypeID";
	public static final String DEBUG_CLIENT_PROVIDER_EXTENSION_POINT_ID = "servoy_debug.debugClientProvider";

	private volatile DebugHeadlessClient debugHeadlessClient;
	private volatile DebugAuthenticator debugAuthenticator;
	@SuppressWarnings("unused")
	private volatile DebugNGClient debugNGClient;
	private volatile IDebugNGClient debugDeveloperNGClient;
	private volatile Solution currentSolution;

	private IDesignerCallback designerCallback;
	private final Map<DebugClientType< ? >, IDebugClient> customDebugClients = new HashMap<DebugClientType< ? >, IDebugClient>(); // for example JSUnit smart debug client

	/**
	 * @param designerCallback the designerCallback to set
	 */
	public void setDesignerCallback(IDesignerCallback designerCallback)
	{
		this.designerCallback = designerCallback;
		if (debugNGClient != null && debugNGClient.getSolution() != null)
		{
			SolutionScope solutionScope = debugNGClient.getScriptEngine().getSolutionScope();
			designerCallback.addScriptObjects(debugNGClient, solutionScope);
		}
		if (debugDeveloperNGClient != null && debugDeveloperNGClient.getSolution() != null)
		{
			SolutionScope solutionScope = debugDeveloperNGClient.getScriptEngine().getSolutionScope();
			designerCallback.addScriptObjects(debugDeveloperNGClient, solutionScope);
		}
		if (debugHeadlessClient != null && debugHeadlessClient.getSolution() != null)
		{
			SolutionScope solutionScope = debugHeadlessClient.getScriptEngine().getSolutionScope();
			designerCallback.addScriptObjects(debugHeadlessClient, solutionScope);
		}
		for (IDebugClient c : customDebugClients.values())
		{
			if (c.getSolution() != null)
			{
				SolutionScope solutionScope = c.getScriptEngine().getSolutionScope();
				designerCallback.addScriptObjects(c, solutionScope);
			}
		}
	}

	public void addScriptObjects(IDebugClient client, Scriptable scope)
	{
		if (designerCallback != null) designerCallback.addScriptObjects(client, scope);

	}

	public List<IDebugClient> getActiveDebugClients()
	{
		ArrayList<IDebugClient> lst = new ArrayList<IDebugClient>();
		if (debugNGClient != null && debugNGClient.getSolution() != null) lst.add(debugNGClient);
		if (debugDeveloperNGClient != null && debugDeveloperNGClient.getSolution() != null) lst.add(debugDeveloperNGClient);
		if (debugHeadlessClient != null && debugHeadlessClient.getSolution() != null) lst.add(debugHeadlessClient);
		for (IDebugClient c : customDebugClients.values())
		{
			if (c.getSolution() != null) lst.add(c);
		}
		return lst;
	}


	public void refreshDebugClientsI18N(boolean recreateForms)
	{
		runInClientEventThread(debugNGClient, (cl) -> cl.refreshForI18NChange(recreateForms));
//		runInClientEventThread(debugDeveloperNGClient, (cl) -> cl.refreshForI18NChange(recreateForms));
		runInClientEventThread(debugHeadlessClient, (cl) -> cl.refreshForI18NChange(recreateForms));
		runInClientEventThread(debugAuthenticator, (cl) -> cl.refreshForI18NChange(recreateForms));
		for (IDebugClient c : customDebugClients.values())
		{
			runInClientEventThread(c, (cl) -> cl.refreshForI18NChange(recreateForms));
		}
	}

	public void refreshDebugClients(Collection<IPersist> changes)
	{
		runInClientEventThread(debugNGClient, (cl) -> cl.refreshPersists(changes));
		runInClientEventThread(debugDeveloperNGClient, (cl) -> cl.refreshPersists(changes));
		runInClientEventThread(debugHeadlessClient, (cl) -> cl.refreshPersists(changes));
		runInClientEventThread(debugAuthenticator, (cl) -> cl.refreshPersists(changes));
		for (IDebugClient c : customDebugClients.values())
		{
			runInClientEventThread(c, (cl) -> cl.refreshPersists(changes));
		}
	}

	private <CT extends IDebugClient> void runInClientEventThread(CT debugClient, Consumer<CT> taskToExecute)
	{
		if (debugClient != null && debugClient.getSolution() != null)
			debugClient.invokeLater(() -> { // move to the correct client event thread - we don't want this executing on some developer worker thread or AWT event thread etc.
				if (debugClient.isShutDown()) return;
				taskToExecute.accept(debugClient);
			});
	}

	public void refreshDebugClients(ITable table)
	{
		refreshDebugClientTable(debugNGClient, table);
//		refreshDebugClientTable(debugDeveloperNGClient, table);
		refreshDebugClientTable(debugHeadlessClient, table);
		refreshDebugClientTable(debugAuthenticator, table);

		for (IDebugClient c : customDebugClients.values())
		{
			refreshDebugClientTable(c, table);
		}
	}

	private void refreshDebugClientTable(IDebugClient debugClient, ITable table)
	{
		runInClientEventThread(debugClient, (cl) -> {
			String dataSource = cl.getFoundSetManager().getDataSource(table);
			((FoundSetManager)cl.getFoundSetManager()).flushSQLSheet(dataSource);
		});
	}

	public IApplication getDebugReadyClient()
	{
		if (getDebugHeadlessClient() != null && getDebugHeadlessClient().getSolution() != null && isDebuggerConnected())
		{
			return getDebugHeadlessClient();
		}
		else if (getDebugNGClient() != null && getDebugNGClient().getSolution() != null && isDebuggerConnected())
		{
			return getDebugNGClient();
		}
		else
		{
			for (IDebugClient c : customDebugClients.values())
			{
				if (c.getSolution() != null && isDebuggerConnected()) return c;
			}
		}
		return null;
	}

	/**
	 * @param persist
	 * @param elementName
	 */
	public void executeMethod(final ISupportChilds persist, final String scopeName, final String methodname)
	{
		final IApplication serviceProvider = getDebugReadyClient();
		if (serviceProvider != null)
		{
			final Runnable run = new Runnable()
			{
				public void run()
				{
					if (persist instanceof Solution)
					{
						try
						{
							serviceProvider.getScriptEngine().getScopesScope().executeGlobalFunction(scopeName, methodname, null, false, false);
						}
						catch (Exception e)
						{
							Debug.log(e);
						}
					}
					else if (persist instanceof Form)
					{
						try
						{
							IFormController fp = serviceProvider.getFormManager().leaseFormPanel(((Form)persist).getName());
							if (fp != null)
							{
								fp.initForJSUsage();
								fp.setView(fp.getView());
								fp.executeOnLoadMethod();
								fp.executeFunction(methodname, null, false, null, false, null);
							}
						}
						catch (Exception e)
						{
							Debug.log(e);
						}
					}
				}
			};
			if (serviceProvider == getDebugHeadlessClient() || serviceProvider == getDebugAuthenticator())
			{
				getApplicationServer().getExecutor().execute(new Runnable()
				{
					public void run()
					{
						serviceProvider.invokeLater(run);
					}
				});
			}
			else
			{
				serviceProvider.invokeLater(run);
			}
		}
	}

	/**
	 * @param solution
	 */
	public void reloadDebugSolution(Solution solution)
	{
		currentSolution = solution;
		if (debugNGClient != null)
		{
			debugNGClient.invokeLater(new Runnable()
			{
				@Override
				public void run()
				{
					debugNGClient.setCurrent(solution);
				}
			});
		}
		if (debugHeadlessClient != null)
		{
			debugHeadlessClient.setCurrent(solution);
		}
		for (IDebugClient c : customDebugClients.values())
		{
			c.setCurrent(solution);
		}
	}

	public void reloadDebugSolutionSecurity()
	{
		if (debugNGClient != null && debugNGClient.getSolution() != null && debugNGClient.getFlattenedSolution() != null)
		{
			try
			{
				debugNGClient.loadSecuritySettings(debugNGClient.getFlattenedSolution());
			}
			catch (Exception e)
			{
				Debug.error(e);
			}
		}
		if (debugHeadlessClient != null && debugHeadlessClient.getSolution() != null && debugHeadlessClient.getFlattenedSolution() != null)
		{
			try
			{
				debugHeadlessClient.loadSecuritySettings(debugHeadlessClient.getFlattenedSolution());
			}
			catch (Exception e)
			{
				Debug.error(e);
			}
		}
		for (IDebugClient c : customDebugClients.values())
		{
			if (c.getSolution() != null && c.getFlattenedSolution() != null)
			{
				try
				{
					c.loadSecuritySettings(c.getFlattenedSolution());
				}
				catch (Exception e)
				{
					Debug.error(e);
				}
			}
		}
	}

	/**
	 * @param form
	 */
	public void showInDebugClients(Form form)
	{
		if (debugNGClient != null && debugNGClient.getSolution() != null)
		{
			debugNGClient.show(form);
		}
		// this has no effect for headless client nor any sense for jsunit client
	}

	public <T extends IDebugClient> T getDebugClient(DebugClientType<T> type)
	{
		@SuppressWarnings("unchecked")
		T client = (T)customDebugClients.get(type);
		if (client == null || client.isShutDown())
		{
			client = createDebugClient(type);
			if (client != null) customDebugClients.put(type, client);
		}
		return client;
	}

	protected <T extends IDebugClient> T createDebugClient(DebugClientType<T> type)
	{
		// find the correct debug client using the providers extension point
		IDebugClientPovider<T> provider;

		IExtensionRegistry reg = getExtensionRegistry();
		IExtensionPoint ep = reg.getExtensionPoint(DEBUG_CLIENT_PROVIDER_EXTENSION_POINT_ID);
		IExtension[] extensions = ep.getExtensions();

		if (extensions != null && extensions.length > 0)
		{
			for (IExtension extension : extensions)
			{
				IConfigurationElement[] ces = extension.getConfigurationElements();
				if (ces != null)
				{
					for (IConfigurationElement ce : ces)
					{
						if (type.getDebugClientTypeID().equals(ce.getAttribute(SUPPORTED_DEBUG_CLIENT_TYPE_ID)))
						{
							try
							{
								provider = (IDebugClientPovider<T>)ce.createExecutableExtension("class");
								T debugClient = createDebugClient(provider);
								if (debugClient != null) return debugClient;
							}
							catch (CoreException e)
							{
								Debug.error(e);
							}
						}
					}
				}
			}
		}
		return null;
	}

	@Override
	public IDebugNGClient getDebugNGClient()
	{
		return debugNGClient;
	}

	public DebugHeadlessClient getDebugHeadlessClient()
	{
		return debugHeadlessClient;
	}

	public DebugAuthenticator getDebugAuthenticator()
	{
		return debugAuthenticator;
	}

	private <T extends IDebugClient> T createDebugClient(final IDebugClientPovider<T> debugClientprovider)
	{
		// wait for application server to start up.
		getApplicationServer();
		final IDebugClient[] client = new IDebugClient[1];
		try
		{
			final Runnable run = new Runnable()
			{
				public void run()
				{
					try
					{
						synchronized (getApplicationServer())
						{
							if (client[0] == null)
							{
								try
								{
									// wait for servoy model to be initialised
									modelInitialised.await(30, TimeUnit.SECONDS);
								}
								catch (InterruptedException e)
								{
									Debug.log(e);
								}

								// Do not call J2DBGlobals.setSingletonServiceProvider here now, it will be set temporary when the unit tests are run
								client[0] = debugClientprovider.createDebugClient(DebugClientHandler.this);
								client[0].setCurrent(currentSolution);
							}
						}
					}
					catch (Exception e)
					{
						Debug.error("Cannot create a DebugClient.", e);
					}
				}
			};
			run.run();
		}
		catch (Exception ex)
		{
			Debug.error(ex);
		}
		return (T)client[0];

	}

	public synchronized IDebugClient createDebugNGClient(Object wsSession) throws Exception
	{
		if (debugNGClient != null && !debugNGClient.isShutDown())
		{
			debugNGClient.shutDown(true);
		}
		debugNGClient = new DebugNGClient((INGClientWebsocketSession)wsSession, designerCallback);
		return debugNGClient;
	}

	public synchronized void registerDebugDeveloperNGClient(IDebugNGClient ngclient)
	{
		debugDeveloperNGClient = ngclient;
	}

	public synchronized SessionClient createDebugHeadlessClient(ServletRequest req, String userName, String password, String method, Object[] objects,
		String preferedSolution) throws Exception
	{
		if (debugHeadlessClient != null && !debugHeadlessClient.isShutDown())
		{
			debugHeadlessClient.shutDown(true);
		}
		SolutionMetaData solutionMetaData = (currentSolution == null) ? null : currentSolution.getSolutionMetaData();
		if (preferedSolution != null && solutionMetaData != null && !preferedSolution.equals(solutionMetaData.getName()))
		{
			Map<String, Solution> modules = new HashMap<String, Solution>();
			currentSolution.getReferencedModulesRecursive(modules);
			if (modules.containsKey(preferedSolution))
			{
				solutionMetaData = (SolutionMetaData)getApplicationServer().getLocalRepository().getRootObjectMetaData(preferedSolution,
					IRepository.SOLUTIONS);
			}
		}
		debugHeadlessClient = new DebugHeadlessClient(req, userName, password, method, objects, solutionMetaData, designerCallback)
		{
			@Override
			public void shutDown(boolean force)
			{
				super.shutDown(force);
				debugHeadlessClient = null;
			}
		};
		testAndStartDebugger();
		return debugHeadlessClient;
	}

	public synchronized SessionClient createDebugAuthenticator(String authenticatorName, String method, Object[] objects) throws Exception
	{
		if (debugAuthenticator != null && debugAuthenticator.getSolution() != null)
		{
			debugAuthenticator.shutDown(true);
		}
		RootObjectMetaData rootObjectMetaData = getApplicationServer().getLocalRepository().getRootObjectMetaData(authenticatorName,
			IRepository.SOLUTIONS);
		debugAuthenticator = new DebugAuthenticator(method, objects, (SolutionMetaData)rootObjectMetaData)
		{
			@Override
			public void shutDown(boolean force)
			{
				super.shutDown(force);
				debugAuthenticator = null;
			}
		};
		return debugAuthenticator;
	}

	public boolean isClientStarted()
	{
		if (debugNGClient != null) return true;
		if (debugHeadlessClient != null) return true;
		return false;
	}

	IApplicationServerSingleton getApplicationServer()
	{
		return ApplicationServerRegistry.get();
	}

	boolean isDebuggerConnected()
	{
		return RemoteDebugScriptEngine.isConnected(0);
	}

	IExtensionRegistry getExtensionRegistry()
	{
		return Platform.getExtensionRegistry();
	}

	void flushValueListOf(IApplication application, ValueList valueList)
	{
		ComponentFactory.flushValueList(application, valueList);
	}

	void flushCachedItemsOf(IApplication application)
	{
		ComponentFactory.flushCachedItems(application);
	}

	public void flushValueList(ValueList valueList)
	{
		if (debugNGClient != null) flushValueListOf(debugNGClient, valueList);
		if (debugHeadlessClient != null) flushValueListOf(debugHeadlessClient, valueList);
		if (debugAuthenticator != null) flushValueListOf(debugAuthenticator, valueList);
		for (IDebugClient c : customDebugClients.values())
		{
			flushValueListOf(c, valueList);
		}
	}

	public void reloadAllStyles()
	{
		// styles were added/removed; refresh all styles
		// TODO really refresh all styles (not just flush cache)
		if (debugNGClient != null) flushCachedItemsOf(debugNGClient);
		if (debugHeadlessClient != null) flushCachedItemsOf(debugHeadlessClient);
		if (debugAuthenticator != null) flushCachedItemsOf(debugAuthenticator);
		for (IDebugClient c : customDebugClients.values())
		{
			flushCachedItemsOf(c);
		}
	}

	CountDownLatch modelInitialised = new CountDownLatch(1);

	public void flagModelInitialised()
	{
		modelInitialised.countDown();
	}

	/**
	 * @see com.servoy.j2db.IDesignerCallback#showFormInDesigner(com.servoy.j2db.persistence.Form)
	 */
	public void showFormInDesigner(Form form)
	{
		if (designerCallback != null) designerCallback.showFormInDesigner(form);
	}

	/*
	 * (non-Javadoc)
	 *
	 * @see com.servoy.j2db.IDesignerCallback#testAndStartDebugger()
	 */
	public void testAndStartDebugger()
	{
		if (designerCallback != null) designerCallback.testAndStartDebugger();
	}

	/*
	 * (non-Javadoc)
	 *
	 * @see com.servoy.j2db.IDesignerCallback#addURLStreamHandler(java.lang.String, java.net.URLStreamHandler)
	 */
	@Override
	public void addURLStreamHandler(String protocolName, IDeveloperURLStreamHandler handler)
	{
		if (designerCallback != null) designerCallback.addURLStreamHandler(protocolName, handler);

	}

	public void setSolution(Solution solution)
	{
		currentSolution = solution;
		if (debugNGClient != null)
		{
			debugNGClient.shutDown(true);
			debugNGClient = null;
		}
		if (debugHeadlessClient != null)
		{
			debugHeadlessClient.shutDown(true);
			debugHeadlessClient = null;
		}
		for (IDebugClient c : customDebugClients.values())
		{
			c.shutDown(true);
		}
		customDebugClients.clear();
	}
}