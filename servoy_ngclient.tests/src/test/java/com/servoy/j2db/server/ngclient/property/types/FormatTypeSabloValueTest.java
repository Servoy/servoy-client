package com.servoy.j2db.server.ngclient.property.types;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.AdditionalAnswers.answer;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer1;

import com.servoy.j2db.component.ComponentFormat;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.server.ngclient.property.FoundsetTypeSabloValue;
import com.servoy.j2db.server.ngclient.property.ValueListConfig;
import com.servoy.j2db.server.ngclient.property.types.FormatPropertyType.FormatPropertyDependencies;
import com.servoy.j2db.server.ngclient.property.types.PropertyTypesTestFixture.CountingChangeListener;

/**
 * {@link FormatTypeSabloValue}: which type the format gets (from a format type property, from the valuelist it is for, or from the
 * dataprovider it is for), and how it follows changes of those properties. Real valuelists, table and columns; the component, the
 * application and the flattened solution are mocks (see {@link PropertyTypesTestFixture}).
 */
@SuppressWarnings("nls")
class FormatTypeSabloValueTest
{
	private static final String DP = "dp";
	private static final String VL = "valuelist";
	private static final String FS = "foundset";
	private static final String FORMAT_TYPE = "formatType";

	private PropertyTypesTestFixture f;
	private final CountingChangeListener monitor = new CountingChangeListener();

	@BeforeEach
	void setUp() throws Exception
	{
		f = new PropertyTypesTestFixture();
	}

	private DataproviderTypeSabloValue dataprovider(String dataProviderID)
	{
		return new DataproviderTypeSabloValue(dataProviderID, f.dataAdapterList, f.dataConverterContext,
			PropertyTypesTestFixture.dataproviderPD(DP, PropertyTypesTestFixture.dataproviderConfig()));
	}

	private ValueListTypeSabloValue valuelistValue(ValueList vl, boolean lazyConfig)
	{
		ValueListConfig config = new ValueListConfig(DP, null, Integer.MAX_VALUE, true, lazyConfig, null, true);
		f.addComponentPropertyDescription(PropertyTypesTestFixture.valuelistPD(VL, config));
		return new ValueListTypeSabloValue(vl.getName(), f.componentPropertyDescriptions.get(VL),
			new ValueListPropertyType.ValuelistPropertyDependencies(DP, null, null, false, null), false, false, f.dataAdapterList);
	}

	private FormatTypeSabloValue attach(String format, FormatPropertyDependencies dependencies)
	{
		FormatTypeSabloValue value = new FormatTypeSabloValue(format, dependencies);
		value.attachToBaseObject(monitor, f.component);
		return value;
	}

	private FormatTypeSabloValue attachForValuelistAndDataprovider(String format)
	{
		return attach(format, new FormatPropertyDependencies(DP, null, VL, null));
	}

	@Nested
	class FormatType
	{
		@Test
		void formatTypePropertyDecidesTheType()
		{
			f.setComponentProperty(FORMAT_TYPE, "NUMBER");

			FormatTypeSabloValue value = attach("#,##0.00", new FormatPropertyDependencies(null, null, null, FORMAT_TYPE));

			ComponentFormat cf = value.getComponentFormat();
			assertAll(() -> assertTrue(value.isInitialized()), () -> assertEquals(IColumnTypes.NUMBER, cf.dpType),
				() -> assertEquals("#,##0.00", cf.parsedFormat.getDisplayFormat()), () -> assertEquals(1, monitor.count, "first init notifies"));
		}

		@Test
		void changedFormatTypeReinitializesAndNotifies()
		{
			f.setComponentProperty(FORMAT_TYPE, "NUMBER");
			FormatTypeSabloValue value = attach("dd-MM-yyyy", new FormatPropertyDependencies(null, null, null, FORMAT_TYPE));

			f.setComponentProperty(FORMAT_TYPE, "DATETIME");
			value.propertyChange(null);

			assertAll(() -> assertEquals(IColumnTypes.DATETIME, value.getComponentFormat().dpType), () -> assertEquals(2, monitor.count));
		}

