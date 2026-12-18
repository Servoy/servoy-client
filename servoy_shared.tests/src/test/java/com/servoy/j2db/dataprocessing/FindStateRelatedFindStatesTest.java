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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The related find states of a find state
 * ({@link FindState#getRelatedFoundSet}): a related find state is made once per
 * relation and is in find mode, a nested relation name goes through the related
 * find state, a relation that does not start at the table of the find state
 * cannot be searched and is reported once, a global relation gives the related
 * foundset of the parent, and an unknown relation gives nothing.
 */
@SuppressWarnings("nls")
class FindStateRelatedFindStatesTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private FindState findState;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "selectedLine", IColumnTypes.INTEGER);
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk" }, new int[] { IColumnTypes.INTEGER });
		orders.addRow(new Object[] { Integer.valueOf(1) });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		BufferedDataSet lines = new BufferedDataSet(new String[] { "linepk", "orderpk", "productpk" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.INTEGER });
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);
		BufferedDataSet products = new BufferedDataSet(new String[] { "prodpk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		fsm.insertToDataSource("products", products, null,
				new WrappedObjectReference<String[]>(new String[] { "prodpk" }), true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Table orderTable = (Table) fsm.getTable("mem:orders");
		Table lineTable = (Table) fsm.getTable("mem:lines");
		Table productTable = (Table) fsm.getTable("mem:products");
		solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "mem:orders", "mem:lines",
				IQueryConstants.INNER_JOIN).createNewRelationItem(fsm, orderTable.getColumn("pk"),
						IBaseSQLCondition.EQUALS_OPERATOR, lineTable.getColumn("orderpk"));
		solution.createNewRelation(DummyValidator.INSTANCE, "lines_to_products", "mem:lines", "mem:products",
				IQueryConstants.INNER_JOIN).createNewRelationItem(fsm, lineTable.getColumn("productpk"),
						IBaseSQLCondition.EQUALS_OPERATOR, productTable.getColumn("prodpk"));
		Relation global = solution.createNewRelation(DummyValidator.INSTANCE, "selected_line", null, "mem:lines",
				IQueryConstants.INNER_JOIN);
		global.createNewRelationItem(fsm,
				fsm.getApplication().getFlattenedSolution().getGlobalDataProvider("scopes.globals.selectedLine"),
				IBaseSQLCondition.EQUALS_OPERATOR, lineTable.getColumn("linepk"));
		fixture.useRealScriptEngine();

		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:orders"));
		foundSet.loadAllRecords();
		foundSet.setFindMode();
		findState = assertInstanceOf(FindState.class, foundSet.getRecord(0));
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void aRelatedFindStateIsMadeOncePerRelationAndIsInFindMode() {
		IFoundSetInternal lines = findState.getRelatedFoundSet("orders_to_lines", null);
		assertNotNull(lines);
		assertSame(lines, findState.getRelatedFoundSet("orders_to_lines", null), "made once");
		assertEquals(true, lines.isInFindMode());
		assertEquals("mem:lines", lines.getDataSource());
	}

	@Test
	void aNestedRelationGoesThroughTheRelatedFindState() {
		IFoundSetInternal products = findState.getRelatedFoundSet("orders_to_lines.lines_to_products", null);
		assertNotNull(products);
		assertEquals("mem:products", products.getDataSource());
		assertEquals(true, products.isInFindMode());
	}

	@Test
	void aRelationOfAnotherTableCannotBeSearched() {
		assertNull(findState.getRelatedFoundSet("lines_to_products", null), "the relation does not start at orders");
		assertNull(findState.getRelatedFoundSet("lines_to_products", null), "and is reported only once");
	}

	@Test
	void aGlobalRelationGivesTheRelatedFoundSetOfTheParent() {
		IFoundSetInternal selected = findState.getRelatedFoundSet("selected_line", null);
		assertNotNull(selected);
		assertEquals("mem:lines", selected.getDataSource());
	}

	@Test
	void anUnknownRelationOrNoNameGivesNothing() {
		assertNull(findState.getRelatedFoundSet("missing", null));
		assertNull(findState.getRelatedFoundSet((String) null, null));
	}
}
