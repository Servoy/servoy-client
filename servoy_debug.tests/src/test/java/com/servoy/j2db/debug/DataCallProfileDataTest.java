package com.servoy.j2db.debug;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;

class DataCallProfileDataTest
{
	private static String toXml(DataCallProfileData data)
	{
		StringBuilder sb = new StringBuilder();
		data.toXML(sb);
		return sb.toString();
	}

	private static Element parse(String xml) throws Exception
	{
		return DocumentBuilderFactory.newInstance().newDocumentBuilder()
			.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))).getDocumentElement();
	}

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

	@Nested
	class XmlEscaping
	{
		private static final String QUERY = "select * from t where a < 1 and b > 2 and c = \"x\" and d = 'y' & e";

		@Test
		void queryWithSpecialCharactersIsEscapedInAttribute()
		{
			String xml = toXml(new DataCallProfileData("Query", "ds", null, 1, 2, QUERY, "a", 1));
			assertAll(
				() -> assertTrue(
					xml.contains("query=\"select * from t where a &lt; 1 and b &gt; 2 and c = &quot;x&quot; and d = &apos;y&apos; &amp; e\""), xml),
				() -> assertFalse(xml.contains(QUERY), "raw query must not appear in the output: " + xml));
		}

		@Test
		void everyStringAttributeRoundTripsThroughXmlParser() throws Exception
		{
			String name = "Na<me>";
			String datasource = "db:/srv?\"a\"&b";
			String args = "[it's, <x>, \"y\", a&b]";
			String transactionId = "tx&<\"'>";
			Element element = parse(toXml(new DataCallProfileData(name, datasource, transactionId, 5, 12, QUERY, args, 1)));
			assertAll(
				() -> assertEquals("sqlprofiledata", element.getTagName()),
				() -> assertEquals(name, element.getAttribute("name")),
				() -> assertEquals(datasource, element.getAttribute("datasource")),
				() -> assertEquals("7", element.getAttribute("time")),
				() -> assertEquals(QUERY, element.getAttribute("query")),
				() -> assertEquals(args, element.getAttribute("argumentString")),
				() -> assertEquals(transactionId, element.getAttribute("transactionid")));
		}

		@Test
		void nullStringValuesStillPrintNull()
		{
			assertEquals("<sqlprofiledata name=\"null\" datasource=\"null\" time=\"0\" query=\"null\" argumentString=\"null\"/>",
				toXml(new DataCallProfileData(null, null, null, 3, 3, null, null, 0)));
		}
	}
}
