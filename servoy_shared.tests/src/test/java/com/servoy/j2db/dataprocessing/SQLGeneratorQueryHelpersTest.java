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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.ColumnInfo;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.query.CompareCondition;
import com.servoy.j2db.query.ExistsCondition;
import com.servoy.j2db.query.IQuerySelectValue;
import com.servoy.j2db.query.IQuerySort;
import com.servoy.j2db.query.ISQLSelect;
import com.servoy.j2db.query.QueryAggregate;
import com.servoy.j2db.query.QueryColumn;
import com.servoy.j2db.query.QueryFunction;
import com.servoy.j2db.query.QueryJoin;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.query.QuerySort;
import com.servoy.j2db.query.QueryTable;
import com.servoy.j2db.query.SetCondition;
import com.servoy.j2db.query.TablePlaceholderKey;
import com.servoy.j2db.util.UUID;

/**
 * The static query helpers of {@link SQLGenerator}: pk value arrays and sets,
 * self joins, distinct and sort, the lock select, aggregate selects with and
 * without joins, the like condition and the queries that cannot return rows.
 */
@SuppressWarnings("nls")
class SQLGeneratorQueryHelpersTest {
	private Table orders;
	private Column id;
	private Column name;

	@BeforeEach
	void setUp() {
		orders = new Table("crm", "orders", true, ITable.TABLE, null, null);
		id = column("id", Types.INTEGER);
		id.setDatabasePK(true);
		name = column("name", Types.VARCHAR);
	}

	private Column column(String columnName, int type) {
		Column column = new Column(orders, columnName, ColumnType.getInstance(type, 50, 0), true);
		ColumnInfo info = new ColumnInfo(true);
		info.setUUID(UUID.randomUUID());
		column.setColumnInfo(info);
		orders.addColumn(column);
		return column;
	}

	@Test
	void pkRowsAreTurnedIntoColumnArraysAndBack() {
		List<Object[]> rows = List.of(new Object[] { "1" }, new Object[] { Integer.valueOf(2) });
		Object[][] values = SQLGenerator.createPKValuesArray(List.of(id), rows);
		assertArrayEquals(new Object[][] { { Integer.valueOf(1), Integer.valueOf(2) } }, values,
				"per column, converted to the column type");

		BufferedDataSet back = SQLGenerator.createPKValuesDataSet(List.of(id), values);
		assertEquals(2, back.getRowCount());
		assertArrayEquals(new Object[] { Integer.valueOf(2) }, back.getRow(1));
		assertEquals(0, SQLGenerator.createPKValuesDataSet(List.of(id), null).getRowCount());

		assertArrayEquals(new Object[][] { { "a", "b" }, { "1", "2" } },
				SQLGenerator.convertPKValuesForQueryCompare(new Object[][] { { "a", "1" }, { "b", "2" } }, 2));
	}

	@Test
	void aSetConditionIsMadeForTheGivenPks() {
		QueryTable table = orders.queryTable();
		QueryColumn[] pkColumns = { id.queryColumn(table) };
		BufferedDataSet pks = new BufferedDataSet(new String[] { "id" }, new int[] { Types.INTEGER });
		assertNull(
				SQLGenerator.createSetConditionFromPKs(IBaseSQLCondition.EQUALS_OPERATOR, pkColumns, List.of(id), pks),
				"no pks");

		pks.addRow(new Object[] { Integer.valueOf(4) });
		SetCondition condition = SQLGenerator.createSetConditionFromPKs(IBaseSQLCondition.EQUALS_OPERATOR, pkColumns,
				List.of(id), pks);
		assertArrayEquals(new Object[][] { { Integer.valueOf(4) } }, (Object[][]) condition.getValues());
		assertTrue(condition.isAndCondition(), "equals is an and condition");
		assertFalse(SQLGenerator.createSetConditionFromPKs(IBaseSQLCondition.NOT_OPERATOR, pkColumns, List.of(id), pks)
				.isAndCondition());

		assertThrows(RuntimeException.class, () -> SQLGenerator
				.createSetConditionFromPKs(IBaseSQLCondition.EQUALS_OPERATOR, pkColumns, List.of(id, name), pks),
				"pk list");
		BufferedDataSet wide = new BufferedDataSet(new String[] { "id", "x" },
				new int[] { Types.INTEGER, Types.INTEGER });
		assertThrows(RuntimeException.class, () -> SQLGenerator
				.createSetConditionFromPKs(IBaseSQLCondition.EQUALS_OPERATOR, pkColumns, List.of(id), wide),
				"pk values");
	}

