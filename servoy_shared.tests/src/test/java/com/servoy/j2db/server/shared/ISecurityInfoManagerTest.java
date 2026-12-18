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

package com.servoy.j2db.server.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.Point;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.ISolutionSecurityManager.TableAndFormSecurityAccessInfo;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Field;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.UUID;

/**
 * The shared security logic of a user manager ({@link ISecurityInfoManager}):
 * the access of a column or form element is added or replaced per group, a
 * missing group is made only when asked, an element is found in the form that
 * holds it, and the access of several groups is merged, with the elements that
 * not all groups set getting implicit access.
 */
@SuppressWarnings("nls")
class ISecurityInfoManagerTest {
	/**
	 * a manager that keeps its groups in a list and records what it is asked to
	 * check and write
	 */
	private static final class TestSecurityManager implements ISecurityInfoManager {
		final List<GroupSecurityInfo> groups = new ArrayList<>();
		final List<String> calls = new ArrayList<>();

		@Override
		public List<GroupSecurityInfo> getGroupInfos() {
			return groups;
		}

		@Override
		public void gatherUserManagerSecurityAccess(SecAccessGatherer<String> gatherer, String clientId,
				UUID[] solution_uuids, int[] releaseNumbers, String[] groupNames) {
			calls.add("gather " + clientId);
		}

		@Override
		public void checkForAdminUser(String clientId, String ownerUserId) {
			calls.add("admin " + clientId);
		}

		@Override
		public void writeSecurityInfoIfNeeded(String serverName, String tableName, boolean later) {
			calls.add("write " + serverName + "." + tableName);
		}

		@Override
		public void writeSecurityInfoIfNeeded(Form form, boolean later) {
			calls.add("write form " + form.getName());
		}
	}

	private TestSecurityManager manager;
	private Solution solution;
	private Form orders;
	private Field amount;
	private Form customers;

