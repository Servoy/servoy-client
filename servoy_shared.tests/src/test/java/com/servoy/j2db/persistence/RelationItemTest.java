/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2016 Servoy BV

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

import static com.servoy.base.query.IBaseSQLCondition.ALL_DEFINED_OPERATORS;
import static com.servoy.base.query.IBaseSQLCondition.ALL_MODIFIERS;
import static com.servoy.base.query.IBaseSQLCondition.EQUALS_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.IN_OPERATOR;
import static com.servoy.base.query.IBaseSQLCondition.IS_SQL_MODIFIER;
import static com.servoy.base.query.IBaseSQLCondition.NOT_IN_OPERATOR;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;


/**
 * @author rgansevles
 *
 */
public class RelationItemTest
{

	@Test
	public void testGetValidOperator()
	{
		assertEquals(-1, RelationItem.getValidOperator("in not", ALL_DEFINED_OPERATORS, null));

		assertEquals(IN_OPERATOR, RelationItem.getValidOperator("in", ALL_DEFINED_OPERATORS, null));
		assertEquals(IN_OPERATOR, RelationItem.getValidOperator("IN", ALL_DEFINED_OPERATORS, null));
		assertEquals(NOT_IN_OPERATOR, RelationItem.getValidOperator("not in", ALL_DEFINED_OPERATORS, null));
		assertEquals(NOT_IN_OPERATOR, RelationItem.getValidOperator("not    in", ALL_DEFINED_OPERATORS, null));
		assertEquals(-1, RelationItem.getValidOperator("notin", ALL_DEFINED_OPERATORS, null));
		assertEquals(NOT_IN_OPERATOR, RelationItem.getValidOperator("not\tin", ALL_DEFINED_OPERATORS, null));
		assertEquals(-1, RelationItem.getValidOperator("not i", ALL_DEFINED_OPERATORS, null));
	}

	@Test
	public void testSqlModifier()
	{
		assertEquals(-1, RelationItem.getValidOperator("sql:=", ALL_DEFINED_OPERATORS, null));
		assertEquals(EQUALS_OPERATOR | IS_SQL_MODIFIER, RelationItem.getValidOperator("sql:=", ALL_DEFINED_OPERATORS, ALL_MODIFIERS));

	}

}
