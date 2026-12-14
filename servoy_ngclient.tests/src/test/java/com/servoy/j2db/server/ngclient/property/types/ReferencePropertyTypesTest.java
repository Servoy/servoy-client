package com.servoy.j2db.server.ngclient.property.types;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.io.StringWriter;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONWriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Undefined;
import org.sablo.IWebObjectContext;
import org.sablo.specification.PropertyDescription;
import org.sablo.specification.PropertyDescriptionBuilder;
import org.sablo.specification.WebObjectSpecification.PushToServerEnum;
import org.sablo.specification.property.IBrowserConverterContext;
import org.sablo.websocket.CurrentWindow;
import org.sablo.websocket.WebsocketSessionKey;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.VariantsHandler;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IValidateName;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.server.ngclient.FormElement;
import com.servoy.j2db.server.ngclient.FormElementContext;
import com.servoy.j2db.server.ngclient.INGApplication;
import com.servoy.j2db.server.ngclient.INGClientWebsocketSession;
import com.servoy.j2db.server.ngclient.INGClientWindow;
import com.servoy.j2db.server.ngclient.IServoyDataConverterContext;
import com.servoy.j2db.server.ngclient.WebFormComponent;
import com.servoy.j2db.server.ngclient.property.TestRepository;
import com.servoy.j2db.util.UUID;

/**
 * Conversions of the small reference-like property types: {@link FormPropertyType}, {@link VariantPropertyType},
 * {@link ClientFunctionPropertyType} and {@link LabelForPropertyType}.
 */
@SuppressWarnings("nls")
class ReferencePropertyTypesTest
{
	private static String write(Consumer<JSONWriter> writeValue)
	{
		StringWriter sw = new StringWriter();
		JSONWriter writer = new JSONWriter(sw);
		writer.object();
		writeValue.accept(writer);
		writer.endObject();
		return sw.toString();
	}

	@Nested
	class FormType
	{
		private static final FormPropertyType TYPE = FormPropertyType.INSTANCE;
		private final PropertyDescription pd = new PropertyDescriptionBuilder().withName("containedForm").withType(TYPE).build();
		private Form form;
		private FlattenedSolution fs;
		private IServoyDataConverterContext dataConverterContext;
		private INGClientWindow window;

		@BeforeEach
		void setup() throws Exception
		{
			TestRepository tr = new TestRepository()
			{
			};
			Solution solution = (Solution)tr.createRootObject(tr.createRootObjectMetaData(UUID.randomUUID(), "TestSolution", IRepository.SOLUTIONS, 1, 1));
			solution.setChangeHandler(new ChangeHandler(tr));
			IValidateName validator = (name, skip, ctx, sqlRelated) -> {
			};
			form = solution.createNewForm(validator, null, "myForm", "mem:myTable", false, new Dimension(600, 400));

			fs = mock(FlattenedSolution.class);
			when(fs.getForm("myForm")).thenReturn(form);
			when(fs.searchPersist(form.getUUID().toString())).thenReturn(form);
			INGApplication application = mock(INGApplication.class);
			when(application.getFlattenedSolution()).thenReturn(fs);
			dataConverterContext = mock(IServoyDataConverterContext.class);
			when(dataConverterContext.getApplication()).thenReturn(application);
			when(dataConverterContext.getSolution()).thenReturn(fs);

			window = mock(INGClientWindow.class);
			INGClientWebsocketSession session = mock(INGClientWebsocketSession.class);
			when(session.getSessionKey()).thenReturn(new WebsocketSessionKey("test", 1));
			when(window.getSession()).thenReturn(session);
			CurrentWindow.set(window);
		}

		@AfterEach
		void clearWindow()
		{
			CurrentWindow.set(null);
		}

		private IBrowserConverterContext componentContext(WebFormComponent component)
		{
			when(component.getDataConverterContext()).thenReturn(dataConverterContext);
			IBrowserConverterContext context = mock(IBrowserConverterContext.class);
			when(context.getWebObject()).thenReturn(component);
			return context;
		}

