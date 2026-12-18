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
import com.servoy.j2db.persistence.IRepository;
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
}
