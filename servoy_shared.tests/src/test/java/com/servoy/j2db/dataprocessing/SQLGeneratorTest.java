/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2020 Servoy BV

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

package com.servoy.j2db.dataprocessing;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * @author rgansevles
 *
 */
public class SQLGeneratorTest
{
	@Test
	public void testIsSelectQuery()
	{
		assertFalse(SQLGenerator.isSelectQuery(null));
		assertFalse(SQLGenerator.isSelectQuery("bla"));
		assertTrue(SQLGenerator.isSelectQuery("select * from tab"));
	}

	@Test
	public void testIsSelectQuery_CaseInsensitive()
	{
		assertFalse(SQLGenerator.isSelectQuery("BLA"));
		assertTrue(SQLGenerator.isSelectQuery("Select * from tab"));
		assertTrue(SQLGenerator.isSelectQuery("select * FROM tab"));
	}

	@Test
	public void testIsSelectQuery_WordsMustBeWhole()
	{
		assertFalse(SQLGenerator.isSelectQuery("selectme * from tab"));
		assertFalse(SQLGenerator.isSelectQuery("meselect * from tab"));
		assertFalse(SQLGenerator.isSelectQuery("select * xfrom tab"));
		assertFalse(SQLGenerator.isSelectQuery("withme select * fromx tab"));
		assertFalse(SQLGenerator.isSelectQuery("mewith select * fromx tab"));
		assertFalse(SQLGenerator.isSelectQuery("medeclare select * from tab"));
		assertFalse(SQLGenerator.isSelectQuery("declareme select * from tab"));
	}

	@Test
	public void testIsSelectQuery_WhitespacingIsIgnored()
	{
		assertTrue(SQLGenerator.isSelectQuery("    select * from tab"));
		assertTrue(SQLGenerator.isSelectQuery(" \r\n   select * \r\nfrom\r\n tab"));
		assertFalse(SQLGenerator.isSelectQuery("    sel ect * from tab"));
	}

	@Test
	public void testIsSelectQuery_WithClause()
	{
		assertTrue(SQLGenerator.isSelectQuery("WITH employee AS (SELECT * FROM Employees) SELECT * FROM employee WHERE ID < 20"));
		assertTrue(SQLGenerator.isSelectQuery("\r\n  WITH employee AS (SELECT * FROM Employees)\r\nSELECT * FROM employee WHERE ID < 20\r\n"));
	}

	@Test
	public void testIsSelectQuery_DeclareStatement()
	{
		assertTrue(SQLGenerator.isSelectQuery("DECLARE @COURSE_ID Int = 1 SELECT * from Guru99 where Tutorial_id = @COURSE_ID"));
		assertTrue(SQLGenerator.isSelectQuery("\r \n DECLARE @COURSE_ID Int = 1 \r\nSELECT * from Guru99 where Tutorial_id = @COURSE_ID"));
	}

	@Test
	public void testIsSelectQuery_FromRequired()
	{
		assertFalse(SQLGenerator.isSelectQuery("select * off tab"));
		assertFalse(SQLGenerator.isSelectQuery("WITH employee AS SELECT BLA"));
		assertFalse(SQLGenerator.isSelectQuery("DECLARE @COURSE_ID Int = 1 SELECT BLA"));
	}
}