		@Test
		void uuidIsSentAsFormNameAndAllowedForTheComponent()
		{
			WebFormComponent component = mock(WebFormComponent.class);
			FormElement formElement = mock(FormElement.class);
			when(component.getFormElement()).thenReturn(formElement);

			String json = write(w -> TYPE.toJSON(w, "f", form.getUUID().toString(), pd, componentContext(component)));

			assertEquals("{\"f\":\"myForm\"}", json);
			verify(window).registerAllowedForm("myForm", formElement);
		}

		@Test
		void otherFormValuesAreSentByName()
		{
			assertAll(() -> assertEquals("{\"f\":\"myForm\"}", write(w -> TYPE.toJSON(w, "f", form, pd, null))),
				() -> assertEquals("{\"f\":\"other\"}", write(w -> TYPE.toJSON(w, "f", new StringBuilder("other"), pd, null))),
				() -> assertEquals("{\"f\":\"plain\"}", write(w -> TYPE.toJSON(w, "f", "plain", pd, null))),
				() -> assertEquals("{\"f\":null}", write(w -> TYPE.toJSON(w, "f", Integer.valueOf(1), pd, null))));
			verify(window).registerAllowedForm("myForm", null);
		}

		@Test
		void fromJSONChecksThatTheFormMayBeShown() throws Exception
		{
			assertAll(() -> assertEquals("myForm", TYPE.fromJSON(new JSONObject().put("formname", "myForm"), null, pd, null, null)),
				() -> assertEquals("myForm", TYPE.fromJSON("myForm", null, pd, null, null)));
			verify(window, org.mockito.Mockito.times(2)).isVisibleAllowed("myForm", null, null);
		}

		@Test
		void formThatIsNotAllowedIsRejected() throws Exception
		{
			when(window.isVisibleAllowed("secret", null, null)).thenThrow(new IllegalAccessException("not allowed"));
			assertNull(TYPE.fromJSON("secret", null, pd, null, null));
		}

		@Test
		void rhinoValueIsTheFormName()
		{
			WebFormComponent component = mock(WebFormComponent.class);
			when(component.getDataConverterContext()).thenReturn(dataConverterContext);
			IWebObjectContext webObjectContext = mock(IWebObjectContext.class);
			when(webObjectContext.getUnderlyingWebObject()).thenReturn(component);
			assertAll(() -> assertEquals("myForm", TYPE.toRhinoValue(form, pd, null, null)),
				() -> assertEquals("myForm", TYPE.toRhinoValue(form.getUUID().toString(), pd, webObjectContext, null)),
				() -> assertEquals("unknown", TYPE.toRhinoValue("unknown", pd, webObjectContext, null)),
				() -> assertEquals("x", TYPE.toRhinoValue("x", pd, null, null)), () -> assertTrue(TYPE.isValueAvailableInRhino(null, pd, null)),
				() -> assertNull(TYPE.defaultValue(pd)));
		}

		@Test
		void templateValueIsTheFormName()
		{
			FormElementContext context = new FormElementContext(mock(FormElement.class), dataConverterContext, null);
			assertAll(() -> assertEquals("{\"f\":\"myForm\"}", write(w -> TYPE.toTemplateJSONValue(w, "f", form.getUUID(), pd, context))),
				() -> assertEquals("{}", write(w -> TYPE.toTemplateJSONValue(w, "f", "unknown", pd, context))),
				() -> assertEquals("{}", write(w -> TYPE.toTemplateJSONValue(w, "f", null, pd, context))));
		}

		@Test
		void rhinoDesignValueIsTheFormUuid()
		{
			IApplication application = mock(IApplication.class);
			when(application.getFlattenedSolution()).thenReturn(fs);
			assertAll(() -> assertEquals(form.getUUID().toString(), TYPE.fromRhinoToDesignValue("myForm", pd, application, null)),
				() -> assertEquals("unknown", TYPE.fromRhinoToDesignValue("unknown", pd, application, null)),
				() -> assertNull(TYPE.fromDesignToRhinoValue("unknown", pd, application, null)));
		}
	}