		@Test
		void unchangedDependenciesDoNotReinitialize()
		{
			f.setComponentProperty(FORMAT_TYPE, "TEXT");
			FormatTypeSabloValue value = attach("|U", new FormatPropertyDependencies(null, null, null, FORMAT_TYPE));
			ComponentFormat first = value.getComponentFormat();

			value.propertyChange(null);
			value.valueChanged();

			assertAll(() -> assertSame(first, value.getComponentFormat()), () -> assertEquals(1, monitor.count));
		}

		@Test
		void valueCreatedFromFormElementIsInitializedRightAway()
		{
			FormatTypeSabloValue value = new FormatTypeSabloValue("#0", new FormatPropertyDependencies(null, null, null, null), null, null, null,
				f.component, "NUMBER");

			assertAll(() -> assertTrue(value.isInitialized()), () -> assertEquals(IColumnTypes.NUMBER, value.getComponentFormat().dpType),
				() -> assertEquals("#0", value.getFormatDesignValue()));
		}
	}

	@Nested
	class TableValuelist
	{
		@Test
		void singleShownColumnGivesTheTypeOfThatColumn() throws Exception
		{
			ValueList vl = f.tableValueList("tableVL", 1, "amount", null);
			f.setComponentProperty(VL, valuelistValue(vl, false));
			f.setComponentProperty(DP, dataprovider("name"));

			FormatTypeSabloValue value = attachForValuelistAndDataprovider("#0.00");

			assertEquals(IColumnTypes.NUMBER, value.getComponentFormat().dpType, "type of the shown column 'amount', not of the dp 'name'");
		}

		@Test
		void secondShownColumnOnlyGivesTheTypeOfThatColumn() throws Exception
		{
			ValueList vl = f.tableValueList("tableVL", 2, "name", "created");
			f.setComponentProperty(VL, valuelistValue(vl, false));

			FormatTypeSabloValue value = attachForValuelistAndDataprovider("dd-MM-yyyy");

			assertEquals(IColumnTypes.DATETIME, value.getComponentFormat().dpType);
		}

		@Test
		void multipleShownColumnsAreText() throws Exception
		{
			ValueList vl = f.tableValueList("tableVL", 1 | 2, "amount", "count");
			f.setComponentProperty(VL, valuelistValue(vl, false));
			f.setComponentProperty(DP, dataprovider("amount"));

			FormatTypeSabloValue value = attachForValuelistAndDataprovider("|U");

			assertEquals(IColumnTypes.TEXT, value.getComponentFormat().dpType, "display value is a concatenation of columns");
		}

		@Test
		void valuelistContentChangeDoesNotReinitializeAFormatTheValuelistDecided() throws Exception
		{
			ValueList vl = f.tableValueList("tableVL", 1, "amount", null);
			ValueListTypeSabloValue vlValue = valuelistValue(vl, false);
			f.setComponentProperty(VL, vlValue);
			FormatTypeSabloValue value = attachForValuelistAndDataprovider("#0.00");
			ComponentFormat first = value.getComponentFormat();

			vlValue.fireUnderlyingPropertyChangeListeners();

			assertAll(() -> assertSame(first, value.getComponentFormat()), () -> assertEquals(1, monitor.count));
		}
	}

	@Nested
	class CustomValuelist
	{
		@Test
		void customValuelistWithRealValuesIsTextByDefault() throws Exception
		{
			ValueList vl = f.customValueList("customVL", "One|1\nTwo|2");
			f.setComponentProperty(VL, valuelistValue(vl, false));
			f.setComponentProperty(DP, dataprovider("amount"));

			FormatTypeSabloValue value = attachForValuelistAndDataprovider("|U");

			assertEquals(IColumnTypes.TEXT, value.getComponentFormat().dpType, "the format is for the display values, not for the NUMBER dp");
		}

		@Test
		void customValuelistWithRealValuesUsesItsDisplayValueType() throws Exception
		{
			ValueList vl = f.customValueList("customVL", "1|a\n2|b");
			vl.setDisplayValueType(IColumnTypes.INTEGER);
			f.setComponentProperty(VL, valuelistValue(vl, false));
			f.setComponentProperty(DP, dataprovider("name"));

			FormatTypeSabloValue value = attachForValuelistAndDataprovider("#0");

			assertEquals(IColumnTypes.INTEGER, value.getComponentFormat().dpType);
		}

