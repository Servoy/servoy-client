package com.servoy.j2db.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IConfigurationElement;
import org.eclipse.core.runtime.IExtension;
import org.eclipse.core.runtime.IExtensionPoint;
import org.eclipse.core.runtime.IExtensionRegistry;
import org.eclipse.core.runtime.Platform;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.DebugClientType;
import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IDebugClient;
import com.servoy.j2db.IDesignerCallback;
import com.servoy.j2db.IFormController;
import com.servoy.j2db.IFormManagerInternal;
import com.servoy.j2db.component.ComponentFactory;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.debug.extensions.IDebugClientPovider;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IPersist;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.ScopesScope;
import com.servoy.j2db.scripting.SolutionScope;
import com.servoy.j2db.server.shared.ApplicationServerRegistry;
import com.servoy.j2db.server.shared.IApplicationServerSingleton;
import com.servoy.j2db.util.IDeveloperURLStreamHandler;

class DebugClientHandlerTest {
	private static final class TestClientType extends DebugClientType<IDebugClient> {
		TestClientType(String id) {
			super(id);
		}
	}

	/**
	 * Hands out the prepared client instead of going through the Eclipse extension
	 * registry.
	 */
	private static final class Handler extends DebugClientHandler {
		IDebugClient created;
		int createCalls;

		@Override
		@SuppressWarnings("unchecked")
		protected <T extends IDebugClient> T createDebugClient(DebugClientType<T> type) {
			createCalls++;
			return (T) created;
		}
	}

	private Handler handler;
	private IDebugClient client;
	private final DebugClientType<IDebugClient> type = new TestClientType("jsunit");

	private static IDebugClient client(boolean withSolution) {
		IDebugClient c = mock(IDebugClient.class);
		when(c.getSolution()).thenReturn(withSolution ? mock(Solution.class) : null);
		// run tasks immediately, like the client's event thread would
		doAnswer(inv -> {
			((Runnable) inv.getArgument(0)).run();
			return null;
		}).when(c).invokeLater(any(Runnable.class));
		return c;
	}

	@BeforeEach
	void setUp() {
		handler = new Handler();
		client = client(true);
		handler.created = client;
	}

	private IDebugClient register(IDebugClient c) {
		handler.created = c;
		return handler.getDebugClient(new TestClientType("id-" + System.identityHashCode(c)));
	}

	@Test
	void customClientIsCreatedOnceAndReusedUntilShutDown() {
		assertSame(client, handler.getDebugClient(type));
		assertSame(client, handler.getDebugClient(type));
		assertEquals(1, handler.createCalls);

		when(client.isShutDown()).thenReturn(true);
		IDebugClient replacement = client(true);
		handler.created = replacement;

		assertSame(replacement, handler.getDebugClient(type));
		assertEquals(2, handler.createCalls);
	}

	@Test
	void nothingIsRegisteredWhenCreationFails() {
		handler.created = null;

		assertNull(handler.getDebugClient(type));
		assertTrue(handler.getActiveDebugClients().isEmpty());
	}

	@Test
	void activeClientsOnlyContainClientsWithLoadedSolution() {
		handler.getDebugClient(type);
		register(client(false));

		assertEquals(List.of(client), handler.getActiveDebugClients());
	}

	@Test
	void clientStartedIsFalseForCustomClientsOnly() {
		handler.getDebugClient(type);
		assertFalse(handler.isClientStarted());
		assertNull(handler.getDebugNGClient());
		assertNull(handler.getDebugHeadlessClient());
		assertNull(handler.getDebugAuthenticator());
	}

	@Test
	void i18nRefreshRunsOnClientThreadForClientsWithSolution() {
		handler.getDebugClient(type);
		IDebugClient noSolution = register(client(false));

		handler.refreshDebugClientsI18N(true);

		verify(client).refreshForI18NChange(true);
		verify(noSolution, never()).refreshForI18NChange(anyBoolean());
	}