	@Test
	void aSelfJoinJoinsOnThePkColumns() {
		QueryTable one = orders.queryTable();
		QueryTable two = orders.queryTable();
		QueryJoin join = assertInstanceOf(QueryJoin.class, SQLGenerator.createSelfJoin(orders, one, two));
		assertSame(one, join.getPrimaryTable());
		assertEquals(IBaseSQLCondition.EQUALS_OPERATOR,
				((CompareCondition) join.getCondition().getAllConditions().get(0)).getOperator());
		assertEquals(com.servoy.base.query.IQueryConstants.INNER_JOIN, join.getJoinType());
	}

	@Test
	void distinctIsAllowedWhenTheSortIsOnSelectedColumns() {
		QueryTable table = orders.queryTable();
		List<IQuerySelectValue> columns = new ArrayList<>(List.of(id.queryColumn(table)));
		List<IQuerySort> sortOnId = List
				.of(new QuerySort(id.queryColumn(table), true, com.servoy.j2db.query.SortOptions.NONE));
		assertTrue(SQLGenerator.isDistinctAllowed(columns, sortOnId));
		assertTrue(SQLGenerator.isDistinctAllowed(columns, null), "no sort");
		assertFalse(
				SQLGenerator.isDistinctAllowed(columns,
						List.of(new QuerySort(name.queryColumn(table), true, com.servoy.j2db.query.SortOptions.NONE))),
				"a sort column that is not selected");
	}

	@Test
	void theLockSelectHasThePksAsPlaceholderValue() {
		QuerySelect select = new QuerySelect(orders.queryTable());
		select.setCondition(SQLGenerator.CONDITION_SEARCH,
				new SetCondition(IBaseSQLCondition.EQUALS_OPERATOR,
						new QueryColumn[] { id.queryColumn(select.getTable()) },
						new com.servoy.j2db.query.Placeholder(
								new TablePlaceholderKey(select.getTable(), SQLGenerator.PLACEHOLDER_PRIMARY_KEY)),
						true));

		assertNull(SQLGenerator.createUpdateLockSelect(select, List.<Object[]>of(), true), "no pks to lock");
		QuerySelect lock = SQLGenerator.createUpdateLockSelect(select,
				List.<Object[]>of(new Object[] { Integer.valueOf(1) }, new Object[] { Integer.valueOf(2) }), true);
		assertNotSame(select, lock);
		assertEquals(ISQLSelect.LOCK_MODE_LOCK_NOWAIT, lock.getLockMode());
		assertArrayEquals(new Object[][] { { Integer.valueOf(1), Integer.valueOf(2) } },
				(Object[][]) lock
						.getPlaceholder(new TablePlaceholderKey(lock.getTable(), SQLGenerator.PLACEHOLDER_PRIMARY_KEY))
						.getValue());
		assertEquals(ISQLSelect.LOCK_MODE_LOCK_BLOCK != lock.getLockMode() ? select.getLockMode() : -1,
				SQLGenerator
						.createUpdateLockSelect(select, List.<Object[]>of(new Object[] { Integer.valueOf(1) }), false)
						.getLockMode(),
				"not locked in the db");
	}

	@Test
	void anAggregateSelectIsOnTheColumnOrAValue() {
		QuerySelect onColumn = SQLGenerator.createAggregateSelect(QueryAggregate.MAX, orders, id);
		QueryAggregate aggregate = assertInstanceOf(QueryAggregate.class, onColumn.getColumns().get(0));
		assertEquals(QueryAggregate.MAX, aggregate.getType());
		assertEquals("maxval", aggregate.getAlias());
		assertEquals("id", ((QueryColumn) aggregate.getAggregee()).getName());

		QuerySelect count = SQLGenerator.createAggregateSelect(QueryAggregate.COUNT, orders, QueryAggregate.ASTERIX);
		assertEquals(QueryAggregate.COUNT, ((QueryAggregate) count.getColumns().get(0)).getType());
	}

