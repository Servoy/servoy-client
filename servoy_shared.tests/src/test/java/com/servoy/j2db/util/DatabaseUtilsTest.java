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

package com.servoy.j2db.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Types;
import java.util.HashMap;
import java.util.List;

import org.json.JSONException;
import org.junit.jupiter.api.Test;

import com.servoy.base.persistence.IBaseColumn;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.ColumnInfo;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.ServerSettings;
import com.servoy.j2db.persistence.SortingNullprecedence;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.util.xmlxport.ColumnInfoDef;
import com.servoy.j2db.util.xmlxport.ServerDef;
import com.servoy.j2db.util.xmlxport.TableDef;

/**
 * Reading the .dbi files of tables and servers ({@link DatabaseUtils}): every
 * column property, the order of the columns, the server settings, and how the
 * column information is put on the columns of a table (also for an in memory
 * table).
 */
@SuppressWarnings("nls")
class DatabaseUtilsTest {
	private static final String FULL_COLUMN = "{name:'Code',creationOrderIndex:1,dataType:" + Types.VARCHAR
			+ ",length:20,allowNull:true,autoEnterType:" + ColumnInfo.SEQUENCE_AUTO_ENTER + ",autoEnterSubType:"
			+ ColumnInfo.SERVOY_SEQUENCE
			+ ",sequenceStepSize:5,preSequenceChars:'C-',postSequenceChars:'-X',defaultValue:'d',lookupValue:'l',databaseSequenceName:'seq'"
			+ ",titleText:'The code',description:'desc',foreignType:'other',converterName:'conv',converterProperties:'cp',validatorName:'val'"
			+ ",validatorProperties:'vp',defaultFormat:'#',elementTemplateProperties:'etp',flags:"
			+ IBaseColumn.UUID_COLUMN
			+ ",dataProviderID:'CODE_DP',containsMetaData:3,sortIgnorecase:true,sortingNullprecedence:'ascNullsLast'"
			+ ",compatibleColumnTypes:'[[" + Types.CHAR + ",20,0]]'}";

	private static String table(String columns) {
		return "{name:'orders',tableType:" + ITable.TABLE + ",columns:[" + columns + "]}";
	}

	@Test
	void everyPropertyOfAColumnIsRead() throws Exception {
		TableDef table = DatabaseUtils.deserializeTableInfo(table(FULL_COLUMN));

		ColumnInfoDef column = table.columnInfoDefSet.get(0);
		assertEquals("Code", column.name);
		assertEquals(ColumnType.getInstance(Types.VARCHAR, 20, 0), column.columnType);
		assertEquals(List.of(ColumnType.getInstance(Types.CHAR, 20, 0)), column.compatibleColumnTypes);
		assertTrue(column.allowNull);
		assertEquals(ColumnInfo.SEQUENCE_AUTO_ENTER, column.autoEnterType);
		assertEquals(ColumnInfo.SERVOY_SEQUENCE, column.autoEnterSubType);
		assertEquals(5, column.sequenceStepSize);
		assertEquals("C-", column.preSequenceChars);
		assertEquals("-X", column.postSequenceChars);
		assertEquals("d", column.defaultValue);
		assertEquals("l", column.lookupValue);
		assertEquals("seq", column.databaseSequenceName);
		assertEquals("The code", column.titleText);
		assertEquals("desc", column.description);
		assertEquals("other", column.foreignType);
		assertEquals("conv", column.converterName);
		assertEquals("cp", column.converterProperties);
		assertEquals("val", column.validatorName);
		assertEquals("vp", column.validatorProperties);
		assertEquals("#", column.defaultFormat);
		assertEquals("etp", column.elementTemplateProperties);
		assertEquals(IBaseColumn.UUID_COLUMN, column.flags);
		assertEquals("code_dp", column.dataProviderID, "the dataprovider id is lower case");
		assertEquals(Integer.valueOf(3), column.containsMetaData);
		assertEquals(Boolean.TRUE, column.sortIgnorecase);
		assertSame(SortingNullprecedence.ascNullsLast, column.sortingNullprecedence);
		assertEquals(table(FULL_COLUMN), table.dbiFileContents, "the file contents are kept");
	}

