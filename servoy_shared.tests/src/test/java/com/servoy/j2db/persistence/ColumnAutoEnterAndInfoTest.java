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

package com.servoy.j2db.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Timestamp;
import java.sql.Types;
import java.util.Date;
import java.util.TimeZone;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.base.persistence.IBaseColumn;
import com.servoy.j2db.IServiceProvider;
import com.servoy.j2db.dataprocessing.IClientHost;
import com.servoy.j2db.dataprocessing.IDataServer;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.util.UUID;

/**
 * The auto enter values of a {@link Column} for a new and a modified record
 * (system values, sequences, custom values), the compatibility and size checks
 * of column types, the flags and the html of a column, and the descriptions and
 * comparisons of a {@link ColumnInfo}.
 */
@SuppressWarnings("nls")
class ColumnAutoEnterAndInfoTest {
	private Table table;
	private IServiceProvider application;
	private IDataServer dataServer;

	@BeforeEach
	void setUp() throws Exception {
		table = new Table("crm", "orders", true, ITable.TABLE, null, null);
		application = mock(IServiceProvider.class);
		dataServer = mock(IDataServer.class);
		IClientHost clientHost = mock(IClientHost.class);
		when(application.getDataServer()).thenReturn(dataServer);
		when(application.getClientHost()).thenReturn(clientHost);
		when(application.getClientID()).thenReturn("client");
		when(application.getUserName()).thenReturn("jane");
		when(application.getTimeZone()).thenReturn(TimeZone.getDefault());
		when(clientHost.getServerTime("client")).thenReturn(new Date(5000L));
	}

	private Column column(String name, int sqlType, int autoEnterType, int autoEnterSubType) {
		Column column = new Column(table, name, ColumnType.getInstance(sqlType, 50, 0), true);
		table.addColumn(column);
		ColumnInfo info = new ColumnInfo(true);
		info.setUUID(UUID.randomUUID());
		info.setAutoEnterType(autoEnterType);
		info.setAutoEnterSubType(autoEnterSubType);
		column.setColumnInfo(info);
		return column;
	}

	@Test
	void creationSystemValuesAreFilledInForANewRecordOnly() throws Exception {
		Column serverTime = column("created_at", Types.TIMESTAMP, ColumnInfo.SYSTEM_VALUE_AUTO_ENTER,
				ColumnInfo.SYSTEM_VALUE_CREATION_SERVER_DATETIME);
		assertEquals(new Timestamp(5000L), serverTime.getNewRecordValue(application));
		assertNull(serverTime.getModificationValue(application), "a creation value does not change on modification");

		long before = System.currentTimeMillis();
		Timestamp clientTime = (Timestamp) column("created", Types.TIMESTAMP, ColumnInfo.SYSTEM_VALUE_AUTO_ENTER,
				ColumnInfo.SYSTEM_VALUE_CREATION_DATETIME).getNewRecordValue(application);
		assertTrue(clientTime.getTime() >= before - 1000, "the client date in the server time zone");

		assertEquals("jane", column("created_by", Types.VARCHAR, ColumnInfo.SYSTEM_VALUE_AUTO_ENTER,
				ColumnInfo.SYSTEM_VALUE_CREATION_USERNAME).getNewRecordValue(application));
		assertNull(column("other", Types.VARCHAR, ColumnInfo.SYSTEM_VALUE_AUTO_ENTER, ColumnInfo.DATABASE_MANAGED)
				.getNewRecordValue(application));
	}

	@Test
	void theUserUidIsConvertedToTheTypeOfTheColumn() throws Exception {
		when(application.getUserUID()).thenReturn("42");
		assertEquals("42", column("uid_text", Types.VARCHAR, ColumnInfo.SYSTEM_VALUE_AUTO_ENTER,
				ColumnInfo.SYSTEM_VALUE_CREATION_USERUID).getNewRecordValue(application));
		assertEquals(Integer.valueOf(42), column("uid_int", Types.INTEGER, ColumnInfo.SYSTEM_VALUE_AUTO_ENTER,
				ColumnInfo.SYSTEM_VALUE_CREATION_USERUID).getNewRecordValue(application));
		assertEquals(Double.valueOf(42), column("uid_num", Types.DOUBLE, ColumnInfo.SYSTEM_VALUE_AUTO_ENTER,
				ColumnInfo.SYSTEM_VALUE_MODIFICATION_USERUID).getModificationValue(application));
		when(application.getUserUID()).thenReturn(null);
		assertEquals("",
				column("uid_none", Types.VARCHAR, ColumnInfo.SYSTEM_VALUE_AUTO_ENTER,
						ColumnInfo.SYSTEM_VALUE_MODIFICATION_USERUID).getModificationValue(application),
				"no user is an empty uid");
	}

