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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Types;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.dataprocessing.ValueFactory.NullValue;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.query.CompareCondition;
import com.servoy.j2db.query.QueryCustomSelect;
import com.servoy.j2db.query.QueryFilter;
import com.servoy.j2db.query.QueryTable;
import com.servoy.j2db.query.SetCondition;

/**
 * How {@link SQLGenerator#createTableFiltercondition} turns a filter on a
 * column into a condition: a single value, a list or an array for (not) equals
 * and in, a sql subquery, between with two values, like without conversion, and
 * other values converted to the column type with a null value when they do not
 * convert.
 */
@SuppressWarnings("nls")
class SQLGeneratorTableFilterConditionTest {
	private static final Table TABLE = table();
	private static final QueryTable QTABLE = TABLE.queryTable();

	private static Table table() {
		Table table = new Table("srv", "orders", true, ITable.TABLE, null, null);
		table.addColumn(new Column(table, "id", ColumnType.getInstance(Types.INTEGER, 0, 0), true));
		table.addColumn(new Column(table, "status", ColumnType.getInstance(Types.VARCHAR, 20, 0), true));
		table.getColumn("id").setDatabasePK(true);
		return table;
	}

	private static QueryFilter filter(String column, int operator, Object value) {
		return SQLGenerator.createTableFiltercondition(QTABLE, TABLE,
				new DataproviderTableFilterdefinition(column, operator, value));
	}

	@Test
	void anUnknownColumnGivesNoFilter() {
		assertNull(filter("unknown", IBaseSQLCondition.EQUALS_OPERATOR, "x"));
	}

	@Test
	void aSingleValueIsConvertedToTheColumnType() {
		SetCondition condition = assertInstanceOf(SetCondition.class,
				filter("id", IBaseSQLCondition.EQUALS_OPERATOR, "42").getCondition());
		assertArrayEquals(new Object[][] { { Integer.valueOf(42) } }, (Object[][]) condition.getValues());
		assertTrue(condition.isAndCondition());
		assertEquals("id", condition.getKeys()[0].getColumnName());
	}

	@Test
	void anEmptyValueBecomesANullValue() {
		SetCondition condition = assertInstanceOf(SetCondition.class,
				filter("id", IBaseSQLCondition.EQUALS_OPERATOR, "").getCondition());
		assertInstanceOf(NullValue.class, ((Object[][]) condition.getValues())[0][0]);
	}

	@Test
	void aListOrArrayIsASetOfValues() {
		SetCondition in = assertInstanceOf(SetCondition.class,
				filter("id", IBaseSQLCondition.IN_OPERATOR, List.of("1", "2")).getCondition());
		assertArrayEquals(new Object[][] { { Integer.valueOf(1), Integer.valueOf(2) } }, (Object[][]) in.getValues());
		assertTrue(in.isAndCondition());

		SetCondition notIn = assertInstanceOf(SetCondition.class,
				filter("status", IBaseSQLCondition.NOT_IN_OPERATOR, new Object[] { "open", "new" }).getCondition());
		assertArrayEquals(new Object[][] { { "open", "new" } }, (Object[][]) notIn.getValues());
		assertFalse(notIn.isAndCondition(), "not in a set: none of the values");
	}

	@Test
	void aSelectIsASubquery() {
		SetCondition condition = assertInstanceOf(SetCondition.class,
				filter("id", IBaseSQLCondition.IN_OPERATOR | IBaseSQLCondition.IS_SQL_MODIFIER, "select id from other")
						.getCondition());
		assertEquals("select id from other", assertInstanceOf(QueryCustomSelect.class, condition.getValues()).getSql());
		assertInstanceOf(QueryCustomSelect.class,
				assertInstanceOf(SetCondition.class,
						filter("id", IBaseSQLCondition.IN_OPERATOR, "select id from other").getCondition()).getValues(),
				"also without the sql modifier");
	}

	@Test
	void betweenTakesTwoConvertedValues() {
		CompareCondition condition = assertInstanceOf(CompareCondition.class,
				filter("id", IBaseSQLCondition.BETWEEN_OPERATOR, List.of("1", "9")).getCondition());
		assertArrayEquals(new Object[] { Integer.valueOf(1), Integer.valueOf(9) }, (Object[]) condition.getOperand2());

		CompareCondition array = assertInstanceOf(CompareCondition.class,
				filter("id", IBaseSQLCondition.NOT_BETWEEN_OPERATOR, new Object[] { "2", "3" }).getCondition());
		assertArrayEquals(new Object[] { Integer.valueOf(2), Integer.valueOf(3) }, (Object[]) array.getOperand2());

		Object[] missing = (Object[]) assertInstanceOf(CompareCondition.class,
				filter("id", IBaseSQLCondition.BETWEEN_OPERATOR, "1").getCondition()).getOperand2();
		assertInstanceOf(NullValue.class, missing[0], "one value is not a range");
		assertInstanceOf(NullValue.class, missing[1]);
	}

	@Test
	void aLikeValueIsNotConverted() {
		CompareCondition condition = assertInstanceOf(CompareCondition.class,
				filter("status", IBaseSQLCondition.LIKE_OPERATOR, "op%").getCondition());
		assertEquals("op%", condition.getOperand2());
		assertEquals(IBaseSQLCondition.LIKE_OPERATOR, condition.getOperator());
	}

	@Test
	void anIsNullValueIsANullOfTheColumnType() {
		CompareCondition condition = assertInstanceOf(CompareCondition.class,
				filter("id", IBaseSQLCondition.ISNULL_OPERATOR, null).getCondition());
		assertInstanceOf(NullValue.class, condition.getOperand2());
	}
}
