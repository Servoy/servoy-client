package com.servoy.j2db.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.sablo.eventthread.IEventDispatcher;
import org.sablo.specification.SpecProviderState;
import org.sablo.specification.WebObjectSpecification;
import org.sablo.specification.WebServiceSpecProvider;

import com.servoy.j2db.IDesignerCallback;
import com.servoy.j2db.dataprocessing.IClientHost;
import com.servoy.j2db.dataprocessing.IDataServer;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.SolutionMetaData;
import com.servoy.j2db.plugins.IPluginManagerInternal;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.PluginScope;
import com.servoy.j2db.scripting.SolutionScope;
import com.servoy.j2db.server.ngclient.NGClientWebsocketSession;
import com.servoy.j2db.server.shared.ApplicationServerRegistry;
import com.servoy.j2db.server.shared.IApplicationServer;
import com.servoy.j2db.server.shared.IApplicationServerAccess;
import com.servoy.j2db.server.shared.IApplicationServerSingleton;
import com.servoy.j2db.server.shared.IClientManager;
import com.servoy.j2db.util.ILogLevel;
import com.servoy.j2db.util.Settings;

class DebugNGClientTest {
	private MockedStatic<ApplicationServerRegistry> registry;
	private NGClientWebsocketSession session;
	private IDesignerCallback designerCallback;
	private DebugNGClient client;
	private IApplicationServer applicationServer;
	private IEventDispatcher dispatcher;

	@BeforeEach
	void setUp() throws Exception {
		session = mock(NGClientWebsocketSession.class);
		designerCallback = mock(IDesignerCallback.class);
		IApplicationServerSingleton server = mock(IApplicationServerSingleton.class);
		applicationServer = mock(IApplicationServer.class);
		dispatcher = mock(IEventDispatcher.class);
		when(session.getEventDispatcher(false)).thenReturn(dispatcher);
		when(session.getEventDispatcher()).thenReturn(dispatcher);
		IClientHost host = mock(IClientHost.class);
		when(applicationServer.getClientHost()).thenReturn(host);
		when(host.register(any(), any()))
				.thenReturn(new Object[] { "client-1", Integer.valueOf(IClientManager.REGISTER_OK) });
		IPluginManagerInternal pluginManager = mock(IPluginManagerInternal.class);
		when(pluginManager.createEfficientCopy(any())).thenReturn(pluginManager);
		when(server.getPluginManager()).thenReturn(pluginManager);
		registry = mockStatic(ApplicationServerRegistry.class);
		registry.when(ApplicationServerRegistry::get).thenReturn(server);
		registry.when(() -> ApplicationServerRegistry.getService(IApplicationServer.class))
				.thenReturn(applicationServer);
		client = new DebugNGClient(session, designerCallback);
	}

	@AfterEach
	void tearDown() {
		// the settings are shared by all clients of the JVM: do not leak the forwarding
		// flag into other tests
		client.getSettings().remove(Settings.DISABLE_SERVER_LOG_FORWARDING_TO_DEBUG_CLIENT_CONSOLE);
		registry.close();
	}

	@Test
	void constructorRegistersDeveloperService() {
		verify(session).registerServerService(eq("developerService"), any(DeveloperServiceHandler.class));
	}

	@Test
	void designerCallbackIsKept() {
		assertEquals(designerCallback, client.getDesignerCallback());
	}

	@Test
	void formManagerIsDebugFormManager() {
		assertInstanceOf(DebugNGFormMananger.class, client.getFormManager());
	}

	@Test
	void solutionTypeFilterIncludesModulesAndImportHooks() {
		int filter = client.getSolutionTypeFilter();
		assertEquals(SolutionMetaData.MODULE, filter & SolutionMetaData.MODULE);
		assertEquals(SolutionMetaData.NG_MODULE, filter & SolutionMetaData.NG_MODULE);
		assertEquals(SolutionMetaData.POST_IMPORT_HOOK, filter & SolutionMetaData.POST_IMPORT_HOOK);
		assertEquals(SolutionMetaData.PRE_IMPORT_HOOK, filter & SolutionMetaData.PRE_IMPORT_HOOK);
		assertNotNull(client.getClientID());
		assertTrue(client.getClientID().length() > 0);
	}

