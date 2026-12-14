package com.servoy.j2db.server.ngclient.property.types;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Font;
import java.awt.Insets;
import java.io.StringWriter;

import javax.swing.BorderFactory;
import javax.swing.border.BevelBorder;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import javax.swing.border.EtchedBorder;
import javax.swing.border.LineBorder;
import javax.swing.border.MatteBorder;
import javax.swing.border.TitledBorder;

import org.json.JSONObject;
import org.json.JSONWriter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.sablo.specification.PropertyDescription;
import org.sablo.specification.PropertyDescriptionBuilder;

import com.servoy.j2db.persistence.IContentSpecConstants;
import com.servoy.j2db.util.ComponentFactoryHelper;
import com.servoy.j2db.util.gui.RoundedBorder;
import com.servoy.j2db.util.gui.SpecialMatteBorder;

/**
 * Conversions of {@link BorderPropertyType}: swing border to browser JSON, browser/design JSON back to a swing border, and the
 * border string form used by rhino and the design value.
 */
@SuppressWarnings("nls")
class BorderPropertyTypeTest
{
	private static final BorderPropertyType TYPE = BorderPropertyType.INSTANCE;
	private final PropertyDescription pd = new PropertyDescriptionBuilder().withName("border").withType(TYPE).build();

	@BeforeEach
	void registerTypes()
	{
		Types.getTypesInstance().registerTypes();
	}

	private static JSONObject toJSON(Border border)
	{
		StringWriter sw = new StringWriter();
		JSONWriter writer = new JSONWriter(sw);
		writer.object();
		TYPE.toJSON(writer, "b", border, null, null);
		writer.endObject();
		return new JSONObject(sw.toString()).getJSONObject("b");
	}

	private Border roundTrip(Border border)
	{
		return TYPE.fromJSON(toJSON(border), null, pd, null, null);
	}

	@Nested
	class ToJSON
	{
		@Test
		void lineBorderIsWrittenAsSolidWithColorAndWidth()
		{
			JSONObject json = toJSON(BorderFactory.createLineBorder(Color.red, 3));
			JSONObject style = json.getJSONObject("borderStyle");
			assertAll(() -> assertEquals(ComponentFactoryHelper.LINE_BORDER, json.getString("type")),
				() -> assertEquals("#ff0000", style.getString("borderColor")),
				() -> assertEquals("3px", style.getString("borderWidth")),
				() -> assertEquals("solid", style.getString("borderStyle")));
		}

		@Test
		void emptyBorderIsWrittenTransparentWithCssOrderedWidths()
		{
			// css order is top right bottom left
			JSONObject json = toJSON(BorderFactory.createEmptyBorder(1, 2, 3, 4));
			JSONObject style = json.getJSONObject("borderStyle");
			assertAll(() -> assertEquals(ComponentFactoryHelper.EMPTY_BORDER, json.getString("type")),
				() -> assertEquals("rgba(0,0,0,0)", style.getString("borderColor")),
				() -> assertEquals("1px 4px 3px 2px ", style.getString("borderWidth")));
		}

		@Test
		void matteBorderIsWrittenWithCssOrderedWidthsAndColor()
		{
			JSONObject json = toJSON(BorderFactory.createMatteBorder(1, 2, 3, 4, Color.red));
			JSONObject style = json.getJSONObject("borderStyle");
			assertAll(() -> assertEquals(ComponentFactoryHelper.MATTE_BORDER, json.getString("type")),
				() -> assertEquals("#ff0000", style.getString("borderColor")),
				() -> assertEquals("1px 4px 3px 2px ", style.getString("borderWidth")),
				() -> assertEquals("solid", style.getString("borderStyle")));
		}

		@Test
		void raisedEtchedBorderIsRidgeWithHighlightFirst()
		{
			JSONObject style = toJSON(BorderFactory.createEtchedBorder(EtchedBorder.RAISED, Color.red, Color.blue)).getJSONObject("borderStyle");
			assertAll(() -> assertEquals("ridge", style.getString("borderStyle")),
				() -> assertEquals("#ff0000 #0000ff #0000ff #ff0000", style.getString("borderColor")),
				() -> assertEquals("2px", style.getString("borderWidth")));
		}

		@Test
		void loweredEtchedBorderIsGrooveWithShadowFirst()
		{
			JSONObject style = toJSON(BorderFactory.createEtchedBorder(EtchedBorder.LOWERED, Color.red, Color.blue)).getJSONObject("borderStyle");
			assertAll(() -> assertEquals("groove", style.getString("borderStyle")),
				() -> assertEquals("#0000ff #ff0000 #ff0000 #0000ff", style.getString("borderColor")));
		}

