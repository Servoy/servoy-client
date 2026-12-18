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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.rmi.RemoteException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.EcmaError;
import org.mozilla.javascript.JavaScriptException;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.dataprocessing.DataServerProxy;
import com.servoy.j2db.dataprocessing.IClient;
import com.servoy.j2db.dataprocessing.IClientHost;
import com.servoy.j2db.dataprocessing.IDataServer;
import com.servoy.j2db.persistence.IActiveSolutionHandler;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.persistence.RootObjectMetaData;
import com.servoy.j2db.persistence.RootObjectReference;
import com.servoy.j2db.persistence.SolutionMetaData;
import com.servoy.j2db.server.shared.IApplicationServer;
import com.servoy.j2db.server.shared.IApplicationServerAccess;
import com.servoy.j2db.server.shared.IClientManager;
import com.servoy.j2db.server.shared.IUserManager;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.UUID;

/**
 * The state of a client without its user interface ({@link ClientState},
 * through {@link TestClientState}): the startup arguments, the login at the
 * application server, the solution that is chosen to load, the services of the
 * server, the registration of the client, its client infos, the logout and
 * shutdown, and the exceptions that scripts see.
 */
@SuppressWarnings("nls")
class ClientStateTest {
	/**
	 * a proxy of a server interface that keeps its calls and answers by method name
	 */
	private static <T> T server(Class<T> type, List<String> calls, Map<String, Function<Object[], Object>> answers) {
		return type.cast(java.lang.reflect.Proxy.newProxyInstance(ClientStateTest.class.getClassLoader(),
				new Class<?>[] { type }, (proxy, method, args) -> {
					calls.add(method.getName() + (args == null ? "" : " " + java.util.Arrays.toString(args)));
					Function<Object[], Object> answer = answers.get(method.getName());
					if (answer != null)
						return answer.apply(args);
					if (method.getReturnType() == boolean.class)
						return Boolean.FALSE;
					if (method.getReturnType() == int.class)
						return Integer.valueOf(0);
					return null;
				}));
	}

	private TestClientState client;
	private final List<String> serverCalls = new ArrayList<>();
	private final Map<String, Function<Object[], Object>> serverAnswers = new HashMap<>();
	private final Map<String, Function<Object[], Object>> hostAnswers = new HashMap<>();
	private final Map<String, Function<Object[], Object>> accessAnswers = new HashMap<>();

	@BeforeEach
	void setUp() {
		client = new TestClientState();
		IClientHost host = server(IClientHost.class, serverCalls, hostAnswers);
		IApplicationServerAccess access = server(IApplicationServerAccess.class, serverCalls, accessAnswers);
		serverAnswers.put("getClientHost", args -> host);
		serverAnswers.put("getApplicationServerAccess", args -> access);
		client.applicationServer = server(IApplicationServer.class, serverCalls, serverAnswers);
	}

	private static SolutionMetaData solution(String name) {
		return new SolutionMetaData(UUID.randomUUID(), name, IRepository.SOLUTIONS, 1, 1);
	}

	@Test
	void plainStartupArgumentsGiveTheSolutionMethodAndArgument() {
		client.handleArguments(new String[] { "system.property.x=1", "crm", "onOpen", "first" });
		assertEquals("crm", client.getPreferedSolutionNameToLoadOnInit());
		assertEquals("onOpen", client.getPreferedSolutionMethodNameToCall());
		assertArrayEquals(new Object[] { "first" }, client.getPreferedSolutionMethodArguments());
		assertNull(client.getClientInfo().getSpecialClientIndentifier());
		client.resetPreferedSolutionMethodNameToCall();
		assertNull(client.getPreferedSolutionMethodNameToCall());

		client.handleArguments(new String[] { "shop", "onStart" });
		assertEquals("shop", client.getPreferedSolutionNameToLoadOnInit());
		assertNull(client.getPreferedSolutionMethodArguments(), "no argument");

		client.handleArguments(new String[0]);
		assertNull(client.getPreferedSolutionNameToLoadOnInit(), "no arguments: no solution");
		assertEquals("onStart", client.getPreferedSolutionMethodNameToCall(),
				"the method stays for the life of the client");
	}

