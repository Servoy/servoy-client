package com.servoy.j2db.server.ngclient.property.types;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Point;
import java.util.List;

import org.json.JSONObject;
import org.json.JSONStringer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Scriptable;
import org.sablo.specification.PropertyDescription;

import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.IValueList;
import com.servoy.j2db.dataprocessing.JSDataSet;
import com.servoy.j2db.persistence.Field;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.solutionmodel.JSSolutionModel;
import com.servoy.j2db.scripting.solutionmodel.JSValueList;
import com.servoy.j2db.server.ngclient.INGFormElement;
import com.servoy.j2db.server.ngclient.property.ValueListConfig;
import com.servoy.j2db.server.ngclient.property.types.IDataLinkedType.TargetDataLinks;
import com.servoy.j2db.server.ngclient.property.types.PropertyTypesTestFixture.CountingChangeListener;

/**
 * {@link ValueListPropertyType}: the spec config, the conversions from form element, Rhino and design values, the Rhino value and the
 * JSON for the browser and the designer. Real valuelists; component, form element and application are mocks (see
 * {@link PropertyTypesTestFixture}).
 */
@SuppressWarnings("nls")
class ValueListPropertyTypeTest
{
	private static final ValueListPropertyType TYPE = ValueListPropertyType.INSTANCE;
	private static final String VL = "valuelist";
	private static final String DP = "dp";
	private static final String FORMAT = "format";

	private PropertyTypesTestFixture f;
	private PropertyDescription pd;
	private ValueList colors;

	@BeforeEach
	void setUp() throws Exception
	{
		f = new PropertyTypesTestFixture();
		colors = f.customValueList("colors", "Red|r\nGreen|g");
		pd = PropertyTypesTestFixture.valuelistPD(VL, PropertyTypesTestFixture.valuelistConfig(DP, null));
		f.addComponentPropertyDescription(pd);
	}

	private ValueListTypeSabloValue fromRhino(Object rhinoValue, ValueListTypeSabloValue previous)
	{
		return TYPE.toSabloComponentValue(rhinoValue, previous, pd, f.component);
	}

	private ValueListTypeSabloValue attachedFromRhino(String name)
	{
		ValueListTypeSabloValue value = fromRhino(name, null);
		value.attachToBaseObject(new CountingChangeListener(), f.component);
		return value;
	}

	@Nested
	class Config
	{
		@Test
		void parsesAllConfigOptions()
		{
			ValueListConfig config = (ValueListConfig)TYPE.parseConfig(new JSONObject().put("for", DP).put("default", "autoVL").put("max", 50)
				.put("lazyLoading", true).put("config", "vlConfig").put("tags", new JSONObject().put("logWhenOverMax", false).put("autoResetFilter", false)));

			assertAll(() -> assertEquals(DP, config.getFor()), () -> assertEquals("autoVL", config.getDefaultValue()),
				() -> assertEquals(50, config.getMaxCount(f.application)), () -> assertTrue(config.getLazyLoading()),
				() -> assertEquals("vlConfig", config.getConfigPropertyName()), () -> assertFalse(config.shouldLogWhenOverMax()),
				() -> assertFalse(config.isAutoResetFilter()));
		}

		@Test
		void defaultsWithoutConfig()
		{
			ValueListConfig config = (ValueListConfig)TYPE.parseConfig(null);

			assertAll(() -> assertEquals("", config.getFor()), () -> assertNull(config.getDefaultValue()),
				() -> assertEquals(Integer.MAX_VALUE, config.getMaxCount(f.application)), () -> assertFalse(config.getLazyLoading()),
				() -> assertTrue(config.shouldLogWhenOverMax()), () -> assertTrue(config.isAutoResetFilter()),
				() -> assertNull(config.getConfigPropertyName()));
		}

		@Test
		void dependsOnTheForDataproviderAndIsNeverInTheTemplate()
		{
			assertAll(() -> assertEquals(List.of(DP), List.of(TYPE.getDependencies(pd))), () -> assertFalse(TYPE.valueInTemplate("x", pd, null)),
				() -> assertSame(TargetDataLinks.NOT_LINKED_TO_DATA, TYPE.getDataLinks("colors", pd, f.flattenedSolution, null)),
				() -> assertTrue(TYPE.shouldAlwaysAllowIncommingJSON()), () -> assertEquals("valuelist", TYPE.getName()));
		}
	}

