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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.query.CustomCondition;
import com.servoy.j2db.query.ISQLCondition;
import com.servoy.j2db.query.QueryCustomJoin;
import com.servoy.j2db.query.QueryCustomSort;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.query.SetCondition;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * How {@link FoundSet#loadByQuery(String, Object[])} turns a sql string into
 * the query of the foundset: a simple query with an order by is split into
 * tables, a where condition and custom sorts, another table becomes a custom
 * join and the alias of the main table is kept; any other query becomes a
 * condition on the pks with the query as subselect, without its final order by.
 */
@SuppressWarnings("nls")
class FoundSetLoadBySqlTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSet foundSet;
	private String table;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		FoundSetManager fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		items.addRow(new Object[] { Integer.valueOf(1), "bolt" });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		table = fsm.getTable("mem:items").getSQLName();
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private ISQLCondition search() {
		return foundSet.getQuerySelectForReading().getCondition(SQLGenerator.CONDITION_SEARCH);
	}

	@Test
	void aSimpleQueryWithAnOrderByIsSplitInItsParts() throws Exception {
		assertTrue(foundSet.loadByQuery("select " + table + ".pk from " + table + " where " + table
				+ ".name = ? order by " + table + ".name desc, " + table + ".pk", new Object[] { "bolt" }));
		QuerySelect select = foundSet.getQuerySelectForReading();
		CustomCondition where = assertInstanceOf(CustomCondition.class, search());
		assertEquals(table + ".name = ?", where.getSql());
		assertEquals(List.of("bolt"), List.of(where.getArgs()));
		assertEquals(List.of(table + ".name desc", table + ".pk"),
				select.getSorts().stream().map(sort -> ((QueryCustomSort) sort).getSort()).toList());
		assertNull(select.getJoins(), "no other tables");
		assertFalse(select.isDistinct());
	}

	@Test
	void withoutWhereTheSearchConditionIsRemoved() throws Exception {
		assertTrue(foundSet.loadByQuery("select " + table + ".pk from " + table + " order by " + table + ".pk", null));
		assertNull(search());
	}

	@Test
	void anotherTableBecomesACustomJoinAndTheAliasOfTheMainTableIsKept() throws Exception {
		assertTrue(foundSet.loadByQuery("select i.pk from " + table + " i, others o where i.pk = o.id order by i.pk",
				null));
		QuerySelect select = foundSet.getQuerySelectForReading();
		assertEquals("i", select.getTable().getAlias());
		QueryCustomJoin join = assertInstanceOf(QueryCustomJoin.class, select.getJoins().get(0));
		assertEquals("others o", join.getForeignTables());
	}

	@Test
	void aQueryWithoutTheMainTableInItsTablesIsRefused() {
		assertThrows(IllegalArgumentException.class, () -> foundSet
				.loadByQuery("select o.id from others o, junk j where o.id = j." + table + " order by o.id", null));
	}

	@Test
	void aGroupedQueryBecomesASubselectWithoutItsOrderBy() throws Exception {
		assertTrue(foundSet.loadByQuery(
				"select " + table + ".pk from " + table + " group by " + table + ".pk order by " + table + ".pk",
				null));
		String condition = assertInstanceOf(SetCondition.class, search()).toString().toLowerCase();
		assertTrue(condition.contains("group by"), condition);
		assertFalse(condition.contains("order by"),
				"databases do not all allow an order by in a subselect: " + condition);
	}

	@Test
	void anOrderByInsideTheQueryIsKept() throws Exception {
		assertTrue(foundSet.loadByQuery(
				"select pk from " + table + " where pk in (select pk from " + table + " order by pk)", null));
		String condition = assertInstanceOf(SetCondition.class, search()).toString().toLowerCase();
		assertTrue(condition.contains("order by pk)"), condition);
	}

	@Test
	void aDateArgumentBecomesATimestamp() throws Exception {
		Date date = new Date(1_000L);
		assertTrue(foundSet.loadByQuery(
				"select " + table + ".pk from " + table + " where " + table + ".name > ? order by " + table + ".pk",
				new Object[] { date }));
		Object arg = assertInstanceOf(CustomCondition.class, search()).getArgs()[0];
		assertEquals(new Timestamp(1_000L), assertInstanceOf(Timestamp.class, arg));
	}

	@Test
	void onlyASelectIsLoaded() throws Exception {
		assertThrows(IllegalArgumentException.class, () -> foundSet.loadByQuery("delete from " + table, null));
		assertFalse(foundSet.loadByQuery((String) null, null));
	}
}
