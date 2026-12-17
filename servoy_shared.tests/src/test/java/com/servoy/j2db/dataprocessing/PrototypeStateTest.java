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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The {@link PrototypeState} of a foundset, the record a form shows when the
 * foundset is empty: it has no column values, cannot be saved or locked, only
 * follows global relations, and its edit flag is only a flag.
 */
@SuppressWarnings("nls")
class PrototypeStateTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;
	private FoundSet foundSet;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "customer" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		BufferedDataSet lines = new BufferedDataSet(new String[] { "linepk", "orderpk" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER });
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "mem:orders",
				"mem:lines", INNER_JOIN);
		relation.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:orders")).getColumn("pk"),
				IBaseSQLCondition.EQUALS_OPERATOR, ((Table) fsm.getTable("mem:lines")).getColumn("orderpk"));
		foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:orders"));
		foundSet.loadAllRecords();
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void aPrototypeHasNoValuesAndIsNeverSaved() {
		PrototypeState prototype = foundSet.getPrototypeState();
		assertSame(prototype, foundSet.getPrototypeState(), "one per foundset");
		assertNull(prototype.getValue("customer"));
		assertSame(Scriptable.NOT_FOUND, prototype.getValue("unknown"));
		assertNull(prototype.getValue((String) null));
		assertTrue(prototype.existInDataSource());
		assertTrue(prototype.isLocked());
		assertNull(prototype.getPKHashKey());
		assertNull(prototype.setValue("customer", "x"));
		assertNull(prototype.getValue("customer"), "nothing is kept");
		assertTrue(prototype.toString().startsWith("PrototypeState[] COLUMNS: "), prototype.toString());
	}

	@Test
	void onlyGlobalRelationsAreFollowed() {
		PrototypeState prototype = foundSet.getPrototypeState();
		assertNull(prototype.getRelatedFoundSet("orders_to_lines", null), "no parent record for a normal relation");
		assertNull(prototype.getValue("orders_to_lines.linepk"));
		assertNull(prototype.getRelatedFoundSet("unknown", null));
		assertNull(prototype.getRelatedFoundSet(null, null));
		assertNull(prototype.getValue("orders_to_lines"), "a valid relation gives no foundset");
	}

	@Test
	void theEditFlagIsOnlyAFlag() {
		PrototypeState prototype = foundSet.getPrototypeState();
		assertFalse(prototype.isEditing());
		assertTrue(prototype.startEditing());
		assertTrue(prototype.isEditing());
		assertFalse(fsm.getEditRecordList().isEditing(), "not in the edit record list");
		assertEquals(ISaveConstants.STOPPED, prototype.stopEditing());
		assertFalse(prototype.isEditing());
	}

	@Test
	void prototypesOfTheSameFoundSetAreEqual() throws Exception {
		PrototypeState prototype = foundSet.getPrototypeState();
		assertEquals(prototype, new PrototypeState(foundSet));
		assertEquals(prototype.hashCode(), new PrototypeState(foundSet).hashCode());
		FoundSet other = (FoundSet) fsm.getNewFoundSet("mem:orders");
		assertNotEquals(prototype, other.getPrototypeState());
		assertNotEquals(prototype, "x");
		assertEquals(prototype.getKey(), new PrototypeState(foundSet).getKey());
	}
}
