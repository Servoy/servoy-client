package com.servoy.j2db.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;

import org.eclipse.dltk.rhino.dbgp.DBGPDebugger;
import org.eclipse.dltk.rhino.dbgp.DBGPStackManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mozilla.javascript.EvaluatorException;

import com.servoy.j2db.IDesignerCallback;
import com.servoy.j2db.IFormController;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IPersist;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.FormScope;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.SolutionScope;
import com.servoy.j2db.server.shared.ApplicationServerRegistry;
import com.servoy.j2db.server.shared.IApplicationServer;
import com.servoy.j2db.util.ILogLevel;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.Settings;

class DebugHeadlessClientTest {
	private MockedStatic<ApplicationServerRegistry> registry;
	private MockedConstruction<RemoteDebugScriptEngine> engines;
	private IDesignerCallback designerCallback;
	private DBGPDebugger debugger;
	private SolutionScope solutionScope;
	private DebugHeadlessClient client;

	/**
	 * Without a loaded solution the client hands out no script engine; the double
	 * hands out the engine the client itself creates.
	 */
	private static final class EngineExposingClient extends DebugHeadlessClient {
		private IExecutingEnviroment engine;

		EngineExposingClient(IDesignerCallback callback) throws Exception {
			super(null, null, null, null, null, null, callback);
		}

		@Override
		public IExecutingEnviroment getScriptEngine() {
			if (engine == null)
				engine = createScriptEngine();
			return engine;
		}
	}

	@BeforeEach
	void setUp() throws Exception {
		registry = ApplicationServerMocks.open(mock(IApplicationServer.class));
		debugger = mock(DBGPDebugger.class);
		solutionScope = mock(SolutionScope.class);
		engines = mockConstruction(RemoteDebugScriptEngine.class, (engine, ctx) -> {
			when(engine.getDebugger()).thenReturn(debugger);
			when(engine.getSolutionScope()).thenReturn(solutionScope);
		});
		designerCallback = mock(IDesignerCallback.class);
		client = new EngineExposingClient(designerCallback);
	}

	@AfterEach
	void tearDown() {
		// the settings are shared by all clients of the JVM: do not leak the forwarding
		// flag into other tests
		client.getSettings().remove(Settings.DISABLE_SERVER_LOG_FORWARDING_TO_DEBUG_CLIENT_CONSOLE);
		engines.close();
		registry.close();
	}

	private void enableErrorForwarding() {
		client.getSettings().setProperty(Settings.DISABLE_SERVER_LOG_FORWARDING_TO_DEBUG_CLIENT_CONSOLE, "true");
	}

	@Test
	void scriptEngineIsRemoteDebugEngineAndDesignerIsNotified() {
		IExecutingEnviroment engine = client.getScriptEngine();

		assertSame(engines.constructed().get(0), engine);
		verify(designerCallback).addScriptObjects(client, solutionScope);
	}

	@Test
	void formManagerIsDebugFormManager() {
		assertTrue(client.getFormManager() instanceof DebugHeadlessClient.DebugHeadlessFormManager);
	}

	@Test
	void normalOutputGoesToDebuggerStdout() {
		client.output("hello", ILogLevel.INFO);

		verify(debugger).outputStdOut("hello\n");
	}

	@Test
	void nullOutputIsShownAsNull() {
		client.stdoutToDebugger(null);

		verify(debugger).outputStdOut("<null>\n");
	}

	@Test
	void warningOutputGoesToStderrWhenForwardingIsEnabled() {
		enableErrorForwarding();

		client.output("careful", ILogLevel.WARNING);

		verify(debugger).outputStdErr(contains("careful"));
		verify(debugger, never()).outputStdOut(anyString());
	}

	@Test
	void errorsAreNotForwardedWhenForwardingIsDisabled() {
		client.errorToDebugger("hidden", new RuntimeException("x"));

		verify(debugger, never()).outputStdErr(anyString());
	}

	@Test
	void errorWithRhinoCauseShowsScriptStack() {
		enableErrorForwarding();
		EvaluatorException rhino = new EvaluatorException("rhino-problem");

		client.errorToDebugger("msg", new RuntimeException("wrapper", rhino));
		client.errorToDebugger(null, rhino);

		verify(debugger).outputStdErr(contains("msg\nrhino-problem"));
		verify(debugger, org.mockito.Mockito.times(2)).outputStdErr(contains("rhino-problem"));
	}

	@Test
	void errorWithExceptionShowsCause() {
		enableErrorForwarding();

		client.errorToDebugger("msg", new RuntimeException("outer", new IllegalStateException("the-cause")));

		verify(debugger).outputStdErr(contains("msg\n > java.lang.IllegalStateException: the-cause"));
	}

	@Test
	void errorWithServoyExceptionAppendsItsScriptStack() {
		enableErrorForwarding();
		ServoyException exception = new ServoyException(0) {
			@Override
			public String getScriptStackTrace() {
				return "at script.js:1";
			}
		};

		client.errorToDebugger("msg", exception);

		verify(debugger).outputStdErr(contains("at script.js:1"));
	}

