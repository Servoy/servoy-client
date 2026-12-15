/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2024 Servoy BV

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

package com.servoy.j2db.querybuilder.impl;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Timestamp;
import java.sql.Types;
import java.util.Date;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.base.query.IQueryConstants;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.ColumnInfo;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.ITableAndRelationProvider;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.AndCondition;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.query.CompareCondition;
import com.servoy.j2db.query.ExistsCondition;
import com.servoy.j2db.query.IQuerySelectValue;
import com.servoy.j2db.query.ISQLCondition;
import com.servoy.j2db.query.OrCondition;
import com.servoy.j2db.query.QueryColumnValue;
import com.servoy.j2db.query.QueryCustomSelect;
import com.servoy.j2db.query.QueryJoin;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.query.QuerySort;
import com.servoy.j2db.util.UUID;

/**
 * Building a select with the query builder on two real tables, orders and
 * lines: the result, sort and group-by parts, where and having conditions,
 * and/or/not, exists, inlined values, parameters, data source joins and how
 * values are converted to the column type. The table provider is a mock that
 * only knows the two tables; nothing here runs sql.
 */
@SuppressWarnings("nls")
class QBSelectBuildTest {
	private static final String ORDERS_DS = "db:/crm/orders";
	private static final String LINES_DS = "db:/crm/lines";

	private ITableAndRelationProvider provider;
	private QBSelect query;

	private static Table table(String name, String dataSource, String pk, String... others) {
		Table table = new Table("crm", name, true, ITable.TABLE, null, null);
		table.setDataSource(dataSource);
		Column pkColumn = withInfo(new Column(table, pk, ColumnType.getInstance(Types.INTEGER, 0, 0), true));
		table.addColumn(pkColumn);
		pkColumn.setDatabasePK(true);
		for (String other : others) {
			String[] nameAndType = other.split(":");
			int type = nameAndType.length > 1 && "date".equals(nameAndType[1]) ? Types.TIMESTAMP
					: nameAndType.length > 1 && "int".equals(nameAndType[1]) ? Types.INTEGER : Types.VARCHAR;
			table.addColumn(withInfo(new Column(table, nameAndType[0], ColumnType.getInstance(type, 50, 0), true)));
		}
		return table;
	}

	/**
	 * a column of a loaded table has a column info with a uuid; its query columns
	 * are equal by that uuid
	 */
	private static Column withInfo(Column column) {
		ColumnInfo info = new ColumnInfo(true);
		info.setUUID(UUID.randomUUID());
		column.setColumnInfo(info);
		return column;
	}

	@BeforeEach
	void setUp() throws RepositoryException {
		Table orders = table("orders", ORDERS_DS, "order_id", "status", "order_date:date", "customer_id:int");
		Table lines = table("lines", LINES_DS, "line_id", "order_id:int", "quantity:int");
		provider = mock(ITableAndRelationProvider.class);
		when(provider.getTable(anyString())).thenReturn(null);
		when(provider.getTable(ORDERS_DS)).thenReturn(orders);
		when(provider.getTable(LINES_DS)).thenReturn(lines);
		query = new QBFactory(provider, null, null, null).createSelect(ORDERS_DS);
	}

	private QBColumnImpl column(QBTableClause clause, String name) throws RepositoryException {
		return (QBColumnImpl) clause.getColumn(name);
	}

	@Test
	void theResultHoldsColumnsValuesAndSubSelectsAndCanBeRemovedOrCleared() throws Exception {
		QBResult result = query.result();
		assertSame(result, query.result(), "one result part per query");
		assertSame(query, result.getParent());

		result.addPk().add("status").add(column(query, "order_date"), "placed").addValue(Integer.valueOf(1), "one")
				.addValue("text");
		result.addSubSelect("select max(x) from y where z = ?", new Object[] { Integer.valueOf(3) }, "maxx");

		QuerySelect select = query.build();
		List<IQuerySelectValue> columns = select.getColumns();
		assertEquals(List.of("order_id", "status", "order_date"),
				columns.subList(0, 3).stream().map(IQuerySelectValue::getColumnName).toList());
		assertEquals("placed", columns.get(2).getAlias());
		QueryColumnValue one = assertInstanceOf(QueryColumnValue.class, columns.get(3));
		assertTrue(one.isFixedvalue(), "an integer value is inlined");
		assertEquals("one", one.getAlias());
		assertFalse(((QueryColumnValue) columns.get(4)).isFixedvalue(), "other values are parameters");
		QueryColumnValue sub = (QueryColumnValue) columns.get(5);
		assertInstanceOf(QueryCustomSelect.class, sub.getValue());
		assertEquals("maxx", sub.getAlias());
		assertEquals(6, result.getColumns().length);

		result.remove("status").remove(column(query, "order_id"));
		assertEquals(4, query.build().getColumns().size());
		assertFalse(result.isDistinct());
		result.setDistinct(true);
		assertTrue(query.build().isDistinct());

		result.clear();
		assertNull(query.build().getColumns());
		assertThrows(RuntimeException.class, () -> result.add((QBColumn) null));
		assertThrows(RepositoryException.class, () -> result.add("no_such_column"));
	}

