package com.servoy.j2db.server.ngclient.property.types;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Date;
import java.util.List;

import javax.swing.event.ListSelectionListener;

import org.json.JSONArray;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.sablo.IllegalChangeFromClientException;
import org.sablo.specification.PropertyDescription;
import org.sablo.specification.PropertyDescriptionBuilder;

import com.servoy.j2db.dataprocessing.IModificationListener;
import com.servoy.j2db.dataprocessing.IRecordInternal;
import com.servoy.j2db.dataprocessing.ISwingFoundSet;
import com.servoy.j2db.dataprocessing.IUIConverter;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.server.ngclient.property.DataproviderConfig;
import com.servoy.j2db.server.ngclient.property.types.FormatPropertyType.FormatPropertyDependencies;
import com.servoy.j2db.server.ngclient.property.types.IDataLinkedType.TargetDataLinks;
import com.servoy.j2db.server.ngclient.property.types.PropertyTypesTestFixture.CountingChangeListener;
import com.servoy.j2db.server.ngclient.property.types.ValueListPropertyType.ValuelistPropertyDependencies;
import com.servoy.j2db.util.Utils;
import com.servoy.j2db.util.model.AlwaysRowSelectedSelectionModel;

/**
 * {@link DataproviderTypeSabloValue}: reading the value of a column, form variable or global variable when the record changes, the
 * JSON for the browser per type, updates from the browser, UI converters, find mode, tags, multiselect and related dataproviders. Real
 * table, columns, form and variables; the record, component and application are mocks (see {@link PropertyTypesTestFixture}).
 */
@SuppressWarnings("nls")
class DataproviderTypeSabloValueTest
{
	private static final String DP = "dp";
	private static final String FORMAT = "format";
	private static final String VL = "valuelist";

	private PropertyTypesTestFixture f;
	private final CountingChangeListener monitor = new CountingChangeListener();

	@BeforeEach
	void setUp() throws Exception
	{
		f = new PropertyTypesTestFixture();
	}

	private DataproviderTypeSabloValue create(String dataProviderID, DataproviderConfig config)
	{
		PropertyDescription pd = PropertyTypesTestFixture.dataproviderPD(DP, config);
		f.addComponentPropertyDescription(pd);
		return new DataproviderTypeSabloValue(dataProviderID, f.dataAdapterList, f.dataConverterContext, pd);
	}

	private DataproviderTypeSabloValue attached(String dataProviderID)
	{
		return attached(dataProviderID, PropertyTypesTestFixture.dataproviderConfig());
	}

	private DataproviderTypeSabloValue attached(String dataProviderID, DataproviderConfig config)
	{
		DataproviderTypeSabloValue value = create(dataProviderID, config);
		value.attachToBaseObject(monitor, f.component);
		return value;
	}

	private static String json(DataproviderTypeSabloValue value)
	{
		return value.toJSON(null).toJSONString();
	}

	@Nested
	class RecordValues
	{
		@Test
		void textColumn()
		{
			f.recordValues.put("name", "Bob");

			DataproviderTypeSabloValue value = attached("name");

			assertAll(() -> assertEquals("Bob", value.getValue()), () -> assertEquals("\"Bob\"", json(value)), () -> assertTrue(value.isInitialized()),
				() -> assertEquals("DP(name)", value.toString()), () -> assertEquals(0, monitor.count, "attach does not fire a change"));
		}

		@Test
		void numberAndIntegerColumns()
		{
			f.recordValues.put("amount", Double.valueOf(12.5));
			f.recordValues.put("count", Integer.valueOf(7));

			assertAll(() -> assertEquals("12.5", json(attached("amount"))), () -> assertEquals("7", json(attached("count"))));
		}

		@Test
		void dateColumnIsSentAsADate()
		{
			f.recordValues.put("created", new Date(1623758400000L)); // 2021-06-15T12:00Z

			String json = json(attached("created"));

			assertTrue(json.contains("2021-06-15"), json);
		}

		@Test
		void recordLinkedDataproviderIsLinkedToTheRecordAndFindModeAware()
		{
			DataproviderTypeSabloValue value = attached("name");

			assertAll(
				() -> verify(f.dataAdapterList).addDataLinkedProperty(same(value),
					argThat(links -> links.recordLinked && Arrays.asList(links.dataProviderIDs).contains("name"))),
				() -> verify(f.dataAdapterList).addFindModeAwareProperty(value));
		}