	@Test
	void shutDownClientIsNotRefreshed() {
		handler.getDebugClient(type);
		when(client.isShutDown()).thenReturn(true);

		handler.refreshDebugClients(List.<IPersist>of());

		verify(client, never()).refreshPersists(any());
	}

	@Test
	void persistChangesAreHandedToClients() {
		handler.getDebugClient(type);
		List<IPersist> changes = List.of(mock(IPersist.class));

		handler.refreshDebugClients(changes);

		verify(client).refreshPersists(changes);
	}

	@Test
	void tableChangeFlushesSqlSheetOfThatTable() {
		handler.getDebugClient(type);
		ITable table = mock(ITable.class);
		FoundSetManager foundSetManager = mock(FoundSetManager.class);
		org.mockito.Mockito.doReturn(foundSetManager).when(client).getFoundSetManager();
		when(foundSetManager.getDataSource(table)).thenReturn("db:/srv/tbl");

		handler.refreshDebugClients(table);

		verify(foundSetManager).flushSQLSheet("db:/srv/tbl");
	}

	@Test
	void debugReadyClientIsOnlyReturnedWhenDebuggerIsConnected() {
		handler.getDebugClient(type);
		try (MockedStatic<RemoteDebugScriptEngine> engine = mockStatic(RemoteDebugScriptEngine.class)) {
			engine.when(() -> RemoteDebugScriptEngine.isConnected(0)).thenReturn(false);
			assertNull(handler.getDebugReadyClient());

			engine.when(() -> RemoteDebugScriptEngine.isConnected(0)).thenReturn(true);
			assertSame(client, handler.getDebugReadyClient());
		}
	}

	@Test
	void executeMethodOnSolutionRunsGlobalFunction() throws Exception {
		handler.getDebugClient(type);
		IExecutingEnviroment scriptEngine = mock(IExecutingEnviroment.class);
		ScopesScope scopes = mock(ScopesScope.class);
		when(client.getScriptEngine()).thenReturn(scriptEngine);
		when(scriptEngine.getScopesScope()).thenReturn(scopes);

		try (MockedStatic<RemoteDebugScriptEngine> engine = mockStatic(RemoteDebugScriptEngine.class)) {
			engine.when(() -> RemoteDebugScriptEngine.isConnected(0)).thenReturn(true);
			handler.executeMethod(mock(Solution.class), "scopes.globals", "doIt");
		}

		verify(scopes).executeGlobalFunction("scopes.globals", "doIt", null, false, false);
	}

	@Test
	void executeMethodOnFormInitializesAndCallsFunction() throws Exception {
		handler.getDebugClient(type);
		Form form = mock(Form.class);
		when(form.getName()).thenReturn("customers");
		IFormManagerInternal formManager = mock(IFormManagerInternal.class);
		IFormController controller = mock(IFormController.class);
		org.mockito.Mockito.doReturn(formManager).when(client).getFormManager();
		when(formManager.leaseFormPanel("customers")).thenReturn(controller);

		try (MockedStatic<RemoteDebugScriptEngine> engine = mockStatic(RemoteDebugScriptEngine.class)) {
			engine.when(() -> RemoteDebugScriptEngine.isConnected(0)).thenReturn(true);
			handler.executeMethod(form, null, "onShow");
		}

		verify(controller).initForJSUsage();
		verify(controller).executeOnLoadMethod();
		verify(controller).executeFunction("onShow", null, false, null, false, null);
	}

	@Test
	void executeMethodFailureIsSwallowed() throws Exception {
		handler.getDebugClient(type);
		IExecutingEnviroment scriptEngine = mock(IExecutingEnviroment.class);
		ScopesScope scopes = mock(ScopesScope.class);
		when(client.getScriptEngine()).thenReturn(scriptEngine);
		when(scriptEngine.getScopesScope()).thenReturn(scopes);
		doThrow(new IllegalStateException("boom")).when(scopes).executeGlobalFunction(any(), any(), any(), anyBoolean(),
				anyBoolean());

		try (MockedStatic<RemoteDebugScriptEngine> engine = mockStatic(RemoteDebugScriptEngine.class)) {
			engine.when(() -> RemoteDebugScriptEngine.isConnected(0)).thenReturn(true);
			handler.executeMethod(mock(Solution.class), "s", "m");
		}

		verify(scopes).executeGlobalFunction("s", "m", null, false, false);
	}

