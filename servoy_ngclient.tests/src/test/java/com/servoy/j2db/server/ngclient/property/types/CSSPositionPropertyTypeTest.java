package com.servoy.j2db.server.ngclient.property.types;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.awt.Point;
import java.io.StringWriter;

import org.json.JSONObject;
import org.json.JSONWriter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.sablo.BaseWebObject;
import org.sablo.IWebObjectContext;
import org.sablo.specification.PropertyDescription;
import org.sablo.specification.PropertyDescriptionBuilder;
import org.sablo.specification.property.IBrowserConverterContext;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.persistence.CSSPosition;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.GraphicalComponent;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IValidateName;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.server.ngclient.FormElement;
import com.servoy.j2db.server.ngclient.FormElementContext;
import com.servoy.j2db.server.ngclient.INGApplication;
import com.servoy.j2db.server.ngclient.IServoyDataConverterContext;
import com.servoy.j2db.server.ngclient.IWebFormController;
import com.servoy.j2db.server.ngclient.WebFormComponent;
import com.servoy.j2db.server.ngclient.property.TestRepository;
import com.servoy.j2db.util.UUID;

/**
 * {@link CSSPositionPropertyType} conversions (browser json, design value, rhino wrapper) and the adjustment of top/bottom
 * for components that are not in the first/last part of a form with parts.
 */
@SuppressWarnings("nls")
class CSSPositionPropertyTypeTest
{
	private static final CSSPositionPropertyType TYPE = CSSPositionPropertyType.INSTANCE;
	private final PropertyDescription pd = new PropertyDescriptionBuilder().withName("cssPosition").withType(TYPE).build();

	private static JSONObject write(CSSPosition position, FormElementContext context)
	{
		StringWriter sw = new StringWriter();
		JSONWriter writer = new JSONWriter(sw);
		writer.object();
		if (context == null) TYPE.toJSON(writer, "p", position, null, null);
		else TYPE.toTemplateJSONValue(writer, "p", position, null, context);
		writer.endObject();
		JSONObject result = new JSONObject(sw.toString());
		return result.optJSONObject("p");
	}

	@Nested
	class ToJSONWithoutForm
	{
		@Test
		void nullPositionWritesNothing()
		{
			assertNull(write(null, null));
		}

		@Test
		void numbersGetPixelsAndUnsetValuesAreLeftOut()
		{
			JSONObject json = write(new CSSPosition("10", "-1", "-1", "20%", "100", "30px"), null);
			assertAll(() -> assertEquals("absolute", json.getString("position")),
				() -> assertEquals("10px", json.getString("top")),
				() -> assertEquals("20%", json.getString("left")),
				() -> assertEquals("100px", json.getString("width")),
				() -> assertEquals("30px", json.getString("height")),
				() -> assertFalse(json.has("bottom")),
				() -> assertFalse(json.has("right")),
				() -> assertFalse(json.has("min-height")),
				() -> assertFalse(json.has("min-width")));
		}

		@Test
		void anchoredOnBothSidesMakesTheSizeAMinimum()
		{
			JSONObject json = write(new CSSPosition("10", "5", "20", "15", "100", "50"), null);
			assertAll(() -> assertEquals("10px", json.getString("top")),
				() -> assertEquals("5px", json.getString("right")),
				() -> assertEquals("20px", json.getString("bottom")),
				() -> assertEquals("15px", json.getString("left")),
				() -> assertEquals("50px", json.getString("min-height")),
				() -> assertEquals("100px", json.getString("min-width")),
				() -> assertFalse(json.has("height")),
				() -> assertFalse(json.has("width")));
		}

		@Test
		void blankValuesAreNotSet()
		{
			JSONObject json = write(new CSSPosition(" ", null, "", "0", null, ""), null);
			assertAll(() -> assertEquals("0px", json.getString("left")), () -> assertFalse(json.has("top")), () -> assertFalse(json.has("bottom")),
				() -> assertEquals(2, json.length(), json.toString()));
		}

		@Test
		void browserContextWithoutWebComponentIsLikeNoContext()
		{
			IBrowserConverterContext context = mock(IBrowserConverterContext.class);
			StringWriter sw = new StringWriter();
			JSONWriter writer = new JSONWriter(sw);
			TYPE.toJSON(writer, null, new CSSPosition("10", "-1", "-1", "20", "100", "30"), pd, context);
			JSONObject json = new JSONObject(sw.toString());
			assertEquals("10px", json.getString("top"));
		}
	}

	@Nested
	class TopAndBottomAreAdjustedForParts
	{
		private Form form;
		private GraphicalComponent component;
		private FormElement formElement;
		private FormElementContext context;

