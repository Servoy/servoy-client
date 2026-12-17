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

import static com.servoy.base.query.IQueryConstants.INNER_JOIN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.CompareCondition;
import com.servoy.j2db.query.ISQLCondition;
import com.servoy.j2db.query.QueryColumn;
import com.servoy.j2db.query.QueryJoin;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * A {@link FindState} of an in memory foundset in find mode: the values it
 * keeps per dataprovider, a related find state for a relation and the join and
 * condition it adds to the search, unknown dataproviders, a duplicate and its
 * own pk.
 */
@SuppressWarnings("nls")
class FindStateValuesAndRelatedTest {
	private static final String RELATION = "orders_to_lines";

	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "customer" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		orders.addRow(new Object[] { Integer.valueOf(1), "acme" });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		BufferedDataSet lines = new BufferedDataSet(new String[] { "linepk", "orderpk", "product" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.TEXT });
		lines.addRow(new Object[] { Integer.valueOf(10), Integer.valueOf(1), "bolt" });
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, RELATION, "mem:orders", "mem:lines",
				INNER_JOIN);
		relation.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:orders")).getColumn("pk"),
				IBaseSQLCondition.EQUALS_OPERATOR, ((Table) fsm.getTable("mem:lines")).getColumn("orderpk"));
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private FoundSet ordersInFind() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:orders"));
		foundSet.loadAllRecords();
		assertTrue(foundSet.find());
		return foundSet;
	}

	@Test
	void aFindStateKeepsTheValuesOfItsColumns() throws Exception {
		FindState state = assertInstanceOf(FindState.class, ordersInFind().getRecord(0));
		assertNull(state.getValue("customer"));
		assertFalse(state.isChanged());
		assertNull(state.setValue("customer", "ac%"));
		assertEquals("ac%", state.getValue("customer"));
		assertEquals("ac%", state.setValue("customer", "acme"), "the old value");
		assertTrue(state.isChanged());
		assertTrue(state.getColumnData().containsKey("customer"));
		assertTrue(state.has("customer"));
		assertSame(Scriptable.NOT_FOUND, state.getValue("missing"));
		assertNull(state.setValue("missing", "ignored"), "an unknown dataprovider is ignored");
		assertTrue(state.toString().startsWith("FindRecord[COLUMNS: {"), state.toString());
	}

	@Test
	void aFindStateIsNotARealRecord() throws Exception {
		FindState state = assertInstanceOf(FindState.class, ordersInFind().getRecord(0));
		assertTrue(state.existInDataSource(), "pretends to be stored so it is never saved");
		assertFalse(state.isFlaggedForDeletion());
		assertNull(state.getRawData());
		assertNull(state.getAsTabSeparated());
		assertFalse(state.isLocked());
		assertEquals(state.getPKHashKey(), state.getPKHashKey(), "a generated pk that stays");
		assertEquals(1, state.getPK().length);
		assertEquals("mem:orders", state.getDataSource());
		assertTrue(state.startEditing());
		assertTrue(state.isEditing());
	}

	@Test
	void aDuplicateHasTheSameValues() throws Exception {
		FindState state = assertInstanceOf(FindState.class, ordersInFind().getRecord(0));
		state.setValue("customer", "acme");
		FindState duplicate = state.duplicate();
		assertNotSame(state, duplicate);
		assertEquals("acme", duplicate.getValue("customer"));
		duplicate.setValue("customer", "other");
		assertEquals("acme", state.getValue("customer"), "the duplicate has its own values");
	}

	@Test
	void aRelatedFindStateIsMadeForTheRelation() throws Exception {
		FindState state = assertInstanceOf(FindState.class, ordersInFind().getRecord(0));
		IFoundSetInternal related = state.getRelatedFoundSet(RELATION);
		assertInstanceOf(FoundSet.class, related);
		assertTrue(((FoundSet) related).isInFindMode());
		assertSame(related, state.getRelatedFoundSet(RELATION), "kept on the find state");
		assertNull(state.getRelatedFoundSet("missing"));
		assertNull(state.getRelatedFoundSet(null));
		assertSame(related, state.getValue(RELATION), "the relation name gives the related find foundset");

		state.setValue(RELATION + ".product", "bolt");
		assertEquals("bolt", state.getValue(RELATION + ".product"));
		assertEquals("bolt", related.getRecord(0).getValue("product"));
		assertTrue(state.getValidSearchRelations().stream().anyMatch(r -> RELATION.equals(r.getName())));
	}

	@Test
	void aRelatedValueAddsTheJoinAndAConditionOnTheForeignTable() throws Exception {
		FoundSet foundSet = ordersInFind();
		FindState state = (FindState) foundSet.getRecord(0);
		state.setValue(RELATION + ".product", "bolt");

		QuerySelect query = foundSet.getCurrentStateQuery(true, true);
		QueryJoin join = assertInstanceOf(QueryJoin.class, query.getJoins().get(0));
		assertEquals(RELATION, join.getName());
		List<ISQLCondition> conditions = query.getConditions(SQLGenerator.CONDITION_SEARCH);
		assertEquals(1, conditions.size(), String.valueOf(conditions));
		CompareCondition condition = assertInstanceOf(CompareCondition.class, conditions.get(0));
		assertEquals("product", ((QueryColumn) condition.getOperand1()).getName());
		assertSame(join.getForeignTable(), ((QueryColumn) condition.getOperand1()).getTable(), "on the joined table");
		assertEquals("bolt", condition.getOperand2());
	}

	@Test
	void anUnchangedRelatedFindStateAddsNoJoin() throws Exception {
		FoundSet foundSet = ordersInFind();
		FindState state = (FindState) foundSet.getRecord(0);
		state.getRelatedFoundSet(RELATION);
		state.setValue("customer", "acme");
		QuerySelect query = foundSet.getCurrentStateQuery(true, true);
		assertNull(query.getJoins(), "the related find state has no values");
		assertEquals(1, query.getConditions(SQLGenerator.CONDITION_SEARCH).size());
	}

	@Test
	void aScriptPutsSearchValuesAndCanReachRelatedColumns() throws Exception {
		FindState state = assertInstanceOf(FindState.class, ordersInFind().getRecord(0));
		state.put("customer", state, "ac%");
		assertEquals("ac%", state.getValue("customer"));
		state.put("foundset", state, "ignored");
		state.put(0, state, "ignored");
		assertTrue(state.has("customer", state));
		assertTrue(state.has("foundset", state));
		assertTrue(state.has(RELATION + ".product", state), "a column of the related find state");
		assertFalse(state.has(RELATION + ".unknown", state));
		assertFalse(state.has("unknown", state));
		assertFalse(state.has((String) null, state));
		assertFalse(state.has(0, state));
	}

	@Test
	void aFoundSetPutInAFindStateIsAListOfItsPks() throws Exception {
		FoundSet orders = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:orders"));
		orders.loadAllRecords();
		FindState state = assertInstanceOf(FindState.class, ordersInFind().getRecord(0));
		state.put("customer", state, orders);
		assertEquals("\n" + orders.getRecord(0).getPKHashKey() + "\n", state.getValue("customer"));
	}

	@Test
	void aFormatIsKeptPerDataproviderAndForRelatedOnesOnTheRelatedFindState() throws Exception {
		FindState state = assertInstanceOf(FindState.class, ordersInFind().getRecord(0));
		com.servoy.j2db.util.FormatParser.ParsedFormat format = com.servoy.j2db.util.FormatParser
				.parseFormatProperty("#,##0");
		state.setFormat("customer", format);
		assertSame(format, state.getFormat("customer"));
		state.setFormat("customer", com.servoy.j2db.util.FormatParser.parseFormatProperty("0.00"));
		assertSame(format, state.getFormat("customer"), "the first format stays");

		state.setFormat(RELATION + ".product", format);
		FindState related = assertInstanceOf(FindState.class, state.getRelatedFoundSet(RELATION).getRecord(0));
		assertSame(format, related.getFormat("product"));

		state.setFormat("scopes.globals.x", format);
		assertNull(state.getFormat("scopes.globals.x"), "a global is not formatted in a find");
		state.setFormat("other", null);
		assertNull(state.getFormat("other"));
	}

	@Test
	void anUnknownRelationGivesNoRelatedFindState() throws Exception {
		FindState state = assertInstanceOf(FindState.class, ordersInFind().getRecord(0));
		assertNull(state.getRelatedFoundSet("unknown", null));
		assertNull(state.getRelatedFoundSet(null, null));
		assertSame(state.getRelatedFoundSet(RELATION), state.getRelatedFoundSet(RELATION), "made once");
	}
}
