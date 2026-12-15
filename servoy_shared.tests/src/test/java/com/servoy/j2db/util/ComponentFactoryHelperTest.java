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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.awt.Color;
import java.awt.Font;
import java.awt.Insets;

import javax.swing.border.BevelBorder;
import javax.swing.border.Border;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.EtchedBorder;
import javax.swing.border.LineBorder;
import javax.swing.border.MatteBorder;
import javax.swing.border.TitledBorder;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.servoy.j2db.util.gui.RoundedBorder;
import com.servoy.j2db.util.gui.SpecialMatteBorder;

/**
 * The string form of the borders of form elements
 * ({@link ComponentFactoryHelper}): every border type is written and read back,
 * and the insets and title height a border takes.
 */
@SuppressWarnings("nls")
class ComponentFactoryHelperTest {
	@ParameterizedTest
	@ValueSource(strings = { //
			"LineBorder,2,#ff0000", //
			"EmptyBorder,1,2,3,4", //
			"MatteBorder,1,2,3,4,#00ff00", //
			"EtchedBorder,0,#ffffff,#000000", //
			"BevelBorder,1", //
			"BevelBorder,0,#010101,#020202,#030303,#040404", //
			"SpecialMatteBorder,1.0,2.0,3.0,4.0,#ff0000,#00ff00,#0000ff,#000000,5.0,2.0;3.0" })
	void aBorderSurvivesItsStringForm(String form) {
		Border border = ComponentFactoryHelper.createBorder(form, true);

		assertEquals(form, ComponentFactoryHelper.createBorderString(border));
	}

	@Test
	void aTitleWithAnEscapedCommaGetsItsCommaBack() {
		TitledBorder border = assertInstanceOf(TitledBorder.class,
				ComponentFactoryHelper.createBorder("TitledBorder,Title|with comma,1,2", true));

		assertEquals("Title,with comma", border.getTitle());
		assertEquals(1, border.getTitleJustification());
		assertEquals(2, border.getTitlePosition());
		assertEquals(true,
				ComponentFactoryHelper.createBorderString(border).startsWith("TitledBorder,Title|with comma,1,2"),
				"written with the comma escaped again (and the font and colour of the look and feel)");
	}

	@Test
	void aCompoundBorderHoldsItsOutsideAndInsideBorder() {
		String form = "CompoundBorder,;LineBorder,1,#000000;EmptyBorder,1,1,1,1;";

		CompoundBorder border = assertInstanceOf(CompoundBorder.class, ComponentFactoryHelper.createBorder(form));

		assertInstanceOf(LineBorder.class, border.getOutsideBorder());
		assertInstanceOf(EmptyBorder.class, border.getInsideBorder());
		assertEquals(form, ComponentFactoryHelper.createBorderString(border));
	}

	@Test
	void theValuesOfABorderAreReadInTheirOrder() {
		LineBorder line = assertInstanceOf(LineBorder.class,
				ComponentFactoryHelper.createBorder("LineBorder,3,#0000ff"));
		assertEquals(3, line.getThickness());
		assertEquals(Color.BLUE, line.getLineColor());

		EmptyBorder empty = assertInstanceOf(EmptyBorder.class,
				ComponentFactoryHelper.createBorder("EmptyBorder,1,2,3,4"));
		assertEquals(new Insets(1, 4, 3, 2), empty.getBorderInsets(), "top, right, bottom, left");

		MatteBorder matte = assertInstanceOf(MatteBorder.class,
				ComponentFactoryHelper.createBorder("MatteBorder,1,2,3,4"));
		assertEquals(Color.BLACK, matte.getMatteColor(), "black without a colour");

		EtchedBorder etched = assertInstanceOf(EtchedBorder.class,
				ComponentFactoryHelper.createBorder("EtchedBorder,1,#ffffff,#000000"));
		assertEquals(EtchedBorder.LOWERED, etched.getEtchType());

		BevelBorder bevel = assertInstanceOf(BevelBorder.class, ComponentFactoryHelper.createBorder("BevelBorder,1"));
		assertEquals(BevelBorder.LOWERED, bevel.getBevelType());
	}

