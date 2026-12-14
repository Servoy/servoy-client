package com.servoy.j2db.server.ngclient.property.types;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONStringer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.dataprocessing.CustomValueList;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.server.ngclient.property.ValueListConfig;
import com.servoy.j2db.server.ngclient.property.types.FormatPropertyType.FormatPropertyDependencies;
import com.servoy.j2db.server.ngclient.property.types.IDataLinkedType.TargetDataLinks;
import com.servoy.j2db.server.ngclient.property.types.PropertyTypesTestFixture.CountingChangeListener;
import com.servoy.j2db.server.ngclient.property.types.ValueListPropertyType.ValuelistPropertyDependencies;

/**
 * {@link ValueListTypeSabloValue} with real custom valuelists: when it initializes, what it sends to the browser, the filter and
 * display value requests of the browser, and how it follows its dependencies. The component and the application are mocks (see
 * {@link PropertyTypesTestFixture}).
 */
@SuppressWarnings("nls")
class ValueListTypeSabloValueTest
{
	private static final String VL = "valuelist";
	private static final String DP = "dp";
	private static final String FORMAT = "format";
	private static final String CONFIG = "vlConfig";

	private PropertyTypesTestFixture f;
	private final CountingChangeListener monitor = new CountingChangeListener();

	@BeforeEach
	void setUp() throws Exception
	{
		f = new PropertyTypesTestFixture();
		f.customValueList("colors", "Red|r\nGreen|g\nDark red|dr");
	}

	private ValueListTypeSabloValue create(String valuelistName, ValueListConfig config, ValuelistPropertyDependencies dependencies,
		boolean waitForDataprovider, boolean waitForFormat)
	{
		f.addComponentPropertyDescription(PropertyTypesTestFixture.valuelistPD(VL, config));
		return new ValueListTypeSabloValue(valuelistName, f.componentPropertyDescriptions.get(VL), dependencies, waitForDataprovider, waitForFormat,
			f.dataAdapterList);
	}

	private ValueListTypeSabloValue attached(String valuelistName)
	{
		ValueListTypeSabloValue value = create(valuelistName, PropertyTypesTestFixture.valuelistConfig(DP, null),
			new ValuelistPropertyDependencies(DP, null, null, false, null), false, false);
		value.attachToBaseObject(monitor, f.component);
		return value;
	}

	private DataproviderTypeSabloValue dataprovider(String id)
	{
		return new DataproviderTypeSabloValue(id, f.dataAdapterList, f.dataConverterContext,
			PropertyTypesTestFixture.dataproviderPD(DP, PropertyTypesTestFixture.dataproviderConfig()));
	}

	private static JSONObject toJSON(ValueListTypeSabloValue value)
	{
		JSONStringer writer = new JSONStringer();
		writer.object();
		value.toJSON(writer, "vl", null);
		writer.endObject();
		return new JSONObject(writer.toString());
	}

	private static List<String> displayValues(JSONObject json)
	{
		JSONArray values = json.getJSONObject("vl").getJSONArray("values");
		List<String> result = new ArrayList<>();
		for (int i = 0; i < values.length(); i++)
		{
			result.add(values.getJSONObject(i).getString("displayValue"));
		}
		return result;
	}

	@Nested
	class Initialization
	{
		@Test
		void customValuelistIsInitializedOnAttach()
		{
			ValueListTypeSabloValue value = attached("colors");

			assertAll(() -> assertTrue(value.isInitialized()), () -> assertInstanceOf(CustomValueList.class, value.getValueList()),
				() -> assertEquals(3, value.getValueList().getSize()), () -> assertEquals("colors", value.getValuelistIdentifier()),
				() -> assertSame(f.dataAdapterList, value.getDataAdapterList()), () -> assertEquals(1, monitor.count),
				() -> verify(f.dataAdapterList).addDataLinkedProperty(same(value), same(TargetDataLinks.NOT_LINKED_TO_DATA)));
		}

		@Test
		void valuelistCanBeFoundByUUID() throws Exception
		{
			ValueList vl = f.customValueList("sizes", "S\nM\nL");

			ValueListTypeSabloValue value = attached(vl.getUUID().toString());

			assertEquals("sizes", value.getValueList().getName());
		}

		@Test
		void unknownValuelistStaysUninitializedAndSendsNull()
		{
			ValueListTypeSabloValue value = attached("noSuchValuelist");

			assertAll(() -> assertFalse(value.isInitialized()), () -> assertNull(value.getValueList()),
				() -> assertTrue(toJSON(value).isNull("vl")));
		}