	@Nested
	class FromFormElement
	{
		private INGFormElement formElement;

		@BeforeEach
		void formElement()
		{
			formElement = mock(INGFormElement.class);
			when(formElement.getPropertyDescription(DP)).thenReturn(PropertyTypesTestFixture.dataproviderPD(DP, PropertyTypesTestFixture.dataproviderConfig()));
			when(formElement.getProperties(FormatPropertyType.INSTANCE)).thenReturn(List.of(PropertyTypesTestFixture.formatPD(FORMAT, DP)));
		}

		@Test
		void waitsForTheDataproviderAndFormatThatTheFormElementHas()
		{
			when(formElement.getPropertyValue(DP)).thenReturn("name");
			when(formElement.getPropertyValue(FORMAT)).thenReturn("|U");
			ValueListTypeSabloValue value = TYPE.toSabloComponentValue("colors", pd, formElement, f.component, null);
			f.setComponentProperty(DP, null);

			value.attachToBaseObject(new CountingChangeListener(), f.component);

			assertAll(() -> assertEquals("colors", value.getValuelistIdentifier()), () -> assertFalse(value.isInitialized(), "dp and format not there yet"));
		}

		@Test
		void initializesRightAwayWhenTheFormElementHasNoDataprovider()
		{
			ValueListTypeSabloValue value = TYPE.toSabloComponentValue("colors", pd, formElement, f.component, null);

			value.attachToBaseObject(new CountingChangeListener(), f.component);

			assertTrue(value.isInitialized());
		}

		@Test
		void legacyFieldWithZeroHasNoValuelist() throws Exception
		{
			Field field = f.form.createNewField(new Point(0, 0));
			when(formElement.getPersistIfAvailable()).thenReturn(field);

			assertAll(() -> assertNull(TYPE.toSabloComponentValue("0", pd, formElement, f.component, null)),
				() -> assertNull(TYPE.toSabloComponentValue(null, pd, formElement, f.component, null)),
				() -> assertNotNull(TYPE.toSabloComponentValue("colors", pd, formElement, f.component, null)));
		}

		@Test
		void findModeAwareOnlyWithAFallbackValuelist() throws Exception
		{
			ValueList withFallback = f.customValueList("withFallback", "a\nb");
			withFallback.setFallbackValueListID(colors.getUUID().toString());

			assertAll(() -> assertTrue(TYPE.isFindModeAware("withFallback", pd, f.flattenedSolution, null)),
				() -> assertFalse(TYPE.isFindModeAware("colors", pd, f.flattenedSolution, null)),
				() -> assertFalse(TYPE.isFindModeAware(null, pd, f.flattenedSolution, null)),
				() -> assertFalse(TYPE.isFindModeAware("colors", pd, null, null)));
		}
	}

	@Nested
	class FromRhino
	{
		@Test
		void nameCreatesAValueForThatValuelist()
		{
			ValueListTypeSabloValue value = fromRhino("colors", null);

			assertAll(() -> assertEquals("colors", value.getValuelistIdentifier()), () -> assertSame(f.dataAdapterList, value.getDataAdapterList()),
				() -> assertNull(fromRhino(null, null)), () -> assertNull(fromRhino(Scriptable.NOT_FOUND, null)),
				() -> assertNull(fromRhino(Integer.valueOf(1), null), "only a name can start a value"));
		}

		@Test
		void sameNameKeepsTheValueAndAnotherNameCreatesANewOne() throws Exception
		{
			f.customValueList("sizes", "S\nM");
			ValueListTypeSabloValue value = attachedFromRhino("colors");

			assertAll(() -> assertSame(value, fromRhino("colors", value)), () -> assertEquals("sizes", fromRhino("sizes", value).getValuelistIdentifier()),
				() -> assertSame(value, fromRhino(Integer.valueOf(1), value), "unsupported value keeps the old one"));
		}

