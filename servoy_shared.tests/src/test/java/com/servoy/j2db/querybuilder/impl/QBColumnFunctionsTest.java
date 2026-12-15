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

import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.abs;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.cast;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.coalesce;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.concat;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.custom;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.locate;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.lower;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.substring;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.trim;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.upper;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.vector_distance;
import static com.servoy.j2db.query.QueryFunction.QueryFunctionType.vector_score;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Types;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.ColumnInfo;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.ITableAndRelationProvider;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.query.CompareCondition;
import com.servoy.j2db.query.IQuerySelectValue;
import com.servoy.j2db.query.QueryAggregate;
import com.servoy.j2db.query.QueryColumnValue;
import com.servoy.j2db.query.QueryCustomSelect;
import com.servoy.j2db.query.QueryFunction;
import com.servoy.j2db.query.QueryFunction.QueryFunctionType;
import com.servoy.j2db.query.QuerySearchedCaseExpression;
import com.servoy.j2db.query.QueryTrimSpecification;
import com.servoy.j2db.query.SetCondition;
import com.servoy.j2db.util.UUID;

/**
 * What the columns of a query builder produce: compare, between, in and like
 * conditions (also negated), sorts, the aggregates and functions on a column or
 * from the functions part, and case expressions. Each produces a query element
 * that is checked for its type, its operator and its arguments.
 */
@SuppressWarnings("nls")
class QBColumnFunctionsTest {
	private static final String ORDERS_DS = "db:/crm/orders";

	private QBSelect query;
	private QBColumnImpl status;
	private QBColumnImpl amount;

	private static Column column(Table table, String name, int type) {
		Column column = new Column(table, name, ColumnType.getInstance(type, 50, 0), true);
		ColumnInfo info = new ColumnInfo(true);
		info.setUUID(UUID.randomUUID());
		column.setColumnInfo(info);
		table.addColumn(column);
		return column;
	}

	@BeforeEach
	void setUp() throws RepositoryException {
		Table orders = new Table("crm", "orders", true, ITable.TABLE, null, null);
		orders.setDataSource(ORDERS_DS);
		column(orders, "order_id", Types.INTEGER).setDatabasePK(true);
		column(orders, "status", Types.VARCHAR);
		column(orders, "amount", Types.DOUBLE);
		ITableAndRelationProvider provider = mock(ITableAndRelationProvider.class);
		when(provider.getTable(anyString())).thenReturn(null);
		when(provider.getTable(ORDERS_DS)).thenReturn(orders);
		query = new QBFactory(provider, null, null, null).createSelect(ORDERS_DS);
		status = (QBColumnImpl) query.getColumn("status");
		amount = (QBColumnImpl) query.getColumn("amount");
	}

	private static CompareCondition compare(QBCondition condition) {
		return assertInstanceOf(CompareCondition.class, condition.getQueryCondition());
	}

	private static Object operandValue(Object operand) {
		return ((QueryColumnValue) operand).getValue();
	}

	private static QueryFunction function(Object column, QueryFunctionType type) {
		QueryFunction function = assertInstanceOf(QueryFunction.class, ((QBColumnImpl) column).getQuerySelectValue());
		assertEquals(type, function.getFunction());
		return function;
	}