	@Test
	void dataServerIsWrappedForProfiling() throws Exception {
		IApplicationServerAccess access = mock(IApplicationServerAccess.class);
		IDataServer dataServer = mock(IDataServer.class);
		when(access.getDataServer()).thenReturn(dataServer);
		when(applicationServer.getApplicationServerAccess("client-1")).thenReturn(access);

		assertInstanceOf(ProfileDataServer.class, client.createDataServer());
	}

	@Test
	void missingDataServerStaysNull() {
		assertNull(client.createDataServer());
	}

	@Test
	void reportToDebuggerRoutesByLevelWithoutScriptEngine() {
		try (MockedStatic<DebugUtils> utils = mockStatic(DebugUtils.class)) {
			client.reportToDebugger("info", false);
			client.reportToDebugger("error", true);

			utils.verify(() -> DebugUtils.stdoutToDebugger(null, "info"));
			utils.verify(() -> DebugUtils.stderrToDebugger(null, "error"));
		}
	}

	@Test
	void errorToDebuggerOnlyForwardsWhenSettingIsEnabled() {
		client.errorToDebugger("ignored", null);
		verify(dispatcher, never()).postEvent(any(Runnable.class));

		client.getSettings().setProperty(Settings.DISABLE_SERVER_LOG_FORWARDING_TO_DEBUG_CLIENT_CONSOLE, "true");
		client.errorToDebugger("forwarded", null);
		verify(dispatcher).postEvent(any(Runnable.class));
	}

	@Test
	void warningOutputIsMovedToEventThread() {
		client.output("warning", ILogLevel.WARNING);
		client.output("error", ILogLevel.ERROR);
		verify(dispatcher, times(2)).postEvent(any(Runnable.class));
	}

	@Test
	void showFormIsQueuedOnEventThread() {
		client.show(mock(Form.class));
		verify(dispatcher).postEvent(any(Runnable.class));
	}

	@Test
	void setCurrentRedirectsBrowserToSolutionOfDeveloper() {
		Solution solution = mock(Solution.class);
		when(solution.getName()).thenReturn("mySolution");

		client.setCurrent(solution);

		verify(session).sendRedirect("/solutions/mySolution/index.html");
	}

	@Test
	void loadingOtherSolutionThanTheCurrentOneRedirectsToCurrent() throws Exception {
		Solution solution = mock(Solution.class);
		when(solution.getName()).thenReturn("mySolution");
		client.setCurrent(solution);

		client.loadSolution("someOtherSolution");

		verify(session, times(2)).sendRedirect("/solutions/mySolution/index.html");
	}

	@Test
	void subActionWithoutDebuggerOnlyDelegates() {
		assertNull(client.onStartSubAction("svc", "fn", null, new Object[0]));
		client.onStopSubAction(null);
	}

	@Test
	void scriptEngineExposesServicesAndNotifiesDesigner() {
		SolutionScope solutionScope = mock(SolutionScope.class);
		PluginScope pluginScope = mock(PluginScope.class);
		when(solutionScope.get(eq("plugins"), any())).thenReturn(pluginScope);
		SpecProviderState state = mock(SpecProviderState.class);
		WebObjectSpecification noApi = mock(WebObjectSpecification.class);
		when(noApi.getApiFunctions()).thenReturn(Collections.emptyMap());
		when(noApi.getAllPropertiesNames()).thenReturn(Collections.emptySet());
		when(state.getAllWebObjectSpecifications()).thenReturn(new WebObjectSpecification[] { noApi });

		try (MockedStatic<WebServiceSpecProvider> specs = mockStatic(WebServiceSpecProvider.class);
				MockedConstruction<RemoteDebugScriptEngine> engines = mockConstruction(RemoteDebugScriptEngine.class,
						(engine, ctx) -> when(engine.getSolutionScope()).thenReturn(solutionScope))) {
			specs.when(WebServiceSpecProvider::getSpecProviderState).thenReturn(state);

			IExecutingEnviroment engine = client.createScriptEngine();

			assertSame(engines.constructed().get(0), engine);
			verify(pluginScope).setLocked(false);
			verify(pluginScope).setLocked(true);
			verify(designerCallback).addScriptObjects(client, solutionScope);
		}
	}
}
