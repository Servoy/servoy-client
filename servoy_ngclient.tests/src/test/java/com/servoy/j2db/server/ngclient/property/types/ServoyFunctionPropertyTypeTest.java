package com.servoy.j2db.server.ngclient.property.types;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.io.StringWriter;
import java.util.List;

import org.json.JSONObject;
import org.json.JSONWriter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.sablo.specification.PropertyDescription;
import org.sablo.specification.PropertyDescriptionBuilder;
import org.sablo.specification.property.IBrowserConverterContext;

import com.servoy.j2db.EncryptionHandler;
import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IValidateName;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.TableNode;
import com.servoy.j2db.server.ngclient.FormElement;
import com.servoy.j2db.server.ngclient.FormElementContext;
import com.servoy.j2db.server.ngclient.INGApplication;
import com.servoy.j2db.server.ngclient.IServoyDataConverterContext;
import com.servoy.j2db.server.ngclient.WebFormComponent;
import com.servoy.j2db.server.ngclient.property.TestRepository;
import com.servoy.j2db.util.UUID;

/**
 * {@link ServoyFunctionPropertyType}: what is sent to the browser for the different kinds of function values (script methods of a
 * scope, a form or an entity, strings naming a method, uuids and already converted json) and what is accepted back.
 */
@SuppressWarnings("nls")
class ServoyFunctionPropertyTypeTest
{
	private static final ServoyFunctionPropertyType TYPE = ServoyFunctionPropertyType.SERVOY_INSTANCE;
	private final PropertyDescription pd = new PropertyDescriptionBuilder().withName("onAction").withType(TYPE).build();

	private Solution solution;
	private Form form;
	private ScriptMethod globalMethod;
	private ScriptMethod formMethod;
	private FlattenedSolution fs;
	private FormElement formElement;
	private FormElementContext context;

	@BeforeEach
	void setup() throws Exception
	{
		TestRepository tr = new TestRepository()
		{
		};
		solution = (Solution)tr.createRootObject(tr.createRootObjectMetaData(UUID.randomUUID(), "TestSolution", IRepository.SOLUTIONS, 1, 1));
		solution.setChangeHandler(new ChangeHandler(tr));
		IValidateName validator = (name, skip, ctx, sqlRelated) -> {
		};
		form = solution.createNewForm(validator, null, "myForm", "mem:myTable", false, new Dimension(600, 400));
		globalMethod = solution.createNewGlobalScriptMethod(validator, "globals", "gm");
		formMethod = form.createNewScriptMethod(validator, "fm");

		// a readable "encryption", so the test can check which script is sent
		EncryptionHandler encryptionHandler = new EncryptionHandler()
		{
			@Override
			public String encryptScript(String value)
			{
				return "enc[" + value + "]";
			}
		};
		fs = mock(FlattenedSolution.class);
		when(fs.getEncryptionHandler()).thenReturn(encryptionHandler);

		formElement = mock(FormElement.class);
		when(formElement.getForm()).thenReturn(form);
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
		TYPE.toTemplateJSONValue(writer, "f", value, pd, context);
		writer.endObject();
		return new JSONObject(sw.toString()).optJSONObject("f");
	}

	@Nested
	class ScriptMethods
	{
		@Test
		void scopeMethodIsCalledThroughItsScope()
		{
			JSONObject json = template(globalMethod);
			assertAll(() -> assertEquals("enc[scopes.globals.gm()]", json.getString("script")), () -> assertFalse(json.has("formname")));
		}

		@Test
		void formMethodIsCalledOnTheDesignForm()
		{
			JSONObject json = template(formMethod);
			assertAll(() -> assertEquals("enc[forms.myForm.fm.fm()]", json.getString("script")),
				() -> assertEquals("myForm.fm", json.getString("formname")));
		}

		@Test
		void formMethodOfARuntimeComponentIsCalledOnTheRuntimeForm()
		{
			WebFormComponent component = mock(WebFormComponent.class, RETURNS_DEEP_STUBS);
			when(component.getFormElement()).thenReturn(formElement);
			when(component.getDataConverterContext()).thenReturn(context.getContext());
			when(component.getDataAdapterList().getForm().getForm().getName()).thenReturn("myForm_runtime");
			IBrowserConverterContext browserContext = mock(IBrowserConverterContext.class);
			when(browserContext.getWebObject()).thenReturn(component);

			StringWriter sw = new StringWriter();
			TYPE.toJSON(new JSONWriter(sw), null, formMethod, pd, browserContext);

			JSONObject json = new JSONObject(sw.toString());
			assertAll(() -> assertEquals("enc[forms.myForm_runtime.fm()]", json.getString("script")),
				() -> assertEquals("myForm_runtime", json.getString("formname")));
		}

