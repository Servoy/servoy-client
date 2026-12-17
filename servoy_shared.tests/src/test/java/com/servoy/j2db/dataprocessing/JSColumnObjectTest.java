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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Types;

import org.junit.jupiter.api.Test;

import com.servoy.base.persistence.IBaseColumn;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.ColumnInfo;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.ColumnType;

/**
 * A column of a new table in scripting ({@link JSColumnObject}): null values,
 * flags, the sequence type, the row identifier type and the database sequence
 * name are set on the column.
 */
@SuppressWarnings("nls")
class JSColumnObjectTest {
	private static JSColumnObject column() {
		Table table = new Table("crm", "orders", true, ITable.TABLE, null, null);
		Column column = new Column(table, "id", ColumnType.getInstance(Types.INTEGER, 0, 0), false);
		table.addColumn(column);
		column.setColumnInfo(new ColumnInfo(true));
		return new JSColumnObject(column, null, table);
	}

	@Test
	void nullValuesAndFlagsAreSetOnTheColumn() {
		JSColumnObject column = column();
		column.js_setAllowNull(false);
		assertFalse(column.js_getAllowNull());
		column.js_setAllowNull(true);
		assertTrue(column.js_getAllowNull());
		column.js_setFlag(IBaseColumn.UUID_COLUMN, true);
		assertTrue(column.js_isUUID());
		column.js_setFlag(IBaseColumn.UUID_COLUMN, false);
		assertFalse(column.js_isUUID());
	}

	@Test
	void theSequenceTypeIsMappedBack() {
		JSColumnObject column = column();
		for (int type : new int[] { JSColumn.SERVOY_SEQUENCE, JSColumn.DATABASE_SEQUENCE, JSColumn.DATABASE_IDENTITY,
				JSColumn.UUID_GENERATOR }) {
			column.js_setSequenceType(type);
			assertEquals(type, column.js_getSequenceType());
		}
		column.js_setSequenceType(JSColumn.NONE);
		assertEquals(JSColumn.NONE, column.js_getSequenceType());
		assertEquals(ColumnInfo.NO_SEQUENCE_SELECTED, column.getColumn().getSequenceType());
	}

	@Test
	void theRowIdentifierType() {
		JSColumnObject column = column();
		column.js_setRowIdentifierType(JSColumn.PK_COLUMN);
		assertEquals(JSColumn.PK_COLUMN, column.js_getRowIdentifierType());
		column.js_setRowIdentifierType(JSColumn.ROWID_COLUMN);
		assertEquals(JSColumn.ROWID_COLUMN, column.js_getRowIdentifierType());
		column.js_setRowIdentifierType(JSColumn.NONE);
		assertEquals(JSColumn.NONE, column.js_getRowIdentifierType());
	}

	@Test
	void theDatabaseSequenceName() {
		JSColumnObject column = column();
		column.js_setDatabaseSequenceName("orders_seq");
		assertEquals("orders_seq", column.getColumn().getColumnInfo().getDatabaseSequenceName());
	}
}
