/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2024 Servoy BV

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

package com.servoy.j2db.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.Point;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.base.persistence.constants.IFormConstants;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * {@link CSSPositionUtils}: reading the pixel location and size of a css
 * position (pixels, percentages and calc() against the size of the form),
 * setting a location or size while keeping the unit and the anchoring of the
 * css position, adjusting it after a move or resize, and converting an anchored
 * form to css positions.
 */
@SuppressWarnings("nls")
class CSSPositionUtilsTest {
	private static final Dimension FORM_SIZE = new Dimension(300, 200);

	private Solution solution;
	private Form form;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, FORM_SIZE);
	}

	private GraphicalComponent label(CSSPosition position) throws Exception {
		GraphicalComponent label = form.createNewGraphicalComponent(new Point(0, 0));
		label.setCssPosition(position);
		return label;
	}

	private static String text(CSSPosition p) {
		return String.join(",", p.top, p.right, p.bottom, p.left, p.width, p.height);
	}

	@Test
	void theLocationOfACssPositionIsMeasuredFromTheLeftTopOrFromTheRightBottom() {
		assertEquals(new Point(20, 10),
				CSSPositionUtils.getLocation(new CSSPosition("10", "-1", "-1", "20", "50", "30"), FORM_SIZE));
		assertEquals(new Point(220, 120),
				CSSPositionUtils.getLocation(new CSSPosition("-1", "30", "50", "-1", "50", "30"), FORM_SIZE),
				"anchored right and bottom");
		assertEquals(new Point(0, 0),
				CSSPositionUtils.getLocation(new CSSPosition("-1", "-1", "-1", "-1", "-1", "-1"), FORM_SIZE));
		assertEquals(new Point(30, 20),
				CSSPositionUtils.getLocation(new CSSPosition("10%", "-1", "-1", "10%", "50", "30"), FORM_SIZE));
		assertEquals(new Point(140, 0), CSSPositionUtils
				.getLocation(new CSSPosition("0", "-1", "-1", "calc(50% - 10px)", "50", "30"), FORM_SIZE));
		assertEquals(new Point(160, 0), CSSPositionUtils
				.getLocation(new CSSPosition("0", "-1", "-1", "calc(50% + 10px)", "50", "30"), FORM_SIZE));
	}

	@Test
	void theSizeOfACssPositionAnchoredOnBothSidesIsWhatIsLeftOfTheForm() {
		assertEquals(new Dimension(50, 30),
				CSSPositionUtils.getSize(new CSSPosition("10", "-1", "-1", "20", "50", "30"), FORM_SIZE));
		assertEquals(new Dimension(250, 160),
				CSSPositionUtils.getSize(new CSSPosition("10", "30", "30", "20", "50", "30"), FORM_SIZE));
		assertEquals(new Dimension(150, 50),
				CSSPositionUtils.getSize(new CSSPosition("0", "-1", "-1", "0", "50%", "25%"), FORM_SIZE));
	}

	@Test
	void valuesAreParsedAsPixels() {
		assertTrue(CSSPositionUtils.isSet("0"));
		assertFalse(CSSPositionUtils.isSet("-1"));
		assertEquals(12, CSSPositionUtils.getPixelsValue("12px"));
		assertEquals(12, CSSPositionUtils.getPixelsValue("12"));
		assertEquals(-1, CSSPositionUtils.getPixelsValue("50%"), "not pixels");
		assertEquals(-1, CSSPositionUtils.getPixelsValue(null));
		assertEquals("12px", CSSPositionUtils.getCSSValue("12"));
		assertEquals("50%", CSSPositionUtils.getCSSValue("50%"));
	}

	@Test
	void theLocationOfSeveralElementsIsTheirSmallestLeftAndTop() throws Exception {
		GraphicalComponent a = label(new CSSPosition("40", "-1", "-1", "10", "50", "30"));
		GraphicalComponent b = label(new CSSPosition("20", "-1", "-1", "60px", "50", "30"));
		GraphicalComponent c = label(new CSSPosition("-1", "0", "0", "-1", "50", "30"));
		assertEquals(new Point(10, 20), CSSPositionUtils.getLocationFromPixels(List.of(a, b, c)));
		assertEquals(new Point(0, 0), CSSPositionUtils.getLocationFromPixels(List.of(c)), "none anchored left or top");
		assertEquals(new Point(0, 0), CSSPositionUtils.getLocationFromPixels(null));
	}

	@Test
	void outsideACssPositionFormTheLocationAndSizeAreThePlainProperties() throws Exception {
		GraphicalComponent label = form.createNewGraphicalComponent(new Point(5, 6));
		label.setSize(new Dimension(70, 20));
		assertFalse(CSSPositionUtils.useCSSPosition(label));
		assertEquals(new Point(5, 6), CSSPositionUtils.getLocation(label));
		assertEquals(new Dimension(70, 20), CSSPositionUtils.getSize(label));

		CSSPositionUtils.setLocation(label, 15, 16);
		CSSPositionUtils.setSize(label, new Dimension(80, 25));
		assertEquals(new Point(15, 16), label.getLocation());
		assertEquals(new Dimension(80, 25), label.getSize());
		assertSame(form, CSSPositionUtils.getParentContainer(label));
	}

	@Test
	void settingTheLocationKeepsTheUnitAndTheAnchoringOfTheCssPosition() throws Exception {
		form.setUseCssPosition(Boolean.TRUE);
		GraphicalComponent percent = label(new CSSPosition("10%", "-1", "-1", "10%", "50", "30"));
		assertTrue(CSSPositionUtils.useCSSPosition(percent));
		CSSPositionUtils.setLocation(percent, new Point(60, 50));
		assertEquals("25%,-1,-1,20%,50,30", text(percent.getCssPosition()));
		assertEquals(new Point(60, 50), CSSPositionUtils.getLocation(percent));

		GraphicalComponent rightBottom = label(new CSSPosition("-1", "30", "50", "-1", "50", "30"));
		CSSPositionUtils.setLocation(rightBottom, 100, 100);
		assertEquals("-1,150,70,-1,50,30", text(rightBottom.getCssPosition()),
				"the right and bottom distance move instead");

		GraphicalComponent stretched = label(new CSSPosition("10", "10", "10", "10", "-1", "-1"));
		CSSPositionUtils.setLocation(stretched, 30, 20);
		assertEquals("20,-10,0,30", String.join(",", stretched.getCssPosition().top, stretched.getCssPosition().right,
				stretched.getCssPosition().bottom, stretched.getCssPosition().left), "both sides move along");
	}

	@Test
	void settingTheSizeChangesTheWidthOrTheOppositeDistance() throws Exception {
		form.setUseCssPosition(Boolean.TRUE);
		GraphicalComponent label = label(new CSSPosition("10", "-1", "-1", "20", "50", "30"));
		CSSPositionUtils.setSize(label, 80, 40);
		assertEquals("10,-1,-1,20,80,40", text(label.getCssPosition()));
		assertEquals(new Dimension(80, 40), CSSPositionUtils.getSize(label));

		GraphicalComponent stretched = label(new CSSPosition("10", "10", "10", "20", "-1", "-1"));
		CSSPositionUtils.setSize(stretched, new Dimension(100, 50));
		assertEquals("10,180,140,20,-1,-1", text(stretched.getCssPosition()));
	}

	@Test
	void adjustingAfterAMoveOrResizeGivesANewCssPosition() throws Exception {
		form.setUseCssPosition(Boolean.TRUE);
		GraphicalComponent leftTop = label(new CSSPosition("10", "-1", "-1", "20", "50", "30"));
		CSSPosition original = leftTop.getCssPosition();
		CSSPosition adjusted = CSSPositionUtils.adjustCSSPosition(leftTop, 40, 30, 60, 35, false);
		assertEquals("30,-1,-1,40,60,35", text(adjusted));
		assertEquals("10,-1,-1,20,50,30", text(original), "the element keeps its position");
		assertNotSame(original, adjusted);

		GraphicalComponent rightBottom = label(new CSSPosition("-1", "30", "50", "-1", "50", "30"));
		assertEquals("-1,190,110,-1,60,40",
				text(CSSPositionUtils.adjustCSSPosition(rightBottom, 50, 50, 60, 40, false)));

		GraphicalComponent stretched = label(new CSSPosition("10", "10", "10", "10", "-1", "-1"));
		assertEquals("20,-10,0,30,-1,-1", text(CSSPositionUtils.adjustCSSPosition(stretched, 30, 20, 280, 180, true)),
				"a move keeps the size");
		assertEquals("10,40,10,10,-1,-1", text(CSSPositionUtils.adjustCSSPosition(stretched, 10, 10, 250, 180, false)),
				"a narrower resize from the right moves the right distance");
	}

	@Test
	void aRecordViewFormIsConvertedToCssPositionsFromItsAnchors() throws Exception {
		GraphicalComponent label = form.createNewGraphicalComponent(new Point(10, 20));
		label.setSize(new Dimension(100, 30));
		GraphicalComponent stretched = form.createNewGraphicalComponent(new Point(5, 5));
		stretched.setSize(new Dimension(200, 40));
		stretched.setAnchors(IAnchorConstants.ALL);

		CSSPositionUtils.convertToCSSPosition(form);

		assertTrue(form.getUseCssPosition().booleanValue());
		assertEquals("20,-1,-1,10,100,30", text(label.getCssPosition()));
		assertEquals("5,95,155,5,200,40", text(stretched.getCssPosition()));
	}

	@Test
	void aTableViewFormIsNeverCssPositioned() throws Exception {
		form.setView(IFormConstants.VIEW_TYPE_TABLE);
		form.setUseCssPosition(Boolean.TRUE);
		CSSPositionUtils.convertToCSSPosition(form);
		assertFalse(form.getUseCssPosition().booleanValue());
		CSSPositionUtils.convertToCSSPosition(null);
	}

	@Test
	void anElementInAResponsiveLayoutContainerIsInResponsiveMode() throws Exception {
		LayoutContainer row = form.createNewLayoutContainer();
		WebComponent button = row.createNewWebComponent("ok", "bootstrapcomponents-button");
		GraphicalComponent onForm = solution
				.createNewForm(DummyValidator.INSTANCE, null, "absolute", null, false, FORM_SIZE)
				.createNewGraphicalComponent(new Point(0, 0));

		assertTrue(CSSPositionUtils.isInResponsiveLayoutMode(button));
		assertFalse(CSSPositionUtils.isInAbsoluteLayoutMode(button));
		assertFalse(CSSPositionUtils.useCSSPosition(button));
		assertFalse(CSSPositionUtils.isInResponsiveLayoutMode(onForm), "a form without layout containers is absolute");
		assertTrue(CSSPositionUtils.isInResponsiveLayoutMode(form.createNewGraphicalComponent(new Point(0, 0))),
				"a form with a layout container is responsive");
		assertFalse(CSSPositionUtils.isCSSPositionContainer((LayoutContainer) null));
		assertFalse(CSSPositionUtils.isCSSPositionContainer((org.sablo.specification.WebLayoutSpecification) null));
	}
}
