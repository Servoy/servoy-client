package com.servoy.j2db.server.ngclient.property.types;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Insets;
import java.awt.Point;
import java.io.StringWriter;
import java.util.function.BiConsumer;

import org.json.JSONObject;
import org.json.JSONWriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.NativeObject;
import org.mozilla.javascript.Scriptable;
import org.sablo.specification.PropertyDescription;
import org.sablo.specification.PropertyDescriptionBuilder;

import com.servoy.j2db.persistence.IContentSpecConstants;

/**
 * The design, template and rhino conversions of the NG variants of the simple awt value types: {@link NGDimensionPropertyType},
 * {@link NGPointPropertyType}, {@link NGInsetsPropertyType}, {@link NGColorPropertyType} and {@link NGFontPropertyType}.
 */
@SuppressWarnings("nls")
class NGAwtValuePropertyTypesTest
{
	private static String template(BiConsumer<JSONWriter, String> writeValue)
	{
		StringWriter sw = new StringWriter();
		JSONWriter writer = new JSONWriter(sw);
		writer.object();
		writeValue.accept(writer, "v");
		writer.endObject();
		return sw.toString();
	}

	@Nested
	class Rhino
	{
		private Context cx;
		private Scriptable scope;

		@BeforeEach
		void enterContext()
		{
			cx = Context.enter();
			scope = cx.initStandardObjects();
		}

		@AfterEach
		void exitContext()
		{
			Context.exit();
		}

		@Test
		void dimensionToRhinoAndBack()
		{
			NGDimensionPropertyType type = NGDimensionPropertyType.NG_INSTANCE;
			NativeObject rhino = assertInstanceOf(NativeObject.class, type.toRhinoValue(new Dimension(10, 20), null, null, scope));
			assertAll(() -> assertEquals(10, ((Number)rhino.get("width", rhino)).intValue()),
				() -> assertEquals(20, ((Number)rhino.get("height", rhino)).intValue()),
				() -> assertEquals(new Dimension(10, 20), type.toSabloComponentValue(rhino, null, null, null)),
				() -> assertNull(type.toRhinoValue(null, null, null, scope)));
		}

		@Test
		void pointToRhinoAndBack()
		{
			NGPointPropertyType type = NGPointPropertyType.NG_INSTANCE;
			NativeObject rhino = assertInstanceOf(NativeObject.class, type.toRhinoValue(new Point(3, 4), null, null, scope));
			assertAll(() -> assertEquals(3, ((Number)rhino.get("x", rhino)).intValue()), () -> assertEquals(4, ((Number)rhino.get("y", rhino)).intValue()),
				() -> assertEquals(new Point(3, 4), type.toSabloComponentValue(rhino, null, null, null)),
				() -> assertNull(type.toRhinoValue(null, null, null, scope)));
		}
	}

	@Nested
	class DimensionType
	{
		private final NGDimensionPropertyType type = NGDimensionPropertyType.NG_INSTANCE;
		private final PropertyDescription pd = new PropertyDescriptionBuilder().withName("size").withType(type).build();

		@Test
		void rhinoArrayOrDimensionIsAccepted()
		{
			Dimension d = new Dimension(1, 2);
			assertAll(() -> assertEquals(new Dimension(5, 6), type.toSabloComponentValue(new Object[] { "5", Integer.valueOf(6) }, null, pd, null)),
				() -> assertSame(d, type.toSabloComponentValue(d, null, pd, null)), () -> assertNull(type.toSabloComponentValue("x", null, pd, null)),
				() -> assertTrue(type.isValueAvailableInRhino(null, pd, null)));
		}

		@Test
		void designValueRoundTrips()
		{
			Object design = type.toDesignValue(new Dimension(7, 8), pd);
			assertAll(() -> assertEquals(new Dimension(7, 8), type.fromDesignValue(design, pd, null)),
				() -> assertEquals(new Dimension(7, 8), type.fromDesignValue(design.toString(), pd, null)),
				() -> assertEquals(new Dimension(7, 8), type.toFormElementValue((JSONObject)design, pd, null, null, null)),
				() -> assertEquals("x", type.toDesignValue("x", pd)), () -> assertNull(type.fromDesignValue("{broken", pd, null)));
		}

