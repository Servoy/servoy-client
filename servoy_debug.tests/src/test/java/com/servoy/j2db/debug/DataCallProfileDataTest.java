package com.servoy.j2db.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DataCallProfileDataTest
{
	@Test
	void timeIsEndMinusStart()
	{
		DataCallProfileData data = new DataCallProfileData("Query", "db:/server", "tid", 100, 175, "select 1", "[1]", 3);
		assertEquals(75, data.getTime());
		assertEquals("Query", data.getName());
		assertEquals("db:/server", data.getDatasource());
		assertEquals("tid", data.getTransactionId());
		assertEquals("select 1", data.getQuery());
		assertEquals("[1]", data.getArgumentString());
		assertEquals(3, data.getCount());
	}

	@Test
	void toXmlWithTransactionId()
	{
		DataCallProfileData data = new DataCallProfileData("Query", "ds", "tid", 1, 11, "q", "a", 1);
		StringBuilder sb = new StringBuilder();
		data.toXML(sb);
		assertEquals("<sqlprofiledata name=\"Query\" datasource=\"ds\" time=\"10\" query=\"q\" argumentString=\"a\" transactionid=\"tid\"/>",
			sb.toString());
	}

	@Test
	void toXmlWithoutTransactionIdOmitsAttribute()
	{
		DataCallProfileData data = new DataCallProfileData("Query", "ds", null, 1, 2, "q", "a", 1);
		StringBuilder sb = new StringBuilder();
		data.toXML(sb);
		assertEquals("<sqlprofiledata name=\"Query\" datasource=\"ds\" time=\"1\" query=\"q\" argumentString=\"a\"/>", sb.toString());
	}
}