	@Test
	void aTitledBorderKeepsItsFontAndColour() {
		TitledBorder border = assertInstanceOf(TitledBorder.class,
				ComponentFactoryHelper.createBorder("TitledBorder,Orders,2,3,Dialog,1,12,#ff0000", true));

		assertEquals("Orders", border.getTitle());
		assertEquals(2, border.getTitleJustification());
		assertEquals(3, border.getTitlePosition());
		assertEquals(Font.BOLD, border.getTitleFont().getStyle());
		assertEquals(12, border.getTitleFont().getSize());
		assertEquals(Color.RED, border.getTitleColor());
		assertEquals(16, ComponentFactoryHelper.getTitledBorderHeight(border), "the font size plus the legend");
		assertEquals("TitledBorder,Orders,2,3," + PersistHelper.createFontString(border.getTitleFont()) + ",#ff0000",
				ComponentFactoryHelper.createBorderString(border));
	}

	@Test
	void aSpecialMatteBorderKeepsItsWidthsColoursRadiusAndDashes() {
		SpecialMatteBorder border = assertInstanceOf(SpecialMatteBorder.class, ComponentFactoryHelper
				.createBorder("SpecialMatteBorder,1,2,3,4,#ff0000,#00ff00,#0000ff,#000000,5,2;3"));

		assertEquals(1f, border.getTop());
		assertEquals(2f, border.getRight());
		assertEquals(3f, border.getBottom());
		assertEquals(4f, border.getLeft());
		assertEquals(Color.RED, border.getTopColor());
		assertEquals(Color.GREEN, border.getRightColor());
		assertEquals(Color.BLUE, border.getBottomColor());
		assertEquals(Color.BLACK, border.getLeftColor());
		assertEquals(5f, border.getRoundingRadius());
		assertArrayEquals(new float[] { 2f, 3f }, border.getDashPattern());
	}

	@Test
	void aRoundedBorderKeepsItsRadiiAndStyles() {
		RoundedBorder border = assertInstanceOf(RoundedBorder.class, ComponentFactoryHelper
				.createBorder("RoundedBorder,1,1,1,1,#ff0000,#ff0000,#ff0000,#ff0000,5,solid;dashed;solid;dotted"));

		assertEquals(5f, border.getRadius()[0]);
		assertArrayEquals(new String[] { "solid", "dashed", "solid", "dotted" }, border.getBorderStyles());

		String form = ComponentFactoryHelper.createBorderString(border);
		assertEquals(form, ComponentFactoryHelper.createBorderString(ComponentFactoryHelper.createBorder(form)),
				"and survives its string form");
	}

	@Test
	void anUnknownOrEmptyTypeIsAnEtchedBorderAndBrokenValuesNoBorder() {
		assertInstanceOf(EtchedBorder.class, ComponentFactoryHelper.createBorder("NoSuchBorder"));
		assertInstanceOf(EtchedBorder.class, ComponentFactoryHelper.createBorder(""));
		assertNull(ComponentFactoryHelper.createBorder("LineBorder,2"), "the colour is missing");
		assertNull(ComponentFactoryHelper.createBorder(null));
		assertNull(ComponentFactoryHelper.createBorderString(null));
		assertEquals("<select>", ComponentFactoryHelper.createBorderString(new Border() {
			public void paintBorder(java.awt.Component c, java.awt.Graphics g, int x, int y, int width, int height) {
			}

			public Insets getBorderInsets(java.awt.Component c) {
				return new Insets(0, 0, 0, 0);
			}

			public boolean isBorderOpaque() {
				return false;
			}
		}), "a border of its own has no string form");
	}

	@Test
	void theInsetsOfABorderAreKnownWithoutAComponent() {
		assertEquals(new Insets(1, 4, 3, 2), ComponentFactoryHelper
				.getBorderInsetsForNoComponent(ComponentFactoryHelper.createBorder("EmptyBorder,1,2,3,4")));
		Insets titled = ComponentFactoryHelper
				.getBorderInsetsForNoComponent(ComponentFactoryHelper.createBorder("TitledBorder,Title", true));
		assertEquals(true, titled.top > titled.bottom, "the title takes room at the top: " + titled);
		assertEquals(0, ComponentFactoryHelper
				.getTitledBorderHeight(ComponentFactoryHelper.createBorder("EmptyBorder,1,1,1,1")));
	}
}