	@Test
	void namedStartupArgumentsAddTheirMapToTheArguments() {
		client.handleArguments(new String[] { "s:crm", "m:onOpen", "a:first", "CI:kiosk", "extra:yes" });
		assertEquals("crm", client.getPreferedSolutionNameToLoadOnInit());
		assertEquals("onOpen", client.getPreferedSolutionMethodNameToCall());
		Object[] arguments = client.getPreferedSolutionMethodArguments();
		assertEquals(2, arguments.length);
		assertEquals("first", arguments[0]);
		assertEquals("yes", ((Map<?, ?>) arguments[1]).get("extra"));
		assertEquals("kiosk", client.getClientInfo().getSpecialClientIndentifier());

		// "CI:x" is a named argument, so a client identifier always takes this way,
		// never the plain one
		client.handleArguments(new String[] { "crm", "CI:desk" });
		assertNull(client.getPreferedSolutionNameToLoadOnInit(),
				"a plain argument next to a named one is not the solution");
		assertEquals("desk", client.getClientInfo().getSpecialClientIndentifier());
	}

	@Test
	void aLoginKeepsTheUserOfTheClient() throws Exception {
		serverAnswers.put("login",
				args -> new ClientLogin("c-1", "u-1", "anna", new String[] { "sales" }, "{\"ok\":true}"));
		String jsReturn = client.authenticate(new com.servoy.j2db.Credentials("c-0", "auth", "login", "{}"));
		assertEquals("{\"ok\":true}", jsReturn);
		assertEquals("c-1", client.getClientID());
		assertEquals("u-1", client.getUserUID());
		assertEquals("anna", client.getUserName());
		assertEquals("auth", client.getClientInfo().getAuthenticatorType());

		serverAnswers.put("login", args -> new ClientLogin("c-1", null, null, null, "{}"));
		client.authenticate(new com.servoy.j2db.Credentials("c-1", "auth", "login", "{}"));
		assertNull(client.getUserUID(), "a login without user");
		assertNull(client.getClientInfo().getAuthenticatorType());

		serverAnswers.put("login", args -> null);
		assertNull(client.authenticate(new com.servoy.j2db.Credentials("c-1", "auth", "login", "{}")));
		assertNull(client.getUserUID());

		serverAnswers.put("login", args -> {
			throw new IllegalStateException(new RemoteException("down"));
		});
		assertThrows(IllegalStateException.class,
				() -> client.authenticate(new com.servoy.j2db.Credentials("c-1", "a", "m", "{}")));
	}

	@Test
	void theSolutionToLoadIsThePreferredOneTheOnlyOneOrTheSelectedOne() throws Exception {
		SolutionMetaData crm = solution("crm");
		SolutionMetaData shop = solution("shop");
		serverAnswers.put("getSolutionDefinition", args -> "crm".equals(args[0]) ? crm : null);
		serverAnswers.put("getSolutionDefinitions", args -> new SolutionMetaData[] { shop });
		client.handleArguments(new String[] { "crm" });
		assertSame(crm, client.selectSolutionToLoad());

		client.handleArguments(new String[] { "unknown" });
		assertSame(shop, client.selectSolutionToLoad(), "an unknown preferred solution: the only one");

		serverAnswers.put("getSolutionDefinitions", args -> new SolutionMetaData[] { crm, shop });
		client.selection = shop;
		assertSame(shop, client.selectSolutionToLoad());
		assertTrue(client.calls.contains("select from 2"));

		serverAnswers.put("getSolutionDefinitions", args -> new SolutionMetaData[0]);
		assertThrows(RuntimeException.class, client::selectSolutionToLoad, "no solutions");
		assertThrows(RuntimeException.class, client::selectAndOpenSolution, "not caught when opening either");

		serverAnswers.put("getSolutionDefinitions", args -> new SolutionMetaData[] { shop });
		client.selectAndOpenSolution();
		assertEquals("load shop", client.calls.get(client.calls.size() - 1));
	}

	@Test
	void theServicesOfTheServerNeedAClientId() throws Exception {
		IRepository repository = server(IRepository.class, serverCalls, Map.of());
		IDataServer dataServer = server(IDataServer.class, serverCalls, Map.of());
		IUserManager userManager = server(IUserManager.class, serverCalls, Map.of());
		accessAnswers.put("getRepository", args -> repository);
		accessAnswers.put("getDataServer", args -> dataServer);
		accessAnswers.put("getUserManager", args -> userManager);

		assertNull(client.getApplicationServerAccess(), "no client id yet");
		assertNull(client.getRepository());
		assertFalse(client.haveRepositoryAccess());
		assertNull(client.getUserManager());

		client.getClientInfo().setClientId("c-1");
		assertSame(repository, client.getRepository());
		assertTrue(client.haveRepositoryAccess());
		assertSame(dataServer, client.getDataServer());
		assertSame(userManager, client.getUserManager());
		assertSame(client.getUserManager(), client.getUserManager(), "made once");
		DataServerProxy proxy = client.getDataServerProxy();
		assertSame(dataServer, proxy.getEnclosingDataServer());
		assertSame(proxy, client.getDataServer(), "the proxy replaces the data server");
		assertSame(proxy, client.getDataServerProxy());

		java.rmi.Remote service = server(java.rmi.Remote.class, serverCalls, Map.of());
		serverAnswers.put("getRemoteService", args -> args[1].equals("pdf") ? service : null);
		assertSame(service, client.getServerService("pdf"));
		assertNull(client.getServerService("other"));
	}