	@Test
	void modificationSystemValuesAreFilledInOnEveryChange() throws Exception {
		assertEquals(new Timestamp(5000L), column("changed_at", Types.TIMESTAMP, ColumnInfo.SYSTEM_VALUE_AUTO_ENTER,
				ColumnInfo.SYSTEM_VALUE_MODIFICATION_SERVER_DATETIME).getModificationValue(application));
		assertInstanceOf(Timestamp.class, column("changed", Types.TIMESTAMP, ColumnInfo.SYSTEM_VALUE_AUTO_ENTER,
				ColumnInfo.SYSTEM_VALUE_MODIFICATION_DATETIME).getModificationValue(application));
		Column changedBy = column("changed_by", Types.VARCHAR, ColumnInfo.SYSTEM_VALUE_AUTO_ENTER,
				ColumnInfo.SYSTEM_VALUE_MODIFICATION_USERNAME);
		assertEquals("jane", changedBy.getModificationValue(application));
		assertNull(column("note", Types.VARCHAR, ColumnInfo.NO_AUTO_ENTER, ColumnInfo.NO_SYSTEM_VALUE)
				.getModificationValue(application));
	}

	@Test
	void aSequenceColumnGetsTheNextSequenceOfTheDataServer() throws Exception {
		Column id = column("order_id", Types.INTEGER, ColumnInfo.SEQUENCE_AUTO_ENTER, ColumnInfo.SERVOY_SEQUENCE);
		when(dataServer.getNextSequence("crm", "orders", "order_id", id.getColumnInfo().getUUID(), "crm"))
				.thenReturn(Integer.valueOf(7));
		assertEquals(Integer.valueOf(7), id.getNewRecordValue(application));
		assertTrue(id.hasSequence());

		when(application.getDataServer()).thenReturn(null);
		assertEquals(Integer.valueOf(0), id.getNewRecordValue(application), "no data server, a placeholder value");
	}

	@Test
	void aColumnWithoutColumnInfoUsesItsOwnSequenceType() throws Exception {
		Column id = new Column(table, "line_id", ColumnType.getInstance(Types.INTEGER, 0, 0), true);
		table.addColumn(id);
		assertNull(id.getNewRecordValue(application), "no sequence");
		id.setSequenceType(ColumnInfo.SERVOY_SEQUENCE);
		when(dataServer.getNextSequence("crm", "orders", "line_id", null, "crm")).thenReturn(Integer.valueOf(3));
		assertEquals(Integer.valueOf(3), id.getNewRecordValue(application),
				"SVY-21731: before the column info is loaded");
		assertNull(id.getModificationValue(application));
	}

	@Test
	void aCustomValueIsConvertedToTheTypeOfTheColumn() throws Exception {
		Column status = column("status", Types.VARCHAR, ColumnInfo.CUSTOM_VALUE_AUTO_ENTER, 0);
		status.getColumnInfo().setDefaultValue("open");
		assertEquals("open", status.getNewRecordValue(application));
		Column count = column("count", Types.INTEGER, ColumnInfo.CUSTOM_VALUE_AUTO_ENTER, 0);
		count.getColumnInfo().setDefaultValue("5");
		assertEquals(Integer.valueOf(5), count.getNewRecordValue(application));
		Column price = column("price", Types.DOUBLE, ColumnInfo.CUSTOM_VALUE_AUTO_ENTER, 0);
		price.getColumnInfo().setDefaultValue("2.5");
		assertEquals(Double.valueOf(2.5), price.getNewRecordValue(application));
		Column noSequence = column("seq", Types.VARCHAR, ColumnInfo.SEQUENCE_AUTO_ENTER,
				ColumnInfo.NO_SEQUENCE_SELECTED);
		noSequence.getColumnInfo().setDefaultValue("x");
		assertEquals("x", noSequence.getNewRecordValue(application),
				"a sequence without a type falls through to the custom value");
	}

