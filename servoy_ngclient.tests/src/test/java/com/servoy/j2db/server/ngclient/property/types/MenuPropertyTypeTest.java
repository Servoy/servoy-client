package com.servoy.j2db.server.ngclient.property.types;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.StringWriter;
import java.util.HashMap;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONWriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.NativeJavaObject;
import org.sablo.IChangeListener;
import org.sablo.specification.PropertyDescription;
import org.sablo.specification.PropertyDescriptionBuilder;
import org.sablo.specification.property.types.ValuesPropertyType;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.MenuManager;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IValidateName;
import com.servoy.j2db.persistence.Menu;
import com.servoy.j2db.persistence.MenuItem;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.JSMenu;
import com.servoy.j2db.scripting.JSMenuItem;
import com.servoy.j2db.server.ngclient.FormElement;
import com.servoy.j2db.server.ngclient.FormElementContext;
import com.servoy.j2db.server.ngclient.INGApplication;
import com.servoy.j2db.server.ngclient.IServoyDataConverterContext;
import com.servoy.j2db.server.ngclient.property.TestRepository;
import com.servoy.j2db.util.PersistIdentifier;
import com.servoy.j2db.util.UUID;

/**
 * {@link MenuPropertyType} and {@link MenuTypeSabloValue}: the extra properties configuration of the spec, the menu json for the
 * template and for the browser, and the updates the browser sends back.
 */
@SuppressWarnings("nls")
class MenuPropertyTypeTest
{
	private static final String CATEGORY = "svy21959TestCategory";
	private static final MenuPropertyType TYPE = MenuPropertyType.INSTANCE;
	private final PropertyDescription pd = new PropertyDescriptionBuilder().withName("menu").withType(TYPE).build();

	private Menu menu;
	private MenuItem first;
	private MenuItem second;
	private Map<String, Map<String, PropertyDescription>> previousManagerExtraProperties;

	@BeforeEach
	void setup() throws Exception
	{
		Types.getTypesInstance().registerTypes();
		previousManagerExtraProperties = MenuManager.getExtraProperties();

		TestRepository tr = new TestRepository()
		{
		};
		Solution solution = (Solution)tr.createRootObject(tr.createRootObjectMetaData(UUID.randomUUID(), "TestSolution", IRepository.SOLUTIONS, 1, 1));
		solution.setChangeHandler(new ChangeHandler(tr));
		IValidateName validator = (name, skip, ctx, sqlRelated) -> {
		};
		menu = solution.createNewMenu(validator, "mainMenu");
		menu.setStyleClass("menuClass");
		first = menu.createNewMenuItem("first");
		first.setText("First");
		first.setStyleClass("firstClass");
		first.setIconStyleClass("fa fa-1");
		first.setToolTipText("tip 1");
		first.setEnabled(true);
		second = menu.createNewMenuItem("second");
		second.setText("Second");
		second.setEnabled(false);
		second.createNewMenuItem("child").setText("Child");
	}

	@AfterEach
	void removeTestCategory()
	{
		// MenuPropertyType is a singleton; keep its extra properties as they were for the other tests
		TYPE.extraProperties.remove(CATEGORY);
		MenuManager.setExtraProperties(previousManagerExtraProperties);
	}

	private void configureExtraProperties()
	{
		TYPE.parseConfig(new JSONObject().put("extraPropertiesCategory", CATEGORY).put("extraProperties",
			new JSONObject().put("plain", "string").put("withDefault", new JSONObject().put("type", "string").put("default", "def")).put("choice",
				new JSONObject().put("type", "string").put("values", new JSONArray().put("a").put("b")).put("default", "a"))));
	}

	private static JSONObject toJSON(MenuTypeSabloValue value)
	{
		StringWriter sw = new StringWriter();
		JSONWriter writer = new JSONWriter(sw);
		writer.object();
		TYPE.toJSON(writer, "m", value, null, null);
		writer.endObject();
		return new JSONObject(sw.toString()).optJSONObject("m");
	}