	@BeforeEach
	void setUp() throws Exception {
		manager = new TestSecurityManager();
		solution = InMemFoundSetFixture.newSolution("Test");
		orders = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(100, 100));
		amount = orders.createNewField(new Point(0, 0));
		customers = solution.createNewForm(DummyValidator.INSTANCE, null, "customers", null, false,
				new Dimension(100, 100));
		IRepository repository = (IRepository) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { IRepository.class },
				(proxy, method, args) -> "getActiveRootObject".equals(method.getName())
						&& solution.getUUID().equals(args[0]) ? solution : null);
		IApplicationServerSingleton server = (IApplicationServerSingleton) Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { IApplicationServerSingleton.class },
				(proxy, method, args) -> "getLocalRepository".equals(method.getName()) ? repository : null);
		assertTrue(ApplicationServerRegistry.setApplicationServerSingleton(server));
	}

	@AfterEach
	void tearDown() {
		ApplicationServerRegistry.destroy();
	}

	@Test
	void anAccessIsAddedOrReplacedByItsElement() {
		List<SecurityInfo> infos = new ArrayList<>();
		assertFalse(manager.setSecurityInfo(infos, "amount", 1), "added");
		assertTrue(manager.setSecurityInfo(infos, "amount", 3), "replaced");
		assertEquals(1, infos.size());
		assertEquals(3, infos.get(0).access);
	}

	@Test
	void aGroupIsFoundByName() {
		GroupSecurityInfo sales = new GroupSecurityInfo("sales");
		manager.groups.add(sales);
		assertSame(sales, manager.getGroupSecurityInfo("sales"));
		assertNull(manager.getGroupSecurityInfo("other"));
		assertNull(manager.getGroupSecurityInfo(null));
	}

	@Test
	void aTableAccessNeedsValidArgumentsAndAGroupThatExistsOrMayBeMade() throws Exception {
		manager.setTableSecurityAccess("c1", null, Integer.valueOf(1), "crm", "orders", "amount", true, true);
		manager.setTableSecurityAccess("c1", "sales", Integer.valueOf(1), "crm", "orders", "amount", false, true);
		assertTrue(manager.calls.isEmpty(), "invalid or not operational: nothing is checked or written");

		manager.setTableSecurityAccess("c1", "sales", Integer.valueOf(1), "crm", "orders", "amount", true, false);
		assertNull(manager.getGroupSecurityInfo("sales"), "the group is not made");
		assertEquals(List.of("admin c1"), manager.calls);

		manager.setTableSecurityAccess("c1", "sales", Integer.valueOf(2), "crm", "orders", "amount", true, true);
		GroupSecurityInfo sales = manager.getGroupSecurityInfo("sales");
		assertEquals(2, sales.tableSecurity.get("crm.orders").get(0).access);
		assertEquals(List.of("admin c1", "admin c1", "write crm.orders"), manager.calls);
	}

	@Test
	void aFormElementAccessIsKeptUnderTheFormThatHoldsTheElement() throws Exception {
		manager.setFormSecurityAccess("c1", "sales", Integer.valueOf(1), amount.getUUID().toString(), true, true,
				solution);
		GroupSecurityInfo sales = manager.getGroupSecurityInfo("sales");
		assertEquals(amount.getUUID().toString(), sales.formSecurity.get(orders.getUUID()).get(0).element_uid);
		assertFalse(sales.formSecurity.containsKey(customers.getUUID()));
		assertTrue(manager.calls.contains("write form orders"));

		manager.setFormSecurityAccess("c1", "sales", Integer.valueOf(1), UUID.randomUUID().toString(), true, true,
				solution);
		assertEquals(1, sales.formSecurity.size(), "an element of no form is not kept");
	}

	@Test
	void aFormElementAccessCanBeGivenWithItsForm() throws Exception {
		manager.setFormSecurityAccess("c1", "sales", Integer.valueOf(4), customers.getUUID(), "anything", true, true,
				solution);
		assertEquals(4, manager.getGroupSecurityInfo("sales").formSecurity.get(customers.getUUID()).get(0).access);
		manager.setFormSecurityAccess("c1", "sales", Integer.valueOf(4), UUID.randomUUID(), "anything", true, true,
				solution);
		assertEquals(1, manager.getGroupSecurityInfo("sales").formSecurity.size(), "an unknown form is not kept");
		manager.addFormSecurityAccess("missing", Integer.valueOf(1), "x", customers.getUUID());
		assertNull(manager.getGroupSecurityInfo("missing"), "adding to a group that does not exist does nothing");
	}

	@Test
	void anElementIsAChildOfTheFormThatHoldsIt() {
		assertTrue(manager.isElementChildOfForm(amount.getUUID().toString(), orders));
		assertFalse(manager.isElementChildOfForm(amount.getUUID().toString(), customers));
		assertTrue(manager.formIsChildOfPersist(solution, orders.getUUID()));
		assertFalse(manager.formIsChildOfPersist(solution, amount.getUUID()), "a field is not a form");
		assertFalse(manager.formIsChildOfPersist(solution, UUID.randomUUID()));
	}

	@Test
	void theAccessOfSeveralGroupsIsMergedAndWhatNotAllGroupsSetIsImplicit() throws Exception {
		String field = amount.getUUID().toString();
		manager.setFormSecurityAccess("c1", "sales", Integer.valueOf(1), field, true, true, solution);
		manager.setFormSecurityAccess("c1", "admins", Integer.valueOf(2), field, true, true, solution);
		manager.setTableSecurityAccess("c1", "sales", Integer.valueOf(1), "crm", "orders", "amount", true, true);
		manager.setTableSecurityAccess("c1", "sales", Integer.valueOf(4), "crm", "orders", "secret", true, true);
		manager.setTableSecurityAccess("c1", "admins", Integer.valueOf(8), "crm", "orders", "amount", true, true);

		TableAndFormSecurityAccessInfo access = manager.getSecurityAccessForTablesAndForms("c1",
				new UUID[] { solution.getUUID() }, new int[] { 1 }, new String[] { "sales", "admins" });
		assertEquals(Map.of(field, Integer.valueOf(3)),
				access.formSecurityAccessInfo().explicitIdentifierToAccessMap());
		assertTrue(access.formSecurityAccessInfo().implicitAccessIdentifiers().isEmpty(), "both groups set the field");
		assertEquals(Map.of("crm.orders.amount", Integer.valueOf(9), "crm.orders.secret", Integer.valueOf(4)),
				access.tableSecurityAccessInfo().explicitIdentifierToAccessMap());
		assertEquals(Set.of("crm.orders.secret"), access.tableSecurityAccessInfo().implicitAccessIdentifiers(),
				"only sales set it");
		assertTrue(manager.calls.contains("gather c1"), "the access the user manager keeps itself comes first");
	}

	@Test
	void oneGroupHasNoImplicitAccessAndAnUnknownSolutionGivesNoFormAccess() throws Exception {
		manager.setFormSecurityAccess("c1", "sales", Integer.valueOf(1), amount.getUUID().toString(), true, true,
				solution);
		manager.setTableSecurityAccess("c1", "sales", Integer.valueOf(1), "crm", "orders", "amount", true, true);
		TableAndFormSecurityAccessInfo one = manager.getSecurityAccessForTablesAndForms("c1",
				new UUID[] { solution.getUUID() }, new int[] { 1 }, new String[] { "sales" });
		assertEquals(1, one.formSecurityAccessInfo().explicitIdentifierToAccessMap().size());
		assertTrue(one.tableSecurityAccessInfo().implicitAccessIdentifiers().isEmpty());

		TableAndFormSecurityAccessInfo unknown = manager.getSecurityAccessForTablesAndForms("c1",
				new UUID[] { UUID.randomUUID() }, new int[] { 1 }, new String[] { "sales" });
		assertTrue(unknown.formSecurityAccessInfo().explicitIdentifierToAccessMap().isEmpty());
		assertTrue(unknown.tableSecurityAccessInfo().explicitIdentifierToAccessMap().isEmpty(),
				"a missing solution stops the gathering");
	}
}