	@Test
	void compareConditionsHaveTheirOperatorAndAConvertedValue() {
		assertEquals(IBaseSQLCondition.GT_OPERATOR, compare(amount.gt(Integer.valueOf(1))).getOperator());
		assertEquals(IBaseSQLCondition.LT_OPERATOR, compare(amount.lt(Integer.valueOf(1))).getOperator());
		assertEquals(IBaseSQLCondition.GTE_OPERATOR, compare(amount.ge(Integer.valueOf(1))).getOperator());
		assertEquals(IBaseSQLCondition.LTE_OPERATOR, compare(amount.le(Integer.valueOf(1))).getOperator());
		CompareCondition eq = compare(amount.eq(Integer.valueOf(3)));
		assertEquals(IBaseSQLCondition.EQUALS_OPERATOR, eq.getOperator());
		assertSame(amount.getQuerySelectValue(), eq.getOperand1());
		assertEquals(Double.valueOf(3), operandValue(eq.getOperand2()), "converted to the double column");

		CompareCondition between = compare(amount.between(Integer.valueOf(1), Integer.valueOf(9)));
		assertEquals(IBaseSQLCondition.BETWEEN_OPERATOR, between.getOperator());
		Object[] range = (Object[]) between.getOperand2();
		assertEquals(Double.valueOf(1), operandValue(range[0]));
		assertEquals(Double.valueOf(9), operandValue(range[1]));

		CompareCondition notEq = compare(((QBColumnImpl) status.not()).eq("open"));
		assertEquals(compare(status.eq("open")).negate(), notEq, "a condition of a negated column is negated");
	}

	@Test
	void inConditionsTakeValuesACustomQueryOrASubQuery() {
		SetCondition values = assertInstanceOf(SetCondition.class,
				status.isin(new Object[] { "open", "new" }).getQueryCondition());
		Object[] row = ((Object[][]) values.getValues())[0];
		assertEquals(List.of("open", "new"), List.of(operandValue(row[0]), operandValue(row[1])));
		SetCondition empty = assertInstanceOf(SetCondition.class, status.isin((Object[]) null).getQueryCondition());
		assertEquals(0, ((Object[][]) empty.getValues())[0].length);

		SetCondition custom = assertInstanceOf(SetCondition.class,
				status.isin("select code from codes where x = ?", new Object[] { "y" }).getQueryCondition());
		QueryCustomSelect customSelect = assertInstanceOf(QueryCustomSelect.class, custom.getValues());
		assertEquals("select code from codes where x = ?", customSelect.getSql());

		QBSelect sub = query;
		SetCondition subSelect = assertInstanceOf(SetCondition.class, status.isin(sub).getQueryCondition());
		assertEquals(IBaseSQLCondition.IN_OPERATOR, subSelect.getOperators()[0]);
		assertTrue(subSelect.isAndCondition());
	}

	@Test
	void likeKeepsAStringPatternAndAnEscapeCharacter() {
		CompareCondition like = compare(status.like("op%"));
		assertEquals(IBaseSQLCondition.LIKE_OPERATOR, like.getOperator());
		assertEquals("op%", like.getOperand2());
		Object[] withEscape = (Object[]) compare(status.like("op!%", '!')).getOperand2();
		assertEquals(List.of("op!%", "!"), List.of(withEscape));
		Object[] columnPattern = (Object[]) compare(status.like(query.functions().upper("x"), '\\')).getOperand2();
		assertInstanceOf(QueryFunction.class, columnPattern[0]);
		assertInstanceOf(QueryFunction.class, compare(status.like(query.functions().lower("x"))).getOperand2());
	}

	@Test
	void sortsAreAscendingOrDescending() {
		assertTrue(status.asc().getQueryQuerySort().isAscending());
		assertFalse(status.desc().getQueryQuerySort().isAscending());
		assertSame(status.getQuerySelectValue(), status.desc().getQueryQuerySort().getColumn());
	}