	@Test
	void aColumnWithOnlyItsRequiredPropertiesGetsTheDefaults() throws Exception {
		ColumnInfoDef column = DatabaseUtils.deserializeTableInfo(table(
				"{name:'id',creationOrderIndex:0,dataType:" + Types.INTEGER + ",allowNull:false}")).columnInfoDefSet
				.get(0);

		assertEquals(ColumnType.getInstance(Types.INTEGER, 0, 0), column.columnType);
		assertNull(column.compatibleColumnTypes);
		assertFalse(column.allowNull);
		assertEquals(ColumnInfo.NO_AUTO_ENTER, column.autoEnterType);
		assertEquals(ColumnInfo.NO_SEQUENCE_SELECTED, column.autoEnterSubType);
		assertEquals(1, column.sequenceStepSize);
		assertNull(column.defaultValue);
		assertNull(column.dataProviderID);
		assertNull(column.containsMetaData);
		assertNull(column.sortIgnorecase);
		assertNull(column.sortingNullprecedence);
		assertEquals(0, column.flags);
	}

	@Test
	void theColumnsAreSortedOnTheirCreationOrderThenTheirNameUnlessAskedNotTo() throws Exception {
		String columns = "{name:'b',creationOrderIndex:2,dataType:4,allowNull:true},{name:'z',creationOrderIndex:1,dataType:4,allowNull:true}"
				+ ",{name:'a',creationOrderIndex:2,dataType:4,allowNull:true}";

		assertEquals(List.of("z", "a", "b"),
				DatabaseUtils.deserializeTableInfo(table(columns)).columnInfoDefSet.stream().map(c -> c.name).toList());
		assertEquals(List.of("b", "z", "a"), DatabaseUtils.deserializeTableInfo(table(columns), false).columnInfoDefSet
				.stream().map(c -> c.name).toList());
	}

	@Test
	void aTableWithoutColumnsHasNoColumnInformation() throws Exception {
		TableDef table = DatabaseUtils.deserializeTableInfo("{name:'empty',tableType:" + ITable.VIEW + "}");

		assertEquals("empty", table.name);
		assertEquals(ITable.VIEW, table.tableType);
		assertTrue(table.columnInfoDefSet.isEmpty());
		assertFalse(table.hiddenInDeveloper);
	}

	@Test
	void anInvalidDbiFileFailsTheRead() {
		assertThrows(JSONException.class, () -> DatabaseUtils.deserializeTableInfo("{name:'x'"));
		assertThrows(JSONException.class, () -> DatabaseUtils.deserializeTableInfo("{tableType:0}"),
				"a table needs a name");
	}

	@Test
	void theServerSettingsSurviveTheirDbiForm() throws Exception {
		ServerSettings settings = new ServerSettings(true, SortingNullprecedence.ascNullsFirst, Boolean.FALSE,
				Boolean.TRUE);

		String dbi = DatabaseUtils.serializeServerSettings(settings);
		ServerDef server = DatabaseUtils.deserializeServerInfo("crm", dbi);

		assertEquals("crm", server.name);
		assertEquals(dbi, server.dbiFileContents);
		assertTrue(server.serverSettings.isSortIgnorecase());
		assertSame(SortingNullprecedence.ascNullsFirst, server.serverSettings.getSortingNullprecedence());
		assertEquals(Boolean.FALSE, server.serverSettings.getQueryProcedures());
		assertEquals(Boolean.TRUE, server.serverSettings.getClientOnlyConnections());
	}

	@Test
	void serverSettingsWithoutTheOptionalValuesKeepThemUnset() throws Exception {
		ServerDef server = DatabaseUtils.deserializeServerInfo("crm",
				DatabaseUtils.serializeServerSettings(new ServerSettings(false, null, null, null)));

		assertFalse(server.serverSettings.isSortIgnorecase());
		assertNull(server.serverSettings.getSortingNullprecedence());
		assertNull(server.serverSettings.getQueryProcedures());
		assertNull(server.serverSettings.getClientOnlyConnections());
		assertSame(ServerSettings.DEFAULT, DatabaseUtils.deserializeServerInfo("crm", null).serverSettings,
				"no file, the default settings");
	}