		@BeforeEach
		void createFormWithParts() throws Exception
		{
			TestRepository tr = new TestRepository()
			{
			};
			Solution solution = (Solution)tr.createRootObject(tr.createRootObjectMetaData(UUID.randomUUID(), "TestSolution", IRepository.SOLUTIONS, 1, 1));
			solution.setChangeHandler(new ChangeHandler(tr));
			IValidateName validator = (name, skip, ctx, sqlRelated) -> {
			};
			form = solution.createNewForm(validator, null, "myForm", "mem:myTable", false, new Dimension(600, 300));
			// a header from 0 to 50 and a body from 50 to 300 (Part.getHeight() is the end y of the part)
			form.createNewPart(Part.HEADER, 50);
			form.createNewPart(Part.BODY, 300);
			component = form.createNewGraphicalComponent(new Point(0, 0));

			formElement = mock(FormElement.class);
			when(formElement.getPersistIfAvailable()).thenReturn(component);
			when(formElement.isInDesigner()).thenReturn(Boolean.FALSE);

			FlattenedSolution fs = mock(FlattenedSolution.class);
			when(fs.getFlattenedForm(form)).thenReturn(form);
			INGApplication application = mock(INGApplication.class);
			when(application.getFlattenedSolution()).thenReturn(fs);
			IWebFormController controller = mock(IWebFormController.class);
			when(controller.getForm()).thenReturn(form);
			IServoyDataConverterContext dataConverterContext = mock(IServoyDataConverterContext.class);
			when(dataConverterContext.getApplication()).thenReturn(application);
			when(dataConverterContext.getForm()).thenReturn(controller);
			context = new FormElementContext(formElement, dataConverterContext, null);
		}

		@Test
		void pixelTopInBodyIsRelativeToTheStartOfTheBody()
		{
			JSONObject json = write(new CSSPosition("100", "-1", "-1", "10", "80", "20"), context);
			assertAll(() -> assertEquals("50px", json.getString("top")), () -> assertEquals("20px", json.getString("height")));
		}

		@Test
		void pxSuffixedTopInBodyIsAdjustedToo()
		{
			assertEquals("50px", write(new CSSPosition("100px", "-1", "-1", "10", "80", "20"), context).getString("top"));
		}

		@Test
		void percentageTopInBodyBecomesACalc()
		{
			// 50% of 300 is 150, which is in the body
			assertEquals("calc(50% - 50px)", write(new CSSPosition("50%", "-1", "-1", "10", "80", "20"), context).getString("top"));
		}

		@Test
		void pixelBottomInHeaderIsRelativeToTheEndOfTheHeader()
		{
			// the header ends at 50, the form is 300 high: 250 px of the form are below the header
			JSONObject json = write(new CSSPosition("10", "-1", "260px", "10", "80", "20"), context);
			assertAll(() -> assertEquals("10px", json.getString("top"), "header starts at 0, top is unchanged"),
				() -> assertEquals("10px", json.getString("bottom")), () -> assertEquals("20px", json.getString("min-height")));
		}

		@Test
		void percentageBottomInHeaderBecomesACalc()
		{
			assertEquals("calc(90% - 250px)", write(new CSSPosition("10", "-1", "90%", "10", "80", "20"), context).getString("bottom"));
		}

		@Test
		void inDesignerNothingIsAdjusted()
		{
			when(formElement.isInDesigner()).thenReturn(Boolean.TRUE);
			assertEquals("100px", write(new CSSPosition("100", "-1", "-1", "10", "80", "20"), context).getString("top"));
		}

		@Test
		void formComponentFormIsNotAdjusted()
		{
			form.setFormComponent(Boolean.TRUE);
			assertEquals("100px", write(new CSSPosition("100", "-1", "-1", "10", "80", "20"), context).getString("top"));
		}

		@Test
		void positionBelowAllPartsIsNotAdjusted()
		{
			assertEquals("400px", write(new CSSPosition("400", "-1", "-1", "10", "80", "20"), context).getString("top"));
		}

		@Test
		void browserContextOfAWebFormComponentAdjustsToo()
		{
			WebFormComponent webComponent = mock(WebFormComponent.class);
			when(webComponent.getFormElement()).thenReturn(formElement);
			IServoyDataConverterContext dataConverterContext = context.getContext();
			when(webComponent.getDataConverterContext()).thenReturn(dataConverterContext);
			IBrowserConverterContext browserContext = mock(IBrowserConverterContext.class);
			when(browserContext.getWebObject()).thenReturn(webComponent);

			StringWriter sw = new StringWriter();
			JSONWriter writer = new JSONWriter(sw);
			TYPE.toJSON(writer, null, new CSSPosition("100", "-1", "-1", "10", "80", "20"), pd, browserContext);
			assertEquals("50px", new JSONObject(sw.toString()).getString("top"));
		}
	}

