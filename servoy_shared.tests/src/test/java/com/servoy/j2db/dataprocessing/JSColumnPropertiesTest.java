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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Types;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.base.persistence.IBaseColumn;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.ColumnInfo;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.ColumnType;

/**
 * A column as scripting sees it ({@link JSColumn}): its names, quoted by the
 * server, its types, length and scale, its row identifier and uuid flags, the
 * sequence type mapped to the scripting constants, and the texts of its column
 * info.
 */
@SuppressWarnings("nls")
class JSColumnPropertiesTest {
	private Table table;
	private IServer server;

	@BeforeEach
	void setUp() {
		table = new Table("crm", "orders", true, ITable.TABLE, null, null);
		server = mock(IServer.class);
	}

	private Column column(String name, int sqlType, int length, int scale) {
		Column column = new Column(table, name, ColumnType.getInstance(sqlType, length, scale), true);
		table.addColumn(column);
		return column;
	}

	@Test
	void theNamesAreQuotedByTheServer() throws Exception {
		JSColumn column = new JSColumn(column("Amount", Types.NUMERIC, 10, 2), server, table);
		when(server.getQuotedIdentifier("orders", "Amount")).thenReturn("\"orders\".\"amount\"");
		when(server.getQuotedIdentifier(null, "Amount")).thenReturn("\"amount\"");
		assertEquals("amount", column.js_getName());
		assertEquals("amount", column.js_getDataProviderID());
		assertEquals("Amount", column.js_getSQLName());
		assertEquals("\"orders\".\"amount\"", column.js_getQualifiedName());
		assertEquals("\"amount\"", column.js_getQuotedSQLName());
		assertEquals("JSColumn[amount]", column.toString());
		assertEquals("JSColumn", column.getPrefix());
		assertSame(server, column.getServer());
		assertNull(column.getAllReturnedTypes());
	}

	@Test
	void aServerThatFailsGivesNoQuotedName() throws Exception {
		JSColumn column = new JSColumn(column("amount", Types.NUMERIC, 10, 2), server, table);
		when(server.getQuotedIdentifier("orders", "amount")).thenThrow(new RepositoryException("down"));
		when(server.getQuotedIdentifier(null, "amount")).thenThrow(new RepositoryException("down"));
		assertNull(column.js_getQualifiedName());
		assertNull(column.js_getQuotedSQLName());
	}

	@Test
	void theTypesLengthAndScale() {
		JSColumn column = new JSColumn(column("amount", Types.NUMERIC, 10, 2), server, table);
		assertEquals(IColumnTypes.NUMBER, column.js_getType());
		assertEquals(Types.NUMERIC, column.js_getSQLType());
		assertEquals("NUMBER", column.js_getTypeAsString());
		assertEquals(10, column.js_getLength());
		assertEquals(2, column.js_getScale());
		assertTrue(column.js_getAllowNull());
		assertEquals("orders", column.js_getTable().js_getSQLName());
	}

	@Test
	void theRowIdentifierAndUuidFlags() {
		Column pk = column("id", Types.VARCHAR, 36, 0);
		pk.setDatabasePK(true);
		pk.setColumnInfo(new ColumnInfo(true));
		pk.setFlag(IBaseColumn.UUID_COLUMN, true);
		JSColumn id = new JSColumn(pk, server, table);
		assertTrue(id.js_isRowIdentifier());
		assertEquals(JSColumn.PK_COLUMN, id.js_getRowIdentifierType());
		assertTrue(id.js_isUUID());
		assertTrue(id.js_hasFlag(IBaseColumn.UUID_COLUMN));

		Column rowId = column("code", Types.INTEGER, 0, 0);
		rowId.setRowIdentType(IBaseColumn.USER_ROWID_COLUMN);
		assertEquals(JSColumn.ROWID_COLUMN, new JSColumn(rowId, server, table).js_getRowIdentifierType());

		JSColumn plain = new JSColumn(column("note", Types.VARCHAR, 50, 0), server, table);
		assertFalse(plain.js_isRowIdentifier());
		assertEquals(JSColumn.NONE, plain.js_getRowIdentifierType());
		assertFalse(plain.js_isUUID());
	}

	@Test
	void theSequenceTypeIsMappedToTheScriptingConstants() {
		Column column = column("id", Types.INTEGER, 0, 0);
		ColumnInfo info = new ColumnInfo(true);
		column.setColumnInfo(info);
		JSColumn js = new JSColumn(column, server, table);
		assertEquals(JSColumn.NONE, js.js_getSequenceType());
		info.setAutoEnterType(ColumnInfo.SEQUENCE_AUTO_ENTER);
		info.setAutoEnterSubType(ColumnInfo.SERVOY_SEQUENCE);
		assertEquals(JSColumn.SERVOY_SEQUENCE, js.js_getSequenceType());
		info.setAutoEnterSubType(ColumnInfo.DATABASE_SEQUENCE);
		assertEquals(JSColumn.DATABASE_SEQUENCE, js.js_getSequenceType());
		info.setAutoEnterSubType(ColumnInfo.DATABASE_IDENTITY);
		assertEquals(JSColumn.DATABASE_IDENTITY, js.js_getSequenceType());
		info.setAutoEnterSubType(ColumnInfo.UUID_GENERATOR);
		assertEquals(JSColumn.UUID_GENERATOR, js.js_getSequenceType());
	}

	@Test
	void theTextsComeFromTheColumnInfo() {
		Column column = column("amount", Types.NUMERIC, 10, 2);
		JSColumn js = new JSColumn(column, server, table);
		assertNull(js.js_getDefaultFormat());
		assertNull(js.js_getForeignType());
		assertNull(js.js_getRawTitle());
		assertNull(js.js_getDescription());
		assertEquals("amount", js.js_getTitle(), "no title: the name");

		ColumnInfo info = new ColumnInfo(true);
		info.setDefaultFormat("#.00");
		info.setForeignType("currencies");
		info.setTitleText("Amount");
		info.setDescription("the total");
		column.setColumnInfo(info);
		assertEquals("#.00", js.js_getDefaultFormat());
		assertEquals("currencies", js.js_getForeignType());
		assertEquals("Amount", js.js_getRawTitle());
		assertEquals("Amount", js.js_getTitle());
		assertEquals("the total", js.js_getDescription());
	}
}