	@Test
	void aggregatesOfAColumnAndOfTheAggregatesPart() {
		QueryAggregate count = assertInstanceOf(QueryAggregate.class,
				((QBColumnImpl) status.count()).getQuerySelectValue());
		assertEquals(QueryAggregate.COUNT, count.getType());
		assertEquals(QueryAggregate.ALL, count.getQuantifier());
		QueryAggregate distinct = (QueryAggregate) ((QBColumnImpl) ((QBAggregateImpl) status.count()).countDistinct())
				.getQuerySelectValue();
		assertEquals(QueryAggregate.DISTINCT, distinct.getQuantifier());

		assertEquals(QueryAggregate.AVG,
				((QueryAggregate) ((QBColumnImpl) amount.avg()).getQuerySelectValue()).getType());
		assertEquals(QueryAggregate.MAX,
				((QueryAggregate) ((QBColumnImpl) amount.max()).getQuerySelectValue()).getType());
		assertEquals(QueryAggregate.MIN,
				((QueryAggregate) ((QBColumnImpl) amount.min()).getQuerySelectValue()).getType());
		assertEquals(QueryAggregate.SUM,
				((QueryAggregate) ((QBColumnImpl) amount.sum()).getQuerySelectValue()).getType());

		QueryAggregate countAll = (QueryAggregate) ((QBColumnImpl) query.aggregates().count()).getQuerySelectValue();
		assertTrue(((QueryColumnValue) countAll.getAggregee()).isFixedvalue(), "count(*) is inlined");
		QueryAggregate countOne = (QueryAggregate) ((QBColumnImpl) query.aggregates().count(Integer.valueOf(1)))
				.getQuerySelectValue();
		assertTrue(((QueryColumnValue) countOne.getAggregee()).isFixedvalue(), "count(1) is inlined");
		assertEquals("QBAggregates(Helper class for creating aggregates)", query.aggregates().toString());
	}

	@Test
	void textFunctionsOfAColumn() {
		assertSame(status.getQuerySelectValue(), function(status.upper(), upper).getArgs()[0]);
		function(status.lower(), lower);
		QueryFunction trimmed = function(status.trim(), trim);
		assertEquals("BOTH", trimmed.getArgs()[0].toString());
		assertInstanceOf(QueryTrimSpecification.class, trimmed.getArgs()[0]);
		assertEquals(Character.valueOf(' '), operandValue(trimmed.getArgs()[1]));
		QueryFunction leading = function(query.functions().trim("leading", "0", status), trim);
		assertEquals("LEADING", leading.getArgs()[0].toString());
		assertThrows(IllegalArgumentException.class, () -> query.functions().trim("both", "ab", status));
		assertThrows(IllegalArgumentException.class, () -> query.functions().trim("both", null, status));

		QueryFunction sub = function(status.substring(2, 3), substring);
		assertEquals(Integer.valueOf(2), operandValue(sub.getArgs()[1]));
		assertEquals(Integer.valueOf(3), operandValue(sub.getArgs()[2]));
		assertEquals(Integer.valueOf(Integer.MAX_VALUE - 2),
				operandValue(function(status.substring(2), substring).getArgs()[2]),
				"without a length the rest of the string");
		QueryFunction loc = function(status.locate("x"), locate);
		assertEquals("x", operandValue(loc.getArgs()[0]));
		assertSame(status.getQuerySelectValue(), loc.getArgs()[1]);
		assertEquals(Integer.valueOf(1), operandValue(loc.getArgs()[2]), "searching starts at 1");
		assertEquals(Integer.valueOf(4), operandValue(function(status.locate("x", 4), locate).getArgs()[2]));
		function(status.concat("!"), concat);
		function(status.len(), QueryFunctionType.length);
		function(status.bit_length(), QueryFunctionType.bit_length);
		assertEquals("int", operandValue(function(status.cast("int"), cast).getArgs()[1]));
	}

