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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.rmi.RemoteException;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mockito.MockedStatic;

import com.servoy.j2db.ApplicationException;
import com.servoy.j2db.FormController;
import com.servoy.j2db.IForm;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.IClientHost;
import com.servoy.j2db.dataprocessing.IFoundSetInternal;
import com.servoy.j2db.dataprocessing.IRecordInternal;
import com.servoy.j2db.persistence.InfoChannel;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.persistence.SolutionMetaData;
import com.servoy.j2db.plugins.IPluginManagerInternal;
import com.servoy.j2db.scripting.FormScope;
import com.servoy.j2db.server.shared.ApplicationServerRegistry;
import com.servoy.j2db.server.shared.IApplicationServer;
import com.servoy.j2db.server.shared.IApplicationServerSingleton;
import com.servoy.j2db.server.shared.IClientManager;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.Settings;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * Tests {@link SessionClient} through its public API. The application server is
 * replaced: {@link ApplicationServerRegistry} is mocked
 * statically on the test thread (the whole client lives on that thread), the
 * server, client host and plugin manager are Mockito mocks.
 * The foundset manager and the form manager are replaced by mocks in
 * {@link TestClient}, they need a real database / solution.
 */
class SessionClientTest {
	/**
	 * SessionClient with the two managers that need a real solution replaced by
	 * mocks.
	 */
	/** an inner class: the seams below are called by the constructor of SessionClient, when only the fields of the test exist yet */
	class TestClient extends SessionClient {
		TestClient(HttpServletRequest req) throws Exception {
			super(req, "user", "pass", "method", new Object[] { "arg" }, "mySolution");
		}

		@Override
		protected IApplicationServerSingleton getApplicationServerSingleton() {
			return singleton;
		}

		@Override
		protected IApplicationServer lookupApplicationServer() {
			if (lookupFailure != null) throw lookupFailure;
			return server;
		}

		@Override
		protected void createFoundSetManager() {
			foundSetManager = mock(FoundSetManager.class);
		}

		@Override
		protected com.servoy.j2db.IFormManagerInternal createFormManager() {
			return mock(HeadlessFormManager.class);
		}

		HeadlessFormManager formManager() {
			return (HeadlessFormManager) getFormManager();
		}
	}

	/** when set, the lookup of the application server fails with it */
	private RuntimeException lookupFailure;
	private IApplicationServerSingleton singleton;
	private IApplicationServer server;
	private IClientHost host;
	private TestClient client;

	@BeforeEach
	void setUp() throws Exception {
		singleton = mock(IApplicationServerSingleton.class);
		server = mock(IApplicationServer.class);
		host = mock(IClientHost.class);
		when(server.getClientHost()).thenReturn(host);
		when(host.register(any(), any()))
				.thenReturn(new Object[] { "client-1", Integer.valueOf(IClientManager.REGISTER_OK) });
		IPluginManagerInternal pm = mock(IPluginManagerInternal.class);
		when(pm.createEfficientCopy(any())).thenReturn(pm);
		when(singleton.getPluginManager()).thenReturn(pm);
	}

	private TestClient newClient() throws Exception {
		client = new TestClient(null);
		return client;
	}

	private HttpServletRequest requestWithSession(HttpSession session, Locale locale) {
		HttpServletRequest req = mock(HttpServletRequest.class);
		when(req.getSession()).thenReturn(session);
		when(req.getLocale()).thenReturn(locale);
		return req;
	}

	private FormController visibleForm(String name) {
		FormController fp = mock(FormController.class);
		when(fp.getName()).thenReturn(name);
		when(Boolean.valueOf(fp.isFormVisible())).thenReturn(Boolean.TRUE);
		return fp;
	}

	// ---- construction / registration

	@Test
	void constructionRegistersClientAndMarksItAsServerProcess() throws Exception {
		newClient();

		assertEquals("client-1", client.getClientID());
		assertEquals(SessionClient.HEADLESS_CLIENT, client.getApplicationType());
		assertEquals("Servoy Headless Client", client.getApplicationName());
		assertEquals(SessionClient.HEADLESS_CLIENT, client.getClientInfo().getApplicationType());
		assertEquals("mySolution", client.getClientInfo().getSolutionIntendedToBeLoaded());
		verify(singleton).setServerProcess("client-1");
		assertSame(server, client.getApplicationServer());
		assertInstanceOf(DummyRuntimeWindowManager.class, client.getRuntimeWindowManager());
		assertEquals("method", client.getPreferedSolutionMethodNameToCall());
		assertArrayEquals(new Object[] { "arg" }, client.getPreferedSolutionMethodArguments());
	}