		@Test
		void customValuelistWithoutRealValuesFallsBackToTheDataprovider() throws Exception
		{
			ValueList vl = f.customValueList("customVL", "1.5\n2.5");
			f.setComponentProperty(VL, valuelistValue(vl, false));
			f.setComponentProperty(DP, dataprovider("amount"));

			FormatTypeSabloValue value = attachForValuelistAndDataprovider("#0.00");

			assertEquals(IColumnTypes.NUMBER, value.getComponentFormat().dpType, "type of the form's table column 'amount'");
		}

		@Test
		void valuelistContentChangeReinitializesAFormatTheDataproviderDecided() throws Exception
		{
			ValueList vl = f.customValueList("customVL", "a\nb");
			ValueListTypeSabloValue vlValue = valuelistValue(vl, false);
			f.setComponentProperty(VL, vlValue);
			f.setComponentProperty(DP, dataprovider("name"));
			FormatTypeSabloValue value = attachForValuelistAndDataprovider("|U");
			ComponentFormat first = value.getComponentFormat();

			vlValue.fireUnderlyingPropertyChangeListeners();

			assertAll(() -> assertNotSame(first, value.getComponentFormat()), () -> assertEquals(IColumnTypes.TEXT, value.getComponentFormat().dpType),
				() -> assertEquals(2, monitor.count));
		}
	}

	@Nested
	class GlobalMethodValuelist
	{
		private ValueList globalMethodVL(int columns) throws Exception
		{
			String[] names = columns == 2 ? new String[] { "display", "real" } : new String[] { "display" };
			Object[][] rows = columns == 2 ? new Object[][] { { "One", Integer.valueOf(1) }, { "Two", Integer.valueOf(2) } }
				: new Object[][] { { "One" }, { "Two" } };
			return f.globalMethodValueList("globalVL", "getValues", new BufferedDataSet(names, List.of(rows)));
		}

		@Test
		void globalMethodValuelistWithRealValuesIsText() throws Exception
		{
			f.setComponentProperty(VL, valuelistValue(globalMethodVL(2), false));
			f.setComponentProperty(DP, dataprovider("amount"));

			FormatTypeSabloValue value = attachForValuelistAndDataprovider("|U");

			assertEquals(IColumnTypes.TEXT, value.getComponentFormat().dpType);
		}

		@Test
		void lazyLoadingGlobalMethodValuelistIsNotCalledAndFallsBackToTheDataprovider() throws Exception
		{
			ValueList vl = globalMethodVL(2);
			vl.setLazyLoading(true);
			f.setComponentProperty(VL, valuelistValue(vl, true));
			f.setComponentProperty(DP, dataprovider("amount"));

			FormatTypeSabloValue value = attachForValuelistAndDataprovider("#0.00");

			assertEquals(IColumnTypes.NUMBER, value.getComponentFormat().dpType, "lazy valuelist is not filled to find its type");
		}

		@Test
		void lazyLoadingOnlyInTheSpecConfigStillCallsTheMethod() throws Exception
		{
			f.setComponentProperty(VL, valuelistValue(globalMethodVL(2), true));
			f.setComponentProperty(DP, dataprovider("amount"));

			FormatTypeSabloValue value = attachForValuelistAndDataprovider("|U");

			assertEquals(IColumnTypes.TEXT, value.getComponentFormat().dpType, "the valuelist persist itself is not lazy");
		}
	}

	@Nested
	class Dataprovider
	{
		@Test
		void dataproviderOfTheFormsTable()
		{
			f.setComponentProperty(DP, dataprovider("created"));

			FormatTypeSabloValue value = attach("dd-MM-yyyy", new FormatPropertyDependencies(DP, null, null, null));

			assertEquals(IColumnTypes.DATETIME, value.getComponentFormat().dpType);
		}

		@Test
		void unknownDataproviderIsText()
		{
			f.setComponentProperty(DP, dataprovider("noSuchColumn"));

			FormatTypeSabloValue value = attach("|U", new FormatPropertyDependencies(DP, null, null, null));

			assertEquals(IColumnTypes.TEXT, value.getComponentFormat().dpType);
		}