	@Nested
	class ParseConfig
	{
		@Test
		void extraPropertiesAreRegisteredPerCategory()
		{
			configureExtraProperties();

			Map<String, PropertyDescription> category = TYPE.getExtraProperties().get(CATEGORY);
			assertAll(() -> assertEquals(3, category.size()), () -> assertFalse(category.get("plain").hasDefault()),
				() -> assertTrue(category.get("withDefault").hasDefault()), () -> assertEquals("def", category.get("withDefault").getDefaultValue()),
				() -> assertSame(ValuesPropertyType.INSTANCE, category.get("choice").getType()),
				() -> assertSame(TYPE.getExtraProperties(), MenuManager.getExtraProperties()),
				() -> assertEquals(CATEGORY, TYPE.getExtraPropertyCategory("withDefault")),
				() -> assertNull(TYPE.getExtraPropertyCategory("noSuchProperty")));
		}

		@Test
		void configWithoutExtraPropertiesRegistersNothing()
		{
			JSONObject config = new JSONObject().put("extraPropertiesCategory", CATEGORY);
			assertSame(config, TYPE.parseConfig(config));
			assertFalse(TYPE.getExtraProperties().containsKey(CATEGORY));
		}
	}

	@Nested
	class TemplateValue
	{
		private FlattenedSolution fs;
		private FormElementContext context;

		@BeforeEach
		void mockSolution()
		{
			fs = mock(FlattenedSolution.class);
			when(fs.getMenu("mainMenu")).thenReturn(menu);
			FormElement formElement = mock(FormElement.class);
			INGApplication application = mock(INGApplication.class);
			when(application.getFlattenedSolution()).thenReturn(fs);
			IServoyDataConverterContext dataConverterContext = mock(IServoyDataConverterContext.class);
			when(dataConverterContext.getApplication()).thenReturn(application);
			context = new FormElementContext(formElement, dataConverterContext, null);
		}

		private JSONObject template(Object value)
		{
			StringWriter sw = new StringWriter();
			JSONWriter writer = new JSONWriter(sw);
			writer.object();
			TYPE.toTemplateJSONValue(writer, "m", value, pd, context);
			writer.endObject();
			return new JSONObject(sw.toString()).optJSONObject("m");
		}

		@Test
		void menuWithItemsAndExtraPropertyDefaults()
		{
			configureExtraProperties();
			first.putExtraProperty(CATEGORY, "plain", "set");

			JSONObject json = template("mainMenu");

			JSONArray items = json.getJSONArray("items");
			JSONObject firstJson = items.getJSONObject(0);
			JSONObject firstExtra = firstJson.getJSONObject("extraProperties").getJSONObject(CATEGORY);
			JSONObject secondJson = items.getJSONObject(1);
			assertAll(() -> assertEquals("mainMenu", json.getString("name")), () -> assertEquals("menuClass", json.getString("styleclass")),
				() -> assertEquals("first", firstJson.getString("itemID")), () -> assertEquals("First", firstJson.getString("menuText")),
				() -> assertEquals("firstClass", firstJson.getString("styleClass")), () -> assertEquals("fa fa-1", firstJson.getString("iconStyleClass")),
				() -> assertEquals("tip 1", firstJson.getString("tooltipText")), () -> assertTrue(firstJson.getBoolean("enabled")),
				() -> assertEquals("set", firstExtra.getString("plain")), () -> assertEquals("def", firstExtra.getString("withDefault")),
				() -> assertEquals("a", firstExtra.getString("choice")), () -> assertFalse(secondJson.getBoolean("enabled")),
				() -> assertEquals("Child", secondJson.getJSONArray("items").getJSONObject(0).getString("menuText")));
		}

		@Test
		void unknownMenuOrNoMenuWritesNothing()
		{
			assertAll(() -> assertNull(template("noSuchMenu")), () -> assertNull(template(null)), () -> assertNull(template(Integer.valueOf(1))));
		}