	@Test
	void theColumnInformationOfTheDefinitionIsPutOnTheColumn() throws Exception {
		Table orders = new Table("crm", "orders", true, ITable.TABLE, null, null);
		Column code = new Column(orders, "code", ColumnType.getInstance(Types.VARCHAR, 20, 0), true);
		orders.addColumn(code);
		Column other = new Column(orders, "other", ColumnType.getInstance(Types.INTEGER, 0, 0), true);
		orders.addColumn(other);
		ColumnInfoDef definition = DatabaseUtils.deserializeTableInfo(table(FULL_COLUMN)).columnInfoDefSet.get(0);
		definition.flags = IBaseColumn.PK_COLUMN;
		HashMap<String, ColumnInfoDef> definitions = new HashMap<>();
		definitions.put("code", definition);

		DatabaseUtils.updateTableColumnInfos(null, orders, definitions);

		ColumnInfo info = code.getColumnInfo();
		assertNotNull(info);
		assertEquals("The code", info.getTitleText());
		assertEquals("C-", info.getPreSequenceChars());
		assertEquals(5, info.getSequenceStepSize());
		assertEquals("code_dp", info.getDataProviderID());
		assertEquals("conv", info.getConverterName());
		assertEquals("val", info.getValidatorName());
		assertEquals(Boolean.TRUE, info.getSortIgnorecase());
		assertSame(SortingNullprecedence.ascNullsLast, info.getSortingNullprecedence());
		assertTrue(code.isDatabasePK(), "the pk flag makes the column a database pk");
		assertNull(other.getColumnInfo(), "a column without a definition is left alone");
	}

	@Test
	void anInMemoryTableGetsTheColumnsOfItsDefinitionAndInformationForTheOthers() throws Exception {
		Table table = new Table("mem", "items", true, ITable.TABLE, null, null);
		Column id = table.createNewColumn(DummyValidator.INSTANCE, "id", ColumnType.getInstance(Types.INTEGER, 0, 0),
				false, true);

		DatabaseUtils.deserializeInMemoryTable(null, table, new ServoyJSONObject(
				"{name:'items',tableType:0,isMetaData:true,columns:[" + FULL_COLUMN.replace("'Code'", "'code'") + "]}",
				false));

		Column code = table.getColumn("code");
		assertNotNull(code, "the column of the definition is created");
		assertEquals("The code", code.getColumnInfo().getTitleText());
		assertNotNull(id.getColumnInfo(), "the existing column gets column information");
		assertEquals(ColumnInfo.NO_AUTO_ENTER, id.getColumnInfo().getAutoEnterType(),
				"no sequence: the table already had column information");
		assertTrue(table.isMarkedAsMetaData());
	}

	@Test
	void theSinglePkOfANewTableGetsAServoySequence() throws Exception {
		Table table = new Table("mem", "items", true, ITable.TABLE, null, null);
		Column id = table.createNewColumn(DummyValidator.INSTANCE, "id", ColumnType.getInstance(Types.INTEGER, 0, 0),
				false, true);

		DatabaseUtils.deserializeInMemoryTable(null, table,
				new ServoyJSONObject("{name:'items',tableType:0,columns:[]}", false));

		assertEquals(ColumnInfo.SEQUENCE_AUTO_ENTER, id.getColumnInfo().getAutoEnterType());
		assertEquals(ColumnInfo.SERVOY_SEQUENCE, id.getColumnInfo().getAutoEnterSubType());
		assertFalse(table.isMarkedAsMetaData());
	}

	@Test
	void aUuidPkGetsTheUuidGeneratorAndATextColumnNoSequence() {
		Table table = new Table("mem", "items", true, ITable.TABLE, null, null);
		Column uuid = new Column(table, "uuid", ColumnType.getInstance(Types.VARCHAR, 36, 0), false);
		uuid.setDatabasePK(true);
		uuid.setFlag(IBaseColumn.UUID_COLUMN, true);
		Column name = new Column(table, "name", ColumnType.getInstance(Types.VARCHAR, 36, 0), false);
		name.setDatabasePK(true);

		DatabaseUtils.createNewColumnInfo(uuid, true);
		DatabaseUtils.createNewColumnInfo(name, true);

		assertEquals(ColumnInfo.UUID_GENERATOR, uuid.getSequenceType());
		assertEquals(ColumnInfo.NO_AUTO_ENTER, name.getColumnInfo().getAutoEnterType(),
				"only numbers get a servoy sequence");
	}
}
