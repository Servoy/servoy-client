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

package com.servoy.j2db.plugins;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.lang.reflect.Proxy;
import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.ModeManager;
import com.servoy.j2db.RuntimeWindowManager;
import com.servoy.j2db.TestFormManager;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.TestRuntimeWindow;
import com.servoy.j2db.util.Utils;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The client of a plugin ({@link ClientPluginAccessProvider}): a plugin runs a
 * global or a form method of the solution, waiting for it or not, its errors
 * come back to the plugin or go to the client, a server service is wrapped to
 * run on its own thread unless the setting says no, the current window is the
 * script window of the client, and value lists and user properties go to the
 * client.
 */
@SuppressWarnings("nls")
class ClientPluginAccessProviderTest {
	/** a server service of a plugin */
	public interface Echo extends Remote {
		String echo(String text) throws RemoteException;
	}

	private Context cx;
	private InMemFoundSetFixture fixture;
	private IApplication application;
	private TestFormManager formManager;
	private ModeManager modeManager;
	private RuntimeWindowManager windows;
	private ClientPluginAccessProvider access;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		FoundSetManager fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		items.addRow(new Object[] { Integer.valueOf(1), "bolt" });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Form orders = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", "mem:items", false,
				new Dimension(100, 100));
		orders.createNewPart(Part.BODY, 100);
		orders.createNewScriptMethod(DummyValidator.INSTANCE, "describe")
				.setDeclaration("function describe(prefix) { return prefix + foundset.getSize(); }");
		solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", "twice")
				.setDeclaration("function twice(x) { return x * 2; }");
		solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", "fail")
				.setDeclaration("function fail() { throw new Error('broken'); }");
		fixture.useRealScriptEngine();
		org.mockito.Mockito.doAnswer(invocation -> {
			((Runnable) invocation.getArgument(0)).run();
			return null;
		}).when((IApplication) fsm.getApplication()).invokeAndWait(org.mockito.ArgumentMatchers.any(Runnable.class));
		ScheduledExecutorService direct = (ScheduledExecutorService) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { ScheduledExecutorService.class }, (proxy, method, args) -> {
					if ("execute".equals(method.getName()))
						((Runnable) args[0]).run();
					return null;
				});
		when(((IApplication) fsm.getApplication()).getScheduledExecutor()).thenReturn(direct);
		application = (IApplication) fsm.getApplication();
		formManager = new TestFormManager(application);
		when(application.getFormManager()).thenReturn(formManager);
		modeManager = new ModeManager(application);
		when(application.getModeManager()).thenReturn(modeManager);
		com.servoy.j2db.cmd.ICmdManager commands = (com.servoy.j2db.cmd.ICmdManager) java.lang.reflect.Proxy
				.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { com.servoy.j2db.cmd.ICmdManager.class },
						(proxy, method, args) -> null);
		when(application.getCmdManager()).thenReturn(commands);
		windows = new RuntimeWindowManager(application) {
			@Override
			protected com.servoy.j2db.scripting.RuntimeWindow getMainApplicationWindow() {
				return null;
			}

			@Override
			protected com.servoy.j2db.scripting.RuntimeWindow createWindowInternal(String windowName, int type,
					com.servoy.j2db.scripting.RuntimeWindow parent) {
				return new TestRuntimeWindow(application, windowName, type, parent);
			}

			@Override
			protected List<String> getOrderedContainers() {
				return new ArrayList<>(formManager.getCreatedMainContainerKeys());
			}
		};
		when(application.getRuntimeWindowManager()).thenReturn(windows);
		for (Form form : Utils.iterate(application.getFlattenedSolution().getForms(false))) {
			formManager.addForm(form, false);
		}
		access = new ClientPluginAccessProvider(application);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void aPluginRunsAGlobalMethodAndGetsItsResult() throws Exception {
		Object result = access.executeMethod(null, "scopes.globals.twice", new Object[] { Integer.valueOf(21) }, false);
		assertEquals(42, ((Number) result).intValue(), "the scope comes from the method name");
		result = access.executeMethod("scopes.globals", "twice", new Object[] { Integer.valueOf(2) }, false);
		assertEquals(4, ((Number) result).intValue());
	}

	@Test
	void anErrorOrAnUnknownMethodComesBackToThePlugin() {
		Exception error = assertThrows(Exception.class,
				() -> access.executeMethod(null, "scopes.globals.fail", null, false));
		assertTrue(String.valueOf(error.getMessage()).contains("broken"), error.getMessage());
		IllegalArgumentException unknown = assertThrows(IllegalArgumentException.class,
				() -> access.executeMethod(null, "scopes.globals.missing", null, false));
		assertTrue(
				unknown.getMessage()
						.startsWith("global methodname: 'missing' didnt resolve to a method in the scope 'globals'"),
				unknown.getMessage());
		assertThrows(IllegalArgumentException.class, () -> access.executeMethod(null, null, null, false),
				"no method name");
	}

	@Test
	void anAsyncMethodGivesNothingBackAndItsErrorGoesToTheClient() throws Exception {
		assertNull(access.executeMethod(null, "scopes.globals.twice", new Object[] { Integer.valueOf(1) }, true));
		assertNull(access.executeMethod(null, "scopes.globals.fail", null, true));
		verify(application).handleException(
				contains("Exception calling global method 'fail' with arguments null in async mode on solution Test"),
				any(Exception.class));
	}

	@Test
	void aPluginRunsAFormMethodOnTheLoadedForm() throws Exception {
		Object result = access.executeMethod("orders", "describe", new Object[] { "size=" }, false);
		assertEquals("size=1", result, "the form is leased and its records loaded");
		IllegalArgumentException unknown = assertThrows(IllegalArgumentException.class,
				() -> access.executeMethod("missing", "describe", null, false));
		assertEquals("form: missing didnt resolve to a form in solution Test", unknown.getMessage());
	}

	@Test
	void withoutASolutionNothingRuns() throws Exception {
		when(Boolean.valueOf(application.isSolutionLoaded())).thenReturn(Boolean.FALSE);
		assertNull(access.executeMethod(null, "scopes.globals.twice", new Object[] { Integer.valueOf(1) }, false));
	}

	@Test
	void aServerServiceIsWrappedToRunOnItsOwnThreadUnlessTheSettingSaysNo() throws Exception {
		Echo echo = text -> "echo " + text;
		when(application.getServerService("echo")).thenReturn(echo);
		Remote wrapped = access.getRemoteService("echo");
		assertNotSame(echo, wrapped);
		assertEquals("echo hi", ((Echo) wrapped).echo("hi"));
		assertNull(access.getRemoteService("missing"));

		application.getSettings().setProperty("servoy.plugins.services.threaded", "false");
		assertSame(echo, new ClientPluginAccessProvider(application).getRemoteService("echo"));
	}

	@Test
	void theCurrentWindowIsTheScriptWindowOfTheClient() {
		assertNull(access.getCurrentRuntimeWindow(), "no current window and no main window");
		windows.setCurrentWindowName("tab2");
		IRuntimeWindow current = access.getCurrentRuntimeWindow();
		assertInstanceOf(TestRuntimeWindow.class, current);
		assertSame(current, access.getRuntimeWindow("tab2"));
	}

	@Test
	void valueListsAndUserPropertiesGoToTheClient() {
		access.setValueListItems("colors", new Object[] { "red" }, new Object[] { Integer.valueOf(1) });
		verify(application).setValueListItems("colors", new Object[] { "red" }, new Object[] { Integer.valueOf(1) },
				true);
		access.setValueListItems("sizes", new Object[] { "big" });
		verify(application).setValueListItems("sizes", new Object[] { "big" }, null, true);

		when(application.getUserPropertyNames()).thenReturn(new String[] { "theme" });
		when(application.getUserProperty("theme")).thenReturn("dark");
		assertEquals(Map.of("theme", "dark"), access.getUserProperties());
		access.setUserProperties(Map.of("lang", "nl"));
		verify(application).setUserProperty("lang", "nl");
		access.setUserProperties(null);
		when(application.getUserPropertyNames()).thenReturn(null);
		assertTrue(access.getUserProperties().isEmpty());
	}

	@Test
	void theOtherCallsGoToTheClient() throws Exception {
		assertEquals("Test", access.getSolutionName());
		assertSame(application, access.getApplication());
		assertSame(application.getSettings(), access.getSettings());
		assertSame(application.getScheduledExecutor(), access.getExecutor());
		assertSame(application.getRuntimeProperties(), access.getRuntimeProperties());
		assertSame(formManager, access.getFormManager());
		assertSame(application.getFoundSetManager(), access.getDatabaseManager());
		assertTrue(access.getMediaURLStreamHandler() != null);
		List<String> outputs = new ArrayList<>();
		org.mockito.Mockito
				.doAnswer(invocation -> outputs.add(invocation.getArgument(0) + ":" + invocation.getArgument(1)))
				.when(application).output(any(), org.mockito.ArgumentMatchers.anyInt());
		access.output("hello");
		access.output("warn", com.servoy.j2db.util.ILogLevel.WARNING);
		assertEquals(List.of("hello:" + com.servoy.j2db.util.ILogLevel.INFO,
				"warn:" + com.servoy.j2db.util.ILogLevel.WARNING), outputs);
		access.reportError("msg", "detail");
		verify(application).reportError("msg", "detail");
		access.reportError(null, "msg2", "detail2");
		verify(application).reportError("msg2", "detail2");
		access.handleException("oops", new RuntimeException("x"));
		verify(application).handleException(org.mockito.ArgumentMatchers.eq("oops"), any(RuntimeException.class));
		access.reportWarningInStatus("careful");
		verify(application).reportWarningInStatus("careful");
		access.blockGUI("busy");
		verify(application).blockGUI("busy");
		access.releaseGUI();
		verify(application).releaseGUI();
		access.setStatusText("status");
		verify(application).setStatusText("status", null);
		access.showUrl("http://x", "_blank");
		verify(application).showURL("http://x", "_blank", null, 0, true);
		access.getI18NMessage("key", new Object[0]);
		verify(application).getI18NMessage(anyString(), any(Object[].class));
		access.getServer("_sv_inmem");
		assertEquals(com.servoy.j2db.ClientVersion.getVersion(), access.getVersion());
		assertEquals(com.servoy.j2db.ClientVersion.getReleaseNumber(), access.getReleaseNumber());
	}
}
