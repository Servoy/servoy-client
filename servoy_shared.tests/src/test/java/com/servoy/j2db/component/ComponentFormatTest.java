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

package com.servoy.j2db.component;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Types;
import java.util.Properties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.IServiceProvider;
import com.servoy.j2db.dataprocessing.IConverterManager;
import com.servoy.j2db.dataprocessing.IFoundSetManagerInternal;
import com.servoy.j2db.dataprocessing.IUIConverter;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.ColumnInfo;
import com.servoy.j2db.persistence.ColumnWrapper;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IDataProviderLookup;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.ColumnType;

/**
 * The {@link ComponentFormat} of a component: the format of its property or
 * else the default format of its column or of the settings for its type, the ui
 * type a ui converter gives, the max length of a text column, and the ui
 * converter applied to and from a value.
 */
@SuppressWarnings("nls")
class ComponentFormatTest {
	private IServiceProvider application;
	private IFoundSetManagerInternal foundSetManager;
	private IConverterManager<IUIConverter> converters;
	private Properties settings;

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setUp() {
		settings = new Properties();
		settings.setProperty("locale.numberformat", "#,##0.00");
		settings.setProperty("locale.integerformat", "#,##0");
		application = mock(IServiceProvider.class);
		foundSetManager = mock(IFoundSetManagerInternal.class);
		converters = mock(IConverterManager.class);
		when(application.getSettings()).thenReturn(settings);
		when(application.getI18NMessageIfPrefixed(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
		when(application.getFoundSetManager()).thenReturn(foundSetManager);
		when(foundSetManager.getUIConverterManager()).thenReturn(converters);
	}

	private IUIConverter converter(String name, int toObjectType) {
		IUIConverter converter = mock(IUIConverter.class);
		when(converter.getToObjectType(org.mockito.ArgumentMatchers.any())).thenReturn(Integer.valueOf(toObjectType));
		when(converters.getConverter(name)).thenReturn(converter);
		return converter;
	}

	private static Column column(String name, int sqlType, int length) {
		Table table = new Table("crm", "orders", true, ITable.TABLE, null, null);
		Column column = new Column(table, name, ColumnType.getInstance(sqlType, length, 0), true);
		table.addColumn(column);
		return column;
	}

	@Test
	void withoutAFormatTheSettingsGiveTheDefaultOfTheType() {
		ComponentFormat number = ComponentFormat.getComponentFormat(null, IColumnTypes.NUMBER, application);
		assertEquals("#,##0.00", number.parsedFormat.getDisplayFormat());
		assertEquals(IColumnTypes.NUMBER, number.dpType);
		assertEquals(IColumnTypes.NUMBER, number.uiType);
		assertEquals("#,##0", ComponentFormat.getComponentFormat("", IColumnTypes.INTEGER, application).parsedFormat
				.getDisplayFormat());
		assertEquals("0.0", ComponentFormat.getComponentFormat("0.0", IColumnTypes.NUMBER, application).parsedFormat
				.getDisplayFormat());
	}

	@Test
	void theConverterFormatIsAnEmptyTextFormat() {
		ComponentFormat format = ComponentFormat.getComponentFormat("converter", IColumnTypes.NUMBER, application);
		assertEquals(IColumnTypes.TEXT, format.dpType);
		assertEquals(IColumnTypes.TEXT, format.uiType);
		assertTrue(format.parsedFormat.isEmpty());
	}

	@Test
	void aUIConverterGivesTheUIType() {
		converter("toNumber", Types.INTEGER);
		ComponentFormat format = ComponentFormat.getComponentFormat("{converter:{name:'toNumber'}}", IColumnTypes.TEXT,
				application);
		assertEquals(IColumnTypes.TEXT, format.dpType);
		assertEquals(IColumnTypes.INTEGER, format.uiType, "mapped to the default type");
		assertEquals("toNumber", format.parsedFormat.getUIConverterName());

		converter("same", Integer.MAX_VALUE);
		assertEquals(IColumnTypes.TEXT,
				ComponentFormat.getComponentFormat("{converter:{name:'same'}}", IColumnTypes.TEXT, application).uiType,
				"a converter without a type keeps the data provider type");
		assertEquals(IColumnTypes.TEXT, ComponentFormat.getComponentFormat("{converter:{name:'missing'}}",
				IColumnTypes.TEXT, application).uiType);
	}

	@Test
	void aColumnGivesItsDefaultFormatAndConvertedType() {
		Column column = column("amount", Types.NUMERIC, 10);
		ColumnInfo info = new ColumnInfo(true);
		info.setDefaultFormat("0.000");
		column.setColumnInfo(info);
		when(Integer.valueOf(foundSetManager.getConvertedTypeForColumn(column, true)))
				.thenReturn(Integer.valueOf(IColumnTypes.INTEGER));
		ComponentFormat format = ComponentFormat.getComponentFormat(null, column, application);
		assertEquals("0.000", format.parsedFormat.getDisplayFormat());
		assertEquals(IColumnTypes.INTEGER, format.dpType, "the type of the column converter");
		assertEquals("#.#",
				ComponentFormat.getComponentFormat("#.#", new ColumnWrapper(column), application).parsedFormat
						.getDisplayFormat(),
				"the format of the property wins");
	}

	@Test
	void aTextColumnFillsTheMaxLengthWhenAsked() {
		Column name = column("name", Types.VARCHAR, 50);
		assertEquals(Integer.valueOf(50),
				ComponentFormat.getComponentFormat("|U", name, application, true).parsedFormat.getMaxLength());
		assertNull(ComponentFormat.getComponentFormat("|U", name, application, false).parsedFormat.getMaxLength());
		assertEquals(Integer.valueOf(5),
				ComponentFormat.getComponentFormat("|U|#(5)", name, application, true).parsedFormat.getMaxLength(),
				"a max length of the format stays");
	}

	@Test
	void theDataProviderIsLookedUpById() throws Exception {
		Column name = column("name", Types.VARCHAR, 50);
		IDataProviderLookup lookup = mock(IDataProviderLookup.class);
		when(lookup.getDataProvider("name")).thenReturn(name);
		when(lookup.getDataProvider("broken")).thenThrow(new RepositoryException("broken"));
		assertEquals(Integer.valueOf(50),
				ComponentFormat.getComponentFormat("|U", "name", lookup, application, true).parsedFormat
						.getMaxLength());
		ComponentFormat fallback = ComponentFormat.getComponentFormat("|U", "broken", lookup, application, true);
		assertEquals(IColumnTypes.TEXT, fallback.dpType);
		assertNull(fallback.parsedFormat.getMaxLength(), "no data provider, no length");
		assertEquals(IColumnTypes.TEXT, ComponentFormat.getComponentFormat(null, null, null, application).dpType);
	}

	@Test
	void theUIConverterIsAppliedToAndFromAValue() throws Exception {
		IUIConverter converter = converter("upper", IColumnTypes.TEXT);
		when(converter.convertToObject(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyInt(),
				org.mockito.ArgumentMatchers.eq("a"))).thenReturn("A");
		when(converter.convertFromObject(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyInt(),
				org.mockito.ArgumentMatchers.eq("A"))).thenReturn("a");
		ComponentFormat format = ComponentFormat.getComponentFormat("{converter:{name:'upper'}}", IColumnTypes.TEXT,
				application);
		assertEquals("A", ComponentFormat.applyUIConverterToObject("a", "name", foundSetManager, format));
		assertEquals("a", ComponentFormat.applyUIConverterFromObject("A", "name", foundSetManager, format));

		ComponentFormat plain = ComponentFormat.getComponentFormat("|U", IColumnTypes.TEXT, application);
		Object value = new Object();
		assertSame(value, ComponentFormat.applyUIConverterToObject(value, "name", foundSetManager, plain));
		assertSame(value, ComponentFormat.applyUIConverterFromObject(value, "name", foundSetManager, null));
	}

	@Test
	void aMissingOrFailingUIConverterIsAnError() throws Exception {
		IUIConverter converter = converter("failing", IColumnTypes.TEXT);
		when(converter.convertToObject(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyInt(),
				org.mockito.ArgumentMatchers.any())).thenThrow(new IllegalStateException("bad"));
		when(converter.convertFromObject(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyInt(),
				org.mockito.ArgumentMatchers.any())).thenThrow(new IllegalStateException("bad"));
		ComponentFormat failing = ComponentFormat.getComponentFormat("{converter:{name:'failing'}}", IColumnTypes.TEXT,
				application);
		IllegalArgumentException to = assertThrows(IllegalArgumentException.class,
				() -> ComponentFormat.applyUIConverterToObject("x", "name", foundSetManager, failing));
		assertInstanceOf(IllegalStateException.class, to.getCause());
		assertThrows(IllegalArgumentException.class,
				() -> ComponentFormat.applyUIConverterFromObject("x", "name", foundSetManager, failing));

		ComponentFormat missing = new ComponentFormat(
				com.servoy.j2db.util.FormatParser.parseFormatProperty("{converter:{name:'gone'}}"), IColumnTypes.TEXT,
				IColumnTypes.TEXT);
		assertThrows(IllegalStateException.class,
				() -> ComponentFormat.applyUIConverterToObject("x", "name", foundSetManager, missing));
		assertThrows(IllegalStateException.class,
				() -> ComponentFormat.applyUIConverterFromObject("x", "name", foundSetManager, missing));
	}

	@Test
	void theValueTypeOfAFormatType() {
		assertEquals(IColumnTypes.NUMBER, ComponentFormat.getValueTypeForFormatType("NUMBER"));
		assertEquals(IColumnTypes.DATETIME, ComponentFormat.getValueTypeForFormatType("DATETIME"));
		assertEquals(IColumnTypes.TEXT, ComponentFormat.getValueTypeForFormatType("TEXT"));
		assertEquals(IColumnTypes.TEXT, ComponentFormat.getValueTypeForFormatType("OTHER"));
		assertEquals(IColumnTypes.TEXT, ComponentFormat.getValueTypeForFormatType(null));
	}
}