	@Test
	void columnTypesAreCompatibleWhenTheirDefaultTypesMatch() {
		ColumnType varchar10 = ColumnType.getInstance(Types.VARCHAR, 10, 0);
		ColumnType varchar20 = ColumnType.getInstance(Types.VARCHAR, 20, 0);
		assertTrue(Column.isColumnInfoCompatible(null, null, true));
		assertFalse(Column.isColumnInfoCompatible(null, varchar10, true));
		assertTrue(Column.isColumnInfoCompatible(varchar10, varchar10, true));
		assertFalse(Column.isColumnInfoCompatible(varchar10, varchar20, true), "a different text length");
		assertTrue(Column.isColumnInfoCompatible(varchar10, varchar20, false));
		assertTrue(Column.isColumnInfoCompatible(varchar10, ColumnType.getInstance(Types.VARCHAR, 0, 0), true),
				"no length is any length");
		assertTrue(Column.isColumnInfoCompatible(ColumnType.getInstance(Types.DOUBLE, 0, 0),
				ColumnType.getInstance(Types.INTEGER, 0, 0), true), "an integer fits in a number");
		assertFalse(Column.isColumnInfoCompatible(ColumnType.getInstance(Types.INTEGER, 0, 0),
				ColumnType.getInstance(Types.DOUBLE, 0, 0), true));
		assertFalse(Column.isColumnInfoCompatible(varchar10, ColumnType.getInstance(Types.INTEGER, 0, 0), false));
	}

	@Test
	void theSizeOfAValueIsMeasuredForTextAndMediaOnly() {
		ColumnType text = ColumnType.getInstance(Types.VARCHAR, 10, 0);
		ColumnType media = ColumnType.getInstance(Types.BLOB, 0, 0);
		assertEquals(0, Column.getObjectSize(null, text));
		assertEquals(5, Column.getObjectSize("hello", text));
		assertEquals(16, Column.getObjectSize(UUID.randomUUID(), text));
		assertEquals(3, Column.getObjectSize(new byte[3], media));
		assertEquals(16, Column.getObjectSize(UUID.randomUUID(), media));
		assertEquals(0, Column.getObjectSize(Integer.valueOf(123456), ColumnType.getInstance(Types.INTEGER, 0, 0)),
				"the db makes numbers fit");
		assertEquals(0, Column.getObjectSize(new Object[] { "a" }, ColumnType.getInstance(Types.ARRAY, 0, 0)));
		assertEquals(Integer.MAX_VALUE, Column.getObjectSize(Integer.valueOf(1), text), "not a string: never fits");
	}

	@Test
	void flagsHtmlAndTitleDescribeTheColumn() {
		assertEquals("pk uuid tenant",
				Column.getFlagsString(IBaseColumn.PK_COLUMN | IBaseColumn.UUID_COLUMN | IBaseColumn.TENANT_COLUMN));
		assertEquals("row_ident excluded native", Column.getFlagsString(
				IBaseColumn.USER_ROWID_COLUMN | IBaseColumn.EXCLUDED_COLUMN | IBaseColumn.NATIVE_COLUMN));
		assertEquals("", Column.getFlagsString(0));

		Column name = column("name", Types.VARCHAR, ColumnInfo.NO_AUTO_ENTER, 0);
		name.setAllowNull(false);
		assertEquals("<b>name</b> TEXT length: 50<br><pre><font color=\"red\">NOT NULL</font></pre>", name.toHTML());
		assertEquals("name", name.getTitle(), "without a title text the name");
		name.getColumnInfo().setTitleText("Customer name");
		assertEquals("Customer name", name.getTitle());

		name.setNativeTypename("citext");
		assertEquals("TEXT", name.getTypeAsString(), "only a native column shows its native type");
		name.setFlag(IBaseColumn.NATIVE_COLUMN, true);
		assertEquals("citext", name.getTypeAsString());
	}