	@Nested
	class VariantType
	{
		private static final VariantPropertyType TYPE = VariantPropertyType.INSTANCE;
		private final PropertyDescription pd = new PropertyDescriptionBuilder().withName("variant").withType(TYPE).build();
		private FlattenedSolution fs;

		@BeforeEach
		void setup()
		{
			VariantsHandler variants = mock(VariantsHandler.class);
			when(variants.getVariantClasses("primary")).thenReturn(new JSONArray().put("btn").put("btn-primary"));
			fs = mock(FlattenedSolution.class);
			when(fs.getVariantsHandler()).thenReturn(variants);
		}

		@Test
		void browserGetsTheClassesOfTheVariant()
		{
			IServoyDataConverterContext dataConverterContext = mock(IServoyDataConverterContext.class);
			when(dataConverterContext.getSolution()).thenReturn(fs);
			WebFormComponent component = mock(WebFormComponent.class);
			when(component.getDataConverterContext()).thenReturn(dataConverterContext);
			IBrowserConverterContext context = mock(IBrowserConverterContext.class);
			when(context.getWebObject()).thenReturn(component);

			assertAll(() -> assertEquals("{\"v\":[\"btn\",\"btn-primary\"]}", write(w -> TYPE.toJSON(w, "v", "primary", pd, context))),
				() -> assertEquals("{}", write(w -> TYPE.toJSON(w, "v", "unknown", pd, context))),
				() -> assertEquals("{}", write(w -> TYPE.toJSON(w, "v", null, pd, context))));
		}

		@Test
		void templateGetsTheClassesOfTheVariant()
		{
			INGApplication application = mock(INGApplication.class);
			when(application.getFlattenedSolution()).thenReturn(fs);
			IServoyDataConverterContext dataConverterContext = mock(IServoyDataConverterContext.class);
			when(dataConverterContext.getApplication()).thenReturn(application);
			FormElementContext context = new FormElementContext(mock(FormElement.class), dataConverterContext, null);

			assertAll(() -> assertEquals("{\"v\":[\"btn\",\"btn-primary\"]}", write(w -> TYPE.toTemplateJSONValue(w, "v", "primary", pd, context))),
				() -> assertEquals("{}", write(w -> TYPE.toTemplateJSONValue(w, "v", null, pd, context))));
		}

		@Test
		void otherConversionsAreStrings()
		{
			assertAll(() -> assertEquals("primary", TYPE.fromJSON("primary", null, pd, null, null)),
				() -> assertEquals("1", TYPE.toSabloComponentValue(Integer.valueOf(1), null, pd, null)),
				() -> assertNull(TYPE.toSabloComponentValue(Undefined.instance, null, pd, null)),
				() -> assertNull(TYPE.toSabloComponentValue(null, null, pd, null)),
				() -> assertEquals("primary", TYPE.toFormElementValue("primary", pd, null, null, null)),
				() -> assertNull(TYPE.toFormElementValue(null, pd, null, null, null)));
		}
	}

	@Nested
	class ClientFunctionType
	{
		private static final ClientFunctionPropertyType TYPE = ClientFunctionPropertyType.CLIENT_FUNCTION_INSTANCE;
		private final PropertyDescription pd = new PropertyDescriptionBuilder().withName("fn").withType(TYPE).build();
		private INGApplication application;
		private IBrowserConverterContext context;
		private final Map<Object, Object> runtimeProperties = new HashMap<>();

		@BeforeEach
		void setup()
		{
			application = mock(INGApplication.class);
			when(application.getRuntimeProperties()).thenReturn(runtimeProperties);
			when(application.registerClientFunction("return 1;")).thenReturn("fn-uuid");
			IServoyDataConverterContext dataConverterContext = mock(IServoyDataConverterContext.class);
			when(dataConverterContext.getApplication()).thenReturn(application);
			WebFormComponent component = mock(WebFormComponent.class);
			when(component.getDataConverterContext()).thenReturn(dataConverterContext);
			context = mock(IBrowserConverterContext.class);
			when(context.getWebObject()).thenReturn(component);
			when(context.getComputedPushToServerValue()).thenReturn(PushToServerEnum.reject);
		}