	@Test
	void errorWithPlainDetailAppendsDetail() {
		enableErrorForwarding();

		client.errorToDebugger("msg", "some detail");
		client.errorToDebugger("only message", null);

		verify(debugger).outputStdErr("msg\nsome detail\n");
		verify(debugger).outputStdErr("only message\n");
	}

	@Test
	void reportToDebuggerRoutesByLevel() {
		client.reportToDebugger("info", false);
		client.reportToDebugger("error", true);

		verify(debugger).outputStdOut("info" + System.lineSeparator());
		verify(debugger).outputStdErr("error" + System.lineSeparator());
	}

	@Test
	void failedAssertionSuspendsDebugger() {
		DBGPStackManager stackManager = mock(DBGPStackManager.class);
		when(debugger.getStackManager()).thenReturn(stackManager);

		client.assertCondition(false, "must hold");

		verify(stackManager).sendSuspend("must hold");
	}

	@Test
	void passedAssertionDoesNotSuspendDebugger() {
		client.assertCondition(true, "fine");

		verify(debugger, never()).getStackManager();
	}

	@Test
	void jsErrorsAndWarningsAreForwardedWhenEnabled() {
		enableErrorForwarding();

		client.reportJSWarning("warn");
		client.reportJSWarning("warn2", null);

		verify(debugger).outputStdErr("warn\n");
		verify(debugger).outputStdErr("warn2\n");
	}

	@Test
	void checkForChangesWithNothingToDoReportsNoChange() {
		assertFalse(client.checkForChanges());

		client.show(mock(Form.class));
		assertFalse(client.checkForChanges(), "a form to show needs a loaded solution");
	}

	@Test
	void queuedChangesAreAppliedOnNextCheck() {
		IFormController controller = mock(IFormController.class);
		FormScope formScope = mock(FormScope.class);
		when(controller.getFormScope()).thenReturn(formScope);
		IPersist change = mock(IPersist.class);

		try (MockedStatic<DebugUtils> utils = mockStatic(DebugUtils.class)) {
			@SuppressWarnings("unchecked")
			Set<IFormController>[] result = new Set[] { Set.of(controller), Set.of() };
			utils.when(() -> DebugUtils.getScopesAndFormsToReload(any(), any())).thenReturn(result);

			client.refreshPersists(List.of(change));
			utils.verifyNoInteractions();
			assertTrue(client.checkForChanges());

			utils.verify(() -> DebugUtils.getScopesAndFormsToReload(client, List.of(change)));
			verify(formScope).reload();
			assertFalse(client.checkForChanges(), "the queue is empty after it was applied");
		}
	}

	@Test
	void i18nRefreshQueuesAllCachedForms() {
		assertFalse(client.checkForChanges());

		client.refreshForI18NChange(false);

		try (MockedStatic<DebugUtils> utils = mockStatic(DebugUtils.class)) {
			@SuppressWarnings("unchecked")
			Set<IFormController>[] none = new Set[] { Set.of(), Set.of() };
			utils.when(() -> DebugUtils.getScopesAndFormsToReload(any(), any())).thenReturn(none);
			assertTrue(client.checkForChanges());
		}
	}

	@Test
	void setCurrentWithoutLoadedSolutionKeepsClientUsable() {
		client.setCurrent(null);

		assertNull(client.getSolution());
		assertFalse(client.checkForChanges());
	}

	@Test
	void formManagerRegistersNewFormsAndForgetsDeletedOnes() {
		DebugHeadlessClient.DebugHeadlessFormManager manager = (DebugHeadlessClient.DebugHeadlessFormManager) client
				.getFormManager();
		Solution parent = mock(Solution.class);
		Form form = mock(Form.class);
		when(form.getName()).thenReturn("orders");
		org.mockito.Mockito.doReturn(parent).when(form).getParent();

		manager.updateForm(form);
		assertSame(form, manager.getPossibleForm("orders"));

		when(parent.getAllObjectsAsList()).thenReturn(List.of());
		manager.updateForm(form);
		assertNull(manager.getPossibleForm("orders"));
	}

	@Test
	void formManagerReRegistersRenamedForm() {
		DebugHeadlessClient.DebugHeadlessFormManager manager = (DebugHeadlessClient.DebugHeadlessFormManager) client
				.getFormManager();
		Solution parent = mock(Solution.class);
		Form form = mock(Form.class);
		when(form.getName()).thenReturn("old");
		org.mockito.Mockito.doReturn(parent).when(form).getParent();
		manager.addForm(form, false);
		when(parent.getAllObjectsAsList()).thenReturn(List.of(form));
		when(form.getName()).thenReturn("new");

		manager.updateForm(form);

		assertSame(form, manager.getPossibleForm("new"));
		assertNull(manager.getPossibleForm("old"));
		assertEquals(1, java.util.stream.StreamSupport.stream(
				java.util.Spliterators.spliteratorUnknownSize(manager.getPossibleFormNames(), 0), false).count());
	}
}