	@Test
	void numberAndDateFunctionsOfAColumn() {
		function(amount.abs(), abs);
		function(amount.sqrt(), QueryFunctionType.sqrt);
		function(amount.mod(Integer.valueOf(3)), QueryFunctionType.mod);
		function(amount.plus(Integer.valueOf(1)), QueryFunctionType.plus);
		function(amount.minus(Integer.valueOf(1)), QueryFunctionType.minus);
		function(amount.multiply(Integer.valueOf(2)), QueryFunctionType.multiply);
		function(amount.divide(Integer.valueOf(2)), QueryFunctionType.divide);
		function(amount.floor(), QueryFunctionType.floor);
		function(amount.round(), QueryFunctionType.round);
		assertEquals(Integer.valueOf(2),
				operandValue(function(query.functions().round(amount, 2), QueryFunctionType.round).getArgs()[1]));
		function(amount.ceil(), QueryFunctionType.ceil);
		function(amount.nullif(Integer.valueOf(0)), QueryFunctionType.nullif);
		QueryFunction coalesced = function(amount.coalesce(Integer.valueOf(0)), coalesce);
		assertSame(amount.getQuerySelectValue(), coalesced.getArgs()[0], "the column is the first argument");
		function(amount.second(), QueryFunctionType.second);
		function(amount.minute(), QueryFunctionType.minute);
		function(amount.hour(), QueryFunctionType.hour);
		function(amount.day(), QueryFunctionType.day);
		function(amount.month(), QueryFunctionType.month);
		function(amount.year(), QueryFunctionType.year);
		function(amount.cardinality(), QueryFunctionType.cardinality);
	}

	@Test
	void aCustomFunctionHasItsNameAsTheFirstArgument() {
		QueryFunction customFunction = function(query.functions().custom("soundex", status), custom);
		IQuerySelectValue[] args = customFunction.getArgs();
		assertEquals("soundex", operandValue(args[0]));
		assertSame(status.getQuerySelectValue(), args[1]);
		assertEquals(2, function(query.functions().custom("now", (Object[]) null), custom).getArgs().length,
				"the name and a null argument");
		assertEquals("upper(<args>)", query.functions().upper("x").toString());
		assertEquals("QBFunctions(Helper class for creating functions)", query.functions().toString());
	}

	@Test
	void sortingOnAVectorScoreSortsOnTheDistanceTheOtherWay() {
		float[] embedding = { 0.1f, 0.2f };
		QBFunctionImpl score = (QBFunctionImpl) query.functions().vector_score(amount, embedding);
		function(score, vector_score);
		QBSort desc = score.desc();
		QueryFunction sortFunction = assertInstanceOf(QueryFunction.class, desc.getQueryQuerySort().getColumn());
		assertEquals(vector_distance, sortFunction.getFunction());
		assertTrue(desc.getQueryQuerySort().isAscending(), "highest score first is lowest distance first");
		assertFalse(score.asc().getQueryQuerySort().isAscending());
		function(query.functions().vector_distance(amount, embedding), vector_distance);
		assertFalse(((QBFunctionImpl) query.functions().upper("x")).desc().getQueryQuerySort().isAscending());
	}

	@Test
	void aCaseExpressionHasAWhenThenPerConditionAndAnElse() {
		QBColumnImpl expression = (QBColumnImpl) query.qcase().when(amount.gt(Integer.valueOf(1000))).then("big")
				.when(amount.gt(Integer.valueOf(100))).then("medium").qelse("small");
		QuerySearchedCaseExpression caseExpression = assertInstanceOf(QuerySearchedCaseExpression.class,
				expression.getQuerySelectValue());
		assertEquals(2, caseExpression.getWhenClauses().size());
		assertEquals("big", operandValue(caseExpression.getWhenClauses().get(0).getResult()));
		assertEquals("small", operandValue(caseExpression.getOtherwiseResult()));
		assertSame(query.js_case().getRoot(), query);
		assertEquals("QBCase(Helper class for creating case expressions)", query.qcase().toString());
		QBColumnImpl viaElseValue = (QBColumnImpl) query.qcase().elseValue("x");
		assertEquals(0, ((QuerySearchedCaseExpression) viaElseValue.getQuerySelectValue()).getWhenClauses().size());
	}

	@Test
	void theTypeOfAColumnIsShownByName() {
		assertEquals("TEXT", status.getTypeAsString());
		assertEquals("NUMBER", amount.getTypeAsString());
		assertEquals(0, status.getFlags());
		assertTrue(status.toString().endsWith("status<12,50,0>"), status.toString());
		assertTrue(status.not().toString().startsWith("!"));
	}
}
