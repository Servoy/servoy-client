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

package com.servoy.j2db.scripting;

import static com.servoy.base.query.IQueryConstants.INNER_JOIN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.IRecordInternal;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.scripting.UsedDataProviderTracker.UsedAggregate;
import com.servoy.j2db.scripting.UsedDataProviderTracker.UsedDataProvider;
import com.servoy.j2db.scripting.UsedDataProviderTracker.UsedRelation;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The {@link UsedDataProviderTracker} that records what a calculation reads, so
 * it is calculated again when that changes: globals, columns of a record by its
 * pk, the columns and related foundset a relation path uses, the selected
 * record of a foundset, and the stack of trackers of the thread.
 */
@SuppressWarnings("nls")
class UsedDataProviderTrackerTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;
	private FoundSet orders;
	private UsedDataProviderTracker tracker;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orderRows = new BufferedDataSet(new String[] { "pk", "customer" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		orderRows.addRow(new Object[] { Integer.valueOf(1), "acme" });
		fsm.insertToDataSource("orders", orderRows, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		BufferedDataSet lineRows = new BufferedDataSet(new String[] { "linepk", "orderpk", "product" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.TEXT });
		lineRows.addRow(new Object[] { Integer.valueOf(10), Integer.valueOf(1), "bolt" });
		fsm.insertToDataSource("lines", lineRows, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "mem:orders",
				"mem:lines", INNER_JOIN);
		relation.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:orders")).getColumn("pk"),
				IBaseSQLCondition.EQUALS_OPERATOR, ((Table) fsm.getTable("mem:lines")).getColumn("orderpk"));
		orders = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:orders"));
		orders.loadAllRecords();
		tracker = new UsedDataProviderTracker(fsm.getApplication().getFlattenedSolution());
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private com.servoy.j2db.dataprocessing.Record order() {
		return (com.servoy.j2db.dataprocessing.Record) orders.getRecord(0);
	}

	@Test
	void aGlobalIsRecordedByItsName() {
		tracker.usedName(order(), "scopes.globals.counter");
		tracker.usedName(order(), "globals.old");
		assertEquals(Set.of("scopes.globals.counter", "globals.old"), tracker.getGlobals());
		assertNull(tracker.getColumns());
	}

	@Test
	void aColumnOfARecordIsRecordedWithItsPk() {
		tracker.usedName(order(), "customer");
		assertEquals(Set.of(new UsedDataProvider("mem:orders", order().getPKHashKey(), "customer")),
				tracker.getColumns());
		tracker.usedName(order(), "missing");
		assertEquals(1, tracker.getColumns().size(), "a name the record does not have is not recorded");
	}

	@Test
	void aFoundSetGivesItsSelectedRecord() {
		tracker.usedName(orders, "customer");
		assertEquals(Set.of(new UsedDataProvider("mem:orders", order().getPKHashKey(), "customer")),
				tracker.getColumns());
	}

	@Test
	void aRelationPathRecordsTheKeyColumnTheRelationAndTheRelatedColumn() {
		tracker.usedName(order(), "orders_to_lines.product");
		IRecordInternal line = order().getRelatedFoundSet("orders_to_lines").getRecord(0);
		assertEquals(Set.of(new UsedDataProvider("mem:orders", order().getPKHashKey(), "pk"),
				new UsedDataProvider("mem:lines", line.getPKHashKey(), "product")), tracker.getColumns());
		assertEquals(1, tracker.getRelations().size());
		assertEquals("orders_to_lines", tracker.getRelations().iterator().next().name);
		String text = tracker.toString();
		assertTrue(text.startsWith("UsedDataProviderTracker [") && text.contains("columns=")
				&& text.contains("relations="), text);
	}

	@Test
	void theTrackersOfTheThreadAreAStack() {
		assertNull(UsedDataProviderTracker.peek());
		UsedDataProviderTracker other = new UsedDataProviderTracker(null);
		tracker.push();
		other.push();
		assertSame(other, UsedDataProviderTracker.peek());
		assertSame(other, UsedDataProviderTracker.pop());
		assertSame(tracker, UsedDataProviderTracker.pop());
		assertNull(UsedDataProviderTracker.peek());
		assertThrows(IllegalStateException.class, UsedDataProviderTracker::pop);
	}

	@Test
	void anAggregateIsRecordedWithItsFoundSet() {
		tracker.usedAggregate(orders, "total");
		tracker.usedGlobal("scopes.globals.x");
		assertEquals(Set.of(new UsedAggregate(orders, "total")), tracker.getAggregates());
		String text = tracker.toString();
		assertTrue(text.contains("aggregates=") && text.contains("globals="), text);
		assertEquals("UsedDataProviderTracker [ ]", new UsedDataProviderTracker(null).toString());
	}

	@Test
	void theRecordedThingsAreEqualByTheirFields() {
		assertEquals(new UsedDataProvider("a", "1", "x"), new UsedDataProvider("a", "1", "x"));
		assertEquals(new UsedDataProvider("a", "1", "x").hashCode(), new UsedDataProvider("a", "1", "x").hashCode());
		assertEquals(new UsedDataProvider(null, null, null), new UsedDataProvider(null, null, null));
		assertNotEquals(new UsedDataProvider("a", "1", "x"), new UsedDataProvider("a", "2", "x"));
		assertNotEquals(new UsedDataProvider("a", "1", "x"), new UsedDataProvider("b", "1", "x"));
		assertNotEquals(new UsedDataProvider("a", "1", "x"), new UsedDataProvider("a", "1", "y"));
		assertNotEquals(new UsedDataProvider(null, "1", "x"), new UsedDataProvider("a", "1", "x"));
		assertNotEquals(new UsedDataProvider("a", "1", "x"), "a");
		assertTrue(new UsedDataProvider("a", "1", "x").toString().contains("dataProviderId=x"));

		assertEquals(new UsedRelation("r", "h"), new UsedRelation("r", "h"));
		assertEquals(new UsedRelation("r", "h").hashCode(), new UsedRelation("r", "h").hashCode());
		assertEquals(new UsedRelation(null, null), new UsedRelation(null, null));
		assertNotEquals(new UsedRelation("r", "h"), new UsedRelation("r", "i"));
		assertNotEquals(new UsedRelation(null, "h"), new UsedRelation("r", "h"));
		assertNotEquals(new UsedRelation("r", "h"), null);
		assertTrue(new UsedRelation("r", "h").toString().contains("name=r"));

		assertEquals(new UsedAggregate(orders, "t"), new UsedAggregate(orders, "t"));
		assertEquals(new UsedAggregate(null, null), new UsedAggregate(null, null));
		assertEquals(new UsedAggregate(orders, "t").hashCode(), new UsedAggregate(orders, "t").hashCode());
		assertNotEquals(new UsedAggregate(orders, "t"), new UsedAggregate(orders, "u"));
		assertNotEquals(new UsedAggregate(null, "t"), new UsedAggregate(orders, "t"));
		assertNotEquals(new UsedAggregate(orders, "t"), "t");
		assertTrue(new UsedAggregate(null, "t").toString().contains("name=t"));
	}
}
