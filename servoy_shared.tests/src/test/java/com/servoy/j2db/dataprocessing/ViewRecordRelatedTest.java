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

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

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
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.querybuilder.impl.QBSelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The related data of a view record ({@link ViewRecord}): a global relation
 * gives the global related foundset of the client, and an unknown relation, a
 * related value through it or no relation name gives nothing.
 */
@SuppressWarnings("nls")
class ViewRecordRelatedTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "chosen", IColumnTypes.INTEGER)
				.setDefaultValue("10");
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
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Table lineTable = (Table) fsm.getTable("mem:lines");
		solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "mem:orders", "mem:lines",
				IQueryConstants.INNER_JOIN).createNewRelationItem(fsm,
						((Table) fsm.getTable("mem:orders")).getColumn("pk"), IBaseSQLCondition.EQUALS_OPERATOR,
						lineTable.getColumn("orderpk"));
		solution.createNewRelation(DummyValidator.INSTANCE, "chosen_line", null, "mem:lines",
				IQueryConstants.INNER_JOIN).createNewRelationItem(fsm,
						fsm.getApplication().getFlattenedSolution().getGlobalDataProvider("scopes.globals.chosen"),
						IBaseSQLCondition.EQUALS_OPERATOR, lineTable.getColumn("linepk"));
		fixture.useRealScriptEngine();
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private ViewRecord order(int index) throws Exception {
		QBSelect query = (QBSelect) fsm.getQueryFactory().createSelect("mem:orders");
		query.result().add("pk").add("customer");
		ViewFoundSet view = fsm.getViewFoundSet("orders_view", query, true);
		view.loadAllRecords();
		return view.getRecord(index);
	}

	@Test
	void aGlobalRelationGivesTheGlobalRelatedFoundSet() throws Exception {
		IFoundSetInternal chosen = order(0).getRelatedFoundSet("chosen_line");
		assertSame(fsm.getGlobalRelatedFoundSet("chosen_line"), chosen);
	}

	@Test
	void anUnknownRelationGivesNothing() throws Exception {
		ViewRecord acme = order(0);
		assertNull(acme.getRelatedFoundSet("missing"));
		assertNull(acme.getValue("missing.product"));
		assertNull(acme.getRelatedFoundSet((String) null));
	}
}