	@Test
	void aClientIsRegisteredAtTheClientHost() throws Exception {
		hostAnswers.put("register", args -> new Object[] { "c-9", Integer.valueOf(IClientManager.REGISTER_OK) });
		IClient user = server(IClient.class, serverCalls, Map.of());
		assertTrue(client.registerClient(user));
		assertEquals("c-9", client.getClientID());
		assertTrue(client.getClientInfo().getLoginTimestamp() > 0);

		TestClientState maintenance = new TestClientState();
		maintenance.applicationServer = client.applicationServer;
		hostAnswers.put("register",
				args -> new Object[] { null, Integer.valueOf(IClientManager.REGISTER_FAILED_MAINTENANCE_MODE) });
		ServoyException e = assertThrows(ServoyException.class, () -> maintenance.registerClient(user));
		assertEquals(ServoyException.MAINTENANCE_MODE, e.getErrorCode());

		TestClientState noLicense = new TestClientState();
		noLicense.applicationServer = client.applicationServer;
		hostAnswers.put("register",
				args -> new Object[] { null, Integer.valueOf(IClientManager.REGISTER_FAILED_NO_MORE_LICENCES) });
		e = assertThrows(ServoyException.class, () -> noLicense.registerClient(user));
		assertEquals(ServoyException.NO_LICENSE, e.getErrorCode());

		TestClientState noHost = new TestClientState();
		e = assertThrows(ServoyException.class, () -> noHost.registerClient(user));
		assertEquals(ServoyException.InternalCodes.INVALID_RMI_SERVER_CONNECTION, e.getErrorCode());
	}

	@Test
	void theClientInfosArePushedToTheClientHost() {
		client.getClientInfo().setClientId("c-1");
		client.addClientInfo("first");
		client.addClientInfo("second");
		assertTrue(client.removeClientInfo("first"));
		assertFalse(client.removeClientInfo("missing"));
		client.removeAllClientInfo();
		assertEquals(5, serverCalls.stream().filter(call -> call.startsWith("pushClientInfo")).count());
		assertTrue(client.getClientInfo().getInfos().isEmpty());
	}

	@Test
	void aLogoutClearsTheUserAndLoadsASolutionAgain() throws Exception {
		serverAnswers.put("login", args -> new ClientLogin("c-1", "u-1", "anna", new String[0], "{}"));
		serverAnswers.put("getSolutionDefinitions", args -> new SolutionMetaData[] { solution("login") });
		client.authenticate(new com.servoy.j2db.Credentials(null, null, null, "{}"));
		client.logout(null);
		assertTrue(serverCalls.contains("logout [c-1]"));
		assertNull(client.getUserUID());
		assertNull(client.getUserName());
		assertEquals("load login", client.calls.get(client.calls.size() - 1),
				"after the logout a solution is chosen again");

		int before = client.calls.size();
		client.handleClientUserUidChanged(null, null);
		assertEquals(before, client.calls.size(), "no user before and after: nothing");
	}

	@Test
	void aShutdownSavesTheSettingsAndUnregistersTheClient() {
		client.getClientInfo().setClientId("c-1");
		assertFalse(client.isShutDown());
		client.shutDown(false);
		assertTrue(client.isShutDown());
		assertTrue(client.calls.contains("save settings"));
		assertTrue(client.calls.contains("unbind"));
		assertTrue(serverCalls.contains("unregister [c-1]"));
		assertNull(client.getClientInfo());
		assertNull(client.getClientID());
		assertNull(client.getUserUID());
		assertNull(client.getUserName());
		assertNull(client.getFoundSetManager(), "no foundset manager after the shutdown");
		assertNull(client.getEventsManager());
		client.selectAndOpenSolution();
		assertFalse(client.calls.stream().anyMatch(call -> call.startsWith("load")),
				"nothing is opened after the shutdown");
	}

