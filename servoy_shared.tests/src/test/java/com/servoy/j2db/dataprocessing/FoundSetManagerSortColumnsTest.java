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

package com.servoy.j2db.dataprocessing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.base.query.IQueryConstants;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.QueryAggregate;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The sort columns that the foundset manager makes of a sort string
 * ({@link FoundSetManager#getSortColumns} and
 * {@link FoundSetManager#getSortColumn}): a column with its direction, an
 * aggregate, a column through a relation, an unknown column or relation is left
 * out, a global relation cannot be sorted on, and without valid columns the pk
 * sort is used.
 */
@SuppressWarnings("nls")
class FoundSetManagerSortColumnsTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Table orders;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "selected", IColumnTypes.INTEGER);
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orderData = new BufferedDataSet(new String[] { "pk", "name", "customerpk" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.INTEGER });
		fsm.insertToDataSource("orders", orderData, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		BufferedDataSet customerData = new BufferedDataSet(new String[] { "custpk", "city" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		fsm.insertToDataSource("customers", customerData, null,
				new WrappedObjectReference<String[]>(new String[] { "custpk" }), true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		orders = (Table) fsm.getTable("mem:orders");
		Table customers = (Table) fsm.getTable("mem:customers");
		Relation toCustomer = solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_customers", "mem:orders",
				"mem:customers", IQueryConstants.INNER_JOIN);
		toCustomer.createNewRelationItem(fsm, orders.getColumn("customerpk"), IBaseSQLCondition.EQUALS_OPERATOR,
				customers.getColumn("custpk"));
		Relation global = solution.createNewRelation(DummyValidator.INSTANCE, "selected_customer", null,
				"mem:customers", IQueryConstants.INNER_JOIN);
		global.createNewRelationItem(fsm,
				fsm.getApplication().getFlattenedSolution().getGlobalDataProvider("scopes.globals.selected"),
				IBaseSQLCondition.EQUALS_OPERATOR, customers.getColumn("custpk"));
		solution.createNewAggregateVariable(DummyValidator.INSTANCE, orders, "order_count", QueryAggregate.COUNT, "pk");
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private static String describe(List<SortColumn> columns) {
		return String.join(",",
				columns.stream().map(
						c -> c.getDataProviderID() + (c.getSortOrder() == SortColumn.DESCENDING ? " desc" : " asc"))
						.toList());
	}

	@Test
	void aSortStringBecomesColumnsWithTheirDirection() {
		assertEquals("name asc,pk desc", describe(fsm.getSortColumns(orders, "name, PK DESC")),
				"names are made lower case");
		assertEquals("name asc", describe(fsm.getSortColumns(orders, "name ascending")));
	}

	@Test
	void anAggregateAndARelatedColumnCanBeSortedOn() throws Exception {
		assertEquals("order_count asc", describe(fsm.getSortColumns(orders, "order_count")));
		SortColumn related = fsm.getSortColumn(orders, "orders_to_customers.city", true);
		assertNotNull(related);
		assertEquals("orders_to_customers.city", related.getDataProviderID());
		assertEquals("orders_to_customers", related.getRelations()[0].getName());
	}

	@Test
	void anUnknownColumnOrRelationIsLeftOutAndThePkSortIsUsedInstead() throws Exception {
		assertEquals("pk asc", describe(fsm.getSortColumns(orders, "missing desc")), "the default pk sort");
		assertEquals("pk asc", describe(fsm.getSortColumns(orders, null)));
		assertEquals("name asc", describe(fsm.getSortColumns(orders, "missing, name")));
		assertNull(fsm.getSortColumn(orders, "nowhere.city", false), "an unknown relation");
		assertNull(fsm.getSortColumn(orders, "orders_to_customers.missing", false),
				"an unknown column of the related table");
		assertNull(fsm.getSortColumn(null, "name", false));
		assertNull(fsm.getSortColumn(orders, null, false));
		assertTrue(fsm.getSortColumns((Table) null, "name").isEmpty());
	}

	@Test
	void aGlobalRelationOrOneOfAnotherTableCannotBeSortedOn() throws Exception {
		assertNull(fsm.getSortColumn(orders, "selected_customer.city", false), "a global relation");
		assertNull(fsm.getSortColumn(fsm.getTable("mem:customers"), "orders_to_customers.city", false),
				"the relation does not start at this table");
	}

	@Test
	void theSortOfADatasourceIsResolvedByItsName() throws Exception {
		assertEquals("name desc", describe(fsm.getSortColumns("mem:orders", "name desc")));
	}
}
