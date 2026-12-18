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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

import com.servoy.base.persistence.constants.IValueListConstants;
import com.servoy.j2db.dataprocessing.CustomValueList;
import com.servoy.j2db.dataprocessing.IClientHost;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IActiveSolutionHandler;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.RootObjectMetaData;
import com.servoy.j2db.persistence.RootObjectReference;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.server.shared.IApplicationServer;
import com.servoy.j2db.server.shared.IApplicationServerAccess;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * A client with an open solution ({@link ClientState}): an error goes to the
 * onError method of the solution, which can handle it or let the client report
 * it, and an error in the onError method is reported instead of the original
 * one; the items of a custom value list are set from a script, with their type
 * guessed when asked; a user that logs out closes a solution that needs a
 * login, after which a solution is chosen again; and shutting down closes the
 * solution.
 */
@SuppressWarnings("nls")
class ClientStateOpenSolutionTest {
	private Context cx;
	private Solution solution;
	private Form orders;
	private TestApplicationClientState client;
	private final List<String> serverCalls = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemRepository.newSolution("crm");
		solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "log", IColumnTypes.TEXT)
				.setDefaultValue("''");
		orders = form("orders");
		client = new TestApplicationClientState();
		IClientHost host = server(IClientHost.class);
		IRepository clientRepository = mock(IRepository.class);
		IApplicationServerAccess access = (IApplicationServerAccess) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { IApplicationServerAccess.class }, (proxy, method, args) -> {
					serverCalls.add(method.getName());
					if ("getRepository".equals(method.getName()))
						return clientRepository;
					return method.getReturnType() == boolean.class ? Boolean.FALSE : null;
				});
		client.applicationServer = (IApplicationServer) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { IApplicationServer.class }, (proxy, method, args) -> switch (method.getName()) {
				case "getClientHost" -> host;
				case "getApplicationServerAccess" -> access;
				default -> method.getReturnType() == boolean.class ? Boolean.FALSE : null;
				});
		client.getClientInfo().setClientId("c-1");
		client.setUseLoginSolution(false);
		IRepository repository = mock(IRepository.class);
		when(repository.getActiveSolutionModuleMetaDatas(solution.getSolutionMetaData().getRootObjectUuid()))
				.thenReturn(List.of(new RootObjectReference(solution.getSolutionMetaData(), 1)));
		IActiveSolutionHandler handler = mock(IActiveSolutionHandler.class);
		when(Boolean.valueOf(handler.haveRepositoryAccess())).thenReturn(Boolean.TRUE);
		when(handler.getRepository()).thenReturn(repository);
		when(handler.loadActiveSolutions(any(RootObjectMetaData[].class))).thenReturn(new Solution[] { solution });
		client.solutionHandler = handler;
		client.startManagers();
	}

	@AfterEach
	void tearDown() {
		J2DBGlobals.removeAllPropertyChangeListeners(client);
		Context.exit();
	}

	private <T> T server(Class<T> type) {
		return type.cast(
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
					serverCalls.add(method.getName());
					return method.getReturnType() == boolean.class ? Boolean.FALSE : null;
				}));
	}

	private Form form(String name) throws Exception {
		Form form = solution.createNewForm(DummyValidator.INSTANCE, null, name, null, false, new Dimension(100, 100));
		form.createNewPart(Part.BODY, 100);
		return form;
	}

	private ScriptMethod global(String name, String code) throws Exception {
		ScriptMethod method = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", name);
		method.setDeclaration(code);
		return method;
	}

	private void open() {
		assertTrue(client.loadSolutionsAndModules(solution.getSolutionMetaData()), client.errors.toString());
		J2DBGlobals.firePropertyChange(client, "solution", null, solution);
	}

	private String log() {
		Scriptable globals = client.getScriptEngine().getScopesScope().getGlobalScope("globals");
		return (String) Context.jsToJava(globals.get("log", globals), String.class);
	}

	@Test
	void anErrorGoesToTheOnErrorMethodWhichCanHandleIt() throws Exception {
		solution.setOnErrorMethodID(
				global("onError", "function onError(e) { scopes.globals.log = 'handled ' + e; return false; }")
						.getUUID().toString());
		open();
		client.handleException(null, new RuntimeException("boom"));
		assertTrue(log().startsWith("handled "), log());
		assertTrue(client.errors.isEmpty(), "handled: not reported " + client.errors);
	}

	@Test
	void anErrorThatTheOnErrorMethodDoesNotHandleIsReported() throws Exception {
		solution.setOnErrorMethodID(global("onError", "function onError(e) { return true; }").getUUID().toString());
		open();
		client.handleException("it failed", new RuntimeException("boom"));
		assertEquals(List.of("it failed"), client.errors);
	}

	@Test
	void anErrorInTheOnErrorMethodIsReportedInsteadOfTheOriginal() throws Exception {
		solution.setOnErrorMethodID(global("onError", "function onError(e) { throw 'again'; }").getUUID().toString());
		open();
		client.handleException("it failed", new RuntimeException("boom"));
		assertEquals(List.of("again (Global Scope Context: globals)"), client.errors,
				"the error of the onError method is reported by the script engine; the original one is not reported again");
	}

	@Test
	void withoutAnOnErrorMethodTheErrorIsReported() {
		open();
		client.handleException(null, new RuntimeException("outer", new IllegalStateException("the cause")));
		assertEquals(List.of("the cause"), client.errors);
	}

	@Test
	void theItemsOfACustomValueListAreSetFromAScript() throws Exception {
		ValueList colors = solution.createNewValueList(DummyValidator.INSTANCE, "colors");
		colors.setValueListType(IValueListConstants.CUSTOM_VALUES);
		colors.setCustomValues("red");
		ValueList sizes = solution.createNewValueList(DummyValidator.INSTANCE, "sizes");
		sizes.setValueListType(IValueListConstants.CUSTOM_VALUES);
		sizes.setCustomValues("small");
		open();
		client.setValueListItems("colors", new Object[] { "one", "two" }, new Object[] { "1", "2" }, true);
		CustomValueList list = (CustomValueList) com.servoy.j2db.component.ComponentFactory.getRealValueList(client,
				colors, false, java.sql.Types.OTHER, null, null);
		assertEquals(3, list.getSize(), "the empty value and the two items");
		assertEquals(Integer.valueOf(1), list.getRealElementAt(1), "numbers in text are guessed to be numbers");
		assertEquals(IColumnTypes.INTEGER, list.getValueType());
		assertTrue(list.isRuntimeChanged());

		client.setValueListItems("sizes", new Object[] { "a", "b" }, new Object[] { "x", null }, true);
		CustomValueList sizeList = (CustomValueList) com.servoy.j2db.component.ComponentFactory.getRealValueList(client,
				sizes, false, java.sql.Types.OTHER, null, null);
		assertEquals("x", sizeList.getRealElementAt(1), "not all numbers: kept as they are");
		client.setValueListItems("unknown", new Object[] { "a" }, null, true);
	}

	@Test
	void aUserThatLogsOutClosesASolutionThatNeedsALoginAndASolutionIsChosenAgain() throws Exception {
		open();
		solution.setMustAuthenticate(true);
		assertSame(solution, client.getSolution());
		RuntimeException noSolution = org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
				() -> client.handleClientUserUidChanged("u-1", null),
				"after the close a solution is chosen again, and the server offers none");
		assertEquals("Cannot open solution", noSolution.getMessage());
		assertNull(client.getSolution(), "logged out: closed");
		client.handleClientUserUidChanged(null, null);
	}

	@Test
	void shuttingDownClosesTheSolution() {
		open();
		client.shutDown(false);
		assertNull(client.getSolution());
		assertTrue(client.isShutDown());
		assertTrue(serverCalls.contains("unregister"), serverCalls.toString());
		assertFalse(client.calls.isEmpty());
	}
}
