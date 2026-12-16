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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * How a {@link RelatedFoundSet} follows a row that was inserted, updated or
 * deleted elsewhere (another foundset or another client): a new row with the
 * foreign key of the foundset invalidates it, a row whose foreign key changed
 * away leaves it, a change of a row that is not cached but touches the foreign
 * column invalidates it, and changes that do not concern the relation leave it
 * alone.
 */
@SuppressWarnings("nls")
class RelatedFoundSetRowChangesTest {
	private static final String RELATION = "orders_to_lines";

	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private RelatedFoundSet linesOfFirstOrder;
	private final List<FoundSetEvent> events = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "customer" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		orders.addRow(new Object[] { Integer.valueOf(1), "acme" });
		orders.addRow(new Object[] { Integer.valueOf(2), "globex" });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		BufferedDataSet lines = new BufferedDataSet(new String[] { "linepk", "orderpk", "product" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.TEXT });
		lines.addRow(new Object[] { Integer.valueOf(10), Integer.valueOf(1), "bolt" });
		lines.addRow(new Object[] { Integer.valueOf(11), Integer.valueOf(1), "nut" });
		lines.addRow(new Object[] { Integer.valueOf(12), Integer.valueOf(2), "screw" });
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, RELATION, "mem:orders", "mem:lines",
				INNER_JOIN);
		relation.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:orders")).getColumn("pk"),
				IBaseSQLCondition.EQUALS_OPERATOR, ((Table) fsm.getTable("mem:lines")).getColumn("orderpk"));

		FoundSet allOrders = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:orders"));
		allOrders.loadAllRecords();
		linesOfFirstOrder = assertInstanceOf(RelatedFoundSet.class,
				allOrders.getRecord(0).getRelatedFoundSet(RELATION));
		assertEquals(2, linesOfFirstOrder.getSize());
		linesOfFirstOrder.addFoundSetEventListener(events::add);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private Row newLine(int linePk, int orderPk) throws Exception {
		return fsm.getRowManager("mem:lines")
				.createExistInDBRowObject(new Object[] { Integer.valueOf(linePk), Integer.valueOf(orderPk), "new" });
	}

	@Test
	void aNewRowWithTheForeignKeyOfTheFoundSetInvalidatesIt() throws Exception {
		linesOfFirstOrder.notifyChange(new RowEvent(this, newLine(13, 1), RowEvent.INSERT, null));
		assertEquals(1, events.size(), "the foundset tells that it must be loaded again");
		assertEquals(FoundSetEvent.FOUNDSET_INVALIDATED, events.get(0).getChangeType());
	}

	@Test
	void aNewRowOfAnotherParentIsIgnored() throws Exception {
		linesOfFirstOrder.notifyChange(new RowEvent(this, newLine(13, 2), RowEvent.INSERT, null));
		assertTrue(events.isEmpty());
		assertEquals(2, linesOfFirstOrder.getSize());
	}

	@Test
	void aRowWhoseForeignKeyChangedAwayLeavesTheFoundSet() throws Exception {
		Row bolt = linesOfFirstOrder.getRecord(0).getRawData();
		bolt.setRawValue("orderpk", Integer.valueOf(2));
		linesOfFirstOrder.notifyChange(new RowEvent(this, bolt, RowEvent.UPDATE, null));
		assertEquals(1, linesOfFirstOrder.getSize());
		assertEquals("nut", linesOfFirstOrder.getRecord(0).getValue("product"));
		assertFalse(events.isEmpty());
	}

	@Test
	void aRowThatStillBelongsToTheFoundSetOnlyChangesItsAggregates() throws Exception {
		Row bolt = linesOfFirstOrder.getRecord(0).getRawData();
		bolt.setRawValue("product", "big bolt");
		linesOfFirstOrder.notifyChange(new RowEvent(this, bolt, RowEvent.UPDATE, null));
		assertEquals(2, linesOfFirstOrder.getSize(), "the row stays");
	}

	@Test
	void anUpdateOfAnUncachedRowOnTheForeignColumnInvalidatesTheFoundSet() throws Exception {
		linesOfFirstOrder
				.notifyChange(new RowEvent(this, null, "some pk", RowEvent.UPDATE, new Object[] { "orderpk" }, false));
		assertFalse(events.isEmpty());
	}

	@Test
	void anUpdateOfAnUncachedRowOnAnotherColumnIsIgnored() throws Exception {
		linesOfFirstOrder
				.notifyChange(new RowEvent(this, null, "some pk", RowEvent.UPDATE, new Object[] { "product" }, false));
		assertTrue(events.isEmpty());
		assertEquals(2, linesOfFirstOrder.getSize());
	}
}
