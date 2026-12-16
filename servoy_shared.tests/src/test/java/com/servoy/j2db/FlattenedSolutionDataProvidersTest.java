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

package com.servoy.j2db;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.awt.Point;
import java.sql.Types;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.base.persistence.IBaseColumn;
import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.base.query.IQueryConstants;
import com.servoy.j2db.dataprocessing.IFoundSetManagerInternal;
import com.servoy.j2db.dataprocessing.SQLGenerator;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.ColumnInfo;
import com.servoy.j2db.persistence.ColumnWrapper;
import com.servoy.j2db.persistence.ConstantDataProvider;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.EnumDataProvider;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IActiveSolutionHandler;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IDataProvider;
import com.servoy.j2db.persistence.IDataProviderLookup;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.Portal;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.RelationItem;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.persistence.RootObjectMetaData;
import com.servoy.j2db.persistence.RootObjectReference;
import com.servoy.j2db.persistence.ScriptCalculation;
import com.servoy.j2db.persistence.ScriptVariable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.SolutionMetaData;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.persistence.TableNode;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.query.ISQLTableJoin;
import com.servoy.j2db.query.QueryJoin;
import com.servoy.j2db.testutils.InMemRepository;
import com.servoy.j2db.util.UUID;

/**
 * The dataproviders a {@link FlattenedSolution} resolves: global, enum and
 * constant variables, related columns, the columns and calculations of a table,
 * the dataprovider lookups of forms, portals and the solution, the internal
 * relation that sorts on a value list, and loading and closing a solution
 * through an {@link IActiveSolutionHandler}.
 */
@SuppressWarnings("nls")
class FlattenedSolutionDataProvidersTest {
	private static final String ORDERS = "db:/crm/orders";
	private static final String LINES = "db:/crm/lines";

	private Solution main;
	private FlattenedSolution flattened;
	private Table orders;
	private Table lines;
	private IServer server;

