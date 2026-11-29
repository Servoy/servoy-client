package com.servoy.j2db.dataprocessing;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * @author jcompagner
 *
 */
public class CustomValueListTest
{
	@Test
	public void testHandleRowDataArraySize1() throws Exception
	{
		Object[] data = new Object[] { "test" };

		Object[] returnValue = CustomValueList.processRow(data, 1, 1); // display and return are both on the first
		assertEquals(data[0], returnValue[0]);
		assertNull(returnValue[1]);
		assertNull(returnValue[2]);

		returnValue = CustomValueList.processRow(data, 2, 2); // display and return are both on the second
		assertNull(returnValue[0]);
		assertEquals(data[0], returnValue[1]);
		assertNull(returnValue[2]);

		returnValue = CustomValueList.processRow(data, 4, 4); // display and return are both on the second
		assertNull(returnValue[0]);
		assertNull(returnValue[1]);
		assertEquals(data[0], returnValue[2]);
	}

	@Test
	public void testHandleRowDataArraySize2() throws Exception
	{
		Object[] data = new Object[] { "test", "test2" };

		Object[] returnValue = CustomValueList.processRow(data, 1, 2); // display first and return second
		assertEquals(data[0], returnValue[0]);
		assertEquals(data[1], returnValue[1]);
		assertNull(returnValue[2]);

		returnValue = CustomValueList.processRow(data, 1, 4); // display first and return third.
		assertEquals(data[0], returnValue[0]);
		assertNull(returnValue[1]);
		assertEquals(data[1], returnValue[2]);

		returnValue = CustomValueList.processRow(data, 2, 4); // display second and return third.
		assertNull(returnValue[0]);
		assertEquals(data[0], returnValue[1]);
		assertEquals(data[1], returnValue[2]);


	}

	@Test
	public void testHandleRowDataArraySize3() throws Exception
	{
		Object[] data = new Object[] { "test", "test2", "test3" };

		Object[] returnValue = CustomValueList.processRow(data, 3, 4); // display first,second and return third
		assertEquals(data[0], returnValue[0]);
		assertEquals(data[1], returnValue[1]);
		assertEquals(data[2], returnValue[2]);

		returnValue = CustomValueList.processRow(data, 5, 2); // display first,third and return second
		assertEquals(data[0], returnValue[0]);
		assertEquals(data[1], returnValue[1]);
		assertEquals(data[2], returnValue[2]);

		returnValue = CustomValueList.processRow(data, 6, 1); // display second,third and return first
		assertEquals(data[0], returnValue[0]);
		assertEquals(data[1], returnValue[1]);
		assertEquals(data[2], returnValue[2]);

		returnValue = CustomValueList.processRow(data, 7, 7); // everything
		assertEquals(data[0], returnValue[0]);
		assertEquals(data[1], returnValue[1]);
		assertEquals(data[2], returnValue[2]);

	}
}