		@Test
		void raisedBevelBorderIsOutsetWithColorsInSwingOrder()
		{
			JSONObject style = toJSON(BorderFactory.createBevelBorder(BevelBorder.RAISED, Color.red, Color.green, Color.blue, Color.yellow))
				.getJSONObject("borderStyle");
			// highlightOuter shadowOuter shadowInner highlightInner
			assertAll(() -> assertEquals("outset", style.getString("borderStyle")),
				() -> assertEquals("#ff0000 #0000ff #ffff00 #00ff00", style.getString("borderColor")),
				() -> assertEquals("2px", style.getString("borderWidth")));
		}

		@Test
		void loweredBevelBorderIsInsetWithHighlightAndShadowSwapped()
		{
			JSONObject style = toJSON(BorderFactory.createBevelBorder(BevelBorder.LOWERED, Color.red, Color.green, Color.blue, Color.yellow))
				.getJSONObject("borderStyle");
			assertAll(() -> assertEquals("inset", style.getString("borderStyle")),
				() -> assertEquals("#0000ff #ff0000 #00ff00 #ffff00", style.getString("borderColor")));
		}

		@Test
		void titledBorderWritesTitleFontColorAndPlacement()
		{
			JSONObject json = toJSON(
				BorderFactory.createTitledBorder(null, "Title", TitledBorder.CENTER, TitledBorder.BOTTOM, new Font("Arial", Font.BOLD, 14), Color.red));
			assertAll(() -> assertEquals(ComponentFactoryHelper.TITLED_BORDER, json.getString("type")),
				() -> assertEquals("Title", json.getString("title")),
				() -> assertEquals("center", json.getString("titleJustification")),
				() -> assertEquals("Bottom", json.getString("titlePosition")),
				() -> assertEquals("#ff0000", json.getString("color")),
				() -> assertEquals("bold", json.getJSONObject("font").getString("fontWeight")),
				() -> assertEquals("14px", json.getJSONObject("font").getString("fontSize")));
		}

		@ParameterizedTest
		@CsvSource({ "1, left", "2, center", "3, right", "4, leading", "5, trailing", "0, left" })
		void titledBorderJustificationNames(int justification, String expected)
		{
			JSONObject json = toJSON(BorderFactory.createTitledBorder(null, "T", justification, TitledBorder.TOP));
			assertEquals(expected, json.getString("titleJustification"));
		}

		@ParameterizedTest
		@CsvSource({ "1, Above top", "2, Top", "3, Below top", "4, Above bottom", "5, Bottom", "6, Below bottom", "0, Top" })
		void titledBorderPositionNames(int position, String expected)
		{
			JSONObject json = toJSON(BorderFactory.createTitledBorder(null, "T", TitledBorder.LEFT, position));
			assertEquals(expected, json.getString("titlePosition"));
		}

		@Test
		void specialMatteBorderWritesWidthsColorsAndRadius()
		{
			SpecialMatteBorder border = new SpecialMatteBorder(1, 2, 3, 4, Color.red, Color.green, Color.blue, Color.black);
			border.setRoundingRadius(5f);
			JSONObject json = toJSON(border);
			JSONObject style = json.getJSONObject("borderStyle");
			assertAll(() -> assertEquals(ComponentFactoryHelper.SPECIAL_MATTE_BORDER, json.getString("type")),
				() -> assertEquals("1.0px", style.getString("borderTopWidth")),
				() -> assertEquals("2.0px", style.getString("borderLeftWidth")),
				() -> assertEquals("3.0px", style.getString("borderBottomWidth")),
				() -> assertEquals("4.0px", style.getString("borderRightWidth")),
				() -> assertEquals("#ff0000", style.getString("borderTopColor")),
				() -> assertEquals("#00ff00", style.getString("borderLeftColor")),
				() -> assertEquals("#0000ff", style.getString("borderBottomColor")),
				() -> assertEquals("#000000", style.getString("borderRightColor")),
				() -> assertEquals("5.0px", style.getString("borderRadius")),
				() -> assertEquals("solid", style.getString("borderStyle")));
		}

		@Test
		void specialMatteBorderWithDashPatternIsDashed()
		{
			SpecialMatteBorder border = new SpecialMatteBorder(1, 1, 1, 1, Color.red, Color.red, Color.red, Color.red);
			border.setDashPattern(new float[] { 3, 3 });
			assertEquals("dashed", toJSON(border).getJSONObject("borderStyle").getString("borderStyle"));
		}

