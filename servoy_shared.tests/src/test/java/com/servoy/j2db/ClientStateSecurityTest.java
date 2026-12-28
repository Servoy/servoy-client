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
import static org.mockito.AdditionalMatchers.aryEq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.awt.Dimension;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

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
	private IUserManager userManager;
	private IClientHost host;
	private Solution main;
	private Solution module;
	private Form orders;
	private FlattenedSolution root;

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

		userManager = mock(IUserManager.class);
		IRepository repository = mock(IRepository.class);
		IApplicationServerAccess access = mock(IApplicationServerAccess.class);
		doReturn(userManager).when(access).getUserManager(any());
		doReturn(repository).when(access).getRepository();
		host = mock(IClientHost.class);
		IApplicationServer applicationServer = mock(IApplicationServer.class);
		doReturn(access).when(applicationServer).getApplicationServerAccess(any());
		doReturn(host).when(applicationServer).getClientHost();
		client = new TestClientState();
		client.applicationServer = applicationServer;
		client.getClientInfo().setClientId("c-1");
	}

	private void answerAccess() throws Exception {
		Map<String, Integer> forms = new HashMap<>();
		forms.put(PersistIdentifier.fromPersist(orders).toJSONString(), Integer.valueOf(IRepository.VIEWABLE));
		doReturn(new TableAndFormSecurityAccessInfo(new SecurityAccessInfo(new HashMap<>(), Set.of()),
				new SecurityAccessInfo(forms, Set.of()))).when(userManager)
						.getSecurityAccessForTablesAndForms(any(), any(), any(), any());
	}

	@Test
	void theAccessOfTheSolutionAndItsModulesIsAskedForTheGroupsOfTheUser() throws Exception {
		client.getClientInfo().setUserUid("u-1");
		client.getClientInfo().setUserGroups(new String[] { "sales" });
		answerAccess();
		client.loadSecuritySettings(root);

		ArgumentCaptor<UUID[]> solutions = ArgumentCaptor.forClass(UUID[].class);
		verify(userManager).getSecurityAccessForTablesAndForms(eq("c-1"), solutions.capture(), any(),
				aryEq(new String[] { "sales" }));
		assertArrayEquals(
				new UUID[] { main.getSolutionMetaData().getRootObjectUuid(),
						module.getSolutionMetaData().getRootObjectUuid() },
				solutions.getValue(), "the solution and its module");
		assertEquals(IRepository.VIEWABLE, root.getFormSecurityAccess(orders, 0), "kept by the flattened solution");
	}

	@Test
	void withoutGroupsInTheClientInfoTheUserManagerGivesThem() throws Exception {
		client.getClientInfo().setUserUid("u-1");
		doReturn(new String[] { "admins" }).when(userManager).getUserGroups("c-1", "u-1");
		answerAccess();
		client.loadSecuritySettings(root);
		verify(userManager).getSecurityAccessForTablesAndForms(any(), any(), any(),
				aryEq(new String[] { "admins" }));
	}

	@Test
	void aClientWithoutAUserGetsNoSecurity() throws Exception {
		answerAccess();
		client.loadSecuritySettings(root);
		verify(userManager, never()).getSecurityAccessForTablesAndForms(any(), any(), any(), any());
		assertEquals(-1, root.getFormSecurityAccess(orders, 0), "no security loaded");
	}

	@Test
	void clearingTheLoginFormWithoutALoadedSolutionPushesTheClientInfoAndReportsTheFailure() throws Exception {
		client.getClientInfo().setUserUid("u-1");
		client.getClientInfo().setUserGroups(new String[] { "sales" });
		answerAccess();
		client.clearLoginForm();
		verify(host).pushClientInfo(any(), any());
		assertEquals(List.of("Cannot load solution <unknown>"), client.errors, "no solution to load the security of");
	}
}