		@Test
		void entityMethodIsCalledOnTheEntityOfTheForm()
		{
			ScriptMethod entityMethod = mock(ScriptMethod.class);
			when(entityMethod.getParent()).thenReturn(mock(TableNode.class));
			when(entityMethod.getName()).thenReturn("em");

			JSONObject json = template(entityMethod);
			assertAll(() -> assertEquals("enc[entity.myForm.em()]", json.getString("script")), () -> assertEquals("myForm", json.getString("formname")));
		}

		@Test
		void uuidIsResolvedToItsScriptMethod()
		{
			String uuid = globalMethod.getUUID().toString();
			when(fs.getScriptMethod(uuid)).thenReturn(globalMethod);
			assertEquals("enc[scopes.globals.gm()]", template(uuid).getString("script"));
		}
	}

	@Nested
	class MethodNames
	{
		@Test
		void existingScopeMethodName()
		{
			when(fs.getScriptMethod("scopes.globals.gm")).thenReturn(globalMethod);
			assertEquals("enc[scopes.globals.gm()]", template("scopes.globals.gm").getString("script"));
		}

		@Test
		void unknownScopeMethodNameSendsNoScript()
		{
			assertFalse(template("scopes.globals.nothing").has("script"));
		}

		@Test
		void formMethodName()
		{
			when(fs.getForm("myForm")).thenReturn(form);
			JSONObject json = template("myForm.fm");
			assertAll(() -> assertEquals("enc[forms.myForm.fm()]", json.getString("script")), () -> assertEquals("myForm", json.getString("formname")));
		}

		@Test
		void unknownFormMethodNameSendsNoScript()
		{
			when(fs.getForm("myForm")).thenReturn(form);
			assertFalse(template("myForm.nothing").has("script"));
		}

		@Test
		void entityMethodName()
		{
			TableNode tableNode = mock(TableNode.class);
			when(tableNode.getFoundsetMethod("em")).thenReturn(globalMethod);
			when(fs.getForm("myForm")).thenReturn(form);
			when(fs.getTableNodes("mem:myTable")).thenAnswer(invocation -> List.of(tableNode).iterator());

			JSONObject json = template("entity.myForm.em");
			assertAll(() -> assertEquals("enc[entity.myForm.em()]", json.getString("script")), () -> assertEquals("myForm", json.getString("formname")));
		}

		@Test
		void nameWithoutDotSendsAnEmptyObject()
		{
			assertEquals(0, template("nodot").length());
		}
	}

	@Nested
	class JsonValues
	{
		@Test
		void convertedJsonIsWrittenAgain()
		{
			JSONObject value = new JSONObject().put("script", "s").put("formname", "f").put(FunctionRefType.FUNCTION_HASH, "h");
			JSONObject json = template(value);
			assertAll(() -> assertEquals("s", json.getString("script")), () -> assertEquals("f", json.getString("formname")),
				() -> assertEquals("h", json.getString(FunctionRefType.FUNCTION_HASH)));
		}

		@Test
		void otherJsonIsNotWritten()
		{
			assertNull(template(new JSONObject().put("other", 1)));
		}

		@Test
		void nullTemplateValueWritesNothing()
		{
			assertNull(template(null));
		}

		@Test
		void fromJSONAcceptsOnlyOwnJson()
		{
			JSONObject script = new JSONObject().put("script", "s");
			JSONObject hash = new JSONObject().put(FunctionRefType.FUNCTION_HASH, "h");
			assertAll(() -> assertSame(script, TYPE.fromJSON(script, null, pd, null, null)),
				() -> assertSame(hash, TYPE.fromJSON(hash, null, pd, null, null)),
				() -> assertNull(TYPE.fromJSON(new JSONObject().put("x", 1), null, pd, null, null)),
				() -> assertNull(TYPE.fromJSON("forms.x.y()", null, pd, null, null)));
		}
	}

	@Test
	void clientSideTypeNameIsWritten()
	{
		StringWriter sw = new StringWriter();
		JSONWriter writer = new JSONWriter(sw);
		writer.object();
		assertTrue(TYPE.writeClientSideTypeName(writer, "t", pd));
		writer.endObject();
		assertEquals(ServoyFunctionPropertyType.TYPE_NAME, new JSONObject(sw.toString()).getString("t"));
	}

	@Test
	void rhinoValueThatIsNotAJSMethodIsTheDesignValue()
	{
		assertEquals("x", TYPE.fromRhinoToDesignValue("x", pd, null, null));
	}
}