		@Test
		void datasetGivesTheComponentItsOwnCustomValuelist()
		{
			ValueListTypeSabloValue value = attachedFromRhino("colors");
			IValueList shared = value.getValueList();
			JSDataSet dataset = new JSDataSet(f.application, new BufferedDataSet(new String[] { "display", "real" },
				List.of(new Object[][] { { "Blue", "b" } })));

			ValueListTypeSabloValue result = fromRhino(dataset, value);

			assertAll(() -> assertSame(value, result), () -> assertNotSame(shared, value.getValueList()), () -> assertEquals(1, value.getValueList().getSize()),
				() -> assertEquals("Blue", value.getValueList().getElementAt(0)), () -> assertEquals("b", value.getValueList().getRealElementAt(0)));
		}

		@Test
		void datasetIsOnlyAllowedForCustomValuelists() throws Exception
		{
			ValueListTypeSabloValue value = attachedFromRhino("colors");
			IValueList before = value.getValueList();
			colors.setValueListType(com.servoy.base.persistence.constants.IValueListConstants.DATABASE_VALUES);

			assertSame(value, fromRhino(new JSDataSet(), value));
			assertSame(before, value.getValueList());
		}

		@Test
		void datasetOnAnUninitializedValueIsIgnoredButANameStartsOver()
		{
			ValueListTypeSabloValue uninitialized = fromRhino("colors", null);

			assertAll(() -> assertSame(uninitialized, fromRhino(new JSDataSet(), uninitialized)),
				() -> assertNotSame(uninitialized, fromRhino("colors", uninitialized)));
		}
	}

	@Nested
	class ToRhino
	{
		@Test
		void rhinoValueGivesNameAndDataset()
		{
			ValueListTypeSabloValue value = attachedFromRhino("colors");

			Scriptable rhino = (Scriptable)TYPE.toRhinoValue(value, pd, f.component, null);
			JSDataSet dataset = (JSDataSet)rhino.get("dataset", rhino);

			assertAll(() -> assertTrue(TYPE.isValueAvailableInRhino(value, pd, f.component)), () -> assertEquals("colors", rhino.get("name", rhino)),
				() -> assertEquals("colors", rhino.toString()), () -> assertEquals("colors", rhino.getDefaultValue(String.class)),
				() -> assertEquals(2, dataset.getDataSet().getRowCount()), () -> assertEquals("Green", dataset.getDataSet().getRow(1)[0]),
				() -> assertEquals("g", dataset.getDataSet().getRow(1)[1]));
		}

		@Test
		void settingTheDatasetInRhinoChangesTheValuelistItems()
		{
			ValueListTypeSabloValue value = attachedFromRhino("colors");
			Scriptable rhino = (Scriptable)TYPE.toRhinoValue(value, pd, f.component, null);

			rhino.put("dataset", rhino, new JSDataSet(f.application, new BufferedDataSet(new String[] { "d" }, List.of(new Object[][] { { "Only" } }))));
			rhino.put("other", rhino, "x");

			assertAll(() -> assertEquals(1, value.getValueList().getSize()), () -> assertEquals("x", rhino.get("other", rhino)));
		}

		@Test
		void noValueInRhino()
		{
			assertAll(() -> assertNull(TYPE.toRhinoValue(null, pd, f.component, null)), () -> assertFalse(TYPE.isValueAvailableInRhino(null, pd, f.component)),
				() -> assertNull(TYPE.toRhinoValue(fromRhino("colors", null), pd, f.component, null).toString(), "not initialized yet"));
		}
	}

	@Nested
	class Design
	{
		@Test
		void rhinoToDesignValueIsTheUUID()
		{
			JSValueList jsValueList = mock(JSValueList.class);
			when(jsValueList.getUUID()).thenReturn(colors.getUUID());

			assertAll(() -> assertEquals(colors.getUUID().toString(), TYPE.fromRhinoToDesignValue("colors", pd, f.application, null)),
				() -> assertEquals(colors.getUUID().toString(), TYPE.fromRhinoToDesignValue(jsValueList, pd, f.application, null)),
				() -> assertEquals("unknown", TYPE.fromRhinoToDesignValue("unknown", pd, f.application, null)));
		}