		@Test
		void waitsForTheDataproviderBeforeInitializing()
		{
			ValueListTypeSabloValue value = create("colors", PropertyTypesTestFixture.valuelistConfig(DP, null),
				new ValuelistPropertyDependencies(DP, null, null, false, null), true, false);
			value.attachToBaseObject(monitor, f.component);
			assertFalse(value.isInitialized(), "dp property not set yet");

			f.setComponentProperty(DP, dataprovider("name"));
			value.propertyChange(null);

			assertAll(() -> assertTrue(value.isInitialized()), () -> assertEquals(1, monitor.count));
		}

		@Test
		void waitsForTheFormatBeforeInitializing()
		{
			ValueListTypeSabloValue value = create("colors", PropertyTypesTestFixture.valuelistConfig(DP, null),
				new ValuelistPropertyDependencies(DP, null, FORMAT, false, null), false, true);
			value.attachToBaseObject(monitor, f.component);
			assertFalse(value.isInitialized(), "format property not set yet");

			FormatTypeSabloValue format = new FormatTypeSabloValue("|U", new FormatPropertyDependencies(null, null, null, null), null, null, null,
				f.component, "TEXT");
			f.setComponentProperty(FORMAT, format);
			value.propertyChange(null);

			assertAll(() -> assertTrue(value.isInitialized()), () -> assertTrue(format.underlyingValueChangeListeners.contains(value)));
		}

		@Test
		void changedDataproviderReinitializesTheValuelist()
		{
			f.setComponentProperty(DP, dataprovider("name"));
			ValueListTypeSabloValue value = attached("colors");
			Object first = value.getValueList();
			toJSON(value); // sends it, which clears the change flag

			f.setComponentProperty(DP, dataprovider("amount"));
			value.propertyChange(null);

			assertAll(() -> assertTrue(value.isInitialized()), () -> assertSame(first, value.getValueList(), "custom valuelists are cached per persist"),
				() -> verify(f.dataAdapterList).removeDataLinkedProperty(value), () -> assertEquals(2, monitor.count));
		}

		@Test
		void autoValuelistWithoutAValuelistPersistIsAnEmptyCustomValuelist()
		{
			ValueListConfig config = new ValueListConfig(DP, "autoVL", Integer.MAX_VALUE, true, false, null, true);
			ValueListTypeSabloValue value = create(null, config, new ValuelistPropertyDependencies(DP, null, null, false, null), false, false);
			f.setComponentProperty(DP, dataprovider("noSuchColumn"));

			value.attachToBaseObject(monitor, f.component);

			assertAll(() -> assertTrue(value.isInitialized()), () -> assertInstanceOf(CustomValueList.class, value.getValueList()),
				() -> assertEquals(0, value.getValueList().getSize()));
		}

		@Test
		void detachClearsTheValuelistAndTheListeners()
		{
			f.setComponentProperty(DP, dataprovider("name"));
			ValueListTypeSabloValue value = attached("colors");

			value.detach();
			value.detach(); // second detach is a no-op

			assertAll(() -> assertFalse(value.isInitialized()), () -> assertNull(value.getValueList()),
				() -> verify(f.component).removePropertyChangeListener(DP, value), () -> verify(f.dataAdapterList).removeFindModeAwareProperty(value),
				() -> verify(f.dataAdapterList).removeDataLinkedProperty(value));
		}

		@Test
		void resetI18nValueInitializesAgain()
		{
			ValueListTypeSabloValue value = attached("colors");
			toJSON(value);

			value.resetI18nValue();

			assertAll(() -> assertTrue(value.isInitialized()), () -> assertEquals(2, monitor.count));
		}
	}

	@Nested
	class ToJSON
	{
		@Test
		void sendsAllDisplayAndRealValues()
		{
			ValueListTypeSabloValue value = attached("colors");

			JSONObject json = toJSON(value).getJSONObject("vl");

			JSONArray values = json.getJSONArray("values");
			assertAll(() -> assertTrue(json.getBoolean("hasRealValues")), () -> assertEquals(3, values.length()),
				() -> assertEquals("Red", values.getJSONObject(0).getString("displayValue")),
				() -> assertEquals("r", values.getJSONObject(0).getString("realValue")),
				() -> assertEquals(f.solution.getValueList("colors").getUUID().toString(), json.getString("valuelistid")));
		}

