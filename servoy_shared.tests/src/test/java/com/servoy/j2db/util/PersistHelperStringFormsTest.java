/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2026 Servoy BV

 This program is free software; you can redistribute it and/or modify it under
 the terms of the GNU Affero General Public License as published by the Free
 Software Foundation; either version 3 of the License, or (at your option) any
 later version.

 This program is distributed in the hope that it will be useful, but WITHOUT
 ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 FOR A PARTICULAR PURPOSE. See the GNU Affero General Public License for more details.

 You should have received a copy of the GNU Affero General Public License along
 with this program; if not, see http://www.gnu.org/licenses or write to the Free
 Software Foundation,Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301
 */

package com.servoy.j2db.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.print.PageFormat;
import java.awt.print.Paper;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.persistence.CSSPosition;

/**
 * The string forms {@link PersistHelper} stores in the properties of persists,
 * and reads back: page formats, dimensions, points, rectangles, insets,
 * locales, colours, css positions and fonts.
 */
@SuppressWarnings("nls")
class PersistHelperStringFormsTest {
	@Nested
	class Geometry {
		@Test
		void aDimensionPointRectangleAndInsetsSurviveTheirStringForm() {
			assertEquals("300,200", PersistHelper.createDimensionString(new Dimension(300, 200)));
			assertEquals(new Dimension(300, 200), PersistHelper.createDimension("300,200"));
			assertEquals("10,-5", PersistHelper.createPointString(new Point(10, -5)));
			assertEquals(new Point(10, -5), PersistHelper.createPoint("10,-5"));
			assertEquals("1,2,30,40", PersistHelper.createRectangleString(new Rectangle(1, 2, 30, 40)));
			assertEquals(new Rectangle(1, 2, 30, 40), PersistHelper.createRectangle("1,2,30,40"));
			assertEquals("1,2,3,4", PersistHelper.createInsetsString(new Insets(1, 2, 3, 4)));
			assertEquals(new Insets(1, 2, 3, 4), PersistHelper.createInsets("1,2,3,4"));
		}

		@Test
		void missingPartsAreZero() {
			assertEquals(new Dimension(5, 0), PersistHelper.createDimension("5"));
			assertEquals(new Point(0, 0), PersistHelper.createPoint(""));
			assertEquals(new Rectangle(1, 2, 0, 0), PersistHelper.createRectangle("1,2"));
			assertEquals(new Insets(7, 0, 0, 0), PersistHelper.createInsets("7"));
		}

		@Test
		void withoutAValueThereIsNoObjectAndNoString() {
			assertNull(PersistHelper.createDimension(null));
			assertNull(PersistHelper.createDimensionString(null));
			assertNull(PersistHelper.createPoint(null));
			assertNull(PersistHelper.createPointString(null));
			assertNull(PersistHelper.createRectangle(null));
			assertNull(PersistHelper.createRectangleString(null));
			assertNull(PersistHelper.createInsets(null));
			assertNull(PersistHelper.createInsetsString(null));
			assertNull(PersistHelper.createLocale(null));
			assertNull(PersistHelper.createLocaleString(null));
			assertNull(PersistHelper.createCSSPosition(null));
			assertNull(PersistHelper.createCSSPositionString(null));
			assertNull(PersistHelper.createPageFormat(null));
			assertNull(PersistHelper.createPageFormatString(null));
		}

		@Test
		void aCssPositionKeepsItsSixValuesInTheirOrder() {
			CSSPosition position = PersistHelper.createCSSPosition("10,20%,calc(100% - 5px),0,50,-1");

			assertEquals("10", position.top);
			assertEquals("20%", position.right);
			assertEquals("calc(100% - 5px)", position.bottom);
			assertEquals("0", position.left);
			assertEquals("50", position.width);
			assertEquals("-1", position.height);
			assertEquals("10,20%,calc(100% - 5px),0,50,-1", PersistHelper.createCSSPositionString(position));
			CSSPosition partial = PersistHelper.createCSSPosition("5");
			assertEquals("5,-1,-1,-1,-1,-1", PersistHelper.createCSSPositionString(partial),
					"the missing values are -1");
		}

		@Test
		void aLocaleKeepsItsLanguageCountryAndVariant() {
			assertEquals("nl,NL,", PersistHelper.createLocaleString(new Locale("nl", "NL")));
			assertEquals(new Locale("nl", "NL", ""), PersistHelper.createLocale("nl,NL,"));
			assertEquals(new Locale("de", "", ""), PersistHelper.createLocale("de"));
		}

		@Test
		void aPageFormatKeepsItsOrientationPaperAndImageableArea() {
			PageFormat format = new PageFormat();
			format.setOrientation(PageFormat.LANDSCAPE);
			Paper paper = new Paper();
			paper.setSize(612, 792);
			paper.setImageableArea(36, 18, 504, 720);
			format.setPaper(paper);

			String stored = PersistHelper.createPageFormatString(format);
			PageFormat read = PersistHelper.createPageFormat(stored);

			assertEquals("0;612.0;792.0;36.0;18.0;504.0;720.0;", stored);
			assertEquals(PageFormat.LANDSCAPE, read.getOrientation());
			assertEquals(612, read.getPaper().getWidth());
			assertEquals(792, read.getPaper().getHeight());
			assertEquals(36, read.getPaper().getImageableX());
			assertEquals(18, read.getPaper().getImageableY());
			assertEquals(504, read.getPaper().getImageableWidth());
			assertEquals(720, read.getPaper().getImageableHeight());
			assertNull(PersistHelper.createPageFormat(""), "no values, no format");
		}