		@Test
		void roundedBorderWritesHorizontalThenVerticalRadiiAsCss()
		{
			// RoundedBorder keeps the 4 horizontal radii (top-left, top-right, bottom-right, bottom-left) followed by the 4 vertical
			// ones (getArcWidth() is radius[0], getArcHeight() is radius[4]); css border-radius is "h1 h2 h3 h4 / v1 v2 v3 v4"
			RoundedBorder border = new RoundedBorder(1, 2, 3, 4, Color.red, Color.green, Color.blue, Color.black);
			border.setRoundingRadius("1;2;3;4;5;6;7;8");
			border.setBorderStyles("dashed;solid;dotted;solid");
			JSONObject json = toJSON(border);
			JSONObject style = json.getJSONObject("borderStyle");
			assertAll(() -> assertEquals(ComponentFactoryHelper.ROUNDED_BORDER, json.getString("type")),
				() -> assertEquals("1.0px 2.0px 3.0px 4.0px /5.0px 6.0px 7.0px 8.0px", style.getString("borderRadius")),
				() -> assertEquals("dashed solid dotted solid", style.getString("borderStyle")));
		}

		@Test
		void unknownBorderWritesEmptyObject()
		{
			JSONObject json = toJSON(BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(), BorderFactory.createEmptyBorder()));
			assertEquals(0, json.length(), json.toString());
		}

		@Test
		void templateValueOfNullBorderWritesNothing()
		{
			StringWriter sw = new StringWriter();
			JSONWriter writer = new JSONWriter(sw);
			writer.object();
			TYPE.toTemplateJSONValue(writer, "b", null, pd, null);
			writer.endObject();
			assertEquals("{}", sw.toString());
		}

