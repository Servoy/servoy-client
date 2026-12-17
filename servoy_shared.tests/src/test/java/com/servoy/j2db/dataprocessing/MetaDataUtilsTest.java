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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.servoy.base.persistence.IBaseColumn;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.ColumnInfo;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.query.QueryColumn;
import com.servoy.j2db.query.QuerySelect;

/**
 * {@link MetaDataUtils}, the meta data tables whose contents are exported with
 * a solution: which tables can be meta data (uuid row identifiers, a
 * modification and a deletion date), the json of their contents both ways, the
 * query that reads them, and the check for columns that the table does not
 * have.
 */
@SuppressWarnings("nls")
class MetaDataUtilsTest {
	private static Column column(Table table, String name, int sqlType) {
		Column column = new Column(table, name, ColumnType.getInstance(sqlType, 0, 0), true);
		table.addColumn(column);
		return column;
	}

	private static Table metaDataTable() {
		Table table = new Table("crm", "settings", true, ITable.TABLE, null, null);
		Column id = column(table, "id", Types.VARCHAR);
		id.setDatabasePK(true);
		id.setColumnInfo(new ColumnInfo(true));
		id.setFlag(IBaseColumn.UUID_COLUMN, true);
		column(table, "modification_date", Types.TIMESTAMP);
		column(table, "deletion_date", Types.TIMESTAMP);
		return table;
	}

	@Test
	void aTableWithUuidKeysAndBothDatesCanBeMetaData() {
		Table table = metaDataTable();
		assertEquals(1, table.getRowIdentColumns().size());
		assertTrue(MetaDataUtils.canBeMarkedAsMetaData(table));
	}

	@Test
	void aTableWithoutUuidKeysOrDatesCannot() {
		Table intKey = new Table("crm", "a", true, ITable.TABLE, null, null);
		column(intKey, "id", Types.INTEGER).setDatabasePK(true);
		column(intKey, "modification_date", Types.TIMESTAMP);
		column(intKey, "deletion_date", Types.TIMESTAMP);
		assertFalse(MetaDataUtils.canBeMarkedAsMetaData(intKey), "the key is not a uuid");

		Table noDeletion = metaDataTable();
		noDeletion.removeColumn("deletion_date");
		assertFalse(MetaDataUtils.canBeMarkedAsMetaData(noDeletion));

		Table textDate = new Table("crm", "b", true, ITable.TABLE, null, null);
		Column id = column(textDate, "id", Types.VARCHAR);
		id.setDatabasePK(true);
		id.setColumnInfo(new ColumnInfo(true));
		id.setFlag(IBaseColumn.UUID_COLUMN, true);
		column(textDate, "modification_date", Types.VARCHAR);
		column(textDate, "deletion_date", Types.TIMESTAMP);
		assertFalse(MetaDataUtils.canBeMarkedAsMetaData(textDate), "the modification date is no date");
	}

	@Test
	void theContentsAreWrittenAsJsonAndReadBack() throws Exception {
		List<Object[]> rows = new ArrayList<>();
		rows.add(new Object[] { "a", Integer.valueOf(1), new byte[] { 1, 2, 3 } });
		rows.add(new Object[] { null, Integer.valueOf(2), null });
		BufferedDataSet set = new BufferedDataSet(new String[] { "name", "count", "data" },
				new int[] { Types.VARCHAR, Types.INTEGER, Types.BLOB }, rows);
		String json = MetaDataUtils.serializeTableMetaDataContents(set);
		assertTrue(json.contains("\"name\":\"name\"") && json.contains("\"rows\""), json);

		BufferedDataSet read = MetaDataUtils.deserializeTableMetaDataContents(json);
		assertArrayEquals(new String[] { "name", "count", "data" }, read.getColumnNames());
		assertEquals(2, read.getRowCount());
		assertEquals("a", read.getRow(0)[0]);
		assertEquals(1, ((Number) read.getRow(0)[1]).intValue());
		assertArrayEquals(new byte[] { 1, 2, 3 }, (byte[]) read.getRow(0)[2], "media is base64 in the json");
		assertNull(read.getRow(1)[0]);
		assertNull(read.getRow(1)[2]);
		assertEquals(Types.BLOB, BufferedDataSetInternal.getColumnTypeInfo(read)[2].getSqlType());

		assertNull(MetaDataUtils.serializeTableMetaDataContents(null));
		assertNull(MetaDataUtils.deserializeTableMetaDataContents(null));
	}

	@Test
	void aDateThatDoesNotParseIsLeftToTheDriver() throws Exception {
		BufferedDataSet read = MetaDataUtils.deserializeTableMetaDataContents(
				"{columns:[{name:'d',type:'[93,0,0]'},{name:'s',type:'[12,10,0,1]'}],rows:[['not a date','x']]}");
		assertEquals("not a date", read.getRow(0)[0]);
		assertEquals(1, BufferedDataSetInternal.getColumnTypeInfo(read)[1].getSubType(), "the optional sub type");
	}

	@Test
	void theQueryReadsAllButExcludedColumnsSortedByTheKey() {
		Table table = metaDataTable();
		column(table, "secret", Types.VARCHAR).setFlag(IBaseColumn.EXCLUDED_COLUMN, true);
		LinkedHashMap<Column, QueryColumn> columns = new LinkedHashMap<>();
		QuerySelect query = MetaDataUtils.createTableMetadataQuery(table, columns);
		assertEquals(List.of("id", "deletion_date", "modification_date"),
				columns.keySet().stream().map(Column::getName).toList(),
				"the key first, then by name, without the excluded column");
		assertEquals(3, query.getColumns().size());
		assertEquals(1, query.getSorts().size());
		assertEquals(3, MetaDataUtils.createTableMetadataQuery(table, null).getColumns().size());
	}

	@Test
	void metaDataWithColumnsTheTableDoesNotHaveIsRefused() {
		Table table = metaDataTable();
		RepositoryException e = assertThrows(RepositoryException.class, () -> MetaDataUtils.loadMetadataInTable(table,
				"{columns:[{name:'id',type:'[12,0,0]'},{name:'gone',type:'[12,0,0]'},{name:'other',type:'[4,0,0]'}],rows:[]}"));
		assertTrue(e.getMessage().contains("'gone' 'other'") && e.getMessage().contains("'settings'")
				&& e.getMessage().contains("'crm'"), e.getMessage());
	}
}
