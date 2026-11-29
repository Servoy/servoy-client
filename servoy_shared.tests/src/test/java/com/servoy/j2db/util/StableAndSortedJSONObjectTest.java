package com.servoy.j2db.util;

import java.util.Comparator;
import java.util.Iterator;

import org.json.JSONException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class StableAndSortedJSONObjectTest
{

	private final static Comparator<String> IGNORE_CASE_COMPARATOR = new Comparator<String>()
	{
		@Override
		public int compare(String o1, String o2)
		{
			return StringComparator.INSTANCE.compare(o1, o2);
		}

	};

	@Test
	public void testSortedJSONObject() throws JSONException
	{
		SortedJSONObject o = new SortedJSONObject("{}");
		assertEqualsIgnoreSpacesAndLineEndings("{\n\n\r\n\r\r\r\n\n\r\n\r\n\n\r}", o.toString(4));

		// alphabetically
		o = new SortedJSONObject("{ \"a\" : 1, \"b\" : 2, \"c\" : 2, \"d\" : 2, \"ef\" : 2, \"Geh\" : 2, \"ijkl\" : 2, \"mnopq\" : 2, \"resttuv\" : 2 }");
		assertEqualsIgnoreSpacesAndLineEndings(
			"{\"Geh\" : 2, \"a\":1,\n\"b\":2, \"c\" : 2, \"d\" : 2, \"ef\" : 2, \"ijkl\" : 2, \"mnopq\" : 2, \"resttuv\" : 2}", o.toString(4));

		o = new SortedJSONObject("{ \"ef\" : 2, \"Geh\" : 2, \"a\" : 1, \"b\" : 2, \"c\" : 2, \"d\" : 2, \"ijkl\" : 2, \"mnopq\" : 2, \"resttuv\" : 2 }");
		assertEqualsIgnoreSpacesAndLineEndings(
			"{\"Geh\" : 2, \"a\":1,\n\"b\":2, \"c\" : 2, \"d\" : 2, \"ef\" : 2, \"ijkl\" : 2, \"mnopq\" : 2, \"resttuv\" : 2}", o.toString(4));

		// add
		o.put("d_somewhereInBetween", true);
		assertEqualsIgnoreSpacesAndLineEndings(
			"{\"Geh\" : 2, \"a\":1,\n\"b\":2, \"c\" : 2, \"d\" : 2, \"d_somewhereInBetween\": true, \"ef\" : 2, \"ijkl\" : 2, \"mnopq\" : 2, \"resttuv\" : 2}",
			o.toString(4));

		// sort ignoring case
		o.setKeysComparator(IGNORE_CASE_COMPARATOR);
		assertEqualsIgnoreSpacesAndLineEndings(
			"{ \"a\":1,\n\"b\":2, \"c\" : 2, \"d\" : 2, \"d_somewhereInBetween\": true, \"ef\" : 2, \"Geh\" : 2,\"ijkl\" : 2, \"mnopq\" : 2, \"resttuv\" : 2}",
			o.toString(4));

		// remove
		o.remove("d");
		assertEqualsIgnoreSpacesAndLineEndings(
			"{ \"a\":1,\n\"b\":2, \"c\" : 2, \"d_somewhereInBetween\": true, \"ef\" : 2, \"Geh\" : 2,\"ijkl\" : 2, \"mnopq\" : 2, \"resttuv\" : 2}",
			o.toString(4));

		Iterator keys = o.keys();
		assertEquals(keys.next(), "a");
		assertEquals(keys.next(), "b");
		assertEquals(keys.next(), "c");
		assertEquals(keys.next(), "d_somewhereInBetween");
		assertEquals(keys.next(), "ef");
		assertEquals(keys.next(), "Geh");
		assertEquals(keys.next(), "ijkl");
		assertEquals(keys.next(), "mnopq");
		assertEquals(keys.next(), "resttuv");
	}

	@Test
	public void testStableKeysJSONObject() throws JSONException
	{
		StableKeysJSONObject o = new StableKeysJSONObject("{}");
		assertEqualsIgnoreSpacesAndLineEndings("{\n\n\r\n\r\r\r\n\n\r\n\r\n\n\r}", o.toString(4));

		// see that it doesn't sort alphabetically
		o = new StableKeysJSONObject("{ \"ef\" : 2, \"Geh\" : 2, \"a\" : 1, \"b\" : 2, \"c\" : 2, \"d\" : 2, \"ijkl\" : 2, \"mnopq\" : 2, \"resttuv\" : 2 }");
		assertEqualsIgnoreSpacesAndLineEndings(
			"{ \"ef\" : 2, \"Geh\" : 2, \"a\" : 1, \"b\" : 2, \"c\" : 2, \"d\" : 2, \"ijkl\" : 2, \"mnopq\" : 2, \"resttuv\" : 2 }", o.toString(4));

		// add without saying where exactly should add to the end, sorted alphabetically
		o.put("d_somewhereInBetween", true);
		assertEqualsIgnoreSpacesAndLineEndings(
			"{ \"ef\" : 2, \"Geh\" : 2, \"a\" : 1, \"b\" : 2, \"c\" : 2, \"d\" : 2, \"ijkl\" : 2, \"mnopq\" : 2, \"resttuv\" : 2 , \"d_somewhereInBetween\": true}",
			o.toString(4));
		o.put("a_somewhereInBetween", true);
		assertEqualsIgnoreSpacesAndLineEndings(
			"{ \"ef\" : 2, \"Geh\" : 2, \"a\" : 1, \"b\" : 2, \"c\" : 2, \"d\" : 2, \"ijkl\" : 2, \"mnopq\" : 2, \"resttuv\" : 2, \"a_somewhereInBetween\": true , \"d_somewhereInBetween\": true}",
			o.toString(4));

		// position newly inserted keys
		o.setKeyPositionAfter("d_somewhereInBetween", "c");
		assertEqualsIgnoreSpacesAndLineEndings(
			"{ \"ef\" : 2, \"Geh\" : 2, \"a\" : 1, \"b\" : 2, \"c\" : 2, \"d_somewhereInBetween\": true, \"d\" : 2, \"ijkl\" : 2, \"mnopq\" : 2, \"resttuv\" : 2, \"a_somewhereInBetween\": true }",
			o.toString(4));
		o.setKeyPositionAfter("a_somewhereInBetween", "d");
		assertEqualsIgnoreSpacesAndLineEndings(
			"{ \"ef\" : 2, \"Geh\" : 2, \"a\" : 1, \"b\" : 2, \"c\" : 2, \"d_somewhereInBetween\": true, \"d\" : 2, \"a_somewhereInBetween\": true, \"ijkl\" : 2, \"mnopq\" : 2, \"resttuv\" : 2 }",
			o.toString(4));

		// remove
		o.remove("d_somewhereInBetween");
		assertEqualsIgnoreSpacesAndLineEndings(
			"{ \"ef\" : 2, \"Geh\" : 2, \"a\" : 1, \"b\" : 2, \"c\" : 2, \"d\" : 2, \"a_somewhereInBetween\": true, \"ijkl\" : 2, \"mnopq\" : 2, \"resttuv\" : 2 }",
			o.toString(4));
		o.put("d_somewhereInBetween", true);
		assertEqualsIgnoreSpacesAndLineEndings(
			"{ \"ef\" : 2, \"Geh\" : 2, \"a\" : 1, \"b\" : 2, \"c\" : 2, \"d\" : 2, \"a_somewhereInBetween\": true, \"ijkl\" : 2, \"mnopq\" : 2, \"resttuv\" : 2, \"d_somewhereInBetween\": true }",
			o.toString(4));

		Iterator< ? > keys = o.keys();
		assertEquals(keys.next(), "ef");
		assertEquals(keys.next(), "Geh");
		assertEquals(keys.next(), "a");
		assertEquals(keys.next(), "b");
		assertEquals(keys.next(), "c");
		assertEquals(keys.next(), "d");
		assertEquals(keys.next(), "a_somewhereInBetween");
		assertEquals(keys.next(), "ijkl");
		assertEquals(keys.next(), "mnopq");
		assertEquals(keys.next(), "resttuv");
		assertEquals(keys.next(), "d_somewhereInBetween");

		// add to initially empty obj
		o = new StableKeysJSONObject("{}");
		o.put("a", "m");
		assertEqualsIgnoreSpacesAndLineEndings("{\"a\" : \"m\"}", o.toString(4));

	}

	private void assertEqualsIgnoreSpacesAndLineEndings(String s1, String s2)
	{
		String s11 = s1, s22 = s2;
		if (s1 != null) s11 = s1.replaceAll(" ", "").replaceAll("\\r\\n", "").replaceAll("\\n", "").replaceAll("\\r", "");
		if (s2 != null) s22 = s2.replaceAll(" ", "").replaceAll("\\r\\n", "").replaceAll("\\n", "").replaceAll("\\r", "");

		assertEquals( 0, StringComparator.INSTANCE.compare(s11, s22),"Comparing '" + s1 + "' with '" + s2 + "'");
	}

}