	@Nested
	class DesignAndFormElementValues
	{
		@Test
		void fromJSONReadsAllSides()
		{
			CSSPosition position = TYPE.fromJSON(new JSONObject().put("top", "1").put("right", "2").put("bottom", "3").put("left", "4").put("width", "5")
				.put("height", "6"), null, pd, null, null);
			assertEquals(new CSSPosition("1", "2", "3", "4", "5", "6"), position);
		}

		@Test
		void fromJSONOfOtherValueIsNull()
		{
			assertNull(TYPE.fromJSON("not json", null, pd, null, null));
		}

		@Test
		void designValueRoundTrips()
		{
			CSSPosition position = new CSSPosition("1", "2", "3", "4", "5", "6");
			Object design = TYPE.toDesignValue(position, pd);
			assertEquals(position, TYPE.fromDesignValue(design.toString(), pd, null));
			assertEquals(position, TYPE.fromDesignValue(design, pd, null));
		}

		@Test
		void toDesignValueOfOtherValueIsUnchanged()
		{
			assertEquals("x", TYPE.toDesignValue("x", pd));
		}

		@Test
		void fromDesignValueOfBrokenJsonIsNull()
		{
			assertNull(TYPE.fromDesignValue("{broken", pd, null));
		}

		@Test
		void formElementValueFromJsonOrPosition()
		{
			CSSPosition position = new CSSPosition("1", "2", "3", "4", "5", "6");
			assertAll(() -> assertSame(position, TYPE.toFormElementValue(position, pd, null, null, null)),
				() -> assertEquals(position, TYPE.toFormElementValue(TYPE.toDesignValue(position, pd), pd, null, null, null)),
				() -> assertNull(TYPE.toFormElementValue("wrong", pd, null, null, null)));
		}

		@Test
		void sabloValueIsARuntimeCopy()
		{
			CSSPosition position = new CSSPosition("1", "2", "3", "4", "5", "6");
			CSSPosition copy = TYPE.toSabloComponentValue(position, pd, null, null, null);
			assertAll(() -> assertEquals(position, copy), () -> assertNotSame(position, copy),
				() -> assertNull(TYPE.toSabloComponentValue(null, pd, null, null, null)));
		}

		@Test
		void typeClassAndDefault()
		{
			assertAll(() -> assertEquals(CSSPosition.class, TYPE.getTypeClass()), () -> assertNull(TYPE.defaultValue(pd)),
				() -> assertEquals("CSSPosition", TYPE.getName()), () -> assertTrue(TYPE.isValueAvailableInRhino(null, pd, null)));
		}
	}

	@Nested
	class RhinoWrapper
	{
		private BaseWebObject webObject;
		private CSSPosition position;
		private UpdateableCSSPosition rhino;

		@BeforeEach
		void createWrapper()
		{
			webObject = mock(BaseWebObject.class);
			IWebObjectContext webObjectContext = mock(IWebObjectContext.class);
			when(webObjectContext.getUnderlyingWebObject()).thenReturn(webObject);
			position = new CSSPosition("1", "2", "3", "4", "5", "6");
			rhino = assertInstanceOf(UpdateableCSSPosition.class, TYPE.toRhinoValue(position, pd, webObjectContext, null));
		}

		@Test
		void gettersReadThePosition()
		{
			assertAll(() -> assertEquals("1", rhino.getTop()), () -> assertEquals("2", rhino.getRight()), () -> assertEquals("3", rhino.getBottom()),
				() -> assertEquals("4", rhino.getLeft()), () -> assertEquals("5", rhino.getWidth()), () -> assertEquals("6", rhino.getHeight()));
		}

		@Test
		void settersChangeThePositionAndMarkTheComponentChanged()
		{
			rhino.setTop("10");
			rhino.setRight("20");
			rhino.setBottom("30");
			rhino.setLeft("40");
			rhino.setWidth("50");
			rhino.setHeight("60");
			assertEquals(new CSSPosition("10", "20", "30", "40", "50", "60"), position);
			verify(webObject, times(6)).setProperty("cssPosition", position);
			verify(webObject, times(6)).markPropertyAsChangedByRef("cssPosition");
		}

		@Test
		void chainedShortSettersChangeThePosition()
		{
			assertSame(rhino, rhino.l("11").t("12").r("13").b("14").w("15").h("16"));
			assertEquals(new CSSPosition("12", "13", "14", "11", "15", "16"), position);
			verify(webObject, times(6)).markPropertyAsChangedByRef("cssPosition");
		}

		@Test
		void toStringShowsTheValues()
		{
			assertEquals("{top: 1, right: 2, bottom: 3, left: 4, width: 5, height: 6}", rhino.toString());
		}

		@Test
		void toStringOfNullPositionIsEmptyObject()
		{
			assertEquals("{}", new UpdateableCSSPosition(null, null, pd).toString());
		}
	}
}
