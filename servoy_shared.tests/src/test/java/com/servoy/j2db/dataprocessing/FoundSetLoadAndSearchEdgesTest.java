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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.persistence.TableNode;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Loading and searching a foundset in the less common ways
 * ({@link FoundSet#loadByQuery(String, Object[])},
 * {@link FoundSet#loadExternalPKList(IDataSet)} and
 * {@link FoundSet#performFind}): a sql load keeps a sort on a related column
 * together with the join it needs, a pk dataset with fewer columns than the pk
 * or a disposed foundset is refused, and an onSearch trigger that answers false
 * blocks the search.
 */
@SuppressWarnings("nls")
class FoundSetLoadAndSearchEdgesTest {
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
		BufferedDataSet lines = new BufferedDataSet(new String[] { "linepk", "orderpk" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER });
		lines.addRow(new Object[] { Integer.valueOf(10), Integer.valueOf(1) });
		lines.addRow(new Object[] { Integer.valueOf(11), Integer.valueOf(1) });
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		solution.createNewRelation(DummyValidator.INSTANCE, "lines_to_orders", "mem:lines", "mem:orders",
				IQueryConstants.INNER_JOIN).createNewRelationItem(fsm,
						((Table) fsm.getTable("mem:lines")).getColumn("orderpk"), IBaseSQLCondition.EQUALS_OPERATOR,
						((Table) fsm.getTable("mem:orders")).getColumn("pk"));
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private FoundSet lines() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:lines"));
		foundSet.loadAllRecords();
		return foundSet;
	}

	@Test
	void aSqlLoadKeepsASortOnARelatedColumnWithItsJoin() throws Exception {
		FoundSet lines = lines();
		lines.sort(fsm.getSortColumns("mem:lines", "lines_to_orders.customer desc"), false);
		String table = fsm.getTable("mem:lines").getSQLName();
		assertTrue(lines.loadByQuery("select " + table + ".linepk from " + table, null));
		QuerySelect query = lines.getPksAndRecords().getQuerySelectForReading();
		assertEquals(2, query.getSorts().size(),
				"the sort on the customer of the order and the pk sort after it are kept");
		assertEquals("mem:orders",
				((com.servoy.j2db.query.QueryColumn) ((com.servoy.j2db.query.QuerySort) query.getSorts().get(0))
						.getColumn()).getTable().getDataSource());
		assertEquals(1, query.getJoins().size(), "with the join to the orders it needs");
	}

	@Test
	void aPkDatasetWithFewerColumnsThanThePkIsRefused() throws Exception {
		FoundSet lines = lines();
		BufferedDataSet noColumns = new BufferedDataSet(new String[0], new int[0]);
		noColumns.addRow(new Object[0]);
		RuntimeException refused = assertThrows(RuntimeException.class, () -> lines.loadExternalPKList(noColumns));
		assertEquals("Dataset column count (0) does not match table pk size (1)", refused.getMessage());
	}

	@Test
	void aDisposedFoundSetLoadsNothing() throws Exception {
		FoundSet lines = lines();
		lines.dispose();
		BufferedDataSet pks = new BufferedDataSet(new String[] { "linepk" }, new int[] { IColumnTypes.INTEGER });
		pks.addRow(new Object[] { Integer.valueOf(10) });
		assertFalse(lines.loadExternalPKList(pks));
	}

	@Test
	void anOnSearchTriggerThatAnswersFalseBlocksTheSearch() throws Exception {
		TableNode node = solution.getOrCreateTableNode("mem:lines");
		ScriptMethod method = node.createNewFoundsetMethod(DummyValidator.INSTANCE, "onSearch", null);
		method.setDeclaration("function onSearch(clear, reduce) { return false; }");
		node.setOnSearchMethodID(method.getUUID().toString());
		fixture.useRealScriptEngine();
		FoundSet lines = lines();
		assertTrue(lines.find());
		assertEquals(0, lines.search(), "a blocked search finds nothing to the script");
		assertEquals(-1, lines.performFind(true, true, true, false, null), "blocked");
		assertTrue(lines.isInFindMode(), "a blocked search stays in find mode");
	}
}
