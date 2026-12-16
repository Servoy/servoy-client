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

package com.servoy.j2db.scripting.solutionmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.query.IQueryConstants;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The {@link JSRelation} and {@link JSRelationItem} of a relation between two
 * in memory tables: the relation items that are created, listed and removed
 * with the dataproviders and operators they are checked against, and the
 * properties of the relation.
 */
@SuppressWarnings("nls")
class JSRelationTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;
	private JSRelation relation;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "id", "customer" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		orders.addRow(new Object[] { Integer.valueOf(1), "acme" });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "id" }),
				true, false);
		BufferedDataSet lines = new BufferedDataSet(new String[] { "id", "order_id", "item" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.TEXT });
		lines.addRow(new Object[] { Integer.valueOf(1), Integer.valueOf(1), "bolt" });
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "id" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Relation persist = solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "mem:orders",
				"mem:lines", IQueryConstants.INNER_JOIN);
		relation = new JSRelation(persist, fsm.getApplication(), false);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void relationItemsAreCreatedListedAndRemoved() throws Exception {
		JSRelationItem item = relation.newRelationItem("id", "=", "order_id");
		assertEquals("id", item.getPrimaryDataProviderID());
		assertEquals("=", item.getOperator());
		assertEquals("order_id", item.getForeignColumnName());
		assertEquals(1, relation.getRelationItems().length);
		assertTrue(relation.toString().contains("orders_to_lines"));
		assertTrue(item.toString().contains("order_id"));

		relation.newRelationItem("customer", "<", "item");
		assertEquals(2, relation.getRelationItems().length);
		relation.removeRelationItem("customer", "<", "item");
		assertEquals(1, relation.getRelationItems().length);
		relation.removeRelationItem("id", "=", "other");
		assertEquals(1, relation.getRelationItems().length, "nothing matches");
	}

	@Test
	void aRelationItemIsRefusedWhenAnArgumentIsWrong() throws Exception {
		assertThrows(IllegalArgumentException.class, () -> relation.newRelationItem(null, "=", "order_id"));
		assertThrows(IllegalArgumentException.class, () -> relation.newRelationItem("id", "=", null));
		assertThrows(IllegalArgumentException.class, () -> relation.newRelationItem("id", "?", "order_id"),
				"not an operator");
		assertThrows(RuntimeException.class, () -> relation.newRelationItem("missing", "=", "order_id"),
				"no such primary dataprovider");
		assertThrows(RuntimeException.class, () -> relation.newRelationItem("id", "=", "missing"),
				"no such foreign column");
		assertEquals(0, relation.getRelationItems().length);
	}

	@Test
	void aLiteralCanBeThePrimarySideOfARelationItem() throws Exception {
		JSRelationItem item = relation.newRelationItem(JSRelationItem.LITERAL_PREFIX + "'acme'", "=", "item");
		assertEquals("acme", item.getPrimaryLiteral());
		item.setPrimaryLiteral(Integer.valueOf(7));
		assertEquals(7, ((Number) item.getPrimaryLiteral()).intValue());
	}

	@Test
	void aRelationItemIsChangedThroughItsProperties() throws Exception {
		JSRelationItem item = relation.newRelationItem("id", "=", "order_id");
		item.setPrimaryDataProviderID("customer");
		item.setForeignColumnName("item");
		item.setOperator(">");
		assertEquals("customer", item.getPrimaryDataProviderID());
		assertEquals("item", item.getForeignColumnName());
		assertEquals(">", item.getOperator());
		assertThrows(IllegalArgumentException.class, () -> item.setOperator("?"));
		assertEquals(">", item.getOperator());
	}

	@Test
	void thePropertiesOfTheRelationAreWrittenOnACopy() throws Exception {
		relation.setAllowCreationRelatedRecords(true);
		relation.setAllowParentDeleteWhenHavingRelatedRecords(false);
		relation.setDeleteRelatedRecords(true);
		relation.setInitialSort("item asc");
		relation.setJoinType(IQueryConstants.LEFT_OUTER_JOIN);
		assertTrue(relation.getAllowCreationRelatedRecords());
		assertFalse(relation.getAllowParentDeleteWhenHavingRelatedRecords());
		assertTrue(relation.getDeleteRelatedRecords());
		assertEquals("item asc", relation.getInitialSort());
		assertEquals(IQueryConstants.LEFT_OUTER_JOIN, relation.getJoinType());
		assertEquals("mem:orders", relation.getPrimaryDataSource());
		assertEquals("mem:lines", relation.getForeignDataSource());
		assertEquals(relation.getSupportChild().getUUID(), relation.getUUID());

		relation.setName("renamed");
		assertEquals("renamed", relation.getName());
		relation.setForeignDataSource("mem:orders");
		assertEquals("mem:orders", relation.getForeignDataSource());
		relation.setPrimaryDataSource("mem:lines");
		assertEquals("mem:lines", relation.getPrimaryDataSource());
		assertThrows(RuntimeException.class, () -> relation.setForeignDataSource("not a uri"));
		assertThrows(RuntimeException.class, () -> relation.setPrimaryDataSource("not a uri"));
	}

	@Test
	void relationsAreEqualWhenTheyAreTheSamePersist() throws Exception {
		JSRelation same = new JSRelation(relation.getSupportChild(), fsm.getApplication(), false);
		assertEquals(relation, same);
		assertEquals(relation.hashCode(), same.hashCode());
		Relation other = solution.createNewRelation(DummyValidator.INSTANCE, "other", "mem:orders", "mem:lines",
				IQueryConstants.INNER_JOIN);
		assertNotEquals(relation, new JSRelation(other, fsm.getApplication(), false));
		assertFalse(relation.equals(null));
		assertFalse(relation.equals("text"));
	}
}
