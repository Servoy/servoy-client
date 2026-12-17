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

package com.servoy.j2db.querybuilder.impl;

import static com.servoy.base.query.IQueryConstants.INNER_JOIN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.WrappedException;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.base.query.IQueryConstants;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.DerivedTable;
import com.servoy.j2db.query.ISQLTableJoin;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The joins of a query builder query ({@link QBJoins}) on relations of the
 * solution: a relation name gives its join once, also with an alias, a relation
 * of another table gives none, a join that is still used cannot be deleted, an
 * unused one can, a sub query becomes a derived table join, and the joins of a
 * query that was built elsewhere are found by alias.
 */
@SuppressWarnings("nls")
class QBJoinsRelationsTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private QBSelect query;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "customer" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		BufferedDataSet lines = new BufferedDataSet(new String[] { "linepk", "orderpk", "qty" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.INTEGER });
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "mem:orders",
				"mem:lines", INNER_JOIN);
		relation.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:orders")).getColumn("pk"),
				IBaseSQLCondition.EQUALS_OPERATOR, ((Table) fsm.getTable("mem:lines")).getColumn("orderpk"));
		Relation back = solution.createNewRelation(DummyValidator.INSTANCE, "lines_to_orders", "mem:lines",
				"mem:orders", INNER_JOIN);
		back.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:lines")).getColumn("orderpk"),
				IBaseSQLCondition.EQUALS_OPERATOR, ((Table) fsm.getTable("mem:orders")).getColumn("pk"));
		query = (QBSelect) fsm.getQueryFactory().createSelect("mem:orders");
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void aRelationNameGivesItsJoinOnce() throws Exception {
		QBJoins joins = query.joins();
		QBJoin lines = assertInstanceOf(QBJoin.class, joins.get("orders_to_lines", joins));
		assertSame(lines, unwrap(joins.get("orders_to_lines", joins)), "made once");
		assertEquals(INNER_JOIN, lines.getJoinType());
		assertEquals(1, query.build().getJoins().size());
		assertSame(Scriptable.NOT_FOUND, joins.get("unknown", joins));
		assertSame(Scriptable.NOT_FOUND, joins.get("lines_to_orders", joins),
				"a relation that does not start at orders");
		assertSame(query, joins.get("root", joins));
		assertSame(query, joins.get("parent", joins));
		assertTrue(joins.has("root", joins));
		assertTrue(joins.has("parent", joins));
	}

	private static Object unwrap(Object value) {
		return value instanceof org.mozilla.javascript.Wrapper wrapper ? wrapper.unwrap() : value;
	}

	@Test
	void aRelationWithAnAliasIsAnotherJoin() throws Exception {
		QBJoins joins = query.joins();
		QBJoin first = joins.add("orders_to_lines", "first");
		QBJoin second = joins.add("orders_to_lines", "second");
		assertNotSame(first, second);
		assertSame(first, joins.add("orders_to_lines", "first"));
		assertEquals(2, query.build().getJoins().size());
		assertNull(joins.add("lines_to_orders", "x"), "not a relation of orders");
		assertSame(first.getJoin(), ((QBJoin) query.findQueryBuilderTableClause("first")).getJoin(), "found by alias");
		assertNull(query.findQueryBuilderTableClause("none"));
	}

	@Test
	void aJoinThatIsUsedCannotBeDeletedAnUnusedOneCan() throws Exception {
		QBJoins joins = query.joins();
		QBJoin used = joins.add("mem:lines", IQueryConstants.LEFT_OUTER_JOIN, "used");
		query.where().add(used.getColumn("qty").gt(Integer.valueOf(1)));
		joins.add("mem:lines", IQueryConstants.LEFT_OUTER_JOIN, "unused");
		assertThrows(WrappedException.class, () -> joins.delete("used"));
		joins.delete("unused");
		assertEquals(1, query.getQuery().getJoins().size());
		joins.delete("nothing");
		assertSame(used, joins.remove("used"));
		assertNull(query.getQuery().getJoins(), "remove takes it away also when it is used");
	}

	@Test
	void aSubQueryBecomesADerivedTableJoin() throws Exception {
		QBSelect sub = (QBSelect) fsm.getQueryFactory().createSelect("mem:lines");
		sub.result().add("orderpk");
		QBJoins joins = query.joins();
		QBJoin derived = joins.add(sub, IQueryConstants.LEFT_OUTER_JOIN, "totals");
		assertSame(derived, joins.add(sub, IQueryConstants.LEFT_OUTER_JOIN, "totals"));
		ISQLTableJoin join = (ISQLTableJoin) query.build().getJoins().get(0);
		assertInstanceOf(DerivedTable.class, join.getForeignTableReference());

		QBSelect otherServer = (QBSelect) fsm.getQueryFactory().createSelect("db:/other/table");
		assertThrows(RuntimeException.class, () -> joins.add(otherServer, IQueryConstants.LEFT_OUTER_JOIN, "x"));
	}

	@Test
	void theJoinsOfTheQueryAreListedByAlias() throws Exception {
		query.joins().add("orders_to_lines", "a");
		query.joins().add("orders_to_lines", "b");
		QBJoins joins = query.joins();
		assertEquals(2, joins.getJoins().length);
		assertTrue(joins.has("a", joins));
		assertTrue(joins.has("b", joins));
		assertFalse(joins.has("c", joins));
	}

}