		@Test
		void templateValueOfBorderIsTheBrowserJson()
		{
			StringWriter sw = new StringWriter();
			JSONWriter writer = new JSONWriter(sw);
			writer.object();
			TYPE.toTemplateJSONValue(writer, "b", BorderFactory.createLineBorder(Color.red, 3), pd, null);
			writer.endObject();
			assertEquals(ComponentFactoryHelper.LINE_BORDER, new JSONObject(sw.toString()).getJSONObject("b").getString("type"));
		}
	}

	@Nested
	class FromJSON
	{
		@Test
		void nullIsNull()
		{
			assertNull(TYPE.fromJSON(null, null, pd, null, null));
		}

		@Test
		void unknownTypeIsNull()
		{
			assertNull(TYPE.fromJSON(new JSONObject("{\"type\":\"NoSuchBorder\",\"borderStyle\":{}}"), null, pd, null, null));
		}

		@Test
		void lineBorderRoundTrips()
		{
			LineBorder border = assertInstanceOf(LineBorder.class, roundTrip(BorderFactory.createLineBorder(Color.red, 3)));
			assertAll(() -> assertEquals(Color.red, border.getLineColor()), () -> assertEquals(3, border.getThickness()));
		}

		@Test
		void emptyBorderRoundTrips()
		{
			EmptyBorder border = assertInstanceOf(EmptyBorder.class, roundTrip(BorderFactory.createEmptyBorder(1, 2, 3, 4)));
			assertEquals(new Insets(1, 2, 3, 4), border.getBorderInsets());
		}

		@Test
		void matteBorderRoundTrips()
		{
			MatteBorder border = assertInstanceOf(MatteBorder.class, roundTrip(BorderFactory.createMatteBorder(1, 2, 3, 4, Color.red)));
			assertAll(() -> assertEquals(new Insets(1, 2, 3, 4), border.getBorderInsets()), () -> assertEquals(Color.red, border.getMatteColor()));
		}

		@Test
		void raisedEtchedBorderRoundTrips()
		{
			EtchedBorder border = assertInstanceOf(EtchedBorder.class,
				roundTrip(BorderFactory.createEtchedBorder(EtchedBorder.RAISED, Color.red, Color.blue)));
			assertAll(() -> assertEquals(EtchedBorder.RAISED, border.getEtchType()), () -> assertEquals(Color.red, border.getHighlightColor()),
				() -> assertEquals(Color.blue, border.getShadowColor()));
		}

		@Test
		void grooveEtchedBorderIsLowered()
		{
			Border border = TYPE.fromJSON(
				new JSONObject("{\"type\":\"EtchedBorder\",\"borderStyle\":{\"borderStyle\":\"groove\",\"borderColor\":\"#ff0000 #0000ff\"}}"),
				null, pd, null, null);
			assertEquals(EtchedBorder.LOWERED, assertInstanceOf(EtchedBorder.class, border).getEtchType());
		}

		@Test
		void raisedBevelBorderRoundTrips()
		{
			BevelBorder border = assertInstanceOf(BevelBorder.class,
				roundTrip(BorderFactory.createBevelBorder(BevelBorder.RAISED, Color.red, Color.green, Color.blue, Color.yellow)));
			assertAll(() -> assertEquals(BevelBorder.RAISED, border.getBevelType()), () -> assertEquals(Color.red, border.getHighlightOuterColor()),
				() -> assertEquals(Color.green, border.getHighlightInnerColor()), () -> assertEquals(Color.blue, border.getShadowOuterColor()),
				() -> assertEquals(Color.yellow, border.getShadowInnerColor()));
		}

		@Test
		void insetBevelBorderIsLowered()
		{
			Border border = TYPE.fromJSON(new JSONObject("{\"type\":\"BevelBorder\",\"borderStyle\":{\"borderStyle\":\"inset\",\"borderColor\":\"\"}}"), null,
				pd, null, null);
			assertEquals(BevelBorder.LOWERED, assertInstanceOf(BevelBorder.class, border).getBevelType());
		}

		@Test
		void titledBorderRoundTrips()
		{
			TitledBorder border = assertInstanceOf(TitledBorder.class, roundTrip(
				BorderFactory.createTitledBorder(null, "Title", TitledBorder.TRAILING, TitledBorder.BELOW_TOP, new Font("Arial", Font.BOLD, 14), Color.red)));
			assertAll(() -> assertEquals("Title", border.getTitle()), () -> assertEquals(TitledBorder.TRAILING, border.getTitleJustification()),
				() -> assertEquals(TitledBorder.BELOW_TOP, border.getTitlePosition()), () -> assertEquals(Color.red, border.getTitleColor()),
				() -> assertEquals(14, border.getTitleFont().getSize()), () -> assertTrue(border.getTitleFont().isBold()));
		}

		@ParameterizedTest
		@CsvSource({ "left, 1", "right, 3", "center, 2", "leading, 4", "trailing, 5", "other, 0" })
		void titledBorderJustificationIsParsed(String name, int expected)
		{
			Border border = TYPE.fromJSON(new JSONObject().put("type", "TitledBorder").put("title", "T").put("titleJustification", name), null, pd, null,
				null);
			assertEquals(expected, assertInstanceOf(TitledBorder.class, border).getTitleJustification());
		}

		@ParameterizedTest
		@CsvSource({ "Above top, 1", "Top, 2", "Below top, 3", "Above bottom, 4", "Bottom, 5", "Below bottom, 6", "other, 0" })
		void titledBorderPositionIsParsed(String name, int expected)
		{
			Border border = TYPE.fromJSON(new JSONObject().put("type", "TitledBorder").put("title", "T").put("titlePosition", name), null, pd, null, null);
			assertEquals(expected, assertInstanceOf(TitledBorder.class, border).getTitlePosition());
		}

		@Test
		void specialMatteBorderRoundTrips()
		{
			SpecialMatteBorder border = assertInstanceOf(SpecialMatteBorder.class,
				roundTrip(new SpecialMatteBorder(1, 2, 3, 4, Color.red, Color.green, Color.blue, Color.black)));
			assertAll(() -> assertEquals(SpecialMatteBorder.class, border.getClass()), () -> assertEquals(1f, border.getTop()),
				() -> assertEquals(2f, border.getLeft()), () -> assertEquals(3f, border.getBottom()), () -> assertEquals(4f, border.getRight()),
				() -> assertEquals(Color.red, border.getTopColor()), () -> assertEquals(Color.green, border.getLeftColor()),
				() -> assertEquals(Color.blue, border.getBottomColor()), () -> assertEquals(Color.black, border.getRightColor()));
		}

		@Test
		void roundedBorderRoundTripsRadiiAndStyles()
		{
			RoundedBorder original = new RoundedBorder(1, 2, 3, 4, Color.red, Color.green, Color.blue, Color.black);
			original.setRoundingRadius("1;2;3;4;5;6;7;8");
			original.setBorderStyles("dashed;solid;dotted;solid");

			RoundedBorder border = assertInstanceOf(RoundedBorder.class, roundTrip(original));

			assertAll(() -> assertEquals(original, border, "the browser json must convert back to the same rounded border"),
				() -> assertEquals("1.0;2.0;3.0;4.0;5.0;6.0;7.0;8.0", border.getRoundingRadiusString()),
				() -> assertEquals("dashed;solid;dotted;solid", border.getBorderStylesString()));
		}
	}

	@Nested
	class StringAndDesignConversions
	{
		@Test
		void formElementValueFromBorderString()
		{
			Border border = TYPE.toFormElementValue("LineBorder,2,#00ff00", pd, null, null, null);
			LineBorder line = assertInstanceOf(LineBorder.class, border);
			assertAll(() -> assertEquals(2, line.getThickness()), () -> assertEquals(Color.green, line.getLineColor()));
		}

		@Test
		void formElementValueFromJson()
		{
			Border border = TYPE.toFormElementValue(toJSON(BorderFactory.createLineBorder(Color.red, 3)), pd, null, null, null);
			assertEquals(3, assertInstanceOf(LineBorder.class, border).getThickness());
		}

		@Test
		void sabloValueFromRhinoString()
		{
			assertInstanceOf(EmptyBorder.class, TYPE.toSabloComponentValue("EmptyBorder,1,2,3,4", null, pd, null));
		}

		@Test
		void sabloValueFromRhinoBorderIsKept()
		{
			Border border = BorderFactory.createLineBorder(Color.red);
			assertSame(border, TYPE.toSabloComponentValue(border, null, pd, null));
		}

		@Test
		void sabloValueFromOtherRhinoValueIsNull()
		{
			assertNull(TYPE.toSabloComponentValue(Integer.valueOf(1), null, pd, null));
		}

		@Test
		void rhinoValueIsTheBorderString()
		{
			assertAll(() -> assertEquals("LineBorder,3,#ff0000", TYPE.toRhinoValue(BorderFactory.createLineBorder(Color.red, 3), pd, null, null)),
				() -> assertNull(TYPE.toRhinoValue(null, pd, null, null)), () -> assertTrue(TYPE.isValueAvailableInRhino(null, pd, null)));
		}

		@Test
		void rhinoStringToDesignValueIsTheBrowserJson()
		{
			Object design = TYPE.fromRhinoToDesignValue("LineBorder,3,#ff0000", pd, null, null);
			JSONObject json = assertInstanceOf(JSONObject.class, design);
			assertAll(() -> assertEquals(ComponentFactoryHelper.LINE_BORDER, json.getString("type")),
				() -> assertEquals("3px", json.getJSONObject("borderStyle").getString("borderWidth")));
		}

		@Test
		void designJsonToRhinoValueIsTheBorderString()
		{
			Object design = TYPE.fromRhinoToDesignValue("MatteBorder,1,2,3,4,#ff0000", pd, null, null);
			assertEquals("MatteBorder,1,2,3,4,#ff0000", TYPE.fromDesignToRhinoValue(design, pd, null, null));
		}

		@Test
		void designValueFromBorderString()
		{
			assertInstanceOf(LineBorder.class, TYPE.fromDesignValue("LineBorder,1,#000000", pd, null));
		}

		@Test
		void designValueFromJsonString()
		{
			Object value = TYPE.fromDesignValue(toJSON(BorderFactory.createLineBorder(Color.red, 3)).toString(), pd, null);
			assertEquals(3, assertInstanceOf(LineBorder.class, value).getThickness());
		}

		@Test
		void designValueFromBrokenJsonIsNull()
		{
			assertNull(TYPE.fromDesignValue("{broken", pd, null));
		}

		@Test
		void designValueOfTheBorderTypePropertyIsNotConverted()
		{
			PropertyDescription borderTypePd = new PropertyDescriptionBuilder().withName(IContentSpecConstants.PROPERTY_BORDERTYPE).withType(TYPE).build();
			assertEquals("LineBorder,1,#000000", TYPE.fromDesignValue("LineBorder,1,#000000", borderTypePd, null));
		}

		@Test
		void toDesignValueOfBorderIsTheBorderString()
		{
			assertAll(() -> assertEquals("LineBorder,3,#ff0000", TYPE.toDesignValue(BorderFactory.createLineBorder(Color.red, 3), pd)),
				() -> assertEquals("other", TYPE.toDesignValue("other", pd)));
		}

		@Test
		void parseConfigReturnsNoConfig()
		{
			assertNull(TYPE.parseConfig(new JSONObject()));
		}
	}
}