	@Test
	void theExceptionThatScriptsSeeIsTheThrownValueOrTheServoyException() {
		Context cx = Context.enter();
		try {
			Scriptable scope = cx.initStandardObjects();
			JavaScriptException thrown = assertThrows(JavaScriptException.class,
					() -> cx.evaluateString(scope, "throw 'plain'", "t.js", 1, null));
			assertEquals("plain", ClientState.getScriptException(thrown));
			EcmaError error = assertThrows(EcmaError.class, () -> cx.evaluateString(scope, "null.x", "t.js", 1, null));
			assertSame(error, ClientState.getScriptException(error));
		} finally {
			Context.exit();
		}
		ServoyException servoy = new ServoyException(ServoyException.BAD_SQL_SYNTAX);
		assertSame(servoy, ClientState.getScriptException(new RuntimeException(new IllegalStateException(servoy))));
		RuntimeException plain = new RuntimeException("x");
		assertSame(plain, ClientState.getScriptException(plain));
	}

	@Test
	void anExceptionWithoutSolutionIsReportedWithTheMessageOfItsCause() {
		client.handleException(null, new RuntimeException("outer", new IllegalStateException("the real cause")));
		assertEquals(List.of("the real cause"), client.errors);
		client.handleException("own message", new RuntimeException("x"));
		assertEquals("own message", client.errors.get(1));
		client.handleException("ignored", new ExitScriptException("exit"));
		assertEquals(2, client.errors.size(), "an exit of a script is not an error");
	}

	@Test
	void invokeLaterNeverFails() {
		List<String> ran = new ArrayList<>();
		client.invokeLater(() -> ran.add("now"));
		client.invokeLater(() -> ran.add("immediate"), true);
		client.invokeLater(() -> {
			throw new IllegalStateException("broken");
		});
		assertEquals(List.of("now", "immediate"), ran);
	}

	@Test
	void theSimpleStateOfTheClient() {
		assertFalse(client.isSolutionLoaded());
		assertNull(client.getSolution());
		assertNull(client.getSolutionName());
		assertNull(client.getScriptEngine(), "no solution: no script engine");
		assertTrue(client.getRuntimeProperties().isEmpty());
		assertInstanceOf(EventsManager.class, client.getEventsManager());
		assertSame(client.getEventsManager(), client.getEventsManager());
		assertInstanceOf(MenuManager.class, client.createMenuManager());
		assertEquals(SolutionMetaData.SOLUTION, client.getSolutionTypeFilter());
		assertTrue(client.closeSolution(false, null), "nothing to close");
		assertSame(client.applicationServer, client.getApplicationServer());
	}