		@Test
		void changedRecordValueNotifiesWhenAsked()
		{
			DataproviderTypeSabloValue value = attached("name");
			CountingChangeListener stateListener = new CountingChangeListener();
			value.addStateChangeListener(stateListener);
			value.addStateChangeListener(stateListener);

			f.recordValues.put("name", "Alice");
			value.dataProviderOrRecordChanged(f.record, "name", false, false, true);
			value.dataProviderOrRecordChanged(f.record, "name", false, false, true); // no change the second time

			assertAll(() -> assertEquals("\"Alice\"", json(value)), () -> assertEquals(1, monitor.count), () -> assertEquals(1, stateListener.count));
		}

		@Test
		void changeWithoutFireEventOnlyUpdatesTheValue()
		{
			DataproviderTypeSabloValue value = attached("name");
			value.removeStateChangeListener(null);

			f.recordValues.put("name", "Alice");
			value.dataProviderOrRecordChanged(f.record, "name", false, false, false);

			assertAll(() -> assertEquals("Alice", value.getValue()), () -> assertEquals(0, monitor.count));
		}

		@Test
		void noRecordGivesNull()
		{
			when(f.dataAdapterList.getRecord()).thenReturn(null);

			DataproviderTypeSabloValue value = attached("name");

			assertAll(() -> assertNull(value.getValue()), () -> assertEquals("null", json(value)));
		}
	}

	@Nested
	class Variables
	{
		@Test
		void formVariable() throws Exception
		{
			f.form.createNewScriptVariable(PropertyTypesTestFixture.VALIDATOR, "myVar", IColumnTypes.INTEGER);
			when(f.formScope.has("myVar", f.formScope)).thenReturn(true);
			when(f.formScope.get("myVar")).thenReturn(Integer.valueOf(5));

			DataproviderTypeSabloValue value = attached("myVar");

			assertAll(() -> assertEquals(Integer.valueOf(5), value.getValue()), () -> assertEquals("5", json(value)),
				() -> verify(f.dataAdapterList).addDataLinkedProperty(same(value), argThat(links -> !links.recordLinked)),
				() -> verify(f.dataAdapterList, never()).addFindModeAwareProperty(value));
		}

		@Test
		void globalVariableWithTheOldGlobalsPrefix()
		{
			when(f.globalScope.get("gv")).thenReturn("hello");

			DataproviderTypeSabloValue value = attached("globals.gv");

			assertAll(() -> assertEquals("scopes.globals.gv", value.getDataProviderID()), () -> assertEquals("hello", value.getValue()),
				() -> verify(f.dataAdapterList, never()).addFindModeAwareProperty(value));
		}
	}

	@Nested
	class FromBrowser
	{
		@Test
		void numberFromTheBrowser()
		{
			DataproviderTypeSabloValue value = attached("amount");
			String before = json(value);

			DataproviderPropertyType.INSTANCE.fromJSON(Double.valueOf(3.25), value, null, null, null);

			assertAll(() -> assertEquals(Double.valueOf(3.25), value.getValue()), () -> assertEquals("3.25", json(value)),
				() -> assertEquals("null", before));
		}

		@Test
		void valueWithoutAKnownTypeIsTakenAsIs()
		{
			DataproviderTypeSabloValue value = attached("noSuchColumn");

			value.browserUpdateReceived("free text", null);

			assertEquals("free text", value.getValue());
		}

		@Test
		void modifiablePropertyWithoutValueBlocksTheUpdate()
		{
			DataproviderTypeSabloValue value = attached("name");
			f.addComponentPropertyDescription(new PropertyDescriptionBuilder().withName("editable").withType(ModifiablePropertyType.INSTANCE)
				.withConfig(DP).build());

			assertThrows(IllegalChangeFromClientException.class, () -> value.browserUpdateReceived("x", null));

			f.setComponentProperty("editable", "yes");
			value.browserUpdateReceived("x", null);
			assertEquals("x", value.getValue());
		}

		@Test
		void checkValueForChangesCorrectsTheClient()
		{
			DataproviderTypeSabloValue value = attached("name");
			value.browserUpdateReceived("client", null);

			f.recordValues.put("name", "server");
			value.checkValueForChanges(f.record);

			assertAll(() -> assertEquals("server", value.getValue()), () -> assertEquals(1, monitor.count));
		}
	}

	@Nested
	class Format
	{
		private IUIConverter converter;

