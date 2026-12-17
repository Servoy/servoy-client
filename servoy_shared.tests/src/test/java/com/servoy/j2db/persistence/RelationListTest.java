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

import static com.servoy.base.query.IQueryConstants.INNER_JOIN;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.persistence.RelationList.PrependingStringBuffer;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * A {@link RelationList}, a chain of relations as the data provider tree of the
 * developer builds it: its relations in order, the relation at a position,
 * whether a relation is in it, its equality and the hash code that a
 * {@link ColumnWrapper} relies on, and its name.
 */
@SuppressWarnings("nls")
class RelationListTest {
	private Relation orders;
	private Relation lines;
	private Relation product;

	@BeforeEach
	void setUp() throws Exception {
		Solution solution = InMemRepository.newSolution("crm");
		orders = solution.createNewRelation(DummyValidator.INSTANCE, "orders", "mem:customers", "mem:orders",
				INNER_JOIN);
		lines = solution.createNewRelation(DummyValidator.INSTANCE, "lines", "mem:orders", "mem:lines", INNER_JOIN);
		product = solution.createNewRelation(DummyValidator.INSTANCE, "product", "mem:lines", "mem:products",
				INNER_JOIN);
	}

	@Test
	void theRelationsAreInOrder() {
		RelationList one = new RelationList(orders);
		RelationList three = new RelationList(new RelationList(one, lines), product);
		assertEquals(3, three.getSize());
		assertArrayEquals(new Relation[] { orders, lines, product }, three.getRelations());
		assertSame(product, three.getRelation());
		assertSame(lines, three.getParent().getRelation());
		assertNull(one.getParent());
		assertArrayEquals(new Relation[] { orders }, one.getRelations());
	}

	@Test
	void theRelationAtAPosition() {
		RelationList three = new RelationList(new RelationList(new RelationList(orders), lines), product);
		assertSame(orders, three.getRelation(0));
		assertSame(lines, three.getRelation(1));
		assertSame(product, three.getRelation(2));
		assertNull(three.getRelation(3));
	}

	@Test
	void aRelationIsInTheChainAnywhere() {
		RelationList two = new RelationList(new RelationList(orders), lines);
		assertTrue(two.contains(orders));
		assertTrue(two.contains(lines));
		assertFalse(two.contains(product));
	}

	@Test
	void theHashCodeIsTheOneOfTheRelationArray() {
		RelationList two = new RelationList(new RelationList(orders), lines);
		assertEquals(Arrays.hashCode(new Relation[] { orders, lines }), two.hashCode());
		assertEquals(Arrays.hashCode(new Relation[] { orders }), new RelationList(orders).hashCode());
	}

	@Test
	void chainsWithTheSameRelationsAreEqual() {
		RelationList two = new RelationList(new RelationList(orders), lines);
		assertEquals(two, new RelationList(new RelationList(orders), lines));
		assertNotEquals(two, new RelationList(new RelationList(lines), orders));
		assertNotEquals(two, new RelationList(lines));
		assertNotEquals(new RelationList(lines), new RelationList(new RelationList(orders), lines), "another size");
		assertNotEquals(two, null);
		assertNotEquals(two, "orders.lines");
	}

	@Test
	void theNameJoinsTheRelationNames() {
		assertEquals("orders.lines.product",
				new RelationList(new RelationList(new RelationList(orders), lines), product).toString());
		assertEquals("orders", new RelationList(orders).toString());
	}

	@Test
	void thePrependingBufferGrowsAtTheFront() {
		PrependingStringBuffer buffer = new PrependingStringBuffer(2);
		buffer.prepend("cd").prepend('b').prepend("a");
		assertEquals("abcd", buffer.toString());
		assertEquals(4, buffer.length());
		PrependingStringBuffer started = new PrependingStringBuffer("end");
		started.prepend('-');
		assertEquals("-end", started.toString());
		assertEquals(new PrependingStringBuffer().prepend("x"), new PrependingStringBuffer("x"));
		assertEquals("x".hashCode(), new PrependingStringBuffer("x").hashCode());
		assertEquals(buffer, "abcd", "equal to anything with the same text");
		assertNotEquals(buffer, null);
	}
}