	@Test
	void theSortAndGroupByPartsAddColumnsInOrder() throws Exception {
		query.sort().addPk().add(column(query, "status").desc()).add(column(query, "order_date"));
		List<QuerySort> sorts = query.build().getSorts().stream().map(QuerySort.class::cast).toList();
		assertEquals(List.of("order_id", "status", "order_date"),
				sorts.stream().map(s -> s.getColumn().getColumnName()).toList());
		assertEquals(List.of(Boolean.TRUE, Boolean.FALSE, Boolean.TRUE),
				sorts.stream().map(s -> Boolean.valueOf(s.isAscending())).toList());
		query.sort().clear();
		assertNull(query.build().getSorts());

		query.groupBy().add("status").addPk().add(column(query, "customer_id"));
		assertEquals(List.of("status", "order_id", "customer_id"),
				query.build().getGroupBy().stream().map(IQuerySelectValue::getColumnName).toList());
		assertThrows(RuntimeException.class, () -> query.groupBy().add((QBColumn) null));
		query.groupBy().clear();
		assertNull(query.build().getGroupBy());
	}

	@Test
	void whereConditionsAreNamedAndCanBeRemovedOrCleared() throws Exception {
		QBWhereCondition where = query.where();
		where.add(column(query, "status").eq("open")).add("recent", column(query, "order_id").gt(Integer.valueOf(100)));

		assertEquals(java.util.Set.of("<anonymous>", "recent"), java.util.Set.of(where.conditionnames()));
		QBLogicalCondition recent = where.getCondition("recent");
		assertNotNull(recent);
		CompareCondition gt = assertInstanceOf(CompareCondition.class,
				recent.getQueryCondition().getConditions("<anonymous>").get(0));
		assertEquals(Integer.valueOf(100), ((QueryColumnValue) gt.getOperand2()).getValue());
		assertNull(where.getCondition("missing"));

		where.remove("recent");
		assertArrayEquals(new String[] { "<anonymous>" }, where.conditionnames());
		where.remove(null);
		assertEquals(0, where.conditionnames().length);
		where.add(column(query, "status").isNull());
		where.clear();
		assertTrue(query.build().getWhere() == null || query.build().getWhere().isEmpty());
	}

	@Test
	void andOrNotAndExistsCombineConditions() throws Exception {
		QBLogicalCondition or = query.or().add(column(query, "status").eq("open"))
				.add(column(query, "status").eq("new"));
		assertInstanceOf(OrCondition.class, or.getQueryCondition());
		QBLogicalCondition and = query.and().add(or).add(column(query, "customer_id").eq(Integer.valueOf(9)));
		assertInstanceOf(AndCondition.class, and.getQueryCondition());

		QBCondition notOr = query.not((com.servoy.j2db.querybuilder.IQueryBuilderLogicalCondition) or);
		assertInstanceOf(AndCondition.class, notOr.getQueryCondition(), "not (a or b) is not a and not b");
		QBCondition notEq = query
				.not((com.servoy.j2db.querybuilder.IQueryBuilderCondition) column(query, "status").eq("open"));
		assertEquals(column(query, "status").not().eq("open").getQueryCondition(), notEq.getQueryCondition());

		QBSelect lines = new QBFactory(provider, null, null, null).createSelect(LINES_DS);
		lines.where().add(column(lines, "order_id").eq(column(query, "order_id")));
		QBCondition exists = query.exists(lines);
		ExistsCondition existsCondition = assertInstanceOf(ExistsCondition.class, exists.getQueryCondition());
		assertTrue(existsCondition.getExists());
		IQuerySelectValue selectOne = ((QuerySelect) existsCondition.getSqlSelect()).getColumns().get(0);
		assertEquals(Integer.valueOf(1), ((QueryColumnValue) selectOne).getValue(),
				"a sub query without columns selects 1");
		assertNull(lines.build().getColumns(), "the sub query itself is not changed");
	}

	@Test
	void havingIsAnAndConditionThatCanBeCleared() throws Exception {
		QBLogicalCondition having = query.having();
		assertSame(having, query.having());
		having.add(((QBColumnImpl) column(query, "order_id").count()).gt(Integer.valueOf(2)));
		assertFalse(query.build().getHaving().isEmpty());
		assertSame(query, query.clearHaving());
		assertNull(query.build().getHaving());
	}

	@Test
	void inlinedValuesAreFixedAndConvertedToTheTypeOfAColumn() throws Exception {
		assertNull(query.inline((Number) null));
		assertNull(query.inline((String) null));
		QueryColumnValue number = (QueryColumnValue) query.inline(Integer.valueOf(5));
		assertTrue(number.isFixedvalue());
		assertEquals(Integer.valueOf(5), number.getValue());
		QueryColumnValue text = (QueryColumnValue) query.inline("o'reilly");
		assertEquals("o'reilly", text.getValue());

		QueryColumnValue converted = (QueryColumnValue) query.inline(Double.valueOf(7.0), column(query, "customer_id"));
		assertEquals(Integer.valueOf(7), converted.getValue(), "converted to the integer column");
	}