	@BeforeEach
	void setUp() throws Exception {
		main = InMemRepository.newSolution("crm");
		IRepository repository = mock(IRepository.class);
		when(repository.getDuplicateServerNames(org.mockito.ArgumentMatchers.anyString()))
				.thenAnswer(invocation -> new String[] { invocation.getArgument(0) });
		main.setRepository(repository);
		orders = table("orders", "id", "line_name");
		lines = table("lines", "order_id", "amount", "name");
		server = mock(IServer.class);
		when(server.getTable("orders")).thenReturn(orders);
		when(server.getTable("lines")).thenReturn(lines);
		main.getServerProxies().put("crm", server);
		flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { main });
			}
		};
	}

	private static Table table(String name, String... columns) {
		Table table = new Table("crm", name, true, ITable.TABLE, null, null);
		for (String column : columns) {
			Column c = new Column(table, column, ColumnType.getInstance(Types.INTEGER, 0, 0), true);
			ColumnInfo info = new ColumnInfo(true);
			info.setUUID(UUID.randomUUID());
			c.setColumnInfo(info);
			table.addColumn(c);
		}
		return table;
	}

	private Relation relation(String name, String primary, String foreign, String primaryDataProvider,
			String foreignColumn) throws Exception {
		Relation relation = main.createNewRelation(DummyValidator.INSTANCE, name, primary, foreign,
				IQueryConstants.INNER_JOIN);
		RelationItem item = (RelationItem) main.getChangeHandler().createNewObject(relation,
				IRepository.RELATION_ITEMS);
		item.setPrimaryDataProviderID(primaryDataProvider);
		item.setForeignColumnName(foreignColumn);
		item.setOperator(IBaseSQLCondition.EQUALS_OPERATOR);
		relation.addChild(item);
		return relation;
	}

	@Test
	void aGlobalVariableIsFoundByItsScope() throws Exception {
		ScriptVariable counter = main.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "counter",
				IColumnTypes.INTEGER);
		assertSame(counter, flattened.getGlobalDataProvider("scopes.globals.counter"));
		assertSame(counter, flattened.getGlobalDataProvider("globals.counter"));
		assertNull(flattened.getGlobalDataProvider("scopes.globals.missing"));
		assertNull(flattened.getGlobalDataProvider(null));

	}

	@Test
	void theValuesOfEnumAndConstantVariablesAreDataProviders() throws Exception {
		ScriptVariable status = main.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "status",
				IColumnTypes.MEDIA);
		status.setComment("/** @enum */");
		ScriptVariable limits = main.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "limits",
				IColumnTypes.MEDIA);
		limits.setComment("/** @constant */");
		main.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "plain", IColumnTypes.MEDIA);

		IDataProvider open = flattened.getGlobalDataProvider("scopes.globals.status.OPEN");
		assertInstanceOf(EnumDataProvider.class, open);
		assertEquals("scopes.globals.status.OPEN", open.getDataProviderID());
		IDataProvider max = flattened.getGlobalDataProvider("scopes.globals.limits.MAX");
		assertInstanceOf(ConstantDataProvider.class, max);
		assertEquals("scopes.globals.limits.MAX", max.getDataProviderID());
		assertNull(flattened.getGlobalDataProvider("scopes.globals.plain.X"), "neither an enum nor a constant");
	}

	@Test
	void aRelatedColumnIsWrappedWithItsRelations() throws Exception {
		Relation ordersToLines = relation("orders_to_lines", ORDERS, LINES, "id", "order_id");

		IDataProvider amount = flattened.getGlobalDataProvider("orders_to_lines.amount");
		ColumnWrapper wrapper = assertInstanceOf(ColumnWrapper.class, amount);
		assertSame(lines.getColumn("amount"), wrapper.getColumn());
		assertArrayEquals(new Relation[] { ordersToLines }, wrapper.getRelations());
		assertNull(flattened.getGlobalDataProvider("orders_to_lines.missing"));
		assertNull(flattened.getGlobalDataProvider("missing_relation.amount"));
		assertNull(flattened.getGlobalDataProvider("amount"), "not a global or related dataprovider");

		assertInstanceOf(ColumnWrapper.class, flattened.getGlobalDataProvider("orders_to_lines.name", true),
				"the server exists");
		relation("other_to_lines", "db:/other/x", "db:/other/lines", "id", "order_id");
		assertNull(flattened.getGlobalDataProvider("other_to_lines.amount", true), "quiet: the server is missing");
	}

	@Test
	void theDataProvidersOfATableAreItsColumnsAndCalculationsUnlessExcluded() throws Exception {
		lines.getColumn("name").getColumnInfo().setFlag(IBaseColumn.EXCLUDED_COLUMN, true);
		TableNode node = main.createNewTableNode(LINES);
		ScriptCalculation total = node.createNewScriptCalculation(DummyValidator.INSTANCE, "total", null, lines);

		assertSame(lines.getColumn("amount"), flattened.getDataProviderForTable(lines, "amount"));
		assertSame(total, flattened.getDataProviderForTable(lines, "total"));
		assertSame(lines.getColumn("name"), flattened.getDataProviderForTable(lines, "name"),
				"an excluded column is not in the map, but is still a column of the table");
		assertTrue(flattened.getAllDataProvidersForTable(lines).containsKey("amount"));
		assertTrue(!flattened.getAllDataProvidersForTable(lines).containsKey("name"), "excluded");
		assertNull(flattened.getDataProviderForTable(lines, "missing"));
		assertNull(flattened.getDataProviderForTable(null, "amount"));
		assertNull(flattened.getAllDataProvidersForTable(null));

		var cached = flattened.getAllDataProvidersForTable(lines);
		assertSame(cached, flattened.getAllDataProvidersForTable(lines));
		flattened.flushDataProvidersForTable(lines);
		assertNotSame(cached, flattened.getAllDataProvidersForTable(lines));
		cached = flattened.getAllDataProvidersForTable(lines);
		flattened.flushDataProvidersForPersist(total);
		assertNotSame(cached, flattened.getAllDataProvidersForTable(lines), "a changed calculation flushes its table");
	}

	@Test
	void formsPortalsAndTheSolutionHaveTheirOwnCachedLookup() throws Exception {
		relation("orders_to_lines", ORDERS, LINES, "id", "order_id");
		Form form = main.createNewForm(DummyValidator.INSTANCE, null, "orders", ORDERS, false, new Dimension(100, 100));
		ScriptVariable formVariable = form.createNewScriptVariable(DummyValidator.INSTANCE, "selected",
				IColumnTypes.INTEGER);
		Portal portal = form.createNewPortal("lines", new Point(0, 0));
		portal.setRelationName("orders_to_lines");
		Portal broken = form.createNewPortal("broken", new Point(0, 0));
		broken.setRelationName("missing");

		IDataProviderLookup formLookup = flattened.getDataproviderLookup(null, form);
		assertSame(orders, formLookup.getTable());
		assertSame(orders.getColumn("id"), formLookup.getDataProvider("id"));
		assertSame(formVariable, formLookup.getDataProvider("selected"));
		assertInstanceOf(ColumnWrapper.class, formLookup.getDataProvider("orders_to_lines.amount"));
		assertSame(formLookup, flattened.getDataproviderLookup(null, form), "cached");

		IFoundSetManagerInternal foundSetManager = mock(IFoundSetManagerInternal.class);
		when(foundSetManager.getTable(ORDERS)).thenReturn(lines);
		flattened.flushDataProviderLookups(form);
		assertSame(lines, flattened.getDataproviderLookup(foundSetManager, form).getTable(),
				"the table from the foundset manager");

		assertSame(lines, flattened.getDataproviderLookup(null, portal).getTable(),
				"the foreign table of the portal relation");
		assertNull(flattened.getDataproviderLookup(null, broken));
		IDataProviderLookup portalLookup = flattened.getDataproviderLookup(null, portal);
		flattened.flushDataProviderLookups(portal);
		assertNotSame(portalLookup, flattened.getDataproviderLookup(null, portal));

		ScriptVariable counter = main.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "counter",
				IColumnTypes.INTEGER);
		IDataProviderLookup solutionLookup = flattened.getDataproviderLookup(null, main);
		assertNull(solutionLookup.getTable());
		assertSame(counter, solutionLookup.getDataProvider("scopes.globals.counter"));
		assertNull(solutionLookup.getDataProvider("id"), "a solution has no table");
	}

	private ValueList valueList(String name, String dataSource, String relationName, int returnDataProviders)
			throws Exception {
		ValueList valueList = main.createNewValueList(DummyValidator.INSTANCE, name);
		valueList.setDataSource(dataSource);
		valueList.setRelationName(relationName);
		valueList.setDataProviderID1("name");
		valueList.setReturnDataProviders(returnDataProviders);
		return valueList;
	}

	@Test
	void aTableValueListGetsAnInternalRelationToSortOn() throws Exception {
		IFoundSetManagerInternal foundSetManager = mock(IFoundSetManagerInternal.class);
		when(foundSetManager.getTable(LINES)).thenReturn(lines);
		ValueList names = valueList("names", LINES, null, 1);

		Relation relation = flattened.getValuelistSortRelation(names, orders, "line_name", foundSetManager);
		assertEquals(Relation.INTERNAL_PREFIX + "VL-" + ORDERS + "-line_name-names-", relation.getName());
		assertEquals(ORDERS, relation.getPrimaryDataSource());
		assertEquals(LINES, relation.getForeignDataSource());
		assertEquals(IQueryConstants.LEFT_OUTER_JOIN, relation.getJoinType());
		ISQLTableJoin join = relation.getRuntimeProperty(Relation.RELATION_JOIN);
		QueryJoin queryJoin = assertInstanceOf(QueryJoin.class, join);
		assertEquals("orders", queryJoin.getPrimaryTable().getName());
		assertEquals("lines", queryJoin.getForeignTable().getName());
		assertSame(relation, flattened.getValuelistSortRelation(names, orders, "line_name", foundSetManager),
				"created once");
		assertSame(relation, flattened.getRelation(relation.getName()), "a relation of the solution model");
	}

	@Test
	void noSortRelationIsMadeWhenItCannotBeJoined() throws Exception {
		IFoundSetManagerInternal foundSetManager = mock(IFoundSetManagerInternal.class);
		when(foundSetManager.getTable(LINES)).thenReturn(lines);
		assertNull(flattened.getValuelistSortRelation(null, orders, "line_name", foundSetManager));
		assertNull(
				flattened.getValuelistSortRelation(valueList("a", LINES, null, 1), null, "line_name", foundSetManager));
		assertNull(flattened.getValuelistSortRelation(valueList("b", "db:/other/lines", null, 1), orders, "line_name",
				foundSetManager), "another server");
		assertNull(flattened.getValuelistSortRelation(valueList("c", "db:/crm/unknown", null, 1), orders, "line_name",
				foundSetManager), "an unknown table");
		assertNull(
				flattened.getValuelistSortRelation(valueList("d", LINES, null, 1), orders, "missing", foundSetManager),
				"no column");
		assertNull(flattened.getValuelistSortRelation(valueList("e", LINES, null, 0), orders, "line_name",
				foundSetManager), "no return dataprovider");
		ValueList otherColumn = valueList("f", LINES, null, 1);
		otherColumn.setDataProviderID1("missing");
		assertNull(flattened.getValuelistSortRelation(otherColumn, orders, "line_name", foundSetManager),
				"the return column is missing");
		assertNull(flattened.getValuelistSortRelation(valueList("g", null, "missing", 1), orders, "line_name",
				foundSetManager), "an unknown relation");
	}

	@Test
	void aRelatedValueListJoinsThroughItsRelation() throws Exception {
		relation("orders_to_lines", ORDERS, LINES, "id", "order_id");
		IFoundSetManagerInternal foundSetManager = mock(IFoundSetManagerInternal.class);
		when(foundSetManager.getTable(LINES)).thenReturn(lines);
		IApplication application = mock(IApplication.class);
		when(application.getSettings()).thenReturn(new java.util.Properties());
		SQLGenerator sqlGenerator = new SQLGenerator(application, false);
		when(foundSetManager.getSQLGenerator()).thenReturn(sqlGenerator);

		Relation relation = flattened.getValuelistSortRelation(valueList("related", null, "orders_to_lines", 1), orders,
				"line_name", foundSetManager);
		assertEquals(Relation.INTERNAL_PREFIX + "VL-" + ORDERS + "-line_name-orders_to_lines-related-",
				relation.getName());
		assertEquals(LINES, relation.getForeignDataSource());
		assertInstanceOf(ISQLTableJoin.class, relation.getRuntimeProperty(Relation.RELATION_JOIN));
	}

	private static IActiveSolutionHandler handler(IRepository repository) throws Exception {
		IActiveSolutionHandler handler = mock(IActiveSolutionHandler.class);
		when(Boolean.valueOf(handler.haveRepositoryAccess())).thenReturn(Boolean.TRUE);
		when(handler.getRepository()).thenReturn(repository);
		return handler;
	}

	@Test
	void aSolutionIsLoadedWithItsModulesThroughTheActiveSolutionHandler() throws Exception {
		Solution module = InMemRepository.newSolution("common");
		main.setModulesNames("common");
		SolutionMetaData metaData = main.getSolutionMetaData();
		IRepository repository = mock(IRepository.class);
		when(repository.getActiveSolutionModuleMetaDatas(metaData.getRootObjectUuid())).thenReturn(List
				.of(new RootObjectReference(metaData, 1), new RootObjectReference(module.getSolutionMetaData(), 1)));
		IActiveSolutionHandler handler = handler(repository);
		when(handler.loadActiveSolutions(any(RootObjectMetaData[].class))).thenReturn(new Solution[] { main, module });

		FlattenedSolution loaded = new FlattenedSolution(metaData, handler);
		assertSame(main, loaded.getSolution());
		assertSame(metaData, loaded.getMainSolutionMetaData());
		assertTrue(loaded.hasModule("common"));

		loaded.close(handler);
		verify(handler).saveActiveSolution(main);
		verify(handler).saveActiveSolution(module);
		assertNull(loaded.getSolution());
		assertNull(loaded.getMainSolutionMetaData());
		assertThrows(IllegalArgumentException.class, () -> loaded.setSolution(null, true, true, handler));
	}

	@Test
	void aModuleThatIsNotInTheRepositoryFailsTheLoad() throws Exception {
		SolutionMetaData metaData = main.getSolutionMetaData();
		IRepository repository = mock(IRepository.class);
		when(repository.getActiveSolutionModuleMetaDatas(metaData.getRootObjectUuid()))
				.thenReturn(List.of(new RootObjectReference("gone", UUID.randomUUID(), null, 1)));
		IActiveSolutionHandler handler = handler(repository);
		assertThrows(RepositoryException.class, () -> new FlattenedSolution(metaData, handler));
	}

	@Test
	void theLoginSolutionIsUsedUntilTheMainSolutionIsLoaded() throws Exception {
		Solution login = InMemRepository.newSolution("login");
		Form loginForm = login.createNewForm(DummyValidator.INSTANCE, null, "loginForm", null, false,
				new Dimension(10, 10));
		SolutionMetaData metaData = main.getSolutionMetaData();
		IActiveSolutionHandler handler = handler(mock(IRepository.class));
		when(handler.loadLoginSolutionAndModules(metaData)).thenReturn(new Solution[] { login });

		FlattenedSolution loading = new FlattenedSolution();
		loading.setSolution(metaData, true, false, handler);
		assertSame(login, loading.getSolution());
		assertSame(loginForm, loading.getForm("loginForm"));
		assertTrue(!loading.isMainSolutionLoaded());

		loading.clearLoginSolution(handler, null);
		verify(handler).saveActiveSolution(login);
		assertNull(loading.getSolution());
	}
}
