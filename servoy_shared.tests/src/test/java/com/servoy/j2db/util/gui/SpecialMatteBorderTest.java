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

package com.servoy.j2db.util.gui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.awt.Color;
import java.awt.Insets;

import org.junit.jupiter.api.Test;

/**
 * The {@link SpecialMatteBorder} of the old border property: its widths and
 * colors, the insets they give, the rounding radius, the dash pattern written
 * as text and read back, and equality by widths, colors and rounding.
 */
@SuppressWarnings("nls")
class SpecialMatteBorderTest {
	private static SpecialMatteBorder border() {
		return new SpecialMatteBorder(1, 2, 3, 4, Color.red, Color.green, Color.blue, Color.black);
	}

	@Test
	void theWidthsAndColors() {
		SpecialMatteBorder border = border();
		assertEquals(1f, border.getTop());
		assertEquals(2f, border.getLeft());
		assertEquals(3f, border.getBottom());
		assertEquals(4f, border.getRight());
		assertEquals(Color.red, border.getTopColor());
		assertEquals(Color.green, border.getLeftColor());
		assertEquals(Color.blue, border.getBottomColor());
		assertEquals(Color.black, border.getRightColor());
		assertEquals(new Insets(1, 2, 3, 4), border.getBorderInsets(null));
		Insets reused = new Insets(0, 0, 0, 0);
		assertEquals(new Insets(1, 2, 3, 4), border.getBorderInsets(null, reused));
		assertFalse(border.isBorderOpaque());
	}

	@Test
	void theRoundingAndDash() {
		SpecialMatteBorder border = border();
		assertEquals(0f, border.getRoundingRadius());
		border.setRoundingRadius(5);
		assertEquals(5f, border.getRoundingRadius());
		assertNull(border.getDashPattern());
		border.setDashPattern(new float[] { 2, 4 });
		assertArrayEquals(new float[] { 2, 4 }, border.getDashPattern());
	}

	@Test
	void theDashIsWrittenAsTextAndReadBack() {
		String text = SpecialMatteBorder.createDashString(new float[] { 2, 4.5f });
		assertArrayEquals(new float[] { 2, 4.5f }, SpecialMatteBorder.createDash(text));
		assertEquals("", SpecialMatteBorder.createDashString(null));
		assertNull(SpecialMatteBorder.createDash(""));
		assertNull(SpecialMatteBorder.createDash(null));
	}

	@Test
	void bordersAreEqualByAllTheirValues() {
		SpecialMatteBorder border = border();
		assertEquals(border, border());
		assertEquals(border, border);
		assertNotEquals(border, new SpecialMatteBorder(9, 2, 3, 4, Color.red, Color.green, Color.blue, Color.black));
		assertNotEquals(border, new SpecialMatteBorder(1, 2, 3, 4, Color.white, Color.green, Color.blue, Color.black));
		SpecialMatteBorder rounded = border();
		rounded.setRoundingRadius(3);
		assertNotEquals(border, rounded);
		assertNotEquals(border, "border");
	}
}