		@Test
		void templateValue()
		{
			assertAll(() -> assertEquals("{}", template((w, k) -> type.toTemplateJSONValue(w, k, null, pd, null))),
				() -> assertEquals(9, new JSONObject(template((w, k) -> type.toTemplateJSONValue(w, k, new Dimension(9, 10), pd, null))).getJSONObject("v")
					.getInt("width")));
		}
	}

	@Nested
	class PointType
	{
		private final NGPointPropertyType type = NGPointPropertyType.NG_INSTANCE;
		private final PropertyDescription pd = new PropertyDescriptionBuilder().withName("location").withType(type).build();

		@Test
		void rhinoArrayOrPointIsAccepted()
		{
			Point p = new Point(1, 2);
			assertAll(() -> assertEquals(new Point(5, 6), type.toSabloComponentValue(new Object[] { "5", Integer.valueOf(6) }, null, pd, null)),
				() -> assertSame(p, type.toSabloComponentValue(p, null, pd, null)), () -> assertNull(type.toSabloComponentValue("x", null, pd, null)),
				() -> assertTrue(type.isValueAvailableInRhino(null, pd, null)));
		}

		@Test
		void designValueRoundTrips()
		{
			Object design = type.toDesignValue(new Point(7, 8), pd);
			assertAll(() -> assertEquals(new Point(7, 8), type.fromDesignValue(design, pd, null)),
				() -> assertEquals(new Point(7, 8), type.fromDesignValue(design.toString(), pd, null)),
				() -> assertEquals(new Point(7, 8), type.toFormElementValue((JSONObject)design, pd, null, null, null)),
				() -> assertEquals("x", type.toDesignValue("x", pd)), () -> assertNull(type.fromDesignValue("{broken", pd, null)));
		}

		@Test
		void templateValue()
		{
			assertAll(() -> assertEquals("{}", template((w, k) -> type.toTemplateJSONValue(w, k, null, pd, null))),
				() -> assertEquals(9,
					new JSONObject(template((w, k) -> type.toTemplateJSONValue(w, k, new Point(9, 10), pd, null))).getJSONObject("v").getInt("x")));
		}
	}

	@Nested
	class InsetsType
	{
		private final NGInsetsPropertyType type = NGInsetsPropertyType.NG_INSTANCE;
		private final PropertyDescription pd = new PropertyDescriptionBuilder().withName("margin").withType(type).build();

		@Test
		void designValueRoundTrips()
		{
			Insets insets = new Insets(1, 2, 3, 4);
			Object design = type.toDesignValue(insets, pd);
			assertAll(() -> assertEquals("1px", ((JSONObject)design).getString("paddingTop")),
				() -> assertEquals(insets, type.fromDesignValue(design, pd, null)),
				() -> assertEquals(insets, type.fromDesignValue(design.toString(), pd, null)),
				() -> assertEquals(insets, type.toFormElementValue(design, pd, null, null, null)), () -> assertEquals("x", type.toDesignValue("x", pd)),
				() -> assertNull(type.fromDesignValue("{broken", pd, null)));
		}

		@Test
		void templateValue()
		{
			assertAll(() -> assertEquals("{}", template((w, k) -> type.toTemplateJSONValue(w, k, null, pd, null))),
				() -> assertEquals("4px", new JSONObject(template((w, k) -> type.toTemplateJSONValue(w, k, new Insets(1, 2, 3, 4), pd, null)))
					.getJSONObject("v").getString("paddingRight")));
		}
	}

	@Nested
	class ColorType
	{
		private final NGColorPropertyType type = NGColorPropertyType.NG_INSTANCE;
		private final PropertyDescription pd = new PropertyDescriptionBuilder().withName("background").withType(type).build();

		@Test
		void rhinoValueIsTheColorString()
		{
			assertAll(() -> assertEquals("#ff0000", type.toRhinoValue(Color.red, pd, null, null)),
				() -> assertEquals(Color.green, type.toSabloComponentValue("#00ff00", null, pd, null)),
				() -> assertSame(Color.blue, type.toSabloComponentValue(Color.blue, null, pd, null)),
				() -> assertNull(type.toSabloComponentValue(Integer.valueOf(1), null, pd, null)),
				() -> assertTrue(type.isValueAvailableInRhino(null, pd, null)));
		}

