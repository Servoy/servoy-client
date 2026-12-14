package com.servoy.j2db.server.ngclient.template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

@SuppressWarnings("nls")
class TextualStyleTest
{
	@Test
	void nullSelectorIsRejected()
	{
		assertThrows(NullPointerException.class, () -> new TextualStyle(null, new TextualCSS()));
	}

	@Test
	void setPropertyKeepsInsertionOrderAndOverrideMovesToEnd()
	{
		TextualStyle style = new TextualStyle();
		style.setProperty("a", "1");
		style.setProperty("b", "2");
		style.setProperty("a", "3");
		assertEquals("b: 2;a: 3;", style.getOnlyProperties());
	}

	@Test
	void setPropertyNullNameIsIgnored()
	{
		TextualStyle style = new TextualStyle();
		assertNull(style.setProperty(null, "x"));
		assertEquals("", style.getOnlyProperties());
	}

	@Test
	void setPropertyNullValueRemovesProperty()
	{
		TextualStyle style = new TextualStyle();
		style.setProperty("a", "1");
		style.setProperty("b", "2");
		assertEquals("1", style.setProperty("a", (String)null));
		assertNull(style.getProperty("a"));
		assertEquals("b: 2;", style.getOnlyProperties());
	}

	@Test
	void setPropertyWithoutOverrideKeepsExistingValue()
	{
		TextualStyle style = new TextualStyle();
		style.setProperty("a", "1");
		assertNull(style.setProperty("a", "2", false));
		assertEquals("1", style.getProperty("a"));
		style.setProperty("c", "5", false);
		assertEquals("5", style.getProperty("c"));
		assertEquals("a: 1;c: 5;", style.getOnlyProperties());
	}

	@Test
	void stackedValuesAreAllRenderedLastOneWins()
	{
		TextualStyle style = new TextualStyle();
		style.setProperty("display", new String[] { "-webkit-box", "flex" }, true);
		assertEquals("flex", style.getProperty("display"));
		assertEquals("display: -webkit-box;display: flex;", style.getValuesAsString(null));
	}

	@Test
	void removeDropsPropertyFromOrder()
	{
		TextualStyle style = new TextualStyle();
		style.setProperty("a", "1");
		style.remove("a");
		assertEquals("", style.getValuesAsString("sel"));
	}

	@Test
	void toStringWithSelectorFormatsBlock()
	{
		TextualCSS css = new TextualCSS();
		TextualStyle style = css.addStyle(".foo");
		style.setProperty("color", "red");
		assertEquals(".foo\n{\n\tcolor: red;\n}\n\n", style.toString());
	}

	@Test
	void toStringWithoutSelectorFormatsStyleAttribute()
	{
		TextualStyle style = new TextualStyle();
		style.setProperty("color", "red");
		style.setProperty("top", "1px");
		assertEquals("style='color: red;top: 1px;' ", style.toString());
	}

	@Test
	void toStringWithGivenSelectorOverridesOwnSelector()
	{
		TextualStyle style = new TextualStyle();
		style.setProperty("color", "red");
		assertEquals(".x\n{\n\tcolor: red;\n}\n\n", style.toString(".x"));
		assertEquals("\n{\n\tcolor: red;\n}\n\n", style.toString(""));
	}

	@Test
	void opacityAddsAlphaFilter()
	{
		TextualStyle style = new TextualStyle();
		style.setProperty("opacity", "0.5");
		String result = style.getValuesAsString(null);
		assertTrue(result.contains("filter: alpha(opacity=50);"), result);
		assertTrue(result.contains("opacity: 0.5;"), result);
	}

	@Test
	void borderRadiusGetsVendorPrefixesAndBackgroundClipWhenBackgroundColorSet()
	{
		TextualStyle style = new TextualStyle();
		style.setProperty("background-color", "#fff");
		style.setProperty("border-radius", "4px");
		String result = style.getValuesAsString(null);
		assertTrue(result.contains("-webkit-border-radius: 4px;"), result);
		assertTrue(result.contains("-moz-border-radius: 4px;"), result);
		assertTrue(result.contains("border-radius: 4px;"), result);
		assertTrue(result.contains("-moz-background-clip: padding;"), result);
		assertTrue(result.contains("-webkit-background-clip: padding-box;"), result);
		assertTrue(result.contains("background-clip: padding-box;"), result);
	}

	@Test
	void borderRadiusWithoutBackgroundColorHasNoBackgroundClip()
	{
		TextualStyle style = new TextualStyle();
		style.setProperty("border-radius", "4px");
		String result = style.getValuesAsString(null);
		assertTrue(result.contains("-webkit-border-radius: 4px;"), result);
		assertFalse(result.contains("background-clip"), result);
	}

	@Test
	void fontFamilyIsMadeValid()
	{
		TextualStyle style = new TextualStyle();
		style.setProperty("font-family", "Courier New");
		String result = style.getValuesAsString(null);
		assertTrue(result.startsWith("font-family: "), result);
		assertTrue(result.contains("Courier New"), result);
	}

