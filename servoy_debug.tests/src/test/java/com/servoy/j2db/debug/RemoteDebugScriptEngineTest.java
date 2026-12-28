package com.servoy.j2db.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.JavaMembers;
import org.mozilla.javascript.RhinoException;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.IDebugClient;
import com.servoy.j2db.J2DBGlobals;
import com.servoy.j2db.dataprocessing.IFoundSetManagerInternal;
import com.servoy.j2db.persistence.IScriptProvider;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.ScriptCalculation;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.plugins.IPluginManager;
import com.servoy.j2db.scripting.ScriptObjectRegistry;
import com.servoy.j2db.server.ngclient.NGClient;

class RemoteDebugScriptEngineTest {
	private IApplication application;
	private RemoteDebugScriptEngine engine;

	@BeforeEach
	void setUp() {
		application = mock(IApplication.class);
		engine = new RemoteDebugScriptEngine(application);
	}

	private static ScriptMethod method(String name, String declaration) {
		ScriptMethod method = mock(ScriptMethod.class);
		when(method.getDataProviderID()).thenReturn(name);
		when(method.getDeclaration()).thenReturn(declaration);
		return method;
	}

	@Test
	void compiledFunctionCanBeCalled() {
		ScriptMethod method = method("add", "function add(a, b) { return a + b; }");
		when(method.getSerializableRuntimeProperty(IScriptProvider.FILENAME)).thenReturn("scopes/globals.js");
		Context cx = Context.enter();
		try {
			Scriptable scope = cx.initStandardObjects();

			Function function = engine.compileFunction(method, scope);

			assertEquals(5.0, ((Number) function.call(cx, scope, scope, new Object[] { 2, 3 })).doubleValue());
			assertEquals("add", function.get("_methodname_", function));
		} catch (Exception e) {
			throw new AssertionError(e);
		} finally {
			Context.exit();
		}
	}

	@Test
	void syntaxErrorIsReportedToApplicationAndRethrown() {
		ScriptMethod method = method("broken", "function broken( { return ; }");
		Context cx = Context.enter();
		try {
			Scriptable scope = cx.initStandardObjects();

			assertThrows(RhinoException.class, () -> engine.compileFunction(method, scope));

			verify(application).reportJSError(
					org.mockito.ArgumentMatchers.startsWith("Compilation failed for method: broken"),
					any(RhinoException.class));
		} finally {
			Context.exit();
		}
	}

	@Test
	void recompilingCalculationWithoutLoadedTableScopeIsNotPossible() throws Exception {
		ScriptCalculation calculation = mock(ScriptCalculation.class);
		ITable table = mock(ITable.class);
		when(table.getDataSource()).thenReturn("db:/srv/tbl");
		when(calculation.getTable()).thenReturn(table);

		assertFalse(engine.recompileScriptCalculation(calculation));
	}

	@Test
	void recompilingInMemoryCalculationLooksUpTableInFoundSetManager() throws Exception {
		ScriptCalculation calculation = mock(ScriptCalculation.class);
		ITable table = mock(ITable.class);
		when(table.getDataSource()).thenReturn("mem:inmem");
		when(calculation.getTable()).thenReturn(table);
		IFoundSetManagerInternal foundSetManager = mock(IFoundSetManagerInternal.class);
		when(application.getFoundSetManager()).thenReturn(foundSetManager);

		assertFalse(engine.recompileScriptCalculation(calculation));

		verify(foundSetManager).getTable("mem:inmem");
	}

	@Test
	void recompilingCalculationWithoutTableFailsGracefully() {
		assertFalse(engine.recompileScriptCalculation(mock(ScriptCalculation.class)));
	}

	@Test
	void functionIsNotExecutedWhenNoSolutionIsLoaded() throws Exception {
		Function function = mock(Function.class);
		when(application.isSolutionLoaded()).thenReturn(false);

		assertNull(engine.executeFunction(function, mock(Scriptable.class), mock(Scriptable.class), new Object[0],
				false, false));

		verify(function, never()).call(any(), any(), any(), any());
	}

	@Test
	void functionIsExecutedWithApplicationAsServiceProvider() throws Exception {
		Function function = mock(Function.class);
		when(application.isSolutionLoaded()).thenReturn(true);
		when(application.getClientInfo()).thenReturn(mock(com.servoy.j2db.dataprocessing.ClientInfo.class));
		IPluginManager pluginManager = mock(IPluginManager.class);
		when(pluginManager.getClassLoader()).thenReturn(getClass().getClassLoader());
		when(application.getPluginManager()).thenReturn(pluginManager);
		when(application.getSettings()).thenReturn(new java.util.Properties());
		when(application.getSolution()).thenReturn(mock(com.servoy.j2db.persistence.Solution.class));
		Scriptable scope = mock(Scriptable.class);
		when(function.call(any(), eq(scope), eq(scope), any()))
				.thenAnswer(inv -> J2DBGlobals.getServiceProvider() == application ? "executed" : "wrong provider");

		Object result = engine.executeFunction(function, scope, scope, new Object[] { "a" }, false, true);

		assertEquals("executed", result);
		assertFalse(engine.isAWTSuspendedRunningScript());
	}

	@Test
	void withoutConnectionThereIsNoDebugger() {
		assertNull(engine.getDebugger());
		assertFalse(RemoteDebugScriptEngine.isConnected(0));
		assertFalse(engine.isAWTSuspendedRunningScript());
		RemoteDebugScriptEngine.stopExecutingCurrentFunction();
	}

	@Test
	void terminationOfDebuggerShutsDownTheClientOnItsEventThread() {
		NGClient client = mock(NGClient.class);
		RemoteDebugScriptEngine clientEngine = new RemoteDebugScriptEngine(client);

		clientEngine.debuggerTerminated();

		ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
		verify(client).invokeLater(task.capture());
		verify(client, never()).shutDown(true);
		task.getValue().run();
		verify(client).shutDown(true);
	}

	@Test
	void destroyWithoutDebuggerStillDestroysTheBaseEngine() {
		Scriptable toplevel = engine.getToplevelScope();
		Context cx = Context.enter();
		try {
			JavaMembers cached = ScriptObjectRegistry.getJavaMembers(java.util.ArrayList.class, toplevel);
			assertSame(cached, ScriptObjectRegistry.getJavaMembers(java.util.ArrayList.class, toplevel));

			engine.destroy();

			assertNotSame(cached, ScriptObjectRegistry.getJavaMembers(java.util.ArrayList.class, toplevel),
				"destroy of the base engine removes the cache entries of its scope");
		} finally {
			Context.exit();
		}
	}

	@Test
	void contextsOfDebugClientsAreTrackedAndOthersAreIgnored() {
		IDebugClient debugClient = mock(IDebugClient.class);
		IPluginManager pluginManager = mock(IPluginManager.class);
		when(debugClient.getPluginManager()).thenReturn(pluginManager);
		when(debugClient.getClientID()).thenReturn("debug-client");
		IApplication plainApplication = mock(IApplication.class);
		when(plainApplication.getClientID()).thenReturn("plain-client");

		try {
			J2DBGlobals.setServiceProvider(plainApplication);
			Context.enter();
			Context.exit();
			verify(plainApplication, never()).getPluginManager();

			J2DBGlobals.setServiceProvider(debugClient);
			Context.enter();
			Context.exit();
			verify(debugClient).getPluginManager();
			assertTrue(Context.getCurrentContext() == null);
		} finally {
			J2DBGlobals.setServiceProvider(null);
		}
		verify(debugClient, never()).isEventDispatchThread();
		verify(debugClient, never()).reportError(anyString(), any());
	}
}