	@Test
	void theDataProviderIdIsKeptInTheColumnInfoWhenItDiffersFromTheName() {
		Column name = column("name", Types.VARCHAR, ColumnInfo.NO_AUTO_ENTER, 0);
		name.setDataProviderID("customer_name");
		assertEquals("customer_name", name.getDataProviderID());
		assertEquals("customer_name", name.getColumnInfo().getDataProviderID());
		assertTrue(name.getColumnInfo().isChanged());
		name.setDataProviderID("name");
		assertNull(name.getColumnInfo().getDataProviderID(), "the name itself is not stored");
		assertEquals("name", name.getDataProviderID());

		Column plain = new Column(table, "code", ColumnType.getInstance(Types.VARCHAR, 5, 0), true);
		plain.setDataProviderID("code_id");
		assertEquals("code_id", plain.getDataProviderID(), "without column info it is kept on the column");
		Column sequenced = column("id", Types.INTEGER, ColumnInfo.SEQUENCE_AUTO_ENTER, ColumnInfo.DATABASE_SEQUENCE);
		sequenced.setDatabaseSequenceName("id_seq");
		assertEquals("id_seq", sequenced.getColumnInfo().getDatabaseSequenceName());
	}

	@Test
	void theColumnInfoDescribesItsAutoEnterAndSettings() {
		ColumnInfo info = new ColumnInfo(true);
		assertNull(info.getTextualPropertyInfo(true), "nothing to show");
		assertEquals("", info.getTextualPropertyInfo(false));

		info.setAutoEnterType(ColumnInfo.SEQUENCE_AUTO_ENTER);
		info.setAutoEnterSubType(ColumnInfo.DATABASE_IDENTITY);
		info.setTitleText("Id");
		info.setDefaultFormat("#");
		info.setForeignType("customers");
		info.setValidatorName("range");
		info.setConverterName("number");
		assertEquals("AE: Sequence Value,database identity T: Id,DF: #,FT: customers,V: range,C: number,",
				info.getTextualPropertyInfo(false));
		assertEquals(info.getTextualPropertyInfo(false), info.toHTML());
		String html = info.getTextualPropertyInfo(true);
		assertTrue(html.startsWith("<html><B>Auto Enter: </B>Sequence Value,database identity <B>Title: </B>Id<br>"),
				html);
		assertTrue(html.endsWith("<B>Converter: </B>number<br></html>"), html);
	}

	@Test
	void autoEnterTypesHaveReadableNames() {
		assertEquals("System Value", ColumnInfo.getAutoEnterTypeString(ColumnInfo.SYSTEM_VALUE_AUTO_ENTER));
		assertEquals("Related Value", ColumnInfo.getAutoEnterTypeString(ColumnInfo.LOOKUP_VALUE_AUTO_ENTER));
		assertEquals("none", ColumnInfo.getAutoEnterTypeString(99));
		assertEquals("db seq", ColumnInfo.getSeqDisplayTypeString(ColumnInfo.DATABASE_SEQUENCE));
		assertEquals("uuid generator", ColumnInfo.getSeqDisplayTypeString(ColumnInfo.UUID_GENERATOR));
		assertEquals("none", ColumnInfo.getSeqDisplayTypeString(ColumnInfo.NO_SEQUENCE_SELECTED));

		ColumnInfo info = new ColumnInfo(true);
		info.setDefaultValue("open");
		info.setLookupValue("orders_to_customers.name");
		assertEquals("modification user uid", info.getAutoEnterSubTypeString(ColumnInfo.SYSTEM_VALUE_AUTO_ENTER,
				ColumnInfo.SYSTEM_VALUE_MODIFICATION_USERUID));
		assertEquals("database managed",
				info.getAutoEnterSubTypeString(ColumnInfo.SYSTEM_VALUE_AUTO_ENTER, ColumnInfo.DATABASE_MANAGED));
		assertEquals("Servoy sequence",
				info.getAutoEnterSubTypeString(ColumnInfo.SEQUENCE_AUTO_ENTER, ColumnInfo.SERVOY_SEQUENCE));
		assertEquals("open", info.getAutoEnterSubTypeString(ColumnInfo.CUSTOM_VALUE_AUTO_ENTER, 0));
		assertEquals("orders_to_customers.name", info.getAutoEnterSubTypeString(ColumnInfo.LOOKUP_VALUE_AUTO_ENTER, 0));
		assertEquals("", info.getAutoEnterSubTypeString(ColumnInfo.NO_AUTO_ENTER, 0));
	}