	@Test
	void linearGradientWithoutRoundedBorderAddsFallbacksAndFilter()
	{
		TextualStyle style = new TextualStyle();
		style.setProperty("background-image", "linear-gradient(top, #ffffff, #000000)");
		String result = style.getValuesAsString(null);
		assertTrue(result.contains("background-image: -webkit-gradient(linear, center top, center bottom, from(#ffffff), to(#000000));"), result);
		assertTrue(result.contains("filter: progid:DXImageTransform.Microsoft.gradient(startColorStr=#ffffff, EndColorStr=#000000, GradientType=0);"), result);
		assertTrue(result.contains("background-image: -webkit-linear-gradient(top, #ffffff, #000000);"), result);
		assertTrue(result.contains("background-image: -moz-linear-gradient(top, #ffffff, #000000);"), result);
		assertTrue(result.contains("background-image: -ms-linear-gradient(top, #ffffff, #000000);"), result);
		assertTrue(result.contains("background-image: -o-linear-gradient(top, #ffffff, #000000);"), result);
		assertTrue(result.endsWith("background-image: linear-gradient(top, #ffffff, #000000);"), result);
	}

	@Test
	void linearGradientHorizontalUsesLeftRightAndGradientType1()
	{
		TextualStyle style = new TextualStyle();
		style.setProperty("background-image", "linear-gradient(left, #111111, #222222)");
		String result = style.getValuesAsString(null);
		assertTrue(result.contains("-webkit-gradient(linear, left top, right top, from(#111111), to(#222222))"), result);
		assertTrue(result.contains("GradientType=1"), result);
	}

	@Test
	void linearGradientWithRgbColorsKeepsWholeColor()
	{
		TextualStyle style = new TextualStyle();
		style.setProperty("background-image", "linear-gradient(top, rgb(1,2,3), rgb(4,5,6))");
		String result = style.getValuesAsString(null);
		assertTrue(result.contains("from(rgb(1,2,3)), to(rgb(4,5,6))"), result);
	}

	@Test
	void linearGradientWithRoundedBorderHasNoFilter()
	{
		TextualStyle style = new TextualStyle();
		style.setProperty("border-radius", "5px");
		style.setProperty("background-image", "linear-gradient(top, #ffffff, #000000)");
		String result = style.getValuesAsString(null);
		assertTrue(result.contains("-webkit-gradient("), result);
		assertFalse(result.contains("progid:DXImageTransform"), result);
	}

	@Test
	void linearGradientWithZeroRadiusStillGetsFilter()
	{
		TextualStyle style = new TextualStyle();
		style.setProperty("border-radius", "0px");
		style.setProperty("background-image", "linear-gradient(top, #ffffff, #000000)");
		assertTrue(style.getValuesAsString(null).contains("progid:DXImageTransform"));
	}

	@Test
	void linearGradientWithStackedRoundedBorderHasNoFilter()
	{
		TextualStyle style = new TextualStyle();
		style.setProperty("border-top-left-radius", new String[] { "0px", "3px" }, true);
		style.setProperty("background-image", "linear-gradient(top, #ffffff, #000000)");
		// the last value is 3px so the property value is rounded
		assertFalse(style.getValuesAsString(null).contains("progid:DXImageTransform"));
	}

	@Test
	void linearGradientWithOnlyOneColorSkipsWebkitGradientButKeepsPrefixes()
	{
		TextualStyle style = new TextualStyle();
		style.setProperty("background-image", "linear-gradient(#ffffff)");
		String result = style.getValuesAsString(null);
		assertFalse(result.contains("-webkit-gradient("), result);
		assertTrue(result.contains("background-image: -webkit-linear-gradient(#ffffff);"), result);
	}

	@Test
	void copyCopiesOnlyExistingProperty()
	{
		TextualStyle source = new TextualStyle();
		source.setProperty("color", "red");
		TextualStyle target = new TextualStyle();
		target.copy("color", source);
		target.copy("missing", source);
		assertEquals("color: red;", target.getOnlyProperties());
	}

	@Test
	void copyAllFromCopiesInOrder()
	{
		TextualStyle source = new TextualStyle();
		source.setProperty("b", "2");
		source.setProperty("a", "1");
		TextualStyle target = new TextualStyle();
		target.setProperty("z", "9");
		target.copyAllFrom(source);
		assertEquals("z: 9;b: 2;a: 1;", target.getOnlyProperties());
	}

	@Test
	void equalsComparesSelector()
	{
		TextualCSS css = new TextualCSS();
		TextualStyle style = css.addStyle(".foo");
		assertTrue(style.equals(".foo"));
		assertFalse(style.equals(".bar"));
		assertFalse(new TextualStyle().equals(".foo"));
	}

	@Test
	void textualCSSIsKeptOnStyle()
	{
		TextualCSS css = new TextualCSS();
		assertSame(css, css.addStyle(".foo").getTextualCSS());
		assertNull(new TextualStyle().getTextualCSS());
	}
}