		@Test
		void displayOnlyValuelistHasNoRealValuesUnlessNewEntriesAreNotAllowed() throws Exception
		{
			f.customValueList("plain", "a\nb");
			ValueListTypeSabloValue value = attached("plain");
			assertFalse(toJSON(value).getJSONObject("vl").getBoolean("hasRealValues"));

			ValueListTypeSabloValue noNewEntries = create("plain", PropertyTypesTestFixture.valuelistConfig(DP, CONFIG),
				new ValuelistPropertyDependencies(DP, null, null, false, CONFIG), false, false);
			f.setComponentProperty(CONFIG, new ValuelistConfigTypeSabloValue(null, null, false));
			noNewEntries.attachToBaseObject(monitor, f.component);

			assertTrue(toJSON(noNewEntries).getJSONObject("vl").getBoolean("hasRealValues"));
		}

		@Test
		void maxCountLimitsTheValuesAndReportsIt()
		{
			ValueListConfig config = new ValueListConfig(DP, null, 2, true, false, null, true);
			ValueListTypeSabloValue value = create("colors", config, new ValuelistPropertyDependencies(DP, null, null, false, null), false, false);
			value.attachToBaseObject(monitor, f.component);

			JSONObject json = toJSON(value);

			assertAll(() -> assertEquals(List.of("Red", "Green"), displayValues(json)),
				() -> verify(f.application).reportJSError(org.mockito.ArgumentMatchers.contains("colors"), any()));
		}

		@Test
		void maxRowsClientPropertyOverridesTheSpecMaximum()
		{
			when(f.application.getClientProperty(IApplication.VALUELIST_MAX_ROWS)).thenReturn("1");
			ValueListTypeSabloValue value = attached("colors");

			assertEquals(List.of("Red"), displayValues(toJSON(value)));
		}

		@Test
		void valuesAreNotSentWhileTheDataproviderResolvesThem()
		{
			ValueListTypeSabloValue value = create("colors", PropertyTypesTestFixture.valuelistConfig(DP, null),
				new ValuelistPropertyDependencies(DP, null, null, true, null), false, false);
			value.attachToBaseObject(monitor, f.component);

			assertEquals(0, toJSON(value).getJSONObject("vl").getJSONArray("values").length());
		}

		@Test
		void changesAreOnlySentWhenChanged()
		{
			ValueListTypeSabloValue value = attached("colors");
			toJSON(value);

			JSONStringer writer = new JSONStringer();
			writer.object();
			value.changesToJSON(writer, "vl", null);
			writer.endObject();

			assertEquals("{}", writer.toString());
		}

		@Test
		void contentChangeOfTheValuelistMarksItChangedAndNotifiesListeners()
		{
			ValueListTypeSabloValue value = attached("colors");
			toJSON(value);
			CountingChangeListener stateListener = new CountingChangeListener();
			value.addStateChangeListener(stateListener);
			value.addStateChangeListener(stateListener);

			value.contentsChanged(null);
			value.intervalAdded(null);
			value.intervalRemoved(null);
			value.removeStateChangeListener(stateListener);
			value.contentsChanged(null);

			assertAll(() -> assertEquals(3, stateListener.count, "added once, removed before the last change"),
				() -> assertEquals(2, monitor.count, "monitor is notified once until the change is sent"));
		}
	}

	@Nested
	class BrowserRequests
	{
		private ValueListTypeSabloValue withFilterConfig(String filterType, String filterDestination)
		{
			ValueListTypeSabloValue value = create("colors", PropertyTypesTestFixture.valuelistConfig(DP, CONFIG),
				new ValuelistPropertyDependencies(DP, null, null, false, CONFIG), false, false);
			f.setComponentProperty(CONFIG, new ValuelistConfigTypeSabloValue(filterType, filterDestination, true));
			value.attachToBaseObject(monitor, f.component);
			return value;
		}

		private JSONObject filter(ValueListTypeSabloValue value, String text)
		{
			value.fromJSON(new JSONObject().put("id", 7).put("filter", text));
			return toJSON(value);
		}

		@ParameterizedTest
		@CsvSource({ "STARTS_WITH, DISPLAY_VALUE, red, Red", "CONTAINS, DISPLAY_VALUE, red, Red|Dark red", "STARTS_WITH, DISPLAY_VALUE, g, Green", "STARTS_WITH, DISPLAY_AND_REAL_VALUE, d, Dark red", "STARTS_WITH, DISPLAY_VALUE, xyz, ''" })
		void filterOnDisplayOrRealValues(String filterType, String destination, String text, String expected)
		{
			ValueListTypeSabloValue value = withFilterConfig(filterType, destination);

			JSONObject json = filter(value, text);

			List<String> expectedValues = expected.isEmpty() ? List.of() : List.of(expected.split("\\|"));
			assertAll(() -> assertEquals(expectedValues, displayValues(json)),
				() -> assertEquals(7, json.getJSONObject("vl").getJSONObject("handledID").getLong("id")));
		}

