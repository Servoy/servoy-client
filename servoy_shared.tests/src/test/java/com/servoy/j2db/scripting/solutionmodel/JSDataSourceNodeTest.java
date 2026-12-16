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

package com.servoy.j2db.scripting.solutionmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The {@link JSDataSourceNode} of an in memory table with the
 * {@link JSCalculation}s and the foundset methods it creates, finds, lists and
 * removes.
 */
@SuppressWarnings("nls")
class JSDataSourceNodeTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private JSDataSourceNode node;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "id", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		items.addRow(new Object[] { Integer.valueOf(1), "bolt" });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "id" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		node = new JSDataSourceNode(fsm.getApplication(), "mem:items");
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void calculationsAreCreatedFoundListedAndRemoved() throws Exception {
		assertEquals("mem:items", node.getDataSource());
		assertEquals(0, node.getCalculations().length);
		JSCalculation label = node.newCalculation("function label() { return name; }", IColumnTypes.TEXT);
		node.newCalculation("function other() { return 1; }");

		assertEquals("label", label.getName());
		assertEquals(IColumnTypes.TEXT, label.getVariableType());
		assertEquals("function label() { return name; }", label.getCode());
		assertFalse(label.isStored(), "no column has this name");
		assertTrue(label.toString().contains("label"));
		assertEquals("label", node.getCalculation("label").getName());
		assertNull(node.getCalculation("missing"));
		assertEquals(2, node.getCalculations().length);

		assertTrue(node.removeCalculation("label"));
		assertFalse(node.removeCalculation("label"));
		assertNull(node.getCalculation("label"));
		assertEquals(1, node.getCalculations().length);
	}

	@Test
	void aCalculationIsChangedOnACopyOfTheTableNode() throws Exception {
		JSCalculation created = node.newCalculation("function total() { return 1; }", IColumnTypes.INTEGER);
		JSCalculation found = node.getCalculation("total");
		found.setVariableType(IColumnTypes.NUMBER);
		assertEquals(IColumnTypes.NUMBER, found.getVariableType());
		found.setCode("function total() { return 2; }");
		assertEquals("function total() { return 2; }", found.getCode());
		found.setCode("function renamed() { return 2; }");
		assertEquals("renamed", found.getName());
		assertEquals(found.getUUID(), node.getCalculation("renamed").getUUID());
		assertFalse(found.hasFlag(1));
		assertEquals(created.getUUID(), created.getUUID());
	}

	@Test
	void foundsetMethodsAreCreatedFoundListedAndRemoved() throws Exception {
		assertEquals(0, node.getMethods().length);
		JSMethod double_ = node.newMethod("function doubled() { return 2; }");
		node.newMethod("function tripled() { return 3; }");
		assertEquals("doubled", double_.getName());
		assertEquals("doubled", node.getMethod("doubled").getName());
		assertNull(node.getMethod("missing"));
		assertEquals(2, node.getMethods().length);

		assertTrue(node.removeMethod("doubled"));
		assertFalse(node.removeMethod("doubled"));
		assertEquals(1, node.getMethods().length);
	}

	@Test
	void nodesAreEqualWhenTheyHaveTheSameDatasource() throws Exception {
		JSDataSourceNode same = new JSDataSourceNode(fsm.getApplication(), "mem:items");
		assertEquals(node, same);
		assertEquals(node.hashCode(), same.hashCode());
		assertNotEquals(node, new JSDataSourceNode(fsm.getApplication(), "mem:other"));
		assertFalse(node.equals(null));
		assertFalse(node.equals("mem:items"));
		assertEquals("JSDataSourceNode[mem:items]", node.toString());
		assertEquals("mem:items", node.getSupportChild().getDataSource());
		assertNull(node.getJSParent());
	}
}
