package com.servoy.j2db.server.ngclient.template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Point;
import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.persistence.IAnchorConstants;
import com.servoy.j2db.persistence.ISupportAnchors;
import com.servoy.j2db.persistence.ISupportBounds;

@SuppressWarnings("nls")
class DefaultCSSBoundsHandlerTest
{
	private static final DefaultCSSBoundsHandler HANDLER = DefaultCSSBoundsHandler.INSTANCE;

	private interface AnchoredBounds extends ISupportBounds, ISupportAnchors
	{
	}

	private static ISupportBounds bounds(Point location, Dimension size)
	{
		return (ISupportBounds)Proxy.newProxyInstance(DefaultCSSBoundsHandlerTest.class.getClassLoader(), new Class[] { ISupportBounds.class },
			(proxy, method, args) -> {
				if ("getLocation".equals(method.getName())) return location;
				if ("getSize".equals(method.getName())) return size;
				throw new UnsupportedOperationException(method.getName());
			});
	}

	private static ISupportBounds anchoredBounds(Point location, Dimension size, int anchors)
	{
		return (ISupportBounds)Proxy.newProxyInstance(DefaultCSSBoundsHandlerTest.class.getClassLoader(), new Class[] { AnchoredBounds.class },
			(proxy, method, args) -> {
				if ("getLocation".equals(method.getName())) return location;
				if ("getSize".equals(method.getName())) return size;
				if ("getAnchors".equals(method.getName())) return anchors;
				throw new UnsupportedOperationException(method.getName());
			});
	}

	@Test
	void applyBoundsWithoutAnchoringSetsPositionAbsolute()
	{
		TextualStyle style = new TextualStyle();
		HANDLER.applyBounds(bounds(new Point(10, 20), new Dimension(100, 50)), style, null, 0, 0, 0, false, null);
		assertEquals("20px", style.getProperty("top"));
		assertEquals("10px", style.getProperty("left"));
		assertEquals("100px", style.getProperty("width"));
		assertEquals("50px", style.getProperty("height"));
		assertEquals("absolute", style.getProperty("position"));
	}

	@Test
	void applyBoundsSubtractsInsetsFromSizeAndAppliesLocationModifier()
	{
		TextualStyle style = new TextualStyle();
		HANDLER.applyBounds(bounds(new Point(10, 20), new Dimension(100, 50)), style, new Insets(1, 2, 3, 4), 0, 0, 0, false, new Point(5, -30));
		assertEquals("0px", style.getProperty("top"), "negative location is clamped to 0");
		assertEquals("15px", style.getProperty("left"));
		assertEquals("94px", style.getProperty("width"));
		assertEquals("46px", style.getProperty("height"));
	}

	@Test
	void createBoundsSkipsMinusOneValuesAndNoPositionWhenTopAndLeftUnset()
	{
		TextualStyle style = new TextualStyle();
		HANDLER.createBounds(style, -1, -1, -1, 7, 0, 0, 0, 0, 0, 0, false);
		assertNull(style.getProperty("top"));
		assertNull(style.getProperty("left"));
		assertNull(style.getProperty("width"));
		assertEquals("7px", style.getProperty("height"));
		assertNull(style.getProperty("position"));
	}

	@Test
	void anchoringWithoutFlagsDefaultsToTopLeft()
	{
		TextualStyle style = new TextualStyle();
		HANDLER.applyBounds(anchoredBounds(new Point(10, 20), new Dimension(100, 50), 0), style, null, 0, 400, 600, true, null);
		assertEquals("20px", style.getProperty("top"));
		assertEquals("10px", style.getProperty("left"));
		assertEquals("100px", style.getProperty("width"));
		assertEquals("50px", style.getProperty("height"));
		assertNull(style.getProperty("bottom"));
		assertNull(style.getProperty("right"));
		assertEquals("absolute", style.getProperty("position"));
	}

	@Test
	void anchoringAllSidesRemovesWidthAndHeightAndSetsEdges()
	{
		TextualStyle style = new TextualStyle();
		int all = IAnchorConstants.NORTH | IAnchorConstants.SOUTH | IAnchorConstants.EAST | IAnchorConstants.WEST;
		HANDLER.applyBounds(anchoredBounds(new Point(10, 20), new Dimension(100, 50), all), style, null, 0, 400, 600, true, null);
		assertEquals("20px", style.getProperty("top"));
		assertEquals("330px", style.getProperty("bottom"), "400 - 0 - 20 - 50");
		assertEquals("10px", style.getProperty("left"));
		assertEquals("490px", style.getProperty("right"), "600 - 10 - 100");
		assertNull(style.getProperty("width"));
		assertNull(style.getProperty("height"));
	}

	@Test
	void anchoringBottomRightDropsTopLeft()
	{
		TextualStyle style = new TextualStyle();
		int flags = IAnchorConstants.SOUTH | IAnchorConstants.EAST;
		HANDLER.applyBounds(anchoredBounds(new Point(10, 20), new Dimension(100, 50), flags), style, null, 0, 400, 600, true, null);
		assertNull(style.getProperty("top"));
		assertNull(style.getProperty("left"));
		assertEquals("330px", style.getProperty("bottom"));
		assertEquals("490px", style.getProperty("right"));
		assertEquals("100px", style.getProperty("width"));
		assertEquals("50px", style.getProperty("height"));
	}

	@Test
	void partStartIsSubtractedFromBottom()
	{
		TextualStyle style = new TextualStyle();
		HANDLER.createBounds(style, 20, 10, 100, 50, 100, 50, IAnchorConstants.SOUTH, 100, 400, 600, true);
		assertEquals("230px", style.getProperty("bottom"), "400 - 100 - 20 - 50");
	}
}