	@Test
	void operandsAreConvertedOrWrapped() throws Exception {
		Date date = new Date(1_000_000L);
		IQuerySelectValue dateOperand = query.createOperand(date, null, 0);
		assertEquals(new Timestamp(1_000_000L), ((QueryColumnValue) dateOperand).getValue(),
				"a date becomes a timestamp");
		QBColumnImpl status = column(query, "status");
		assertSame(status.getQuerySelectValue(), query.createOperand(status, null, 0));
		IQuerySelectValue[] operands = query.createOperands(new Object[] { "a", Integer.valueOf(2) }, null, 0);
		assertEquals(2, operands.length);
		assertEquals("a", ((QueryColumnValue) operands[0]).getValue());
	}

	@Test
	void parametersArePlaceholdersThatGetAValue() throws Exception {
		QBParameter customer = query.getParameter("customer");
		assertSame(customer, query.getParameter("customer"));
		assertEquals("customer", customer.getName());
		assertFalse(customer.isSet());
		query.where().add(column(query, "customer_id").eq(customer));

		customer.setValue(Integer.valueOf(42));
		assertTrue(customer.isSet());
		assertEquals(Integer.valueOf(42), customer.getValue());
		assertEquals(Integer.valueOf(42), query.getQuery().getPlaceholder(customer.getPlaceholderKey()).getValue());
		assertTrue(query.params().has("customer", null));
		assertFalse(query.params().has("other", null));

		// a new builder on the same query finds the parameter in the query
		QBSelect again = new QBFactory(provider, null, null, null).createSelect(ORDERS_DS, null, query.getQuery());
		assertTrue(again.params().has("customer", null));
		assertEquals(Integer.valueOf(42), again.getParameter("customer").getValue());
	}

	@Test
	void validatingTheArgumentsOfAQueryRejectsUnsetParametersAndMissingColumns() throws Exception {
		com.servoy.j2db.IApplication application = mock(com.servoy.j2db.IApplication.class);
		assertTrue(QBSelect.validateQueryArguments(null, application));
		assertFalse(QBSelect.validateQueryArguments(query.build(), application), "no columns selected");

		query.result().addPk();
		QBParameter status = query.getParameter("status");
		query.where().add(column(query, "status").eq(status));
		assertFalse(QBSelect.validateQueryArguments(query.build(), application), "the parameter has no value");

		status.setValue(new Date(5000L));
		QuerySelect select = query.build();
		assertTrue(QBSelect.validateQueryArguments(select, application));
		assertEquals(new Timestamp(5000L), select.getPlaceholder(status.getPlaceholderKey()).getValue(),
				"a date argument becomes a timestamp");
	}

	@Test
	void aDataSourceJoinIsAddedOnceByAliasAndCanBeRemovedWhenUnused() throws Exception {
		QBJoins joins = query.joins();
		assertSame(query, joins.getParent());
		assertSame(query, joins.getRoot());
		QBJoin lines = joins.add(LINES_DS, IQueryConstants.INNER_JOIN, "l");
		assertSame(lines, joins.add(LINES_DS, IQueryConstants.INNER_JOIN, "l"), "the same alias gives the same join");
		assertEquals(IQueryConstants.INNER_JOIN, lines.getJoinType());
		lines.on().add(column(lines, "order_id").eq(column(query, "order_id")));
		assertSame(lines, query.findQueryBuilderTableClause("l"));
		assertEquals("quantity", column(query.getColumn("l", "quantity") == null ? lines : lines, "quantity")
				.getQuerySelectValue().getColumnName());

		QueryJoin queryJoin = assertInstanceOf(QueryJoin.class, query.build().getJoins().get(0));
		assertEquals(IQueryConstants.INNER_JOIN, queryJoin.getJoinType());
		assertEquals(1, joins.getJoins().length);

		QBJoin unnamed = joins.add(LINES_DS);
		assertEquals(IQueryConstants.LEFT_OUTER_JOIN, unnamed.getJoinType());
		assertEquals(2, query.build().getJoins().size());
		joins.removeUnused(true);
		assertEquals(1, query.build().getJoins().size(), "the unused outer join is removed, the inner join is kept");

		assertThrows(RepositoryException.class, () -> joins.add("no_relation", "x"),
				"not a relation and not a data source");
		assertThrows(IllegalArgumentException.class, () -> query.getColumn(null, "status"));
		assertThrows(RepositoryException.class, () -> query.getColumn("nope", "status"));
	}

	@Test
	void theCommentAndTheTextFormOfTheQuery() throws Exception {
		assertNull(query.getComment());
		query.setComment("monthly report");
		assertEquals("monthly report", query.getComment());
		assertTrue(query.toString().startsWith("QBSelect(/* monthly report */ SELECT"), query.toString());
		assertFalse(query.isConversionLenient());
		assertEquals(ORDERS_DS, query.getDataSource());
		ISQLCondition condition = query.build().getWhere();
		assertTrue(condition == null || ((AndCondition) condition).isEmpty());
	}
}