		@Test
		void valueIsInTheTemplateOnlyForTheDesigner()
		{
			FormElement formElement = context.getFormElement();
			assertTrue(TYPE.valueInTemplate(null, pd, context));
			assertFalse(TYPE.valueInTemplate("mainMenu", pd, context));
			when(formElement.getDesignId()).thenReturn(PersistIdentifier.fromSimpleUUID(UUID.randomUUID()));
			assertTrue(TYPE.valueInTemplate("mainMenu", pd, context));
		}
	}

	@Nested
	class SabloValue
	{
		private JSMenu jsMenu;

		@BeforeEach
		void createJSMenu()
		{
			jsMenu = new JSMenu(menu, null);
		}

		@Test
		void rhinoJSMenuBecomesASabloValueAndBack()
		{
			NativeJavaObject wrapped = mock(NativeJavaObject.class);
			when(wrapped.unwrap()).thenReturn(jsMenu);
			MenuTypeSabloValue value = TYPE.toSabloComponentValue(wrapped, null, pd, null);
			assertAll(() -> assertSame(jsMenu, value.getJSMenu()), () -> assertSame(jsMenu, TYPE.toRhinoValue(value, pd, null, null)),
				() -> assertTrue(TYPE.isValueAvailableInRhino(value, pd, null)), () -> assertFalse(TYPE.isValueAvailableInRhino(null, pd, null)),
				() -> assertNull(TYPE.toRhinoValue(null, pd, null, null)), () -> assertNull(TYPE.toSabloComponentValue("menu", null, pd, null)));
		}

		@Test
		void browserJsonHasItemsWithSelectionAndCallbackArguments()
		{
			configureExtraProperties();
			JSMenuItem firstItem = jsMenu.getMenuItem("first");
			firstItem.setCallbackArguments(new Object[] { "arg1" });
			firstItem.setExtraProperty(CATEGORY, "plain", "runtime");
			firstItem.setCustomProperty("custom", "customValue");
			jsMenu.updateSelectedMenuItem(firstItem);

			JSONObject json = toJSON(new MenuTypeSabloValue(jsMenu, TYPE.getExtraProperties()));

			JSONObject firstJson = json.getJSONArray("items").getJSONObject(0);
			JSONObject secondJson = json.getJSONArray("items").getJSONObject(1);
			assertAll(() -> assertEquals("mainMenu", json.getString("name")), () -> assertEquals("menuClass", json.getString("styleClass")),
				() -> assertEquals("First", firstJson.getString("menuText")), () -> assertEquals("tip 1", firstJson.getString("tooltipText")),
				() -> assertTrue(firstJson.getBoolean("isSelected")), () -> assertFalse(secondJson.getBoolean("isSelected")),
				() -> assertFalse(secondJson.getBoolean("enabled")),
				() -> assertEquals("arg1", firstJson.getJSONArray("callbackArguments").getString(0)),
				() -> assertEquals("customValue", firstJson.getString("custom")),
				() -> assertEquals("runtime", firstJson.getJSONObject("extraProperties").getJSONObject(CATEGORY).getString("plain")),
				() -> assertEquals("def", firstJson.getJSONObject("extraProperties").getJSONObject(CATEGORY).getString("withDefault")),
				() -> assertEquals("Child", secondJson.getJSONArray("items").getJSONObject(0).getString("menuText")));
		}

		@Test
		void nullSabloValueWritesNothing()
		{
			assertNull(toJSON(null));
		}

		@Test
		void browserSelectsAMenuItem()
		{
			MenuTypeSabloValue value = new MenuTypeSabloValue(jsMenu, TYPE.getExtraProperties());
			assertSame(value, TYPE.fromJSON(new JSONObject().put("selectedItemID", "child"), value, pd, null, null));
			assertEquals("child", jsMenu.getSelectedItem().getName());
		}