		@Test
		void designToRhinoValueIsTheSolutionModelValuelist()
		{
			IExecutingEnviroment engine = f.scriptEngine;
			JSSolutionModel solutionModel = mock(JSSolutionModel.class);
			JSValueList jsValueList = mock(JSValueList.class);
			when(engine.getSolutionModifier()).thenReturn(solutionModel);
			when(solutionModel.getValueList("colors")).thenReturn(jsValueList);
			when(f.flattenedSolution.searchPersist(colors.getUUID().toString())).thenReturn(colors);

			assertAll(() -> assertSame(jsValueList, TYPE.fromDesignToRhinoValue("colors", pd, f.application, null)),
				() -> assertSame(jsValueList, TYPE.fromDesignToRhinoValue(colors.getUUID(), pd, f.application, null)),
				() -> assertNull(TYPE.fromDesignToRhinoValue(null, pd, f.application, null)));
		}

		@Test
		void designerDefaultHasThreeSampleItems()
		{
			JSONStringer writer = new JSONStringer();
			writer.object();
			TYPE.toDesignerDefaultJSONValue(writer, "vl");
			writer.endObject();
			JSONObject json = new JSONObject(writer.toString()).getJSONObject("vl");

			assertAll(() -> assertTrue(json.getBoolean("hasRealValues")), () -> assertEquals(3, json.getJSONArray("values").length()),
				() -> assertEquals("Item1", json.getJSONArray("values").getJSONObject(0).getString("displayValue")));
		}

		@Test
		void clientSideTypeName()
		{
			JSONStringer writer = new JSONStringer();
			writer.object();
			assertTrue(TYPE.writeClientSideTypeName(writer, "t", pd));
			writer.endObject();

			assertEquals("{\"t\":\"valuelist\"}", writer.toString());
		}
	}

	@Nested
	class Browser
	{
		private JSONObject write(boolean changesOnly, ValueListTypeSabloValue value)
		{
			JSONStringer writer = new JSONStringer();
			writer.object();
			if (changesOnly) TYPE.changesToJSON(writer, "vl", value, pd, null);
			else TYPE.toJSON(writer, "vl", value, pd, null);
			writer.endObject();
			return new JSONObject(writer.toString());
		}

		@Test
		void toJSONAndChangesToJSON()
		{
			ValueListTypeSabloValue value = attachedFromRhino("colors");

			assertAll(() -> assertEquals(2, write(false, value).getJSONObject("vl").getJSONArray("values").length()),
				() -> assertFalse(write(true, value).has("vl"), "nothing changed since the full value was sent"),
				() -> assertFalse(write(false, null).has("vl")), () -> assertFalse(write(true, null).has("vl")));
		}

		@Test
		void filterFromTheBrowserIsPassedToTheValue()
		{
			ValueListTypeSabloValue value = attachedFromRhino("colors");

			ValueListTypeSabloValue result = TYPE.fromJSON(new JSONObject().put("id", 2).put("filter", "gr"), value, pd, null, null);

			JSONObject json = write(false, value).getJSONObject("vl");
			assertAll(() -> assertSame(value, result), () -> assertEquals(1, json.getJSONArray("values").length()),
				() -> assertNull(TYPE.fromJSON("not an object", null, pd, null, null)), () -> assertNull(TYPE.fromJSON(null, null, pd, null, null)));
		}

		@Test
		void resetI18nValueKeepsTheSameValue()
		{
			ValueListTypeSabloValue value = attachedFromRhino("colors");

			assertAll(() -> assertSame(value, TYPE.resetI18nValue(value, pd, f.component)), () -> assertTrue(value.isInitialized()),
				() -> assertNull(TYPE.resetI18nValue(null, pd, f.component)));
		}

		@Test
		void formatForTheValuelistPropertyItselfIsADependency()
		{
			f.addComponentPropertyDescription(PropertyTypesTestFixture.formatPD(FORMAT, VL));

			ValueListTypeSabloValue value = fromRhino("colors", null);
			value.attachToBaseObject(new CountingChangeListener(), f.component);

			assertInstanceOf(ValueListTypeSabloValue.class, value);
			org.mockito.Mockito.verify(f.component).addPropertyChangeListener(FORMAT, value);
		}
	}
}
