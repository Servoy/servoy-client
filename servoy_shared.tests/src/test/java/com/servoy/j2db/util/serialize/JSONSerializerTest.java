package com.servoy.j2db.util.serialize;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class JSONSerializerTest
{
	@Test
	public void testStringSerialization() throws Exception
	{
		String testString = "";
		JSONConverter converter = new JSONConverter();
		String json = converter.convertToJSON(testString);
		String converted = converter.convertFromJSON(json).toString();
		assertEquals(testString, converted);

		testString = null;
		converter = new JSONConverter();
		json = converter.convertToJSON(testString);
		assertNull(converter.convertFromJSON(json));

		testString = "\"";
		converter = new JSONConverter();
		json = converter.convertToJSON(testString);
		converted = converter.convertFromJSON(json).toString();
		assertEquals(testString, converted);

		testString = "test1";
		converter = new JSONConverter();
		json = converter.convertToJSON(testString);
		converted = converter.convertFromJSON(json).toString();
		assertEquals(testString, converted);

		testString = "c:/test1/test2";
		json = converter.convertToJSON(testString);
		converted = converter.convertFromJSON(json).toString();
		assertEquals(testString, converted);
	}

	@Test
	public void testArraySerialization() throws Exception
	{
		Object[] array = new Object[] { "test1", "c:/test1/test2", "\"" };
		JSONConverter converter = new JSONConverter();
		String json = converter.convertToJSON(array);
		Object[] converted = (Object[])converter.convertFromJSON(json);
		assertEquals(array.length, converted.length);
		assertEquals(array[0], converted[0]);
		assertEquals(array[1], converted[1]);
	}

	@Test
	public void testByteArraySerialization() throws Exception
	{
		Object[] array = new Object[] { "bytes", new byte[] { 1, 2, 3 } };
		JSONConverter converter = new JSONConverter();
		String json = converter.convertToJSON(array);
		Object[] converted = (Object[])converter.convertFromJSON(json);
		assertEquals(array.length, converted.length);
		assertEquals(array[0], converted[0]);
		assertNotNull(converted[1]);
		assertTrue(converted[1] instanceof byte[]);
		assertEquals(3, ((byte[])converted[1]).length);
		assertEquals(2, ((byte[])converted[1])[1]);
	}
}