	/**
	 * a client that loads its solution through a mocked active solution handler and
	 * has a script engine without scripts
	 */
	private TestClientState loadingClient(com.servoy.j2db.persistence.Solution main,
			com.servoy.j2db.persistence.Solution module) throws Exception {
		IRepository repository = org.mockito.Mockito.mock(IRepository.class);
		org.mockito.Mockito
				.when(repository.getActiveSolutionModuleMetaDatas(main.getSolutionMetaData().getRootObjectUuid()))
				.thenReturn(List.of(new RootObjectReference(main.getSolutionMetaData(), 1),
						new RootObjectReference(module.getSolutionMetaData(), 1)));
		IActiveSolutionHandler handler = org.mockito.Mockito.mock(IActiveSolutionHandler.class);
		org.mockito.Mockito.when(Boolean.valueOf(handler.haveRepositoryAccess())).thenReturn(Boolean.TRUE);
		org.mockito.Mockito.when(handler.getRepository()).thenReturn(repository);
		org.mockito.Mockito
				.when(handler.loadActiveSolutions(org.mockito.ArgumentMatchers.any(RootObjectMetaData[].class)))
				.thenReturn(new com.servoy.j2db.persistence.Solution[] { main, module });
		Context cx = Context.enter();
		Scriptable topLevel;
		try {
			topLevel = cx.initStandardObjects();
		} finally {
			Context.exit();
		}
		com.servoy.j2db.scripting.IExecutingEnviroment[] engine = new com.servoy.j2db.scripting.IExecutingEnviroment[1];
		com.servoy.j2db.scripting.ScopesScope[] scopes = new com.servoy.j2db.scripting.ScopesScope[1];
		engine[0] = (com.servoy.j2db.scripting.IExecutingEnviroment) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { com.servoy.j2db.scripting.IExecutingEnviroment.class },
				(proxy, method, args) -> "getScopesScope".equals(method.getName()) ? scopes[0] : null);
		scopes[0] = new com.servoy.j2db.scripting.ScopesScope(topLevel, engine[0], null);
		TestClientState loading = new TestClientState() {
			@Override
			protected IActiveSolutionHandler createActiveSolutionHandler() {
				return handler;
			}

			@Override
			public com.servoy.j2db.scripting.IExecutingEnviroment getScriptEngine() {
				return getSolution() == null ? null : engine[0];
			}
		};
		loading.applicationServer = client.applicationServer;
		loading.getClientInfo().setClientId("c-1");
		loading.setUseLoginSolution(false);
		org.mockito.Mockito.verifyNoInteractions(repository);
		this.loadedHandler = handler;
		return loading;
	}

	private IActiveSolutionHandler loadedHandler;

	@Test
	void aSolutionIsLoadedWithItsModulesAndClosedAgain() throws Exception {
		com.servoy.j2db.persistence.Solution main = com.servoy.j2db.testutils.InMemRepository.newSolution("crm");
		com.servoy.j2db.persistence.Solution module = com.servoy.j2db.testutils.InMemRepository.newSolution("common");
		main.setModulesNames("common");
		TestClientState loading = loadingClient(main, module);
		assertTrue(loading.loadSolutionsAndModules(main.getSolutionMetaData()));
		assertTrue(loading.isSolutionLoaded());
		assertSame(main, loading.getSolution());
		assertEquals("crm", loading.getSolutionName());
		assertTrue(loading.getFlattenedSolution().hasModule("common"));
		assertEquals(main.getSolutionMetaData().getRootObjectUuid(), loading.getClientInfo().getOpenSolutionUUID());
		assertTrue(serverCalls.stream().anyMatch(call -> call.startsWith("pushClientInfo")),
				"the open solution is pushed");
		assertFalse(
				loading.loadSolutionsAndModules(
						com.servoy.j2db.testutils.InMemRepository.newSolution("other").getSolutionMetaData()),
				"another solution is not loaded while one is open");

		assertTrue(loading.closeSolution(true, null));
		assertNull(loading.getSolution());
		assertFalse(loading.isSolutionLoaded());
		assertNull(loading.getClientInfo().getOpenSolutionUUID());
		org.mockito.Mockito.verify(loadedHandler).saveActiveSolution(main);
		assertTrue(loading.closeSolution(true, null), "nothing open: nothing to close");
	}

	@Test
	void theArgumentsOfACloseAreTheStartupArgumentsOfTheNextSolution() throws Exception {
		com.servoy.j2db.persistence.Solution main = com.servoy.j2db.testutils.InMemRepository.newSolution("crm");
		TestClientState loading = loadingClient(main, com.servoy.j2db.testutils.InMemRepository.newSolution("common"));
		assertTrue(loading.loadSolutionsAndModules(main.getSolutionMetaData()));
		Context cx = Context.enter();
		try {
			Scriptable scope = cx.initStandardObjects();
			org.mozilla.javascript.NativeObject named = (org.mozilla.javascript.NativeObject) cx.evaluateString(scope,
					"({ a: 'first', b: 'second' })", "t.js", 1, null);
			assertTrue(loading.closeSolution(false, new Object[] { "shop", named, null }));
		} finally {
			Context.exit();
		}
		assertEquals("shop", loading.getPreferedSolutionNameToLoadOnInit());
		assertEquals("first&b=second", loading.getPreferedSolutionMethodNameToCall(),
				"a js object becomes its default argument and query");
		assertNull(loading.getSolution());
	}

	@Test
	void aSolutionThatIsNotFoundIsReported() throws Exception {
		com.servoy.j2db.persistence.Solution main = com.servoy.j2db.testutils.InMemRepository.newSolution("crm");
		TestClientState loading = loadingClient(main, com.servoy.j2db.testutils.InMemRepository.newSolution("common"));
		org.mockito.Mockito
				.when(loadedHandler.loadActiveSolutions(org.mockito.ArgumentMatchers.any(RootObjectMetaData[].class)))
				.thenThrow(new com.servoy.j2db.persistence.RepositoryException("gone"));
		assertFalse(loading.loadSolutionsAndModules(main.getSolutionMetaData()));
		assertEquals(1, loading.errors.size(), loading.errors.toString());
		assertNull(loading.getSolution());
	}
}