		@Test
		void browserPushesAnExtraPropertyValue()
		{
			MenuTypeSabloValue value = new MenuTypeSabloValue(jsMenu, TYPE.getExtraProperties());
			TYPE.fromJSON(new JSONObject().put("category", CATEGORY).put("propertyName", "plain").put("itemIndex", 1).put("dataproviderValue", "pushed"),
				value, pd, null, null);
			assertEquals("pushed", jsMenu.getMenuItem("second").getExtraProperty(CATEGORY, "plain"));
		}

		@Test
		void pushWithAnIndexOutOfRangeChangesNothing()
		{
			MenuTypeSabloValue value = new MenuTypeSabloValue(jsMenu, TYPE.getExtraProperties());
			value.pushDataProviderValue(CATEGORY, "plain", 5, "pushed");
			value.pushDataProviderValue(CATEGORY, "plain", -1, "pushed");
			assertAll(() -> assertNull(jsMenu.getMenuItem("first").getExtraProperty(CATEGORY, "plain")),
				() -> assertNull(jsMenu.getMenuItem("second").getExtraProperty(CATEGORY, "plain")));
		}

		@Test
		void fromJSONWithoutPreviousValueIsNull()
		{
			assertNull(TYPE.fromJSON(new JSONObject().put("selectedItemID", "first"), null, pd, null, null));
		}

		@Test
		void attachedValueReportsMenuChangesUntilDetached()
		{
			MenuTypeSabloValue value = new MenuTypeSabloValue(jsMenu, TYPE.getExtraProperties());
			IChangeListener changeMonitor = mock(IChangeListener.class);
			value.attachToBaseObject(changeMonitor, null);

			jsMenu.setStyleClass("changed");
			verify(changeMonitor).valueChanged();

			value.detach();
			value.detach(); // a second detach is ignored
			jsMenu.setStyleClass("changedAgain");
			verify(changeMonitor).valueChanged();
			assertNull(value.getJSMenu());
		}
	}

	@Nested
	class ExtraPropertyDefaults
	{
		@Test
		void withoutDefinitionsTheValuesAreReturnedAsIs()
		{
			Map<String, Map<String, Object>> values = new HashMap<>();
			assertSame(values, MenuTypeSabloValue.getExtraPropertiesWithDefaultValues(values, null, null, null));
		}

		@Test
		void defaultsAreAddedWithoutChangingTheGivenValues()
		{
			configureExtraProperties();
			Map<String, Object> category = new HashMap<>();
			category.put("plain", "x");
			Map<String, Map<String, Object>> values = new HashMap<>();
			values.put(CATEGORY, category);

			Map<String, Map<String, Object>> result = MenuTypeSabloValue.getExtraPropertiesWithDefaultValues(values, TYPE.getExtraProperties(), null, null);

			assertAll(() -> assertEquals("x", result.get(CATEGORY).get("plain")), () -> assertEquals("def", result.get(CATEGORY).get("withDefault")),
				() -> assertEquals(1, category.size(), "the given map must not be changed"));
		}

		@Test
		void noValuesGivesOnlyTheDefaults()
		{
			configureExtraProperties();
			Map<String, Map<String, Object>> result = MenuTypeSabloValue.getExtraPropertiesWithDefaultValues(null, TYPE.getExtraProperties(), null, null);
			assertAll(() -> assertEquals("def", result.get(CATEGORY).get("withDefault")), () -> assertFalse(result.get(CATEGORY).containsKey("plain")));
		}
	}

	@Test
	void typeMetadata()
	{
		StringWriter sw = new StringWriter();
		JSONWriter writer = new JSONWriter(sw);
		writer.object();
		assertTrue(TYPE.writeClientSideTypeName(writer, "t", pd));
		writer.endObject();
		assertAll(() -> assertEquals(MenuPropertyType.TYPE_NAME, new JSONObject(sw.toString()).getString("t")),
			() -> assertEquals(MenuPropertyType.TYPE_NAME, TYPE.getName()),
			() -> assertInstanceOf(String[].class, TYPE.getDependencies(pd)));
	}
}
