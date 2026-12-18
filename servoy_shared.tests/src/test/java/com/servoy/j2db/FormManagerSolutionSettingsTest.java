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
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import com.servoy.j2db.server.shared.IApplicationServer;
import com.servoy.j2db.server.shared.IApplicationServerAccess;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * A client opening and closing a solution with its form manager
 * ({@link FormManager#makeSolutionSettings} through
 * {@link ClientState#loadSolutionsAndModules} and
 * {@link ClientState#closeSolution}): the first form of the solution is shown,
 * or the first form that can be shown, the onOpen method runs with the startup
 * arguments, a login form is shown until a user logs in, a headless client
 * shows no form, and closing runs the onClose method, which can refuse it, and
 * hides and forgets all forms.
 */
@SuppressWarnings("nls")
class FormManagerSolutionSettingsTest {
	private Context cx;
	private Solution solution;
	private Form orders;
	private Form customers;
	private TestApplicationClientState client;
	private final List<String> serverCalls = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemRepository.newSolution("crm");
		solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "log", IColumnTypes.TEXT)
				.setDefaultValue("''");
		orders = form("orders");
		customers = form("customers");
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

	private FormController shown() {
		return (FormController) client.getFormManager().getCurrentMainShowingFormController();
	}

	@Test
	void theFirstFormOfTheSolutionIsShown() {
		solution.setFirstFormID(customers.getUUID().toString());
		open();
		assertNotNull(shown());
		assertEquals("customers", shown().getName());
		assertEquals(IModeManager.EDIT_MODE, client.getModeManager().getMode());
		assertTrue(client.calls.contains("loading false"));
	}

	@Test
	void withoutAFirstFormTheFirstFormThatCanBeShownIsShown() {
		open();
		assertNotNull(shown());
		assertTrue(List.of("orders", "customers").contains(shown().getName()), shown().getName());
	}

	@Test
	void theOnOpenMethodRunsWithTheStartupArguments() throws Exception {
		solution.setOnOpenMethodID(global("onOpen", "function onOpen(arg) { scopes.globals.log = 'opened ' + arg; }")
				.getUUID().toString());
		client.handleArguments(new String[] { "crm", "a:first" });
		open();
		assertEquals("opened first", log(), "the startup argument a: is the first argument");
		assertNotNull(shown(), "the first form after the onOpen method");
	}

	@Test
	void aLoginFormIsShownUntilAUserLogsIn() throws Exception {
		Form login = form("login");
		solution.setLoginFormID(login.getUUID().toString());
		solution.setMustAuthenticate(true);
		solution.setFirstFormID(orders.getUUID().toString());
		solution.setOnBeforeLoginMethodID(
				global("beforeLogin", "function beforeLogin() { scopes.globals.log = 'before login'; }").getUUID()
						.toString());
		client.setUseLoginSolution(true);
		open();
		assertEquals("login", shown().getName());
		assertEquals("before login", log(), "the onBeforeLogin method ran");
	}

	@Test
	void aHeadlessClientShowsNoForm() {
		client.applicationType = IApplication.HEADLESS_CLIENT;
		solution.setFirstFormID(orders.getUUID().toString());
		open();
		assertNull(shown());
		assertNotNull(client.getFormManager().getPossibleForm("orders"), "the forms are there for scripting");
	}

	@Test
	void closingRunsTheOnCloseMethodWhichCanRefuseIt() throws Exception {
		solution.setOnCloseMethodID(
				global("onClose", "function onClose(force) { return force; }").getUUID().toString());
		solution.setFirstFormID(orders.getUUID().toString());
		open();
		FormController shownOrders = shown();
		assertFalse(client.closeSolution(false, null), "refused by the onClose method");
		assertSame(solution, client.getSolution());
		assertTrue(client.closeSolution(true, null), "a forced close goes on");
		assertNull(client.getSolution());
		assertFalse(shownOrders.isFormVisible(), "the forms are hidden");
		assertTrue(client.getFormManager().getCachedFormControllers().isEmpty(), "and forgotten");
		assertTrue(serverCalls.contains("pushClientInfo"), "the server is told the solution is closed");
	}
}