		@Test
		void containsSearchClientPropertyFiltersWithContains()
		{
			when(f.application.getClientProperty(IApplication.VALUELIST_CONTAINS_SEARCH)).thenReturn(Boolean.TRUE);
			ValueListTypeSabloValue value = attached("colors");

			assertEquals(List.of("Red", "Dark red"), displayValues(filter(value, "red")));
		}

		@Test
		void emptyFilterWithoutAutoResetShowsAllValuesAgain()
		{
			ValueListConfig config = new ValueListConfig(DP, null, Integer.MAX_VALUE, true, false, null, false);
			ValueListTypeSabloValue value = create("colors", config, new ValuelistPropertyDependencies(DP, null, null, false, null), false, false);
			value.attachToBaseObject(monitor, f.component);
			filter(value, "gr");

			assertEquals(List.of("Red", "Green", "Dark red"), displayValues(filter(value, "")));
		}

		@Test
		void newRecordRevertsTheFilter()
		{
			ValueListTypeSabloValue value = attached("colors");
			value.dataProviderOrRecordChanged(f.record, null, false, false, false);
			filter(value, "gr");

			value.dataProviderOrRecordChanged(org.mockito.Mockito.mock(com.servoy.j2db.dataprocessing.IRecordInternal.class), null, false, false,
				false);

			assertEquals(3, displayValues(toJSON(value)).size());
		}

		@Test
		void filterOnUninitializedValuelistIsIgnored()
		{
			ValueListTypeSabloValue value = attached("noSuchValuelist");

			int notificationsBefore = monitor.count;

			value.fromJSON(new JSONObject().put("id", 1).put("filter", "a"));

			assertAll(() -> verify(f.dataAdapterList, never()).getRecord(),
				() -> assertEquals(notificationsBefore, monitor.count, "no change is announced for an ignored filter"),
				() -> assertFalse(toJSON(value).optString("vl").contains("handledID"), "no answer to the filter request is sent"));
		}

		@Test
		void displayValueOfARealValue()
		{
			ValueListTypeSabloValue value = attached("colors");

			value.fromJSON(new JSONObject().put("id", 3).put("getDisplayValue", "g"));
			JSONObject json = toJSON(value).getJSONObject("vl");

			assertAll(() -> assertEquals("Green", json.getString("getDisplayValue")), () -> assertEquals(3, json.getJSONObject("handledID").getLong("id")),
				() -> assertTrue(toJSON(value).getJSONObject("vl").has("values"), "after the answer the values are sent again"));
		}

		@Test
		void displayValueOfAnUnknownRealValueIsTheRealValue()
		{
			ValueListTypeSabloValue value = attached("colors");

			value.fromJSON(new JSONObject().put("id", 4).put("getDisplayValue", "unknown"));

			assertEquals("unknown", toJSON(value).getJSONObject("vl").getString("getDisplayValue"));
		}

		@Test
		void otherBrowserUpdatesAreIgnored()
		{
			ValueListTypeSabloValue value = attached("colors");
			toJSON(value);

			value.fromJSON(new JSONObject().put("somethingElse", 1));

			assertEquals(1, monitor.count);
		}
	}

	@Nested
	class FindMode
	{
		@Test
		void findModeChangeMarksTheValueChangedOnlyOnARealChange()
		{
			ValueListTypeSabloValue value = attached("colors");
			toJSON(value);

			value.findModeChanged(false);
			assertEquals(1, monitor.count, "no change");

			value.findModeChanged(true);
			assertEquals(2, monitor.count);
		}

		@Test
		void customDatasetFromSetValuelistItemsIsUsed()
		{
			ValueListTypeSabloValue value = attached("colors");
			CountingChangeListener stateListener = new CountingChangeListener();
			value.addStateChangeListener(stateListener);
			CustomValueList runtime = new CustomValueList(f.application, f.solution.getValueList("colors"), "X|x", false, java.sql.Types.OTHER, null);

			value.setNewCustomValuelistInstance(runtime, null);

			assertAll(() -> assertSame(runtime, value.getValueList()), () -> assertEquals(List.of("X"), displayValues(toJSON(value))),
				() -> assertEquals(1, stateListener.count));
		}

		@Test
		void toStringNamesTheValuelistAndProperty()
		{
			assertAll(() -> assertEquals("Valuelist('colors' on prop. 'valuelist')", attached("colors").toString()),
				() -> assertEquals("Valuelist('<not initialized>' on prop. 'valuelist')", attached("noSuchValuelist").toString()));
		}
	}
}