		@Test
		void ng2GetsARegisteredFunctionUuid()
		{
			runtimeProperties.put("NG2", Boolean.TRUE);
			BasicTagStringTypeSabloValue value = new BasicTagStringTypeSabloValue("return 1;", null);
			assertEquals("{\"f\":\"fn-uuid\"}", write(w -> TYPE.toJSON(w, "f", value, pd, context)));
		}

		@Test
		void ng1GetsTheFunctionText()
		{
			BasicTagStringTypeSabloValue value = new BasicTagStringTypeSabloValue("return 1;", null);
			assertAll(() -> assertEquals("{\"f\":\"return 1;\"}", write(w -> TYPE.toJSON(w, "f", value, pd, context))),
				() -> assertEquals("{\"f\":\"\"}", write(w -> TYPE.toJSON(w, "f", null, pd, context))));
		}

		@Test
		void jsonValueForAMapIsARegisteredFunctionInNg2Only()
		{
			assertEquals("return 1;", TYPE.createJSONValue("return 1;", application, null, context));
			runtimeProperties.put("NG2", Boolean.TRUE);
			JSONObject json = (JSONObject)TYPE.createJSONValue("return 1;", application, null, context);
			assertAll(() -> assertEquals("fn-uuid", json.getString(org.sablo.websocket.utils.JSONUtils.VALUE_KEY)),
				() -> assertEquals(DynamicClientFunctionPropertyType.CLIENT_SIDE_TYPE_NAME,
					json.getString(org.sablo.websocket.utils.JSONUtils.CONVERSION_CL_SIDE_TYPE_KEY)),
				() -> assertEquals(Integer.valueOf(1), TYPE.createJSONValue(Integer.valueOf(1), application, null, context)));
		}

		@Test
		void browserCannotChangeTheValueAndNothingIsInTheTemplate()
		{
			BasicTagStringTypeSabloValue value = new BasicTagStringTypeSabloValue("return 1;", null);
			assertAll(() -> assertSame(value, TYPE.fromJSON("other", value, pd, context, null)),
				() -> assertFalse(TYPE.valueInTemplate("return 1;", pd, null)),
				() -> assertEquals("{}", write(w -> TYPE.toTemplateJSONValue(w, "f", "return 1;", pd, null))),
				() -> assertEquals("{\"t\":\"clientfunction\"}", write(w -> TYPE.writeClientSideTypeName(w, "t", pd))));
		}
	}

	@Nested
	class LabelForType
	{
		private static final LabelForPropertyType TYPE = LabelForPropertyType.INSTANCE;
		private final PropertyDescription pd = new PropertyDescriptionBuilder().withName("labelFor").withType(TYPE).build();

		@Test
		void emptyOrNoComponentContextSendsNull()
		{
			assertAll(() -> assertEquals("{\"l\":null}", write(w -> TYPE.toJSON(w, "l", "", pd, null))),
				() -> assertEquals("{\"l\":null}", write(w -> TYPE.toJSON(w, "l", "field", pd, null))));
		}

		@Test
		void templateAndBrowserValues()
		{
			JSONObject config = new JSONObject();
			assertAll(() -> assertEquals("{\"l\":\"field\"}", write(w -> TYPE.toTemplateJSONValue(w, "l", "field", pd, null))),
				() -> assertEquals("{}", write(w -> TYPE.toTemplateJSONValue(w, "l", null, pd, null))),
				() -> assertEquals("field", TYPE.fromJSON("field", null, pd, null, null)), () -> assertFalse(TYPE.valueInTemplate("field", pd, null)),
				() -> assertSame(config, TYPE.parseConfig(config)));
		}
	}

}
