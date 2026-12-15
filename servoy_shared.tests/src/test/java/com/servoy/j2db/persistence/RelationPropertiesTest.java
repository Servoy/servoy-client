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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Types;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.base.query.IQueryConstants;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * What a {@link Relation} derives from its items: global and literal relations,
 * the scopes it uses, whether it can be used in a search or sort, its server
 * and table names, its html, its validity and the creation of its items; and
 * when two relations have the same content.
 */
@SuppressWarnings("nls")
class RelationPropertiesTest {
	private static final String ORDERS = "db:/crm/orders";
	private static final String LINES = "db:/crm/lines";

	private Solution solution;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
	}

	private Relation relation(String name, String primary, String foreign, String[]... items) throws Exception {
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, name, primary, foreign,
				IQueryConstants.INNER_JOIN);
		for (String[] item : items) {
			RelationItem relationItem = (RelationItem) solution.getChangeHandler().createNewObject(relation,
					IRepository.RELATION_ITEMS);
			relationItem.setPrimaryDataProviderID(item[0]);
			relationItem.setForeignColumnName(item[1]);
			relationItem.setOperator(item.length > 2 ? Integer.parseInt(item[2]) : IBaseSQLCondition.EQUALS_OPERATOR);
			relation.addChild(relationItem);
		}
		return relation;
	}

	@Test
	void aRelationOnScopeVariablesOrLiteralsIsGlobal() throws Exception {
		Relation byScope = relation("by_scope", null, LINES, new String[] { "scopes.app.orderId", "order_id" },
				new String[] { "globals.status", "status" });
		assertTrue(byScope.isGlobal());
		assertTrue(byScope.containsGlobal());
		assertTrue(byScope.usesScope("app"));
		assertTrue(byScope.usesScope("globals"));
		assertFalse(byScope.usesScope("other"));
		assertFalse(byScope.isLiteral());

		Relation literal = relation("literal", ORDERS, LINES,
				new String[] { LiteralDataprovider.LITERAL_PREFIX + "1", "status" });
		assertTrue(literal.isLiteral());
		assertTrue(literal.isGlobal());

		Relation plain = relation("orders_to_lines", ORDERS, LINES, new String[] { "order_id", "order_id" });
		assertFalse(plain.isGlobal());
		assertFalse(plain.containsGlobal());
		assertFalse(plain.usesScope("globals"), "only global relations use scopes");
		Relation mixed = relation("mixed", ORDERS, LINES, new String[] { "order_id", "order_id" },
				new String[] { "globals.status", "status" });
		assertFalse(mixed.isGlobal());
		assertTrue(mixed.containsGlobal());

		Relation empty = relation("empty", ORDERS, LINES);
		assertFalse(empty.isGlobal());
		assertFalse(empty.containsGlobal());
		assertFalse(empty.isLiteral());
	}

	@Test
	void serverAndTableNamesComeFromTheDataSources() throws Exception {
		Relation relation = relation("orders_to_lines", ORDERS, "db:/archive/lines",
				new String[] { "order_id", "order_id" });
		assertEquals("crm", relation.getPrimaryServerName());
		assertEquals("orders", relation.getPrimaryTableName());
		assertEquals("archive", relation.getForeignServerName());
		assertEquals("lines", relation.getForeignTableName());
		assertTrue(relation.isMultiServer());

		Relation global = relation("global", null, LINES, new String[] { "globals.id", "order_id" });
		assertNull(global.getPrimaryServerName());
		assertNull(global.getPrimaryTableName());
	}

	@Test
	void onlyASingleServerNonGlobalRelationIsUsableInSearchAndSort() throws Exception {
		Relation inner = relation("orders_to_lines", ORDERS, LINES, new String[] { "order_id", "order_id" });
		assertTrue(inner.isUsableInSearch());
		assertTrue(inner.isUsableInSort());

		Relation orNull = relation("or_null", ORDERS, LINES, new String[] { "order_id", "order_id",
				String.valueOf(IBaseSQLCondition.EQUALS_OPERATOR | IBaseSQLCondition.ORNULL_MODIFIER) });
		orNull.setJoinType(IQueryConstants.LEFT_OUTER_JOIN);
		assertTrue(orNull.isUsableInSearch());
		assertFalse(orNull.isUsableInSort(), "an outer join with an or-null modifier does not sort");
		orNull.setJoinType(IQueryConstants.INNER_JOIN);
		assertTrue(orNull.isUsableInSort());

		assertFalse(relation("multi", ORDERS, "db:/archive/lines", new String[] { "order_id", "order_id" })
				.isUsableInSearch());
		assertFalse(relation("global", null, LINES, new String[] { "globals.id", "order_id" }).isUsableInSort());
	}

	@Test
	void theHtmlListsTheTablesAndTheItems() throws Exception {
		Relation relation = relation("orders_to_lines", ORDERS, LINES, new String[] { "order_id", "order_id" },
				new String[] { "amount", "amount", String.valueOf(IBaseSQLCondition.LT_OPERATOR) });
		assertEquals("<b>orders_to_lines (crm)</b><pre><b>From: </b>crm - orders<br><b>To: </b>crm - lines<br><br>"
				+ "order_id <font color=\"red\">=</font> order_id<br>amount <font color=\"red\">&lt;</font> amount</pre>",
				relation.toHTML());
		assertTrue(relation("global", null, LINES, new String[] { "globals.id", "order_id" }).toHTML()
				.contains("<br>Global relation"));
	}

	@Test
	void aRelationIsInvalidWhenItsForeignDataSourceCannotBeResolved() throws Exception {
		Relation relation = relation("orders_to_lines", ORDERS, LINES, new String[] { "order_id", "order_id" });
		IDataProviderHandler handler = mock(IDataProviderHandler.class);
		IServer server = mock(IServer.class);
		when(handler.getServer(LINES)).thenReturn(server);
		when(server.isValid()).thenReturn(Boolean.TRUE);
		assertFalse(Relation.isValid(relation, handler), "no table");
		assertFalse(relation.isUsableInSearch(), "remembered on the relation");

		relation.setValid(true);
		assertTrue(relation.isUsableInSearch());
		assertFalse(Relation.isValid(null, handler));
		Relation noForeign = relation("no_foreign", ORDERS, null);
		assertTrue(Relation.isValid(noForeign, handler), "nothing to check defaults to valid");
	}

	@Test
	void relationItemsAreCreatedForColumnsOfTheForeignTable() throws Exception {
		Table lines = new Table("crm", "lines", true, ITable.TABLE, null, null);
		Column orderId = new Column(lines, "order_id", ColumnType.getInstance(Types.INTEGER, 0, 0), true);
		lines.addColumn(orderId);
		Table orders = new Table("crm", "orders", true, ITable.TABLE, null, null);
		Column id = new Column(orders, "id", ColumnType.getInstance(Types.INTEGER, 0, 0), true);
		orders.addColumn(id);
		Relation relation = relation("orders_to_lines", ORDERS, LINES);

		relation.createNewRelationItems(new IDataProvider[] { id }, new int[] { IBaseSQLCondition.GT_OPERATOR },
				new Column[] { orderId });

		RelationItem item = (RelationItem) relation.getAllObjectsAsList().get(0);
		assertEquals("id", item.getPrimaryDataProviderID());
		assertEquals("order_id", item.getForeignColumnName());
		assertEquals(IBaseSQLCondition.GT_OPERATOR, item.getOperator());

		assertThrows(RepositoryException.class,
				() -> relation.checkIfRelationItemsValid(new IDataProvider[0], new Column[] { orderId }));
		assertThrows(RepositoryException.class,
				() -> relation.checkIfRelationItemsValid(new IDataProvider[] { id }, new Column[] { id }),
				"a column of another table");
		assertTrue(relation.checkIfRelationItemsValid(new IDataProvider[] { id }, new Column[] { orderId }));
	}

	@Test
	void relationsHaveTheSameContentWhenTheirNameItemsAndTablesAreTheSame() throws Exception {
		Relation a = relation("a", ORDERS, LINES, new String[] { "order_id", "order_id" });
		Relation b = relation("a", ORDERS, LINES, new String[] { "order_id", "order_id" });
		assertTrue(a.contentEquals(b));
		assertFalse(a.contentEquals(relation("b", ORDERS, LINES, new String[] { "order_id", "order_id" })),
				"another name");
		assertFalse(a.contentEquals(relation("a", ORDERS, LINES, new String[] { "id", "order_id" })), "another item");
		assertFalse(a.contentEquals(relation("a", ORDERS, "db:/crm/other", new String[] { "order_id", "order_id" })),
				"another table");
		assertFalse(a.contentEquals(relation("a", ORDERS, LINES)), "fewer items");
		assertFalse(a.contentEquals("not a relation"));
	}
}
