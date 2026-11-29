/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2010 Servoy BV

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

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import com.servoy.j2db.util.UUID;


/**
 * @author jcompagner
 *
 */
public class ColumnWrapperEqualsAndHashCodeTest
{
	@Test
	public void testHashCodeWithEqualArrayOf1() throws Exception
	{
		Relation relation1 = new Relation(null, UUID.randomUUID());

		ColumnWrapper wrapper1 = new ColumnWrapper(null, relation1);

		ColumnWrapper wrapper2 = new ColumnWrapper(null, new RelationList(relation1));

		assertEquals(wrapper1.hashCode(), wrapper2.hashCode());
	}

	@Test
	public void testHashCodeWithEqualArrayOf2() throws Exception
	{
		Relation relation1 = new Relation(null, UUID.randomUUID());
		Relation relation2 = new Relation(null, UUID.randomUUID());

		ColumnWrapper wrapper1 = new ColumnWrapper(null, new Relation[] { relation1, relation2 });

		ColumnWrapper wrapper2 = new ColumnWrapper(null, new RelationList(new RelationList(relation1), relation2));

		assertEquals(wrapper1.hashCode(), wrapper2.hashCode());
	}

	@Test
	public void testHashCodeWithNoneEqualArrayOf1() throws Exception
	{
		ColumnWrapper wrapper1 = new ColumnWrapper(null, new Relation(null, UUID.randomUUID()));

		ColumnWrapper wrapper2 = new ColumnWrapper(null, new RelationList(new Relation(null, UUID.randomUUID())));

		assertTrue(wrapper1.hashCode() != wrapper2.hashCode());
	}

	@Test
	public void testHashCodeWithNoneEqualArrayOf2() throws Exception
	{
		Relation relation1 = new Relation(null, UUID.randomUUID());
		Relation relation2 = new Relation(null, UUID.randomUUID());

		ColumnWrapper wrapper1 = new ColumnWrapper(null, new Relation[] { relation1, relation2 });

		ColumnWrapper wrapper2 = new ColumnWrapper(null, new RelationList(new RelationList(relation2), relation1));

		assertTrue(wrapper1.hashCode() != wrapper2.hashCode());
	}

	@Test
	public void testEqualsWithEqualArrayOf1() throws Exception
	{
		Relation relation1 = new Relation(null, UUID.randomUUID());

		ColumnWrapper wrapper1 = new ColumnWrapper(null, relation1);

		ColumnWrapper wrapper2 = new ColumnWrapper(null, new RelationList(relation1));

		assertTrue(wrapper1.equals(wrapper2));
	}

	@Test
	public void testEqualsWithEqualArrayOf2() throws Exception
	{
		Relation relation1 = new Relation(null, UUID.randomUUID());
		Relation relation2 = new Relation(null, UUID.randomUUID());

		ColumnWrapper wrapper1 = new ColumnWrapper(null, new Relation[] { relation1, relation2 });

		ColumnWrapper wrapper2 = new ColumnWrapper(null, new RelationList(new RelationList(relation1), relation2));

		assertTrue(wrapper1.equals(wrapper2));
	}

	@Test
	public void testEqualsWithNoneEqualArrayOf1() throws Exception
	{
		ColumnWrapper wrapper1 = new ColumnWrapper(null, new Relation(null, UUID.randomUUID()));

		ColumnWrapper wrapper2 = new ColumnWrapper(null, new RelationList(new Relation(null, UUID.randomUUID())));

		assertFalse(wrapper1.equals(wrapper2));
	}

	@Test
	public void testEqualsWithNoneEqualArrayOf2() throws Exception
	{
		Relation relation1 = new Relation(null, UUID.randomUUID());
		Relation relation2 = new Relation(null, UUID.randomUUID());

		ColumnWrapper wrapper1 = new ColumnWrapper(null, new Relation[] { relation1, relation2 });

		ColumnWrapper wrapper2 = new ColumnWrapper(null, new RelationList(new RelationList(relation2), relation1));

		assertFalse(wrapper1.equals(wrapper2));
	}


}
