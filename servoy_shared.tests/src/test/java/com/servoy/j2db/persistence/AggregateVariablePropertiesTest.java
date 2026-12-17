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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Types;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.base.persistence.IBaseColumn;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.query.QueryAggregate;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * An {@link AggregateVariable} of a table: its data provider type per kind of
 * aggregate, the sql name of the column it aggregates, its html and type text,
 * and that it is no real column.
 */
@SuppressWarnings("nls")
class AggregateVariablePropertiesTest {
	private Solution solution;
	private Table table;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		table = new Table("_sv_inmem", "mem_orders", true, ITable.TABLE, null, null);
		table.setDataSource("mem:orders");
		table.addColumn(new Column(table, "Amount", ColumnType.getInstance(Types.NUMERIC, 10, 2), true));
		table.addColumn(new Column(table, "created", ColumnType.getInstance(Types.TIMESTAMP, 0, 0), true));
	}

	private AggregateVariable aggregate(String name, int type, String column) throws Exception {
		AggregateVariable aggregate = solution.createNewAggregateVariable(DummyValidator.INSTANCE, table, name, type,
				column);
		((TableNode) aggregate.getParent()).setTable(table);
		return aggregate;
	}

	@Test
	void theTypeDependsOnTheKindOfAggregate() throws Exception {
		assertEquals(IColumnTypes.INTEGER, aggregate("n", QueryAggregate.COUNT, "amount").getDataProviderType());
		assertEquals(IColumnTypes.NUMBER, aggregate("s", QueryAggregate.SUM, "amount").getDataProviderType());
		assertEquals(IColumnTypes.NUMBER, aggregate("a", QueryAggregate.AVG, "amount").getDataProviderType());
		assertEquals(IColumnTypes.DATETIME, aggregate("last", QueryAggregate.MAX, "created").getDataProviderType(),
				"the type of the column");
		assertEquals(IColumnTypes.NUMBER, aggregate("first", QueryAggregate.MIN, "missing").getDataProviderType(),
				"no column: a number");
	}

	@Test
	void theAggregatedColumnIsFoundByItsSqlName() throws Exception {
		AggregateVariable total = aggregate("total", QueryAggregate.SUM, "amount");
		assertEquals("Amount", total.getColumnNameToAggregate());
		assertEquals("missing", aggregate("other", QueryAggregate.SUM, "missing").getColumnNameToAggregate(),
				"not found: the data provider");
		assertSame(table, total.getTable());
	}

	@Test
	void theHtmlAndTypeText() throws Exception {
		AggregateVariable total = aggregate("total", QueryAggregate.SUM, "amount");
		assertEquals("sum", total.getTypeAsString());
		assertEquals("count", AggregateVariable.getTypeAsString(QueryAggregate.COUNT));
		assertEquals("<b>total</b> sum( amount )", total.toHTML());
		total.setAggregateQuantifier(QueryAggregate.DISTINCT);
		assertEquals("<b>total</b> sum( distinct amount )", total.toHTML());
		assertEquals("total", total.toString());
		assertEquals("total", total.getDataProviderID());
	}

	@Test
	void anAggregateIsNoRealColumn() throws Exception {
		AggregateVariable total = aggregate("total", QueryAggregate.SUM, "amount");
		assertTrue(total.isAggregate());
		assertFalse(total.isEditable());
		assertFalse(total.getExistInDB());
		assertFalse(total.getAllowNull());
		assertEquals(-1, total.getLength());
		assertEquals(IBaseColumn.NORMAL_COLUMN, total.getFlags());
		assertEquals(0, total.getSequenceType());
		assertNull(total.getColumnWrapper());
		assertNull(total.getColumnInfo());
		assertNull(total.getConfiguredColumnType());
		total.setAllowNull(true);
		total.setDatabasePK(true);
		total.setSequenceType(1);
		total.removeColumnInfo();
		assertFalse(total.getAllowNull(), "nothing to set");
	}

	@Test
	void aggregatesWithTheSameDefinitionHaveTheSameContent() throws Exception {
		AggregateVariable total = aggregate("total", QueryAggregate.SUM, "amount");
		Solution other = InMemRepository.newSolution("other");
		AggregateVariable same = other.createNewAggregateVariable(DummyValidator.INSTANCE, table, "total",
				QueryAggregate.SUM, "amount");
		assertTrue(total.contentEquals(same));
		same.setType(QueryAggregate.AVG);
		assertFalse(total.contentEquals(same));
		assertFalse(total.contentEquals("total"));
	}
}