	@Test
	void anAggregateOverAJoinUsesAnExistsQuery() {
		QuerySelect select = new QuerySelect(orders.queryTable());
		select.addColumn(id.queryColumn(select.getTable()));
		select.addSort(
				new QuerySort(name.queryColumn(select.getTable()), true, com.servoy.j2db.query.SortOptions.NONE));
		QuerySelect aggregate = SQLGenerator.createAggregateSelect(QueryAggregate.COUNT, orders, id);

		QuerySelect simple = SQLGenerator.createAggregateSelect(select, List.of(aggregate), List.of(id));
		assertNull(simple.getSorts(), "sorts are dropped");
		assertInstanceOf(QueryAggregate.class, simple.getColumns().get(0));
		assertNull(simple.getCondition("EXISTS"));

		Table lines = new Table("crm", "lines", true, ITable.TABLE, null, null);
		QueryTable linesTable = lines.queryTable();
		select.addJoin(new QueryJoin("orders_to_lines", select.getTable(), linesTable,
				new com.servoy.j2db.query.AndCondition(), com.servoy.base.query.IQueryConstants.INNER_JOIN, false));
		select.addCondition("search", new CompareCondition(IBaseSQLCondition.EQUALS_OPERATOR,
				new QueryColumn(linesTable, "product"), "bolt"));
		QuerySelect withJoin = SQLGenerator.createAggregateSelect(select, List.of(aggregate), List.of(id));
		assertInstanceOf(ExistsCondition.class, withJoin.getCondition("EXISTS"));
		assertNull(withJoin.getJoins(), "the join is inside the exists query");
	}

	@Test
	void aLikeConditionIsCaseInsensitiveForTextAndCastsOtherTypes() {
		QueryTable table = orders.queryTable();
		CompareCondition text = SQLGenerator.createLikeCompareCondition(name.queryColumn(table),
				com.servoy.j2db.persistence.IColumnTypes.TEXT, "A%");
		assertEquals(IBaseSQLCondition.LIKE_OPERATOR, text.getOperator());
		assertEquals("upper", ((QueryFunction) text.getOperand1()).getFunction().name());
		assertEquals("A%", text.getOperand2());

		CompareCondition number = SQLGenerator.createLikeCompareCondition(id.queryColumn(table),
				com.servoy.j2db.persistence.IColumnTypes.INTEGER, "1%");
		assertEquals("cast", ((QueryFunction) number.getOperand1()).getFunction().name());
	}

	@Test
	void aQueryOnAnEmptyPkSetReturnsAnEmptyDataSetWithoutQuerying() {
		QuerySelect select = new QuerySelect(orders.queryTable());
		select.addColumn(id.queryColumn(select.getTable()));
		assertNull(SQLGenerator.getEmptyDataSetForDummyQuery(select), "no conditions");
		select.setCondition("pks", new SetCondition(IBaseSQLCondition.EQUALS_OPERATOR,
				new QueryColumn[] { id.queryColumn(select.getTable()) }, new Object[][] { {} }, true));
		IDataSet empty = SQLGenerator.getEmptyDataSetForDummyQuery(select);
		assertNotNull(empty);
		assertEquals(0, empty.getRowCount());
		select.setCondition("pks",
				new SetCondition(IBaseSQLCondition.EQUALS_OPERATOR,
						new QueryColumn[] { id.queryColumn(select.getTable()) },
						new Object[][] { { Integer.valueOf(1) } }, true));
		assertNull(SQLGenerator.getEmptyDataSetForDummyQuery(select), "a pk to look for");
	}

	@Test
	void aMediaColumnIsABlobUnlessItIsAUuid() {
		Column media = column("picture", Types.BLOB);
		assertTrue(SQLGenerator.isBlobColumn(media));
		media.setFlag(com.servoy.base.persistence.IBaseColumn.UUID_COLUMN, true);
		assertFalse(SQLGenerator.isBlobColumn(media));
		assertFalse(SQLGenerator.isBlobColumn(name));
	}
}