		@Test
		void aListIsSplitOnlyOnSeparatorsOutsideBraces() {
			assertEquals(List.of("a", "rgb(1,2,3)", "b"),
					PersistHelper.splitStringWithBracesOnSeparator("a,rgb(1,2,3),b", ','));
			assertEquals(List.of("x", ""), PersistHelper.splitStringWithBracesOnSeparator("x,", ','));
			assertEquals(List.of(), PersistHelper.splitStringWithBracesOnSeparator("", ','));
			assertEquals(List.of(), PersistHelper.splitStringWithBracesOnSeparator(null, ','));
		}
	}

	@Nested
	class Colors {
		@Test
		void aHexColorIsReadInItsLongAndShortForm() {
			assertEquals(new Color(0x12, 0x34, 0x56), PersistHelper.createColor("#123456"));
			assertEquals(new Color(0xAA, 0xBB, 0xCC), PersistHelper.createColor("#abc"));
		}

		@Test
		void aNamedColorIsAJavaOrABasicCssColor() {
			assertEquals(Color.ORANGE, PersistHelper.createColor("orange"), "a constant of java.awt.Color");
			assertEquals(new Color(0, 0, 0x80), PersistHelper.createColor("navy"), "a basic css colour");
			assertEquals(new Color(0, 0xFF, 0xFF), PersistHelper.createColor("AQUA"), "css colour names ignore case");
			assertNull(PersistHelper.createColor("no-such-colour"));
			assertNull(PersistHelper.createColor(null));
		}

		@Test
		void transparentAndRgbaColorsKeepTheirAlpha() {
			assertSame(PersistHelper.COLOR_TRANSPARENT, PersistHelper.createColor("transparent"));
			assertEquals(new Color(10, 20, 30, 127),
					PersistHelper.createColorWithTransparencySupport("rgba(10,20,30,0.5)"));
			assertEquals(new Color(1, 2, 3), PersistHelper.createColorWithTransparencySupport("#010203"),
					"a plain colour is read as usual");
			assertNull(PersistHelper.createColorWithTransparencySupport("rgba(1,2,3)"), "rgba needs four values");
			assertNull(PersistHelper.createColorWithTransparencySupport("rgba(a,b,c,d)"));
		}

		@Test
		void aColorIsWrittenAsHexTransparentOrRgba() {
			assertEquals("#0a0b0c", PersistHelper.createColorString(new Color(10, 11, 12)));
			assertEquals("transparent", PersistHelper.createColorString(new Color(1, 2, 3, 0)));
			assertEquals("rgba(10,20,30,0.5)", PersistHelper.createColorString(new Color(10, 20, 30, 128)));
			assertNull(PersistHelper.createColorString(null));
		}
	}

	@Nested
	class Fonts {
		@Test
		void aFontIsCreatedFromItsStringFormAndCached() {
			Font font = PersistHelper.createFont("Dialog,1,14");

			assertNotNull(font);
			assertEquals(Font.BOLD, font.getStyle());
			assertEquals(14, font.getSize());
			assertSame(font, PersistHelper.createFont("Dialog,1,14"), "the same font for the same description");
			assertNull(PersistHelper.createFont("Dialog,1"), "a font needs a name, style and size");
			assertNull(PersistHelper.createFont((String) null));
		}

		@Test
		void aFontHasASizeOfAtLeastOne() {
			Font font = PersistHelper.createFont("Dialog", Font.ITALIC, 0);

			assertEquals(1, font.getSize());
			assertEquals(Font.ITALIC, font.getStyle());
			assertSame(font, PersistHelper.createFont("Dialog", Font.ITALIC, -3), "cached under size 1 too");
			assertNull(PersistHelper.createFont(null, Font.PLAIN, 10));
		}

		@Test
		void aFontIsWrittenWithItsNameStyleAndSize() {
			Font font = new Font("Dialog", Font.BOLD | Font.ITALIC, 12);

			assertEquals(
					"Dialog," + (Font.BOLD | Font.ITALIC) + ",12"
							+ (font.getName().equals(font.getFamily()) ? "" : "," + font.getFamily()),
					PersistHelper.createFontString(font));
			assertEquals("bold italic 12pt \"Dialog\"", PersistHelper.createFontCssString(font));
			assertEquals("10pt \"Dialog\"", PersistHelper.createFontCssString(new Font("Dialog", Font.PLAIN, 10)));
			assertNull(PersistHelper.createFontString(null));
			assertNull(PersistHelper.createFontCssString(null));
		}

		@Test
		void theCssOfAFontNamesItsFamilySizeAndStyle() {
			assertArrayEquals(
					new Object[] { new Pair<>("font-family", "\"Times New Roman\", Verdana, Arial"),
							new Pair<>("font-size", "12px"), new Pair<>("font-style", "italic"),
							new Pair<>("font-weight", "bold") },
					PersistHelper.createFontCSSProperties("Times New Roman," + (Font.BOLD | Font.ITALIC) + ",12"));
			assertArrayEquals(
					new Object[] { new Pair<>("font-family", "Serif, Verdana, Arial"), new Pair<>("font-size", "9px"),
							new Pair<>("font-style", "normal"), new Pair<>("font-weight", "normal") },
					PersistHelper.createFontCSSProperties("TimesRoman,0,9,Serif"),
					"the family, when given, is the css font family");
			assertArrayEquals(
					new Object[] { new Pair<>("font-family", "Arial, Verdana, Arial"), new Pair<>("font-size", "8px"),
							null, new Pair<>("font-weight", "bold") },
					PersistHelper.createFontCSSProperties("Arial," + Font.BOLD + ",8"));
			assertNull(PersistHelper.createFontCSSProperties("Arial,1"));
			assertNull(PersistHelper.createFontCSSProperties(null));
		}
	}
}
