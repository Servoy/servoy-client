package com.servoy.j2db.server.ngclient.template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.util.Pair;

@SuppressWarnings("nls")
class TextualCSSTest
{
	@Test
	void addStyleReturnsSameInstanceForSameSelector()
	{
		TextualCSS css = new TextualCSS();
		TextualStyle first = css.addStyle(".a");
		assertSame(first, css.addStyle(".a"));
		assertEquals(1, css.size());
	}

	@Test
	void knownSelectorsComeFirstInFixedOrderThenOthersCaseInsensitive()
	{
		TextualCSS css = new TextualCSS();
		css.addStyle("zeta");
		css.addStyle(".field");
		css.addStyle("Beta");
		css.addStyle("input.button");
		css.addStyle("alpha");
		css.addStyle(".label");
		List<String> keys = new ArrayList<>(css.keySet());
		assertEquals(List.of(".field", ".label", "input.button", "alpha", "Beta", "zeta"), keys);
	}

	@Test
	void toStringConcatenatesAllStyles()
	{
		TextualCSS css = new TextualCSS();
		css.addStyle("b").setProperty("x", "1");
		css.addStyle("a").setProperty("y", "2");
		assertEquals("a\n{\n\ty: 2;\n}\n\nb\n{\n\tx: 1;\n}\n\n", css.toString());
	}

	@Test
	void selectorValuePairsRenderEachStyleWithEmptySelector()
	{
		TextualCSS css = new TextualCSS();
		css.addStyle("a").setProperty("y", "2");
		ArrayList<Pair<String, String>> pairs = css.getAsSelectorValuePairs();
		assertEquals(1, pairs.size());
		assertEquals("a", pairs.get(0).getLeft());
		assertEquals("\n{\n\ty: 2;\n}\n\n", pairs.get(0).getRight());
	}

	@Test
	void boundsHandlerStackDefaultsAndPushPop()
	{
		TextualCSS css = new TextualCSS();
		ICSSBoundsHandler defaultHandler = css.getCSSBoundsHandler();
		assertSame(DefaultCSSBoundsHandler.INSTANCE, defaultHandler);
		ICSSBoundsHandler custom = (component, styleObj, ins, partStartY, partEndY, partWidth, enableAnchoring, locationModifier) -> {
		};
		css.addCSSBoundsHandler(custom);
		assertSame(custom, css.getCSSBoundsHandler());
		css.removeCSSBoundsHandler();
		assertSame(defaultHandler, css.getCSSBoundsHandler());
	}

	@Test
	void removingTheDefaultHandlerLeavesNone()
	{
		TextualCSS css = new TextualCSS();
		css.removeCSSBoundsHandler();
		assertThrows(java.util.EmptyStackException.class, css::getCSSBoundsHandler);
	}
}