		@BeforeEach
		void converter() throws Exception
		{
			converter = mock(IUIConverter.class);
			when(converter.getToObjectType(any())).thenReturn(Integer.valueOf(IColumnTypes.TEXT));
			when(converter.convertToObject(any(), anyInt(), eq(Double.valueOf(5)))).thenReturn("five");
			when(converter.convertFromObject(any(), anyInt(), eq("five"))).thenReturn(Double.valueOf(5));
			when(f.uiConverterManager.getConverter("toText")).thenReturn(converter);
			f.addComponentPropertyDescription(PropertyTypesTestFixture.formatPD(FORMAT, DP));
		}

		@Test
		void uiConverterTurnsTheRecordValueIntoTheUIValueAndBack()
		{
			f.recordValues.put("amount", Double.valueOf(5));
			f.setComponentProperty(FORMAT, new FormatTypeSabloValue("{converter:{name:'toText'}}", new FormatPropertyDependencies(null, null, null, null),
				null, null, null, f.component, "NUMBER"));

			DataproviderTypeSabloValue value = attached("amount");

			assertAll(() -> assertEquals("\"five\"", json(value), "sent as text, the type of the converter"),
				() -> assertEquals(Double.valueOf(5), value.getValue(), "the record value"));
		}

		@Test
		void formatWithoutConverterKeepsTheTypeOfTheColumn()
		{
			f.recordValues.put("amount", Double.valueOf(5));
			f.setComponentProperty(FORMAT,
				new FormatTypeSabloValue("#0.00", new FormatPropertyDependencies(null, null, null, null), null, null, null, f.component, "NUMBER"));

			DataproviderTypeSabloValue value = attached("amount");

			assertAll(() -> assertEquals("5", json(value)), () -> assertEquals(Double.valueOf(5), value.getValue()));
		}
	}

	@Nested
	class FindMode
	{
		@Test
		void findModeSendsTheValueAsText()
		{
			f.recordValues.put("amount", Double.valueOf(12.5));
			DataproviderTypeSabloValue value = attached("amount");

			value.findModeChanged(true);
			value.findModeChanged(true);
			value.dataProviderOrRecordChanged(f.record, null, false, false, false);

			assertAll(() -> assertEquals("\"12.5\"", json(value)), () -> assertEquals(1, monitor.count, "only a real change notifies"));
		}

		@Test
		void findModeValueFromTheBrowserIsKeptAsIs()
		{
			DataproviderTypeSabloValue value = attached("amount");
			value.findModeChanged(true);

			value.browserUpdateReceived(">10", null);

			assertEquals(">10", value.getValue());
		}

		@Test
		void findModeWithMultipleValuesTag()
		{
			PropertyDescription pd = new PropertyDescriptionBuilder().withName(DP).withType(DataproviderPropertyType.INSTANCE)
				.withConfig(PropertyTypesTestFixture.dataproviderConfig()).withTags(new org.json.JSONObject().put("multivalues", true)).build();
			f.addComponentPropertyDescription(pd);
			DataproviderTypeSabloValue value = new DataproviderTypeSabloValue("name", f.dataAdapterList, f.dataConverterContext, pd);
			value.attachToBaseObject(monitor, f.component);
			value.findModeChanged(true);

			value.browserUpdateReceived("a\nb", null);

			assertEquals(Utils.getFindModeValueForMultipleValues(List.of("a", "b")), value.getValue(), "one find condition per entered line");
		}
	}

	@Nested
	class TagsMultiselectAndValuelist
	{
		@Test
		void displayTagsAreReplacedAndLinked()
		{
			f.recordValues.put("greeting", "Hello %%name%%");
			when(f.dataAdapterList.getStringValue("name")).thenReturn("Bob");

			DataproviderTypeSabloValue value = attached("greeting", new DataproviderConfig(null, null, false, null, true, false, null));

			assertAll(() -> assertEquals("\"Hello Bob\"", json(value)), () -> verify(f.dataAdapterList).addDataLinkedProperty(same(value),
				argThat(links -> links != null && Arrays.asList(links.dataProviderIDs).contains("name"))));
		}

		@Test
		void displayTagsPropertyFalseDoesNotReplace()
		{
			f.recordValues.put("greeting", "Hello %%name%%");
			f.setComponentProperty("showTags", Boolean.FALSE);

			DataproviderTypeSabloValue value = attached("greeting", new DataproviderConfig(null, null, false, "showTags", false, false, null));

			assertEquals("\"Hello %%name%%\"", json(value));
		}