		@Test
		void dataproviderOfTheTableOfTheFoundsetProperty()
		{
			FoundsetTypeSabloValue foundset = mock(FoundsetTypeSabloValue.class);
			when(foundset.getFoundsetSelector()).thenReturn(f.otherTable.getDataSource());
			f.setComponentProperty(FS, foundset);
			f.setComponentProperty(DP, dataprovider("amount"));

			FormatTypeSabloValue value = attach("#0", new FormatPropertyDependencies(DP, FS, null, null));

			assertEquals(IColumnTypes.INTEGER, value.getComponentFormat().dpType, "'amount' of the foundset's table, not the NUMBER of the form's table");
		}

		@Test
		void changedDataproviderReinitializes()
		{
			f.setComponentProperty(DP, dataprovider("amount"));
			FormatTypeSabloValue value = attach("#0", new FormatPropertyDependencies(DP, null, null, null));

			f.setComponentProperty(DP, dataprovider("created"));
			value.valueChanged();

			assertAll(() -> assertEquals(IColumnTypes.DATETIME, value.getComponentFormat().dpType), () -> assertEquals(2, monitor.count));
		}

		@Test
		void listensToTheDataproviderValueUntilDetached()
		{
			DataproviderTypeSabloValue dp = dataprovider("amount");
			f.setComponentProperty(DP, dp);
			FormatTypeSabloValue value = attach("#0", new FormatPropertyDependencies(DP, null, null, null));
			assertTrue(dp.underlyingValueChangeListeners.contains(value));

			value.detach();

			assertAll(() -> assertFalse(value.isInitialized()), () -> assertFalse(dp.underlyingValueChangeListeners.contains(value)),
				() -> verify(f.component).addPropertyChangeListener(DP, value), () -> verify(f.component).removePropertyChangeListener(DP, value));
		}

		@Test
		void secondDetachDoesNothing()
		{
			f.setComponentProperty(DP, dataprovider("amount"));
			FormatTypeSabloValue value = attach("#0", new FormatPropertyDependencies(DP, null, null, null));
			value.detach();

			value.detach();

			verify(f.component).removePropertyChangeListener(DP, value);
		}

		@Test
		void reattachInitializesAgain()
		{
			f.setComponentProperty(DP, dataprovider("amount"));
			FormatTypeSabloValue value = attach("#0", new FormatPropertyDependencies(DP, null, null, null));
			value.detach();

			value.attachToBaseObject(monitor, f.component);

			assertAll(() -> assertTrue(value.isInitialized()), () -> assertEquals(IColumnTypes.NUMBER, value.getComponentFormat().dpType));
		}
	}

	@Nested
	class I18N
	{
		private String translated = "#0.0";

		@BeforeEach
		void translateFormatKey()
		{
			when(f.application.getI18NMessageIfPrefixed(anyString()))
				.thenAnswer(answer((Answer1<String, String>)key -> "i18n:my.format".equals(key) ? translated : key));
			f.setComponentProperty(FORMAT_TYPE, "NUMBER");
		}

		@Test
		void i18nFormatIsTranslatedAgainAfterALanguageChange()
		{
			FormatTypeSabloValue value = attach("i18n:my.format", new FormatPropertyDependencies(null, null, null, FORMAT_TYPE));
			assertEquals("#0.0", value.getComponentFormat().parsedFormat.getDisplayFormat());

			translated = "#0.000";
			value.resetI18nValue();

			assertAll(() -> assertEquals("#0.000", value.getComponentFormat().parsedFormat.getDisplayFormat()), () -> assertEquals(2, monitor.count));
		}

		@Test
		void plainFormatIsKeptOnALanguageChange()
		{
			FormatTypeSabloValue value = attach("#0.00", new FormatPropertyDependencies(null, null, null, FORMAT_TYPE));
			ComponentFormat first = value.getComponentFormat();

			value.resetI18nValue();

			assertAll(() -> assertSame(first, value.getComponentFormat()), () -> assertEquals(1, monitor.count));
		}

		@Test
		void toStringShowsTheFormat()
		{
			FormatTypeSabloValue value = attach("#0.00", new FormatPropertyDependencies(null, null, null, FORMAT_TYPE));
			assertTrue(value.toString().contains("#0.00"), value.toString());
			assertNull(new FormatTypeSabloValue("#0", new FormatPropertyDependencies(null, null, null, null)).getComponentFormat());
		}
	}
}
