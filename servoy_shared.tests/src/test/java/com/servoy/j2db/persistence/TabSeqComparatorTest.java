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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.Point;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.testutils.InMemRepository;

/**
 * The {@link TabSeqComparator} that orders the elements of a form for tabbing:
 * an explicit tab index first and in its order, elements without one after
 * them, ordered by their position on the form from top to bottom and left to
 * right.
 */
@SuppressWarnings("nls")
class TabSeqComparatorTest {
	private Form form;

	@BeforeEach
	void setUp() throws Exception {
		Solution solution = InMemRepository.newSolution("crm");
		form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(400, 300));
	}

	private Field field(String name, int x, int y, int tabSeq) throws Exception {
		Field field = form.createNewField(new Point(x, y));
		field.setName(name);
		field.setTabSeq(tabSeq);
		return field;
	}

	private static List<String> sorted(ISupportTabSeq... elements) {
		List<ISupportTabSeq> list = new ArrayList<>(List.of(elements));
		list.sort(TabSeqComparator.INSTANCE);
		List<String> names = new ArrayList<>();
		for (ISupportTabSeq element : list) {
			names.add(((ISupportName) element).getName());
		}
		return names;
	}

	@Test
	void anExplicitTabIndexComesFirstInItsOrder() throws Exception {
		Field third = field("third", 0, 0, 3);
		Field first = field("first", 100, 100, 1);
		Field noIndex = field("none", 0, 0, ISupportTabSeq.DEFAULT);
		assertEquals(List.of("first", "third", "none"), sorted(third, noIndex, first));
	}

	@Test
	void elementsWithoutATabIndexAreOrderedTopToBottomThenLeftToRight() throws Exception {
		Field bottom = field("bottom", 0, 200, ISupportTabSeq.DEFAULT);
		Field topRight = field("topRight", 200, 10, ISupportTabSeq.DEFAULT);
		Field topLeft = field("topLeft", 10, 10, ISupportTabSeq.DEFAULT);
		assertEquals(List.of("topLeft", "topRight", "bottom"), sorted(bottom, topRight, topLeft));
	}

	@Test
	void elementsAtTheSamePlaceAreOrderedByUuid() throws Exception {
		Field a = field("a", 10, 10, ISupportTabSeq.DEFAULT);
		Field b = field("b", 10, 10, ISupportTabSeq.DEFAULT);
		int compare = TabSeqComparator.INSTANCE.compare(a, b);
		assertEquals(a.getUUID().compareTo(b.getUUID()), compare);
		assertEquals(0, TabSeqComparator.INSTANCE.compare(a, a));
	}

	@Test
	void plainValuesAreComparedByTheirTabIndex() {
		assertTrue(TabSeqComparator.compareTabSeq(1, "a", 2, "b") < 0);
		assertTrue(TabSeqComparator.compareTabSeq(ISupportTabSeq.DEFAULT, "a", 2, "b") > 0, "no index after one");
		assertTrue(TabSeqComparator.compareTabSeq(2, "a", ISupportTabSeq.DEFAULT, "b") < 0);
	}
}