	@Test
	void executeMethodWithoutConnectedDebuggerDoesNothing() {
		handler.getDebugClient(type);
		try (MockedStatic<RemoteDebugScriptEngine> engine = mockStatic(RemoteDebugScriptEngine.class)) {
			engine.when(() -> RemoteDebugScriptEngine.isConnected(0)).thenReturn(false);
			handler.executeMethod(mock(Solution.class), "s", "m");
		}

		verify(client, never()).invokeLater(any(Runnable.class));
	}

	@Test
	void reloadDebugSolutionSetsCurrentOnClients() {
		handler.getDebugClient(type);
		Solution solution = mock(Solution.class);

		handler.reloadDebugSolution(solution);

		verify(client).setCurrent(solution);
	}

	@Test
	void securityIsReloadedForClientsWithSolution() throws Exception {
		handler.getDebugClient(type);
		FlattenedSolution flattened = mock(FlattenedSolution.class);
		when(client.getFlattenedSolution()).thenReturn(flattened);
		IDebugClient broken = register(client(true));
		FlattenedSolution brokenSolution = mock(FlattenedSolution.class);
		when(broken.getFlattenedSolution()).thenReturn(brokenSolution);
		doThrow(new IllegalStateException("boom")).when(broken).loadSecuritySettings(brokenSolution);
		IDebugClient noFlattened = register(client(true));

		handler.reloadDebugSolutionSecurity();

		verify(client).loadSecuritySettings(flattened);
		verify(broken).loadSecuritySettings(brokenSolution);
		verify(noFlattened, never()).loadSecuritySettings(any());
	}

	@Test
	void valueListAndStylesAreFlushedOnAllClients() {
		handler.getDebugClient(type);
		ValueList valueList = mock(ValueList.class);

		try (MockedStatic<ComponentFactory> factory = mockStatic(ComponentFactory.class)) {
			handler.flushValueList(valueList);
			handler.reloadAllStyles();

			factory.verify(() -> ComponentFactory.flushValueList(client, valueList));
			factory.verify(() -> ComponentFactory.flushCachedItems(client));
		}
	}

	@Test
	void setSolutionShutsDownAndForgetsCustomClients() {
		handler.getDebugClient(type);

		handler.setSolution(mock(Solution.class));

		verify(client).shutDown(true);
		assertTrue(handler.getActiveDebugClients().isEmpty());
		IDebugClient fresh = client(true);
		handler.created = fresh;
		assertSame(fresh, handler.getDebugClient(type));
		assertNotSame(client, fresh);
	}

	@Test
	void designerCallbackReceivesScriptObjectsOfExistingClientsWithSolution() {
		handler.getDebugClient(type);
		SolutionScope scope = mock(SolutionScope.class);
		IExecutingEnviroment engine = mock(IExecutingEnviroment.class);
		when(client.getScriptEngine()).thenReturn(engine);
		when(engine.getSolutionScope()).thenReturn(scope);
		IDebugClient without = register(client(false));
		IDesignerCallback callback = mock(IDesignerCallback.class);

		handler.setDesignerCallback(callback);

		verify(callback).addScriptObjects(client, scope);
		verify(callback, never()).addScriptObjects(eq(without), any(Scriptable.class));
	}