	@Test
	void noAutoEnterEqualsAnAutoEnterWithoutASubType() {
		ColumnInfo none = new ColumnInfo(true);
		assertTrue(none.hasSameAutoEnterType(ColumnInfo.SEQUENCE_AUTO_ENTER, ColumnInfo.NO_SEQUENCE_SELECTED, null));
		assertTrue(none.hasSameAutoEnterType(ColumnInfo.SYSTEM_VALUE_AUTO_ENTER, ColumnInfo.NO_SYSTEM_VALUE, null));
		assertFalse(none.hasSameAutoEnterType(ColumnInfo.SEQUENCE_AUTO_ENTER, ColumnInfo.SERVOY_SEQUENCE, null));

		ColumnInfo sequence = new ColumnInfo(true);
		sequence.setAutoEnterType(ColumnInfo.SEQUENCE_AUTO_ENTER);
		sequence.setAutoEnterSubType(ColumnInfo.DATABASE_SEQUENCE);
		sequence.setDatabaseSequenceName("seq_a");
		assertTrue(
				sequence.hasSameAutoEnterType(ColumnInfo.SEQUENCE_AUTO_ENTER, ColumnInfo.DATABASE_SEQUENCE, "seq_a"));
		assertFalse(
				sequence.hasSameAutoEnterType(ColumnInfo.SEQUENCE_AUTO_ENTER, ColumnInfo.DATABASE_SEQUENCE, "seq_b"),
				"a renamed sequence");
		assertFalse(sequence.hasSameAutoEnterType(ColumnInfo.NO_AUTO_ENTER, 0, null));
		assertTrue(sequence.hasSequence());
		assertFalse(sequence.hasSystemValue());

		ColumnInfo emptySequence = new ColumnInfo(true);
		emptySequence.setAutoEnterType(ColumnInfo.SEQUENCE_AUTO_ENTER);
		emptySequence.setAutoEnterSubType(ColumnInfo.NO_SEQUENCE_SELECTED);
		assertTrue(emptySequence.hasSameAutoEnterType(ColumnInfo.NO_AUTO_ENTER, 0, null));
		assertFalse(emptySequence.hasSequence());
	}

	@Test
	void copyFromTakesAllSettingsOfAnotherColumnInfo() {
		ColumnInfo source = new ColumnInfo(true);
		source.setAutoEnterType(ColumnInfo.CUSTOM_VALUE_AUTO_ENTER);
		source.setDefaultValue("open");
		source.setTitleText("Status");
		source.setDescription("the status");
		source.setDataProviderID("state");
		source.setFlags(IBaseColumn.TENANT_COLUMN);
		source.setSortIgnorecase(Boolean.TRUE);
		source.addCompatibleColumnType(ColumnType.getInstance(Types.VARCHAR, 20, 0));
		source.addCompatibleColumnType(ColumnType.getInstance(Types.VARCHAR, 20, 0));

		ColumnInfo copy = new ColumnInfo(true);
		copy.copyFrom(source);
		copy.copyFrom(null);

		assertEquals(ColumnInfo.CUSTOM_VALUE_AUTO_ENTER, copy.getAutoEnterType());
		assertEquals("open", copy.getDefaultValue());
		assertEquals("Status", copy.getTitleText());
		assertEquals("the status", copy.getDescription());
		assertEquals("state", copy.getDataProviderID());
		assertTrue(copy.hasFlag(IBaseColumn.TENANT_COLUMN));
		assertEquals(Boolean.TRUE, copy.getSortIgnorecase());
		assertEquals(1, copy.getCompatibleColumnTypes().size(), "a compatible type is added once");
		assertTrue(copy.isCompatibleColumnType(ColumnType.getInstance(Types.VARCHAR, 20, 0)));
	}
}