	@Test
	void constructionSetsAjaxAndAnchorRuntimeProperties() throws Exception {
		Settings.getInstance().setProperty("servoy.webclient.useAjax.mySolution", "false");
		try {
			newClient();
			assertEquals("false", client.getRuntimeProperties().get("useAJAX"));
			assertEquals("true", client.getRuntimeProperties().get("enableAnchors"));
		} finally {
			Settings.getInstance().remove("servoy.webclient.useAjax.mySolution");
		}
	}

	@Test
	void constructionWithoutRequestUsesDefaultLocaleAndNoSession() throws Exception {
		newClient();
		assertNotNull(client.getLocale());
		assertNull(client.session);
	}

	@Test
	void constructionWithRequestTakesSessionAndLocaleAndGuessesMissingCountry() throws Exception {
		HttpSession session = mock(HttpSession.class);
		client = new TestClient(requestWithSession(session, new Locale("en")));

		assertSame(session, client.session);
		assertEquals("en", client.getLocale().getLanguage());
		assertFalse(client.getLocale().getCountry().isEmpty(),
				"a locale without country gets a country of the same language");
	}

	@Test
	void constructionKeepsLocaleThatHasACountry() throws Exception {
		client = new TestClient(requestWithSession(mock(HttpSession.class), Locale.GERMANY));
		assertEquals(Locale.GERMANY, client.getLocale());
	}

	@Test
	void registrationWithoutLicenseThrowsAndShutsTheClientDown() throws Exception {
		when(host.register(any(), any())).thenReturn(
				new Object[] { null, Integer.valueOf(IClientManager.REGISTER_FAILED_MAINTENANCE_MODE + 1000) });

		ApplicationException e = assertThrows(ApplicationException.class, this::newClient);
		assertEquals(ServoyException.NO_LICENSE, e.getErrorCode());
	}

	@Test
	void registrationInMaintenanceModeThrows() throws Exception {
		when(host.register(any(), any()))
				.thenReturn(new Object[] { null, Integer.valueOf(IClientManager.REGISTER_FAILED_MAINTENANCE_MODE) });

		ApplicationException e = assertThrows(ApplicationException.class, this::newClient);
		assertEquals(ServoyException.MAINTENANCE_MODE, e.getErrorCode());
	}

	@Test
	void registrationWithoutClientHostThrowsInvalidConnection() throws Exception {
		when(server.getClientHost()).thenReturn(null);

		ApplicationException e = assertThrows(ApplicationException.class, this::newClient);
		assertEquals(ServoyException.InternalCodes.INVALID_RMI_SERVER_CONNECTION, e.getErrorCode());
	}

	@Test
	void missingApplicationServerServiceIsReportedAndRegistrationFails() {
		lookupFailure = new IllegalStateException("no server");

		assertThrows(ApplicationException.class, this::newClient);
	}

	// ---- solution loading

