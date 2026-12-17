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

package com.servoy.j2db.persistence;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.base.persistence.constants.IValueListConstants;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * The parts of a form (names, css selectors, which can move, the previous part,
 * the editor name of a subsummary) and the properties of a {@link ValueList}
 * (the server and table of its data source, the deprecated n-m relation name,
 * its data providers).
 */
@SuppressWarnings("nls")
class PartAndValueListPropertiesTest {
	private Solution solution;
	private Form form;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(300, 400));
	}

	@Test
	void everyPartTypeHasANameAndOnlySomeACssSelector() {
		assertEquals("Title Header", Part.getDisplayName(Part.TITLE_HEADER));
		assertEquals("Leading Subsummary", Part.getDisplayName(Part.LEADING_SUBSUMMARY));
		assertEquals("Trailing Grand Summary", Part.getDisplayName(Part.TRAILING_GRAND_SUMMARY));
		assertEquals("<not Init>", Part.getDisplayName(99));
		assertEquals("body", Part.getCSSSelector(Part.BODY));
		assertEquals("title_footer", Part.getCSSSelector(Part.TITLE_FOOTER));
		assertNull(Part.getCSSSelector(Part.LEADING_GRAND_SUMMARY));
		assertTrue(Part.canBeMoved(Part.TRAILING_SUBSUMMARY));
		assertFalse(Part.canBeMoved(Part.BODY));
		assertTrue(Part.rendersOnlyInPrint(Part.TITLE_FOOTER));
		assertFalse(Part.rendersOnlyInPrint(Part.HEADER));
	}

	@Test
	void apartKnowsThePartAboveIt() throws Exception {
		Part header = form.createNewPart(Part.HEADER, 50);
		Part body = form.createNewPart(Part.BODY, 300);
		Part summary = form.createNewPart(Part.LEADING_SUBSUMMARY, 200);
		summary.setGroupbyDataProviderIDs("customer");
		assertSame(summary, body.getPreviousPart());
		assertSame(header, summary.getPreviousPart());
		assertNull(header.getPreviousPart());
		assertEquals("Leading Subsummary ON customer", summary.getEditorName());
		assertEquals("Body", body.getEditorName());
		assertEquals("Body", body.toString());
		assertTrue(summary.canBeMoved());
	}

	@Test
	void aPartKeepsItsPrintProperties() throws Exception {
		Part body = form.createNewPart(Part.BODY, 300);
		body.setAllowBreakAcrossPageBounds(true);
		body.setDiscardRemainderAfterBreak(true);
		body.setPageBreakBefore(true);
		body.setPageBreakAfterOccurrence(3);
		body.setRestartPageNumber(true);
		body.setSinkWhenLast(true);
		body.setStyleClass("main");
		body.setBackground(java.awt.Color.red);
		assertTrue(body.getAllowBreakAcrossPageBounds() && body.getDiscardRemainderAfterBreak()
				&& body.getPageBreakBefore() && body.getRestartPageNumber() && body.getSinkWhenLast());
		assertEquals(3, body.getPageBreakAfterOccurrence());
		assertEquals("main", body.getStyleClass());
		assertEquals(java.awt.Color.red, body.getBackground());
		assertEquals(300, body.getSize().height, "the height of the part");
	}

	@Test
	void theServerAndTableOfAValueListComeFromItsDataSource() throws Exception {
		ValueList valueList = solution.createNewValueList(DummyValidator.INSTANCE, "countries");
		assertNull(valueList.getServerName());
		assertNull(valueList.getTableName());
		valueList.setDataSource("db:/crm/countries");
		assertEquals("crm", valueList.getServerName());
		assertEquals("countries", valueList.getTableName());
		valueList.setTableName("cities");
		assertEquals("db:/crm/cities", valueList.getDataSource());
		valueList.setServerName("other");
		assertEquals("db:/other/cities", valueList.getDataSource());
		valueList.setDataSource("mem:cache");
		assertEquals("_sv_inmem", valueList.getServerName());
		assertEquals("cache", valueList.getTableName());
		valueList.setDataSource("view:report");
		assertNull(valueList.getServerName());
	}

	@SuppressWarnings("deprecation")
	@Test
	void theDeprecatedNmRelationIsTheLastPartOfTheRelationName() throws Exception {
		ValueList valueList = solution.createNewValueList(DummyValidator.INSTANCE, "nm");
		assertNull(valueList.getRelationNMName());
		valueList.setRelationNMName("links");
		assertEquals(".links", valueList.getRelationName(), "stored before the main relation is set");
		valueList.setRelationName("orders");
		assertEquals("orders.links", valueList.getRelationName(), "the stored n-m part is added");
		assertEquals("links", valueList.getRelationNMName());
		valueList.setRelationNMName("others");
		assertEquals("orders.others", valueList.getRelationName());
		assertEquals(IValueListConstants.RELATED_VALUES, valueList.getDatabaseValuesType());

		ValueList single = solution.createNewValueList(DummyValidator.INSTANCE, "single");
		single.setRelationName("orders");
		single.setRelationNMName("links");
		assertEquals("orders.links", single.getRelationName());
		single.setRelationNMName(null);
		assertEquals("orders.links", single.getRelationName(), "null changes nothing");
	}

	@Test
	void theDataProvidersAreTheShownAndReturnedOnes() throws Exception {
		ValueList valueList = solution.createNewValueList(DummyValidator.INSTANCE, "dps");
		valueList.setDataProviderID1("a");
		valueList.setDataProviderID2("b");
		valueList.setDataProviderID3("c");
		valueList.setShowDataProviders(1);
		valueList.setReturnDataProviders(4);
		assertArrayEquals(new String[] { "a", "c" }, valueList.getDataProviderIDs());
		assertEquals(IValueListConstants.TABLE_VALUES, valueList.getDatabaseValuesType());
		assertEquals("dps", valueList.toString());
	}
}
