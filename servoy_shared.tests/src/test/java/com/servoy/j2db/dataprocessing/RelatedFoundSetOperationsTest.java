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
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;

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
 * A {@link RelatedFoundSet} of an in memory relation: the arguments it was
 * created with, its hash, a reload with its own query, the operations that a
 * related foundset refuses (clear, foundset filters), the scripting record
 * index, new related records and the related foundsets of several parent
 * records made in one go.
 */
@SuppressWarnings("nls")
class RelatedFoundSetOperationsTest {
	private static final String RELATION = "orders_to_lines";

	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;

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
		relation.setAllowCreationRelatedRecords(true);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private FoundSet orders() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:orders"));
		foundSet.loadAllRecords();
		return foundSet;
	}

	private RelatedFoundSet linesOf(IRecordInternal order) throws Exception {
		return assertInstanceOf(RelatedFoundSet.class, order.getRelatedFoundSet(RELATION));
	}

	private static List<Object> products(IFoundSetInternal foundSet) {
		List<Object> products = new ArrayList<>();
		for (int i = 0; i < foundSet.getSize(); i++) {
			products.add(foundSet.getRecord(i).getValue("product"));
		}
		return products;
	}

	@Test
	void aRelatedFoundSetKnowsTheArgumentsItWasCreatedWith() throws Exception {
		FoundSet orders = orders();
		RelatedFoundSet first = linesOf(orders.getRecord(0));
		RelatedFoundSet second = linesOf(orders.getRecord(1));
		assertArrayEquals(new Object[] { Integer.valueOf(1) }, first.getWhereArgs(false));
		assertArrayEquals(new Object[] { Integer.valueOf(1) }, first.getWhereArgs(true), "an equals condition");
		assertArrayEquals(new Object[] { Integer.valueOf(2) }, second.getWhereArgs(false));
		assertEquals(RowManager.createPKHashKey(new Object[] { Integer.valueOf(1) }), first.getWhereArgsHash());
		assertNotSame(first.getWhereArgsHash(), second.getWhereArgsHash());
		assertFalse(first.getWhereArgsHash().equals(second.getWhereArgsHash()));
	}

	@Test
	void loadingAllRecordsAgainKeepsTheRelationAndTheArguments() throws Exception {
		RelatedFoundSet lines = linesOf(orders().getRecord(0));
		assertEquals(List.of("bolt", "nut"), products(lines));
		lines.loadAllRecords();
		assertEquals(RELATION, lines.getRelationName());
		assertArrayEquals(new Object[] { Integer.valueOf(1) }, lines.getWhereArgs(false),
				"the creation arguments are kept");
	}

	@Test
	void aRelatedFoundSetCannotBeClearedOrFilteredByScript() throws Exception {
		RelatedFoundSet lines = linesOf(orders().getRecord(0));
		lines.js_clear();
		assertEquals(2, lines.getSize(), "not cleared");
		verify(fsm.getApplication()).reportJSError("Clearing a relatedfoundset is not possible", null);

		assertFalse(lines.js_addFoundSetFilterParam("product", "=", "bolt", "onlyBolt"));
		verify(fsm.getApplication()).reportJSError("Cannot addFoundSetFilterParam to related foundset", null);
		assertEquals(2, lines.getSize());
		assertFalse(lines.addFoundSetFilterParam(null, "name"));
	}

	@Test
	void theRecordIndexOfScriptingIsOneBasedAndSelectsARecord() throws Exception {
		RelatedFoundSet lines = linesOf(orders().getRecord(0));
		assertEquals(Integer.valueOf(1), lines.get("recordIndex", lines));
		lines.put("recordIndex", lines, Integer.valueOf(2));
		assertEquals(1, lines.getSelectedIndex());
		assertEquals(Integer.valueOf(2), lines.get("recordIndex", lines));
		lines.put("recordIndex", lines, Integer.valueOf(9));
		assertEquals(1, lines.getSelectedIndex(), "an index past the records is ignored");
		assertSame(lines.getRecord(1), lines.getSelectedRecord());
	}

	@Test
	void aNewRelatedRecordIsAddedToTheRelatedFoundSet() throws Exception {
		IRecordInternal order = orders().getRecord(1);
		RelatedFoundSet lines = linesOf(order);
		assertEquals(1, lines.getSize());
		int index = lines.newRecord(0, true);
		assertEquals(2, lines.getSize());
		assertEquals(Integer.valueOf(2), lines.getRecord(index).getValue("orderpk"), "the foreign key of the order");
		assertEquals(0, lines.getRecordIndex(lines.getRecord(0)));
	}

	@Test
	void relatedFoundSetsOfSeveralParentsAreMadeInOneCall() throws Exception {
		FoundSet orders = orders();
		IFoundSetInternal[] foundSets = RelatedFoundSet.createRelatedFoundSets(new SwingFoundSetFactory(), fsm,
				new IRecordInternal[] { orders.getRecord(0), orders.getRecord(1) },
				fsm.getApplication().getFlattenedSolution().getRelation(RELATION),
				orders.getSQLSheet().getRelatedSheet(fsm.getApplication().getFlattenedSolution().getRelation(RELATION),
						fsm.getSQLGenerator()),
				new Object[][] { { Integer.valueOf(1) }, { Integer.valueOf(2) } }, null);
		assertEquals(2, foundSets.length);
		assertEquals(List.of("bolt", "nut"), products(foundSets[0]));
		assertEquals(List.of("screw"), products(foundSets[1]));
	}
}
