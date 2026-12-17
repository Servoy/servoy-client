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

package com.servoy.j2db.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.query.QueryAggregate;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * What a {@link Solution} holds per table and form kind: the table nodes of a
 * table, the calculations and aggregates of a table sorted or not, the normal
 * forms and the form component forms apart, and the data sources a table can be
 * known by.
 */
@SuppressWarnings("nls")
class SolutionTableNodesAndFormsTest {
	private Solution solution;
	private Table orders;
	private Table lines;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		orders = table("orders");
		lines = table("lines");
	}

	private static Table table(String name) {
		Table table = new Table("crm", name, true, ITable.TABLE, null, null);
		table.setDataSource("mem:" + name); // an in memory table: the repository has no servers to look up duplicates
											// in
		table.addColumn(new Column(table, "amount", ColumnType.getInstance(Types.INTEGER, 0, 0), true));
		return table;
	}

	private static <T extends ISupportName> List<String> names(Iterator<T> it) {
		List<String> names = new ArrayList<>();
		it.forEachRemaining(persist -> names.add(persist.getName()));
		return names;
	}

	@Test
	void theCalculationsAndAggregatesOfATableAreFoundSortedOrNot() throws Exception {
		TableNode node = solution.getOrCreateTableNode(orders.getDataSource());
		node.createNewScriptCalculation(DummyValidator.INSTANCE, "zeta", null, orders);
		node.createNewScriptCalculation(DummyValidator.INSTANCE, "alpha", null, orders);
		solution.getOrCreateTableNode(lines.getDataSource()).createNewScriptCalculation(DummyValidator.INSTANCE,
				"other", null, lines);
		solution.createNewAggregateVariable(DummyValidator.INSTANCE, orders, "total", QueryAggregate.SUM, "amount");
		solution.createNewAggregateVariable(DummyValidator.INSTANCE, orders, "count", QueryAggregate.COUNT, "amount");

		assertEquals(List.of("alpha", "zeta"), names(solution.getScriptCalculations(orders, true)));
		assertEquals(2, names(solution.getScriptCalculations(orders, false)).size(), "only the calculations of orders");
		assertEquals(List.of("count", "total"), names(solution.getAggregateVariables(orders, true)));
		assertEquals(2, names(solution.getAggregateVariables(orders, false)).size());
		assertFalse(solution.getScriptCalculations((ITable) null, true).hasNext(), "no table, nothing");
	}

	@Test
	void aTableNodeIsMadeOnceAndFoundByTableOrDataSource() throws Exception {
		TableNode node = solution.getOrCreateTableNode(orders.getDataSource());
		assertEquals(node, solution.getOrCreateTableNode(orders.getDataSource()), "made once");
		Iterator<TableNode> byTable = solution.getTableNodes(orders);
		assertEquals(node, byTable.next());
		assertFalse(byTable.hasNext());
		assertEquals(node, solution.getTableNodes(orders.getDataSource()).next());
		assertFalse(solution.getTableNodes(lines).hasNext());
		assertFalse(solution.getTableNodes((ITable) null).hasNext());
	}

	@Test
	void formComponentsAndNormalFormsAreListedApart() throws Exception {
		solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(10, 10));
		solution.createNewForm(DummyValidator.INSTANCE, null, "customers", null, false, new Dimension(10, 10));
		Form component = solution.createNewForm(DummyValidator.INSTANCE, null, "address", null, false,
				new Dimension(10, 10));
		component.setFormComponent(Boolean.TRUE);

		assertEquals(List.of("customers", "orders"), names(solution.getAllNormalForms(true)));
		assertEquals(List.of("address"), names(solution.getAllComponentForms(true)));
		assertEquals(2, names(solution.getAllNormalForms(false)).size());
	}

	@Test
	void aTableIsKnownByItsOwnDataSourceWithoutARepository() throws Exception {
		assertEquals(List.of("db:/crm/orders"), Solution.getTableDataSources(null, "db:/crm/orders"));
		assertEquals(List.of("mem:orders"), Solution.getTableDataSources(null, orders));
		assertEquals(List.of("mem:items"), Solution.getTableDataSources(null, "mem:items"));
		assertNull(Solution.getTableDataSources(null, (ITable) null));
		assertNull(Solution.getTableDataSources(null, (String) null));
		assertTrue(Solution.areDataSourcesCompatible(null, "db:/crm/orders", "db:/crm/orders"));
		assertFalse(Solution.areDataSourcesCompatible(null, "db:/crm/orders", "db:/crm/lines"));
	}
}
