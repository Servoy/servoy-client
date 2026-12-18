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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.ISolutionSecurityManager.SecurityAccessInfo;
import com.servoy.j2db.ISolutionSecurityManager.TableAndFormSecurityAccessInfo;
import com.servoy.j2db.dataprocessing.IClientHost;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.server.shared.IApplicationServer;
import com.servoy.j2db.server.shared.IApplicationServerAccess;
import com.servoy.j2db.server.shared.IUserManager;
import com.servoy.j2db.testutils.InMemRepository;
import com.servoy.j2db.util.PersistIdentifier;
import com.servoy.j2db.util.UUID;

/**
 * The security of a logged in client
 * ({@link ClientState#loadSecuritySettings}): the groups of the user come from
 * the client info or else from the user manager, the access of the solution and
 * its modules is asked for those groups and kept by the flattened solution, a
 * client without a user gets no security, and clearing the login form pushes
 * the client info and loads the security.
 */
@SuppressWarnings("nls")
class ClientStateSecurityTest {
	private TestClientState client;
	private final List<String> calls = new ArrayList<>();
	private final Map<String, java.util.function.Function<Object[], Object>> userManagerAnswers = new HashMap<>();
	private Solution main;
	private Solution module;
	private Form orders;
	private FlattenedSolution root;

	private <T> T proxy(Class<T> type, Map<String, java.util.function.Function<Object[], Object>> answers) {
		return type.cast(
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { type }, (p, method, args) -> {
					calls.add(method.getName());
					java.util.function.Function<Object[], Object> answer = answers.get(method.getName());
					if (answer != null)
						return answer.apply(args);
					return method.getReturnType() == boolean.class ? Boolean.FALSE : null;
				}));
	}

	@BeforeEach
	void setUp() throws Exception {
		main = InMemRepository.newSolution("crm");
		module = InMemRepository.newSolution("common");
		orders = main.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(10, 10));
		main.setModulesNames("common");
		root = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { main, module });
			}
		};

		IUserManager userManager = proxy(IUserManager.class, userManagerAnswers);
		IRepository repository = proxy(IRepository.class, Map.of());
		IApplicationServerAccess access = proxy(IApplicationServerAccess.class,
				Map.of("getUserManager", args -> userManager, "getRepository", args -> repository));
		IClientHost host = proxy(IClientHost.class, Map.of());
		client = new TestClientState();
		client.applicationServer = proxy(IApplicationServer.class,
				Map.of("getApplicationServerAccess", args -> access, "getClientHost", args -> host));
		client.getClientInfo().setClientId("c-1");
	}

	private void answerAccess(List<Object[]> asked) {
		userManagerAnswers.put("getSecurityAccessForTablesAndForms", args -> {
			asked.add(args);
			Map<String, Integer> forms = new HashMap<>();
			forms.put(PersistIdentifier.fromPersist(orders).toJSONString(), Integer.valueOf(IRepository.VIEWABLE));
			return new TableAndFormSecurityAccessInfo(new SecurityAccessInfo(new HashMap<>(), Set.of()),
					new SecurityAccessInfo(forms, Set.of()));
		});
	}

	@Test
	void theAccessOfTheSolutionAndItsModulesIsAskedForTheGroupsOfTheUser() throws Exception {
		client.getClientInfo().setUserUid("u-1");
		client.getClientInfo().setUserGroups(new String[] { "sales" });
		List<Object[]> asked = new ArrayList<>();
		answerAccess(asked);
		client.loadSecuritySettings(root);

		assertEquals(1, asked.size());
		Object[] args = asked.get(0);
		assertEquals("c-1", args[0]);
		assertArrayEquals(
				new UUID[] { main.getSolutionMetaData().getRootObjectUuid(),
						module.getSolutionMetaData().getRootObjectUuid() },
				(UUID[]) args[1], "the solution and its module");
		assertArrayEquals(new String[] { "sales" }, (String[]) args[3]);
		assertEquals(IRepository.VIEWABLE, root.getFormSecurityAccess(orders, 0), "kept by the flattened solution");
	}

	@Test
	void withoutGroupsInTheClientInfoTheUserManagerGivesThem() throws Exception {
		client.getClientInfo().setUserUid("u-1");
		userManagerAnswers.put("getUserGroups", args -> new String[] { "admins" });
		List<Object[]> asked = new ArrayList<>();
		answerAccess(asked);
		client.loadSecuritySettings(root);
		assertTrue(calls.contains("getUserGroups"));
		assertArrayEquals(new String[] { "admins" }, (String[]) asked.get(0)[3]);
	}

	@Test
	void aClientWithoutAUserGetsNoSecurity() throws Exception {
		List<Object[]> asked = new ArrayList<>();
		answerAccess(asked);
		client.loadSecuritySettings(root);
		assertTrue(asked.isEmpty());
		assertEquals(-1, root.getFormSecurityAccess(orders, 0), "no security loaded");
	}

	@Test
	void clearingTheLoginFormWithoutALoadedSolutionPushesTheClientInfoAndReportsTheFailure() throws Exception {
		client.getClientInfo().setUserUid("u-1");
		client.getClientInfo().setUserGroups(new String[] { "sales" });
		List<Object[]> asked = new ArrayList<>();
		answerAccess(asked);
		client.clearLoginForm();
		assertTrue(calls.contains("pushClientInfo"));
		assertEquals(List.of("Cannot load solution <unknown>"), client.errors, "no solution to load the security of");
	}
}