	@Test
	void designerCallbackCallsAreDelegatedWhenSetAndIgnoredOtherwise() {
		Form form = mock(Form.class);
		IDeveloperURLStreamHandler streamHandler = mock(IDeveloperURLStreamHandler.class);
		Scriptable scope = mock(Scriptable.class);

		// no callback yet: must not fail
		handler.showFormInDesigner(form);
		handler.testAndStartDebugger();
		handler.addURLStreamHandler("svy", streamHandler);
		handler.addScriptObjects(client, scope);

		IDesignerCallback callback = mock(IDesignerCallback.class);
		handler.setDesignerCallback(callback);
		handler.showFormInDesigner(form);
		handler.testAndStartDebugger();
		handler.addURLStreamHandler("svy", streamHandler);
		handler.addScriptObjects(client, scope);

		verify(callback).showFormInDesigner(form);
		verify(callback).testAndStartDebugger();
		verify(callback).addURLStreamHandler("svy", streamHandler);
		verify(callback).addScriptObjects(client, scope);
	}

	// ---- creation through the extension registry (real createDebugClient) ----

	private static final class ProviderHolder {
		static IDebugClient provided;
		static final AtomicInteger calls = new AtomicInteger();
	}

	public static class TestProvider implements IDebugClientPovider<IDebugClient> {
		@Override
		public IDebugClient createDebugClient(DebugClientHandler debugClientHandler) {
			ProviderHolder.calls.incrementAndGet();
			return ProviderHolder.provided;
		}
	}

	private MockedStatic<Platform> platform;
	private MockedStatic<ApplicationServerRegistry> registry;

	@AfterEach
	void tearDown() {
		if (platform != null)
			platform.close();
		if (registry != null)
			registry.close();
	}

	private void mockExtensions(IConfigurationElement... elements) {
		IExtensionRegistry extensionRegistry = mock(IExtensionRegistry.class);
		IExtensionPoint point = mock(IExtensionPoint.class);
		IExtension extension = mock(IExtension.class);
		when(extensionRegistry.getExtensionPoint(DebugClientHandler.DEBUG_CLIENT_PROVIDER_EXTENSION_POINT_ID))
				.thenReturn(point);
		when(point.getExtensions()).thenReturn(new IExtension[] { extension });
		when(extension.getConfigurationElements()).thenReturn(elements);
		platform = mockStatic(Platform.class);
		platform.when(Platform::getExtensionRegistry).thenReturn(extensionRegistry);
		registry = mockStatic(ApplicationServerRegistry.class);
		registry.when(ApplicationServerRegistry::get).thenReturn(mock(IApplicationServerSingleton.class));
	}

	private static IConfigurationElement element(String typeId, Object provider) throws CoreException {
		IConfigurationElement element = mock(IConfigurationElement.class);
		when(element.getAttribute(DebugClientHandler.SUPPORTED_DEBUG_CLIENT_TYPE_ID)).thenReturn(typeId);
		when(element.createExecutableExtension("class")).thenReturn(provider);
		return element;
	}

	@Test
	void clientIsCreatedByMatchingExtensionProvider() throws Exception {
		DebugClientHandler real = new DebugClientHandler();
		real.flagModelInitialised();
		ProviderHolder.provided = client(true);
		ProviderHolder.calls.set(0);
		mockExtensions(element("other", new TestProvider()), element("jsunit", new TestProvider()));

		IDebugClient created = real.getDebugClient(type);

		assertSame(ProviderHolder.provided, created);
		assertEquals(1, ProviderHolder.calls.get(), "only the provider of the requested type is used");
		verify(created).setCurrent(null);
	}

	@Test
	void providerThatFailsToInstantiateGivesNoClient() throws Exception {
		DebugClientHandler real = new DebugClientHandler();
		IConfigurationElement failing = mock(IConfigurationElement.class);
		when(failing.getAttribute(DebugClientHandler.SUPPORTED_DEBUG_CLIENT_TYPE_ID)).thenReturn("jsunit");
		doThrow(mock(CoreException.class)).when(failing).createExecutableExtension("class");
		mockExtensions(failing);

		assertNull(real.getDebugClient(type));
	}

	@Test
	void noMatchingExtensionGivesNoClient() throws Exception {
		DebugClientHandler real = new DebugClientHandler();
		mockExtensions(element("other", new TestProvider()));

		assertNull(real.getDebugClient(type));
	}
}