		@Test
		void multiselectTextColumnIsSentAsArrayAndJoinedBack()
		{
			f.recordValues.put("name", "a\nb");
			DataproviderTypeSabloValue value = attached("name", new DataproviderConfig(null, null, false, null, false, false, "true"));

			assertEquals("[\"a\",\"b\"]", json(value));

			value.browserUpdateReceived(new JSONArray().put("c").put("d"), null);
			assertEquals("c\nd", value.getValue());
		}

		@Test
		void multiselectFromAPropertyThatIsOff()
		{
			f.recordValues.put("name", "a\nb");
			f.setComponentProperty("multi", Boolean.FALSE);

			DataproviderTypeSabloValue value = attached("name", new DataproviderConfig(null, null, false, null, false, false, "multi"));

			assertEquals("\"a\\nb\"", json(value));
		}

		@Test
		void resolveValuelistSendsTheDisplayValue() throws Exception
		{
			f.customValueList("colors", "Red|r\nGreen|g");
			PropertyDescription vlPD = PropertyTypesTestFixture.valuelistPD(VL, PropertyTypesTestFixture.valuelistConfig(DP, null));
			f.addComponentPropertyDescription(vlPD);
			ValueListTypeSabloValue vl = new ValueListTypeSabloValue("colors", vlPD, new ValuelistPropertyDependencies(null, null, null, true, null), false,
				false, f.dataAdapterList);
			vl.attachToBaseObject(new CountingChangeListener(), f.component);
			f.setComponentProperty(VL, vl);
			f.recordValues.put("name", "g");

			DataproviderTypeSabloValue value = attached("name", new DataproviderConfig(null, null, false, null, false, true, null));

			assertEquals("\"Green\"", json(value));
		}
	}

	@Nested
	class RelatedDataprovider
	{
		@Test
		void listensToTheRelatedFoundsetAndRecordUntilDetached() throws Exception
		{
			f.addRelation("rel", PropertyTypesTestFixture.DATASOURCE);
			ISwingFoundSet related = mock(ISwingFoundSet.class);
			AlwaysRowSelectedSelectionModel selection = mock(AlwaysRowSelectedSelectionModel.class);
			IRecordInternal relatedRecord = mock(IRecordInternal.class);
			when(related.getSelectionModel()).thenReturn(selection);
			when(related.getRecord(anyInt())).thenReturn(relatedRecord);
			when(f.record.getRelatedFoundSet("rel")).thenReturn(related);
			f.recordValues.put("rel", related);
			f.recordValues.put("rel.name", "first");

			DataproviderTypeSabloValue value = attached("rel.name");
			ArgumentCaptor<ListSelectionListener> selectionListener = ArgumentCaptor.forClass(ListSelectionListener.class);
			verify(selection).addListSelectionListener(selectionListener.capture());
			ArgumentCaptor<IModificationListener> modificationListener = ArgumentCaptor.forClass(IModificationListener.class);
			verify(relatedRecord).addModificationListener(modificationListener.capture());

			f.recordValues.put("rel.name", "second");
			selectionListener.getValue().valueChanged(null);
			assertAll(() -> assertEquals("second", value.getValue()), () -> assertEquals(1, monitor.count));

			f.recordValues.put("rel.name", "third");
			modificationListener.getValue().valueChanged(null);
			assertAll(() -> assertEquals("third", value.getValue()), () -> assertEquals(2, monitor.count));

			value.detach();
			value.detach();
			assertAll(() -> verify(selection).removeListSelectionListener(selectionListener.getValue()),
				() -> verify(relatedRecord).removeModificationListener(modificationListener.getValue()),
				() -> verify(f.dataAdapterList).removeDataLinkedProperty(value), () -> verify(f.dataAdapterList).removeFindModeAwareProperty(value),
				() -> assertFalse(value.isInitialized()));
		}

		@Test
		void relatedDataproviderDependsOnTheRelation() throws Exception
		{
			f.addRelation("rel", PropertyTypesTestFixture.DATASOURCE);

			TargetDataLinks links = DataproviderPropertyType.INSTANCE.getDataLinks("rel.name", f.form, f.flattenedSolution);

			assertAll(() -> assertTrue(links.recordLinked), () -> assertEquals(1, links.relations.length),
				() -> assertSame(f.solution.getRelation("rel"), links.relations[0]));
		}
	}
}