	@Test
	void loadSolutionOfUnknownNameFails() throws Exception {
		newClient();
		when(server.getSolutionDefinition(eq("nope"), anyInt())).thenReturn(null);

		IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> client.loadSolution("nope"));
		assertTrue(e.getMessage().contains("nope"), "the message names the solution");
	}

	@Test
	void loadSolutionWrapsRemoteExceptionInRepositoryException() throws Exception {
		newClient();
		when(server.getSolutionDefinition(eq("remote"), anyInt())).thenThrow(new RemoteException("down"));

		assertThrows(RepositoryException.class, () -> client.loadSolution("remote"));
	}

	@Test
	void solutionTypeFilterAllowsServicesAndModules() throws Exception {
		newClient();
		int filter = client.getSolutionTypeFilter();
		assertEquals(SolutionMetaData.SERVICE, filter & SolutionMetaData.SERVICE);
		assertEquals(SolutionMetaData.MCP_SERVICE, filter & SolutionMetaData.MCP_SERVICE);
		assertEquals(SolutionMetaData.MODULE, filter & SolutionMetaData.MODULE);
		assertEquals(SolutionMetaData.PRE_IMPORT_HOOK, filter & SolutionMetaData.PRE_IMPORT_HOOK);
	}

	@Test
	void closeSolutionWithoutSolutionReturnsTrue() throws Exception {
		newClient();
		assertTrue(client.closeSolution(true));
		assertTrue(client.closeSolution(false, new Object[0]));
	}

	// ---- shutdown / validity

	@Test
	void shutDownMarksClientShutDownAndUnregisters() throws Exception {
		newClient();
		client.shutDown(true);

		assertTrue(client.isShutDown());
		verify(host).unregister("client-1");
		assertFalse(client.isValid());
	}

	@Test
	void valueUnboundShutsTheClientDown() throws Exception {
		newClient();
		client.valueBound(null);
		assertFalse(client.isShutDown());
		client.valueUnbound(null);
		assertTrue(client.isShutDown());
	}

	@Test
	void sessionPassivationShutsTheClientDown() throws Exception {
		newClient();
		client.sessionDidActivate(null);
		assertFalse(client.isShutDown());
		client.sessionWillPassivate(null);
		assertTrue(client.isShutDown());
	}

	@Test
	void isValidFollowsTheRegistrationOnTheServer() throws Exception {
		newClient();
		when(Boolean.valueOf(host.isRegistered("client-1"))).thenReturn(Boolean.TRUE);
		assertTrue(client.isValid());
		when(Boolean.valueOf(host.isRegistered("client-1"))).thenReturn(Boolean.FALSE);
		assertFalse(client.isValid());
	}

	@Test
	void isValidIsFalseWhenTheServerCannotBeAsked() throws Exception {
		newClient();
		when(Boolean.valueOf(host.isRegistered("client-1"))).thenThrow(new RemoteException("down"));
		assertFalse(client.isValid());
	}

	@Test
	void unregisteredClientInSessionInvalidatesTheHttpSession() throws Exception {
		HttpSession session = mock(HttpSession.class);
		client = new TestClient(requestWithSession(session, Locale.US));

		ServoyException notRegistered = new ServoyException(ServoyException.InternalCodes.CLIENT_NOT_REGISTERED);
		assertFalse(client.testClientRegistered(notRegistered));

		verify(session).invalidate();
		assertTrue(client.isShutDown());
	}

	@Test
	void unregisteredClientWithoutSessionOnlyReportsFalse() throws Exception {
		newClient();
		assertFalse(
				client.testClientRegistered(new ServoyException(ServoyException.InternalCodes.CLIENT_NOT_REGISTERED)));
		assertFalse(client.isShutDown());
	}

	@Test
	void otherExceptionsDoNotMeanUnregistered() throws Exception {
		newClient();
		assertTrue(client.testClientRegistered(new ServoyException(ServoyException.NO_LICENSE)));
		assertTrue(client.testClientRegistered("not a servoy exception"));
	}

	// ---- user properties (session based)

	@Test
	void userPropertiesAreStoredInTheHttpSession() throws Exception {
		HttpSession session = mock(HttpSession.class);
		client = new TestClient(requestWithSession(session, Locale.US));

		client.setUserProperty("p", "v");
		verify(session).setAttribute(Settings.USER + "p", "v");

		when(session.getAttribute(Settings.USER + "p")).thenReturn("v");
		assertEquals("v", client.getUserProperty("p"));

		client.setUserProperty("p", null);
		client.removeUserProperty("p");
		verify(session, org.mockito.Mockito.times(2)).removeAttribute(Settings.USER + "p");
	}

	@Test
	void userPropertyNamesCombineSessionAndDefaultProperties() throws Exception {
		HttpSession session = mock(HttpSession.class);
		when(session.getAttributeNames()).thenReturn(Collections.enumeration(List.of(Settings.USER + "a", "other")));
		client = new TestClient(requestWithSession(session, Locale.US));
		client.getDefaultUserProperties().put("d", "1");

		List<String> names = List.of(client.getUserPropertyNames());
		assertTrue(names.contains(Settings.USER + "a"));
		assertTrue(names.contains("d"));
		assertFalse(names.contains("other"), "only user properties of the session are listed");
	}

	@Test
	void removeAllUserPropertiesRemovesAllSessionAttributes() throws Exception {
		HttpSession session = mock(HttpSession.class);
		when(session.getAttributeNames()).thenReturn(Collections.enumeration(List.of("a", "b")));
		client = new TestClient(requestWithSession(session, Locale.US));

		client.removeAllUserProperties();

		verify(session).removeAttribute("a");
		verify(session).removeAttribute("b");
	}

	// ---- user properties (no session)

	@Test
	void userPropertiesWithoutSessionLiveInTheDefaultProperties() throws Exception {
		newClient();
		client.setUserProperty("p", "v");
		assertEquals("v", client.getUserProperty("p"));
		assertTrue(List.of(client.getUserPropertyNames()).contains("p"));

		client.setUserProperty("p", null);
		assertNull(client.getUserProperty("p"));

		client.setUserProperty("q", "w");
		client.removeUserProperty("q");
		assertNull(client.getUserProperty("q"));

		client.setUserProperty("r", "x");
		client.removeAllUserProperties();
		assertTrue(client.getDefaultUserProperties().isEmpty());
	}

	@Test
	void nullUserPropertyNameIsIgnored() throws Exception {
		newClient();
		assertNull(client.getUserProperty(null));
		client.setUserProperty(null, "v");
		client.removeUserProperty(null);
		assertEquals(0, client.getUserPropertyNames().length, "nothing was stored for a null name");
	}

	@Test
	void userPropertyValuesAreLimitedTo255Characters() throws Exception {
		newClient();
		client.setUserProperty("long", "x".repeat(300));
		assertEquals(255, client.getUserProperty("long").length());
	}

	// ---- client properties and simple behaviour

	@Test
	void clientPropertiesAreStored() throws Exception {
		newClient();
		assertNull(client.getClientProperty("k"));
		assertTrue(client.putClientProperty("k", "v"));
		assertEquals("v", client.getClientProperty("k"));
	}

	@Test
	void headlessClientHasNoUi() throws Exception {
		newClient();
		assertEquals(-1, client.getScreenSize().width);
		assertFalse(client.showURL("http://x", null, null, 0, false));
		assertEquals("f", client.generateBrowserFunction("f"));
		assertNull(client.createUrlBlobloaderBuilder("dp"));
		assertEquals("", client.getFormNameFor(null));
		assertTrue(client.isEventDispatchThread());
		assertNotNull(client.getPrintingRendererParent());
		assertSame(client.getPrintingRendererParent(), client.getPrintingRendererParent());
		assertNotNull(client.getPageFormat());
		client.looseFocus();
	}

	@Test
	void formElementsAreEditableInFindModeByDefaultAndCanBeChanged() throws Exception {
		newClient();
		assertTrue(client.isFormElementsEditableInFindMode());
		client.setFormElementsEditableInFindMode(false);
		assertFalse(client.isFormElementsEditableInFindMode());
	}

	@Test
	void outputGoesToTheOutputChannelWhenSet() throws Exception {
		newClient();
		InfoChannel channel = mock(InfoChannel.class);
		client.setOutputChannel(channel);

		client.output("hello", 3);
		client.output(null, 4);

		verify(channel).clientInfo("hello", 3);
		verify(channel).clientInfo("NULL", 4);
	}

	@Test
	void outputAfterRemovingTheChannelNoLongerReachesIt() throws Exception {
		newClient();
		InfoChannel channel = mock(InfoChannel.class);
		client.setOutputChannel(channel);
		client.output("first", 1);

		client.setOutputChannel(null);
		client.output("second", 2); // falls back to the default logging

		verify(channel).clientInfo("first", 1);
		verify(channel, never()).clientInfo(eq("second"), anyInt());
	}

	@Test
	void performanceDataIsNullWithoutALoadedSolution() throws Exception {
		newClient();
		assertNull(client.getPerformanceData());
	}

	@Test
	void scheduledExecutorIsCreatedOnceAndStoppedOnShutDown() throws Exception {
		newClient();
		java.util.concurrent.ScheduledExecutorService executor = client.getScheduledExecutor();
		assertNotNull(executor);
		assertSame(executor, client.getScheduledExecutor());

		client.shutDown(true);

		assertTrue(executor.isShutdown());
	}

	@Test
	@Timeout(10)
	void scheduledTasksRunWithTheClientAsServiceProvider() throws Exception {
		newClient();
		AtomicBoolean ran = new AtomicBoolean();
		client.getScheduledExecutor()
				.submit(() -> ran.set(com.servoy.j2db.J2DBGlobals.getThreadServiceProvider() == client)).get();
		assertTrue(ran.get());
	}

	// ---- invoke / locking

	@Test
	void invokeAndWaitRunsTheRunnableAndReleasesTheLock() throws Exception {
		newClient();
		AtomicInteger counter = new AtomicInteger();
		client.invokeAndWait(counter::incrementAndGet);
		client.doInvokeLater(counter::incrementAndGet);

		assertEquals(2, counter.get());
		assertFalse(client.isExecutionLocked());
	}

	@Test
	@Timeout(10)
	void invokeAndWaitOfAnInterruptedThreadSkipsTheRunnable() throws Exception {
		newClient();
		AtomicBoolean ran = new AtomicBoolean();
		AtomicBoolean interruptedAfter = new AtomicBoolean();
		Thread t = new Thread(() -> {
			Thread.currentThread().interrupt();
			client.invokeAndWait(() -> ran.set(true));
			interruptedAfter.set(Thread.currentThread().isInterrupted());
		});
		t.start();
		t.join();

		assertFalse(ran.get());
		assertTrue(interruptedAfter.get(), "the interrupt flag is preserved");
		assertFalse(client.isExecutionLocked());
	}

	@Test
	@Timeout(10)
	void discardWaitingInvocationsInterruptsWaitingThreads() throws Exception {
		newClient();
		java.util.concurrent.CountDownLatch holding = new java.util.concurrent.CountDownLatch(1);
		java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
		AtomicBoolean waiterRan = new AtomicBoolean();
		AtomicBoolean waiterInterrupted = new AtomicBoolean();

		Thread holder = new Thread(() -> client.invokeAndWait(() -> {
			holding.countDown();
			try {
				release.await();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}));
		holder.start();
		holding.await();

		Thread waiter = new Thread(() -> {
			client.invokeAndWait(() -> waiterRan.set(true));
			waiterInterrupted.set(Thread.currentThread().isInterrupted());
		});
		waiter.start();
		while (!client.isExecutionLocked() || waiter.getState() == Thread.State.NEW
				|| waiter.getState() == Thread.State.RUNNABLE) {
			Thread.onSpinWait();
		}

		client.discardWaitingInvocations();
		waiter.join();
		release.countDown();
		holder.join();

		assertFalse(waiterRan.get());
		assertTrue(waiterInterrupted.get());
	}

	// ---- executeMethod

	@Test
	void executeMethodRunsTheFunctionOnTheVisibleForm() throws Exception {
		newClient();
		FormController fp = visibleForm("f1");
		when(client.formManager().leaseFormPanel("f1")).thenReturn(fp);
		when(fp.executeFunction(eq("m"), any(), anyBoolean(), any(), anyBoolean(), any())).thenReturn("result");

		assertEquals("result", client.executeMethod("f1", "m", new Object[] { 1 }));
	}

	@Test
	void executeMethodUsesTheCurrentFormWhenNoneIsGiven() throws Exception {
		newClient();
		IForm current = mock(IForm.class);
		when(current.getName()).thenReturn("cur");
		when(client.formManager().getCurrentForm()).thenReturn(current);
		FormController fp = visibleForm("cur");
		when(client.formManager().leaseFormPanel("cur")).thenReturn(fp);
		when(fp.executeFunction(eq("m"), any(), anyBoolean(), any(), anyBoolean(), any())).thenReturn("fromCurrent");

		assertEquals("fromCurrent", client.executeMethod(null, "m", null));
	}

	@Test
	void executeMethodWithoutAnyFormFails() throws Exception {
		newClient();
		assertThrows(IllegalArgumentException.class, () -> client.executeMethod(null, "m", null));
	}

	@Test
	void executeMethodOnInvisibleFormFails() throws Exception {
		newClient();
		FormController fp = mock(FormController.class);
		when(client.formManager().leaseFormPanel("f1")).thenReturn(fp);

		assertThrows(IllegalStateException.class, () -> client.executeMethod("f1", "m", null));
	}

	@Test
	void executeMethodSwallowsOtherFailuresAndReturnsNull() throws Exception {
		newClient();
		FormController fp = visibleForm("f1");
		when(client.formManager().leaseFormPanel("f1")).thenReturn(fp);
		when(fp.executeFunction(anyString(), any(), anyBoolean(), any(), anyBoolean(), any()))
				.thenThrow(new UnsupportedOperationException("boom"));

		assertNull(client.executeMethod("f1", "m", null));
	}

	// ---- data providers

	private record Context(FormController form, FormScope scope, IRecordInternal record) {
	}

	private Context formWithRecord(String name) throws Exception {
		FormController fp = mock(FormController.class);
		FormScope scope = mock(FormScope.class);
		IFoundSetInternal foundset = mock(IFoundSetInternal.class);
		IRecordInternal record = mock(IRecordInternal.class);
		when(client.formManager().leaseFormPanel(name)).thenReturn(fp);
		when(Boolean.valueOf(fp.isShowingData())).thenReturn(Boolean.TRUE);
		when(fp.getFormScope()).thenReturn(scope);
		when(fp.getFoundSet()).thenReturn(foundset);
		when(Integer.valueOf(foundset.getSelectedIndex())).thenReturn(Integer.valueOf(-1));
		when(foundset.getRecord(0)).thenReturn(record);
		return new Context(fp, scope, record);
	}

	@Test
	void getDataProviderValueReadsFromTheRecordOfTheForm() throws Exception {
		newClient();
		Context ctx = formWithRecord("f1");
		when(ctx.record().getValue("dp")).thenReturn("value");

		assertEquals("value", client.getDataProviderValue("f1", "dp"));
	}

	@Test
	void getDataProviderValuePrefersAFormScopeVariable() throws Exception {
		newClient();
		Context ctx = formWithRecord("f1");
		when(Boolean.valueOf(ctx.scope().has(eq("var"), any()))).thenReturn(Boolean.TRUE);
		when(ctx.scope().get("var")).thenReturn("scoped");

		assertEquals("scoped", client.getDataProviderValue("forms.f1", "var"));
	}

	@Test
	void getDataProviderValueOfNullProviderIsNull() throws Exception {
		newClient();
		assertNull(client.getDataProviderValue("f1", null));
	}

	@Test
	void getDataProviderValueLoadsRecordsOfAFormThatIsNotShowingData() throws Exception {
		newClient();
		Context ctx = formWithRecord("f1");
		when(Boolean.valueOf(ctx.form().isShowingData())).thenReturn(Boolean.FALSE);

		client.getDataProviderValue("f1", "dp");

		verify(ctx.form()).loadAllRecords();
	}

	@Test
	void getDataProviderValueClearsTheFoundSetOfAFormThatWantsAnEmptyOne() throws Exception {
		newClient();
		Context ctx = formWithRecord("f1");
		when(Boolean.valueOf(ctx.form().isShowingData())).thenReturn(Boolean.FALSE);
		when(Boolean.valueOf(ctx.form().wantEmptyFoundSet())).thenReturn(Boolean.TRUE);
		IFoundSetInternal model = mock(IFoundSetInternal.class);
		when(ctx.form().getFormModel()).thenReturn(model);

		client.getDataProviderValue("f1", "dp");

		verify(model).clear();
		verify(ctx.form(), never()).loadAllRecords();
	}

	@Test
	void getDataProviderValueOfUnknownFormIsNull() throws Exception {
		newClient();
		// leaseFormPanel returns null: the NPE in the lookup is logged and no context
		// is found
		assertNull(client.getDataProviderValue("unknown", "dp"));
	}

	@Test
	void setDataProviderValueChangesTheRecordAndReturnsThePreviousValue() throws Exception {
		newClient();
		Context ctx = formWithRecord("f1");
		when(Boolean.valueOf(ctx.record().startEditing())).thenReturn(Boolean.TRUE);
		when(ctx.record().getValue("dp")).thenReturn("old");

		assertEquals("old", client.setDataProviderValue("f1", "dp", "new"));

		verify(ctx.record()).setValue("dp", "new");
	}

	@Test
	void setDataProviderValueChangesAFormScopeVariable() throws Exception {
		newClient();
		Context ctx = formWithRecord("f1");
		when(Boolean.valueOf(ctx.scope().has(eq("var"), any()))).thenReturn(Boolean.TRUE);
		when(ctx.scope().get("var")).thenReturn("old");

		assertEquals("old", client.setDataProviderValue("f1", "var", "new"));

		verify(ctx.scope()).put("var", "new");
		verify(ctx.record(), never()).setValue(anyString(), any());
	}

	@Test
	void setDataProviderValueDoesNothingWhenTheRecordCannotBeEdited() throws Exception {
		newClient();
		Context ctx = formWithRecord("f1");
		when(Boolean.valueOf(ctx.record().startEditing())).thenReturn(Boolean.FALSE);

		assertNull(client.setDataProviderValue("f1", "dp", "new"));

		verify(ctx.record(), never()).setValue(anyString(), any());
	}

	@Test
	void setDataProviderValueIgnoresAnInvalidValue() throws Exception {
		newClient();
		Context ctx = formWithRecord("f1");
		when(Boolean.valueOf(ctx.record().startEditing())).thenReturn(Boolean.TRUE);
		when(ctx.record().getValue("dp")).thenReturn("old");
		org.mockito.Mockito.doThrow(new IllegalArgumentException("bad")).when(ctx.record()).setValue("dp", "new");

		assertEquals("old", client.setDataProviderValue("f1", "dp", "new"));
	}

	@Test
	void setDataProviderValuesCountsTheChangedValues() throws Exception {
		newClient();
		Context ctx = formWithRecord("f1");
		when(Boolean.valueOf(ctx.record().startEditing())).thenReturn(Boolean.TRUE);
		when(ctx.record().getValue("same")).thenReturn("1");
		when(ctx.record().getValue("changed")).thenReturn("old");
		HttpServletRequest data = mock(HttpServletRequest.class);
		when(data.getParameterNames()).thenReturn(Collections.enumeration(List.of("same", "changed")));
		when(data.getParameter("same")).thenReturn("1");
		when(data.getParameter("changed")).thenReturn("new");

		assertEquals(1, client.setDataProviderValues("f1", data));
	}

	@Test
	void saveDataStopsEditingWithoutSaveErrorsEscalating() throws Exception {
		newClient();
		com.servoy.j2db.dataprocessing.IFoundSetManagerInternal fsm = client.getFoundSetManager();
		com.servoy.j2db.dataprocessing.EditRecordList editRecordList = mock(
				com.servoy.j2db.dataprocessing.EditRecordList.class);
		when(fsm.getEditRecordList()).thenReturn(editRecordList);

		client.saveData();

		verify(editRecordList).stopEditing(false);
	}

	// ---- main form / value lists

	@Test
	void setMainFormReturnsTrueWhenTheFormIsShown() throws Exception {
		newClient();
		FormController fp = mock(FormController.class);
		when(fp.getName()).thenReturn("f1");
		when(client.formManager().showFormInMainPanel("f1")).thenReturn(fp);

		assertTrue(client.setMainForm("f1"));
	}

	@Test
	void setMainFormOfUnknownFormFails() throws Exception {
		newClient();
		FormController other = mock(FormController.class);
		when(other.getName()).thenReturn("other");
		when(client.formManager().showFormInMainPanel("f1")).thenReturn(other);

		assertThrows(IllegalArgumentException.class, () -> client.setMainForm("f1"));
	}

	@Test
	void setMainFormReturnsFalseOnUnexpectedFailure() throws Exception {
		newClient();
		when(client.formManager().showFormInMainPanel("f1")).thenThrow(new UnsupportedOperationException("boom"));

		assertFalse(client.setMainForm("f1"));
	}

	@Test
	void getValueListItemsOfUnknownValueListIsNull() throws Exception {
		newClient();
		// the unknown value list is logged, the caller gets null
		assertNull(client.getValueListItems("f1", "nope"));
	}
}