		@Test
		void designValueRoundTrips()
		{
			assertAll(() -> assertEquals("#0000ff", type.toDesignValue(Color.blue, pd)),
				() -> assertEquals(Color.blue, type.fromDesignValue("#0000ff", pd, null)),
				() -> assertEquals(Color.blue, type.toFormElementValue("#00f", pd, null, null, null)), () -> assertEquals("x", type.toDesignValue("x", pd)),
				() -> assertNull(type.fromDesignValue(Integer.valueOf(1), pd, null), "a value that is not a string cannot be parsed"));
		}

		@Test
		void templateValue()
		{
			assertAll(() -> assertEquals("{}", template((w, k) -> type.toTemplateJSONValue(w, k, null, pd, null))),
				() -> assertEquals("{\"v\":\"#ff0000\"}", template((w, k) -> type.toTemplateJSONValue(w, k, Color.red, pd, null))));
		}
	}

	@Nested
	class FontType
	{
		private final NGFontPropertyType type = NGFontPropertyType.NG_INSTANCE;
		private final PropertyDescription pd = new PropertyDescriptionBuilder().withName("font").withType(type).build();

		@Test
		void rhinoValueIsTheFontString()
		{
			Font font = new Font("Dialog", Font.BOLD, 14);
			assertAll(() -> assertEquals("Dialog,1,14", type.toRhinoValue(font, pd, null, null)),
				() -> assertEquals(14, ((Font)type.toSabloComponentValue("Dialog,1,14", null, pd, null)).getSize()),
				() -> assertSame(font, type.toSabloComponentValue(font, null, pd, null)),
				() -> assertNull(type.toSabloComponentValue(Integer.valueOf(1), null, pd, null)),
				() -> assertTrue(type.isValueAvailableInRhino(null, pd, null)));
		}

		@Test
		void rhinoStringToDesignJsonAndBack()
		{
			JSONObject design = assertInstanceOf(JSONObject.class, type.fromRhinoToDesignValue("Dialog,1,14", pd, null, null));
			assertAll(() -> assertEquals("14px", design.getString("fontSize")), () -> assertEquals("bold", design.getString("fontWeight")),
				// the family name the jvm resolves for a logical font differs per platform, so only style and size are checked
				() -> assertTrue(((String)type.fromDesignToRhinoValue(design, pd, null, null)).endsWith(",1,14")));
		}

		@Test
		void designValues()
		{
			Font font = new Font("Dialog", Font.ITALIC, 12);
			Object design = type.toDesignValue(font, pd);
			PropertyDescription fontTypePd = new PropertyDescriptionBuilder().withName(IContentSpecConstants.PROPERTY_FONTTYPE).withType(type).build();
			assertAll(() -> assertEquals("Dialog,2,12", design), () -> assertEquals(12, ((Font)type.fromDesignValue(design, pd, null)).getSize()),
				() -> assertEquals(16, ((Font)type.fromDesignValue("{\"fontSize\":\"16px\",\"fontFamily\":\"Dialog\"}", pd, null)).getSize()),
				() -> assertEquals("Dialog,2,12", type.fromDesignValue("Dialog,2,12", fontTypePd, null), "the fontType property is kept as string"),
				() -> assertNull(type.fromDesignValue("{broken", pd, null)), () -> assertEquals("x", type.toDesignValue("x", pd)),
				() -> assertEquals(12, type.toFormElementValue("Dialog,2,12", pd, null, null, null).getSize()),
				() -> assertEquals(16, type.toFormElementValue(new JSONObject("{\"fontSize\":\"16px\"}"), pd, null, null, null).getSize()));
		}

		@Test
		void templateValue()
		{
			assertAll(() -> assertEquals("{}", template((w, k) -> type.toTemplateJSONValue(w, k, null, pd, null))),
				() -> assertEquals("14px", new JSONObject(template((w, k) -> type.toTemplateJSONValue(w, k, new Font("Dialog", Font.BOLD, 14), pd, null)))
					.getJSONObject("v").getString("fontSize")));
		}
	}
}
