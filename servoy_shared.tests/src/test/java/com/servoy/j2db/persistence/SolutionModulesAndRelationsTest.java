/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2024 Servoy BV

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

package com.servoy.j2db.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.base.query.IQueryConstants;
import com.servoy.j2db.persistence.Solution.AUTHENTICATOR_TYPE;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * A {@link Solution} and its modules (by name, by uuid, with a release, the
 * login solution, recursively), how it authenticates, the datasources of a
 * table in duplicate servers, the relations it returns for a table and its
 * scope names.
 */
@SuppressWarnings("nls")
class SolutionModulesAndRelationsTest {
	private Solution solution;
	private IRepository repository;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		repository = mock(IRepository.class);
		when(repository.getDuplicateServerNames(anyString()))
				.thenAnswer(invocation -> new String[] { invocation.getArgument(0) });
		solution.setRepository(repository);
	}

	private Solution module(String name, int solutionType) throws Exception {
		Solution module = InMemRepository.newSolution(name);
		module.getSolutionMetaData().setSolutionType(solutionType);
		module.setRepository(repository);
		when(repository.getRootObjectMetaData(name, IRepository.SOLUTIONS)).thenReturn(module.getRootObjectMetaData());
		when(repository.getRootObjectMetaData(module.getUUID())).thenReturn(module.getRootObjectMetaData());
		when(repository.getActiveRootObject(module.getUUID())).thenReturn(module);
		return module;
	}

	@Test
	void modulesAreReferencedByNameOrUuidWithAnOptionalRelease() throws Exception {
		Solution common = module("common", SolutionMetaData.MODULE);
		Solution utils = module("utils", SolutionMetaData.MODULE);
		solution.setModulesNames("common;" + utils.getUUID() + ":4,unknown");

		List<RootObjectReference> modules = solution.getReferencedModules(null);

		assertEquals(3, modules.size());
		assertEquals("common", modules.get(0).getName());
		assertEquals(common.getUUID(), modules.get(0).getUuid());
		assertEquals(-1, modules.get(0).getReleaseNumber(), "no release given");
		assertEquals("utils", modules.get(1).getName(), "the name of a uuid reference comes from its metadata");
		assertEquals(4, modules.get(1).getReleaseNumber());
		assertEquals("unknown", modules.get(2).getName());
		assertNull(modules.get(2).getMetaData(), "a module that is not in the repository");

		Map<String, Solution> known = new HashMap<>();
		known.put("common", common);
		assertEquals(List.of("utils", "unknown"),
				solution.getReferencedModules(known).stream().map(RootObjectReference::getName).toList(),
				"already known modules are skipped");

		solution.setModulesNames(null);
		assertTrue(solution.getReferencedModules(null).isEmpty());
	}

	@Test
	void theModulesOfModulesAreCollectedOnce() throws Exception {
		Solution common = module("common", SolutionMetaData.MODULE);
		Solution utils = module("utils", SolutionMetaData.MODULE);
		solution.setModulesNames("common,utils");
		common.setModulesNames("utils");
		utils.setModulesNames("common");

		Map<String, Solution> all = solution.getReferencedModulesRecursive(new HashMap<>());

		assertEquals(Set.of("common", "utils"), all.keySet(), "a cycle is visited once");
		assertEquals(utils, all.get("utils"));
	}

	@Test
	void theLoginSolutionIsTheModuleOfTypeLoginSolution() throws Exception {
		module("common", SolutionMetaData.MODULE);
		module("login", SolutionMetaData.LOGIN_SOLUTION);
		module("other_login", SolutionMetaData.LOGIN_SOLUTION);
		solution.setModulesNames("common,login");
		assertEquals("login", solution.getLoginSolutionName());
		assertTrue(solution.requireAuthentication(), "a login solution needs authentication");

		solution.setLoginSolutionName("other_login");
		assertEquals("common,other_login", solution.getModulesNames(), "the old login solution is replaced");
		solution.setLoginSolutionName(null);
		assertEquals("common", solution.getModulesNames());
		assertNull(solution.getLoginSolutionName());
		assertFalse(solution.requireAuthentication());

		solution.setModulesNames("login");
		solution.setLoginSolutionName(null);
		assertNull(solution.getModulesNames(), "no modules left");
	}

	@Test
	void theAuthenticatorKeepsMustAuthenticateInSync() {
		assertEquals(AUTHENTICATOR_TYPE.NONE, solution.getAuthenticator());
		solution.setMustAuthenticate(true);
		assertEquals(AUTHENTICATOR_TYPE.DEFAULT, solution.getAuthenticator(),
				"the old property without an authenticator");

		solution.setAuthenticator(AUTHENTICATOR_TYPE.OAUTH);
		assertEquals(AUTHENTICATOR_TYPE.OAUTH, solution.getAuthenticator());
		assertTrue(solution.getMustAuthenticate(), "unchanged by another authenticator");
		solution.setAuthenticator(AUTHENTICATOR_TYPE.NONE);
		assertFalse(solution.getMustAuthenticate());
		solution.setAuthenticator(AUTHENTICATOR_TYPE.DEFAULT);
		assertTrue(solution.getMustAuthenticate());
		assertTrue(solution.requireAuthentication());
		solution.setAuthenticator(null);
		assertFalse(solution.getMustAuthenticate());
		assertEquals(AUTHENTICATOR_TYPE.NONE, solution.getAuthenticator());

		for (AUTHENTICATOR_TYPE type : AUTHENTICATOR_TYPE.values()) {
			assertEquals(type, AUTHENTICATOR_TYPE.get(type.getValue()));
		}
		assertNull(AUTHENTICATOR_TYPE.get(99));
	}

	@Test
	void aTableInDuplicateServersHasADatasourcePerServer() throws Exception {
		when(repository.getDuplicateServerNames("crm")).thenReturn(new String[] { "crm", "crm_copy" });
		Table orders = new Table("crm", "orders", true, ITable.TABLE, null, null);

		assertEquals(Set.of("db:/crm/orders", "db:/crm_copy/orders"),
				new HashSet<>(Solution.getTableDataSources(repository, orders)));
		assertEquals(List.of("db:/other/orders"), Solution.getTableDataSources(repository, "db:/other/orders"));
		assertEquals(List.of("mem:orders"), Solution.getTableDataSources(repository, "mem:orders"),
				"an in memory table");
		assertEquals(List.of("db:/crm/orders"), Solution.getTableDataSources(null, "db:/crm/orders"));
		assertNull(Solution.getTableDataSources(repository, (ITable) null));
		assertNull(Solution.getTableDataSources(repository, (String) null));

		assertTrue(Solution.areDataSourcesCompatible(repository, "db:/crm/orders", "db:/crm/orders"));
		assertTrue(Solution.areDataSourcesCompatible(repository, "db:/crm_copy/orders", "db:/crm/orders"));
		assertFalse(Solution.areDataSourcesCompatible(repository, "db:/other/orders", "db:/crm/orders"));
		assertFalse(Solution.areDataSourcesCompatible(repository, "db:/crm/orders", null));
	}

	private Relation relation(String name, String primary, String foreign, String primaryDataProvider)
			throws Exception {
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, name, primary, foreign,
				IQueryConstants.INNER_JOIN);
		RelationItem item = (RelationItem) solution.getChangeHandler().createNewObject(relation,
				IRepository.RELATION_ITEMS);
		item.setPrimaryDataProviderID(primaryDataProvider);
		item.setForeignColumnName("id");
		item.setOperator(IBaseSQLCondition.EQUALS_OPERATOR);
		relation.addChild(item);
		return relation;
	}

	private static List<String> names(Iterator<Relation> relations) {
		List<String> names = new ArrayList<>();
		relations.forEachRemaining(r -> names.add(r.getName()));
		return names;
	}

	@Test
	void theRelationsOfATableAreFilteredOnPrimaryOrForeignAndGlobal() throws Exception {
		relation("orders_to_lines", "db:/crm/orders", "db:/crm/lines", "order_id");
		relation("customers_to_orders", "db:/crm/customers", "db:/crm/orders", "customer_id");
		relation("by_scope", null, "db:/crm/orders", "globals.orderId");
		relation("by_literal", "db:/crm/lines", "db:/crm/orders", LiteralDataprovider.LITERAL_PREFIX + "1");
		Table orders = new Table("crm", "orders", true, ITable.TABLE, null, null);
		List<IPersist> children = solution.getAllObjectsAsList();

		assertEquals(List.of("orders_to_lines"),
				names(Solution.getRelations(repository, children, orders, true, true, false, false, false)));
		assertEquals(List.of("by_literal", "by_scope", "orders_to_lines"),
				names(Solution.getRelations(repository, children, orders, true, true, true, false, false)),
				"with the global relations, sorted");
		assertEquals(List.of("by_literal", "by_scope", "customers_to_orders"),
				names(Solution.getRelations(repository, children, orders, false, true, false, false, false)),
				"relations to the table");
		assertEquals(List.of("by_literal", "by_scope"),
				names(Solution.getRelations(repository, children, orders, false, true, false, true, false)));
		assertEquals(List.of("by_literal"),
				names(Solution.getRelations(repository, children, orders, false, true, false, false, true)));
		assertEquals(List.of("by_literal", "by_scope"),
				names(Solution.getRelations(repository, children, null, true, true, true, false, false)),
				"without a table only the global relations");
		assertEquals("orders_to_lines", solution.getRelation("orders_to_lines").getName());
		assertNull(solution.getRelation("missing"));
	}

	@Test
	void tableNodesAreFoundByDatasource() throws Exception {
		TableNode orders = solution.createNewTableNode("db:/crm/orders");
		solution.createNewTableNode("db:/crm/lines");
		Table ordersTable = new Table("crm", "orders", true, ITable.TABLE, null, null);

		Iterator<TableNode> byTable = solution.getTableNodes(ordersTable);
		assertEquals(orders, byTable.next());
		assertFalse(byTable.hasNext());
		Iterator<TableNode> byDataSource = solution.getTableNodes("db:/crm/orders");
		assertEquals(orders, byDataSource.next());
		assertFalse(byDataSource.hasNext());
		assertFalse(solution.getTableNodes((String) null).hasNext());
		assertFalse(solution.getTableNodes((ITable) null).hasNext());
	}

	@Test
	void theScopeNamesAreTheGlobalsAndTheScopesOfItsObjectsUnlessSetByTheDeveloper() throws Exception {
		solution.createNewScriptVariable(DummyValidator.INSTANCE, "app", "counter", IColumnTypes.INTEGER);
		solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "utils", "init");
		assertEquals(Set.of("globals", "app", "utils"), new HashSet<>(solution.getScopeNames()));

		solution.setRuntimeProperty(Solution.SCOPE_NAMES, new String[] { "fromFiles" });
		assertEquals(List.of("fromFiles"), List.copyOf(solution.getScopeNames()));
	}
}
