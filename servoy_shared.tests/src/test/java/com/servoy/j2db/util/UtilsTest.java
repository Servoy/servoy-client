package com.servoy.j2db.util;

import static java.util.Arrays.asList;
import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import org.apache.commons.codec.binary.Base64;
import org.mozilla.javascript.Wrapper;

import com.servoy.base.util.DataSourceUtilsBase;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.util.AliasKeyMap.AliasGetter;

/**
 * @author joas
 * @author sandor
 *
 */
public class UtilsTest
{
	@Test
	public void testEqualObjects()
	{
		// Strings
		assertTrue(Utils.equalObjects("Servoy", "Servoy"));
		assertTrue(Utils.equalObjects(new TestWrapper("Servoy"), "Servoy"));
		assertTrue(Utils.equalObjects("Servoy", new TestWrapper("Servoy")));
		assertTrue(Utils.equalObjects(new TestWrapper("Servoy"), new TestWrapper("Servoy")));

		assertFalse(Utils.equalObjects("Servoy", "servoy"));
		assertFalse(Utils.equalObjects(new TestWrapper("Servoy"), "servoy"));
		assertFalse(Utils.equalObjects("Servoy", new TestWrapper("servoy")));
		assertFalse(Utils.equalObjects(new TestWrapper("Servoy"), new TestWrapper("servoy")));

		assertFalse(Utils.equalObjects("servoy", "Servoy"));
		assertFalse(Utils.equalObjects("servoy", "Servoy", false));
		assertTrue(Utils.equalObjects("servoy", "Servoy", true));
		assertTrue(Utils.equalObjects("Servoy", new TestWrapper("servoy"), true));

		// Booleans
		assertTrue(Utils.equalObjects(Boolean.TRUE, Boolean.valueOf(true)));
		assertTrue(Utils.equalObjects(Boolean.FALSE, Boolean.valueOf(false)));
		assertFalse(Utils.equalObjects(Boolean.valueOf(true), Boolean.valueOf(false)));

		assertTrue(Utils.equalObjects(new TestWrapper(Boolean.TRUE), Boolean.valueOf(true)));
		assertTrue(Utils.equalObjects(Boolean.FALSE, new TestWrapper(Boolean.valueOf(false))));
		assertFalse(Utils.equalObjects(new TestWrapper(Boolean.valueOf(true)), new TestWrapper(Boolean.valueOf(false))));

		// Bytes
		// Testing this is more of a Java test

		// Shorts
		// Testing this is more of a Java test

		// Integers
		assertTrue(Utils.equalObjects(Integer.valueOf(123), Integer.valueOf(123)));
		assertTrue(Utils.equalObjects(Integer.valueOf(-123), Integer.valueOf(-123)));
		assertFalse(Utils.equalObjects(Integer.valueOf(123), Integer.valueOf(124)));
		assertFalse(Utils.equalObjects(Integer.valueOf(123), Integer.valueOf(-123)));
		assertFalse(Utils.equalObjects(Integer.valueOf(-123), Integer.valueOf(-122)));

		assertTrue(Utils.equalObjects(new TestWrapper(Integer.valueOf(123)), Integer.valueOf(123)));
		assertTrue(Utils.equalObjects(Integer.valueOf(-123), new TestWrapper(Integer.valueOf(-123))));
		assertFalse(Utils.equalObjects(Integer.valueOf(123), new TestWrapper(Integer.valueOf(124))));
		assertFalse(Utils.equalObjects(Integer.valueOf(123), new TestWrapper(Integer.valueOf(-123))));
		assertFalse(Utils.equalObjects(new TestWrapper(Integer.valueOf(-123)), new TestWrapper(Integer.valueOf(-122))));

		// Longs
		// Testing this is more of a Java test

		// Floats - use float literals to avoid deprecated new Float(double)
		assertTrue(Utils.equalObjects(Float.valueOf(10.1f), Float.valueOf(10.1f)));
		assertTrue(Utils.equalObjects(Float.valueOf(99999999.9f), Float.valueOf(99999999.9f)));
		assertTrue(Utils.equalObjects(Float.valueOf(-10.1f), Float.valueOf(-10.1f)));
		assertTrue(Utils.equalObjects(Float.valueOf(-99999999.9f), Float.valueOf(-99999999.9f)));

		assertTrue(Utils.equalObjects(Float.valueOf(10.01f), Float.valueOf(10.01f), 1e-2d));
		assertTrue(Utils.equalObjects(Float.valueOf(10.0011f), Float.valueOf(10.0019f), 1e-2d));
		assertTrue(Utils.equalObjects(Float.valueOf(10.0019f), Float.valueOf(10.0011f), 1e-2d));
		assertTrue(Utils.equalObjects(Float.valueOf(0f), Float.valueOf(-0.0000014305115f), 0.001d));
		assertTrue(Utils.equalObjects(Float.valueOf(0f), Float.valueOf(0.0000014305115f), 0.001d));
		assertTrue(Utils.equalObjects(Float.valueOf(-0.0000014305115f), Float.valueOf(0f), 0.001d));
		assertTrue(Utils.equalObjects(Float.valueOf(0.0000014305115f), Float.valueOf(0f), 0.001d));
		assertTrue(Utils.equalObjects(Float.valueOf(99999999.9f), Float.valueOf(99999999.9f), 1e-2d));
		assertTrue(Utils.equalObjects(Float.valueOf(-10.1f), Float.valueOf(-10.1f)));
		assertTrue(Utils.equalObjects(Float.valueOf(-99999999.9f), Float.valueOf(-99999999.9f)));

		assertTrue(Utils.equalObjects(Float.valueOf(-0.0000014305115f), Float.valueOf(0.0000014305115f), 0.01d));
		assertTrue(Utils.equalObjects(Float.valueOf(0.0000014305115f), Float.valueOf(-0.0000014305115f), 0.01d));

		assertTrue(Utils.equalObjects(Float.valueOf(0.000001f), Float.valueOf(0.000000001f), 0.01d));
		assertTrue(Utils.equalObjects(Float.valueOf(0.000000001f), Float.valueOf(0.000001f), 0.01d));

		assertTrue(Utils.equalObjects(Long.valueOf(7925685771357952535l), BigDecimal.valueOf(7925685771357952535l)));
		assertFalse(Double.valueOf(7925685771357952535l).longValue() == BigDecimal.valueOf(7925685771357952535l).longValue());
		assertFalse(Utils.equalObjects(Double.valueOf(7925685771357952535l), BigDecimal.valueOf(7925685771357952535l)));
		assertTrue(Utils.equalObjects(Double.valueOf(124.620000000005), new BigDecimal(124.62)));
		assertTrue(Utils.equalObjects(new BigDecimal(124.620000000005), new BigDecimal(124.62)));
		assertTrue(Utils.equalObjects(new BigDecimal(124.62), new BigDecimal(124.620000000005)));
		assertTrue(Utils.equalObjects(Double.valueOf(124.620000000005), Double.valueOf(124.62)));
		assertTrue(Utils.equalObjects(Double.valueOf(1.0), BigDecimal.valueOf(1.0)));
		assertTrue(Utils.equalObjects(Long.valueOf(1), BigDecimal.valueOf(1.0)));
		assertFalse(Utils.equalObjects(Long.valueOf(1), BigDecimal.valueOf(1.1)));

		assertTrue(Utils.equalObjects(Double.valueOf(1 + Utils.DEFAULT_EQUALS_PRECISION), Double.valueOf(1 + Utils.DEFAULT_EQUALS_PRECISION)));
		assertFalse(Utils.equalObjects(Double.valueOf(1 + Utils.DEFAULT_EQUALS_PRECISION + Utils.DEFAULT_EQUALS_PRECISION),
			Double.valueOf(1 + Utils.DEFAULT_EQUALS_PRECISION)));
		assertFalse(Utils.equalObjects(Double.valueOf(1), Double.valueOf(1 + Utils.DEFAULT_EQUALS_PRECISION)));
		assertTrue(Utils.equalObjects(Double.valueOf(1), Double.valueOf(1 + Utils.DEFAULT_EQUALS_PRECISION - Utils.DEFAULT_EQUALS_PRECISION / 10)));

		assertTrue(Utils.equalObjects(new BigDecimal(1 + Utils.DEFAULT_EQUALS_PRECISION), Double.valueOf(1 + Utils.DEFAULT_EQUALS_PRECISION)));
		assertFalse(Utils.equalObjects(new BigDecimal(1 + Utils.DEFAULT_EQUALS_PRECISION + Utils.DEFAULT_EQUALS_PRECISION),
			Double.valueOf(1 + Utils.DEFAULT_EQUALS_PRECISION)));
		assertFalse(Utils.equalObjects(new BigDecimal(1), Double.valueOf(1 + Utils.DEFAULT_EQUALS_PRECISION)));
		assertTrue(Utils.equalObjects(new BigDecimal(1), Double.valueOf(1 + Utils.DEFAULT_EQUALS_PRECISION - Utils.DEFAULT_EQUALS_PRECISION / 10)));

		// UUID byte arrays
		UUID randomUUID = UUID.randomUUID();
		assertTrue(Utils.equalObjects(randomUUID.toBytes(), randomUUID.toBytes(), 0, true));

//		for (int i = -100; i <= 100; i++)
//		{
//			assertEquals("Failed for i == " + i, (i > -100 && i < 100), Utils.equalObjects(Float.valueOf(10f), Float.valueOf(10 + i), 1e+2d));
//		}

		// Doubles
		// Testing this is more of a Java test
	}

	public class TestWrapper implements Wrapper
	{
		protected Object wrappedObject = null;

		TestWrapper(Object something)
		{
			wrappedObject = something;
		}

		public Object unwrap()
		{
			return wrappedObject;
		}
	}

	@Test
	public void testgetAsInteger()
	{
		assertEquals(Utils.getAsInteger("", false), 0);
		assertEquals(Utils.getAsInteger("0", true), 0);
		assertEquals(Utils.getAsInteger("1", true), 1);
		assertEquals(Utils.getAsInteger("-1", true), -1);
		assertEquals(Utils.getAsInteger("0001", true), 1);
		assertEquals(Utils.getAsInteger("000100", true), 100);
		assertEquals(Utils.getAsInteger("1.0", true), 1);
		assertEquals(Utils.getAsInteger("1.1", true), 1);
		assertEquals(Utils.getAsInteger("1.1a", false), 0);
		assertEquals(Utils.getAsInteger("1,0", true), 1);
		assertEquals(Utils.getAsInteger("1,a", false), 0);
		assertEquals(Utils.getAsInteger("a", false), 0);
		assertEquals(Utils.getAsInteger("12a", false), 0);
		assertEquals(Utils.getAsInteger("1.2E3", true), 1200);
		assertEquals(Utils.getAsInteger("1.2E-3", false), 0);
		assertEquals(Utils.getAsInteger(" 100", true), 100);

		Object o = new Object();
		assertEquals(Utils.getAsInteger(o), 0);
	}

	@Test
	public void testgetAsLong()
	{
		assertEquals(Utils.getAsLong("", false), 0);
		assertEquals(Utils.getAsLong("0", true), 0);
		assertEquals(Utils.getAsLong("1", true), 1);
		assertEquals(Utils.getAsLong("-1", true), -1);
		assertEquals(Utils.getAsLong("0001", true), 1);
		assertEquals(Utils.getAsLong("000100", true), 100);
		assertEquals(Utils.getAsLong("1.0", true), 1);
		assertEquals(Utils.getAsLong("1.1", true), 1);
		assertEquals(Utils.getAsLong("1.1a", false), 0);
		assertEquals(Utils.getAsLong("1,0", true), 1);
		assertEquals(Utils.getAsLong("1,a", false), 0);
		assertEquals(Utils.getAsLong("a", false), 0);
		assertEquals(Utils.getAsLong("12a", false), 0);
		assertEquals(Utils.getAsLong("1.2E3", true), 1200);
		assertEquals(Utils.getAsLong("1.2E-3", true), 0);
		assertEquals(Utils.getAsLong(" 100", true), 100);

		Object o = new Object();
		assertEquals(Utils.getAsInteger(o), 0);
	}

	@Test
	public void testgetAsDouble()
	{
		assertTrue(Utils.getAsDouble("", false) == 0);
		assertTrue(Utils.getAsDouble("0", true) == 0);
		assertTrue(Utils.getAsDouble("1", true) == 1);
		assertTrue(Utils.getAsDouble("-1", true) == -1);
		assertTrue(Utils.getAsDouble("0001", true) == 1);
		assertTrue(Utils.getAsDouble("000100", true) == 100);
		assertTrue(Utils.getAsDouble("1.0", true) == 1);
		assertTrue(Utils.getAsDouble("1.1", true) == 1.1);
		assertTrue(Utils.getAsDouble("1.0000001", true) == 1.0000001);
		assertTrue(Utils.getAsDouble("1.1.1", false) == 0);
		assertTrue(Utils.getAsDouble("1.1a", false) == 0);
		assertTrue(Utils.getAsDouble("1,0", true) == 1);
		assertTrue(Utils.getAsDouble("1,a", false) == 0);
		assertTrue(Utils.getAsDouble("a", false) == 0);
		assertTrue(Utils.getAsDouble("12a", false) == 0);
		assertTrue(Utils.getAsDouble("1.22222E3", true) == 1222.22);
		assertTrue(Utils.getAsDouble("1.22222E3", true) == 1.22222E3);
		assertTrue(Utils.getAsDouble("1.2E-3", true) == 0.0012);
	}

	@Test
	public void testgetAsBoolean()
	{
		assertFalse(Utils.getAsBoolean(""));
		assertFalse(Utils.getAsBoolean("x"));
		assertFalse(Utils.getAsBoolean("false"));
		//assertFalse(Utils.getAsBoolean("talse"));

		assertTrue(Utils.getAsBoolean("true"));
		assertTrue(Utils.getAsBoolean("TRUE"));
	}

	@Test
	public void testStringEquals()
	{
		assertTrue(Utils.stringSafeEquals(null, null));
		assertTrue(Utils.stringSafeEquals("", ""));
		assertTrue(Utils.stringSafeEquals("a", "a"));
		assertFalse(Utils.stringSafeEquals("a", "b"));
		assertFalse(Utils.stringSafeEquals("", "b"));
		assertFalse(Utils.stringSafeEquals("a", ""));
		assertFalse(Utils.stringSafeEquals(null, ""));
		assertFalse(Utils.stringSafeEquals("", null));
	}

	@Test
	public void testFormatNumber()
	{
		Locale locale_en = new Locale("en");
		Locale locale_nl = new Locale("nl");

		assertEquals(Utils.formatNumber(locale_en, null, null), "0");
		assertEquals(Utils.formatNumber(locale_en, "", ""), "0");
		assertEquals(Utils.formatNumber(locale_en, "0", "0"), "0");
		assertEquals(Utils.formatNumber(locale_en, "3456", "1"), "3,456.0");
		assertEquals(Utils.formatNumber(locale_nl, "3456", "1"), "3.456,0");
	}

	@Test
	public void testFormatTime()
	{
		Locale loc = Locale.getDefault();
		TimeZone tz = TimeZone.getDefault();
		try
		{
			Locale.setDefault(new Locale("en"));
			TimeZone.setDefault(TimeZone.getTimeZone("CET"));
			assertEquals(Utils.formatTime(0, null), "1970.01.01 AD at 12:00:00 GMT");
			assertEquals(Utils.formatTime(1000, null), "1970.01.01 AD at 12:00:01 GMT");
			assertEquals(Utils.formatTime(30000000000000L, null), "2920.08.30 AD at 07:20:00 CEST");
			assertEquals(Utils.formatTime(30000000000000L, "HH"), "07");
		}
		finally
		{
			Locale.setDefault(loc);
			TimeZone.setDefault(tz);
		}
	}

	@Test
	public void testParseJSExpression()
	{
		assertEquals("hello world", Utils.parseJSExpression("'hello world'"));
		assertEquals("hello world", Utils.parseJSExpression("'hello world'   "));
		assertEquals("hello world", Utils.parseJSExpression("   'hello world'"));
		assertNull(Utils.parseJSExpression("hello"));
		assertEquals(Boolean.TRUE, Utils.parseJSExpression("true"));
		assertEquals(Utils.parseJSExpression("false"), Boolean.FALSE);
		assertEquals(Boolean.FALSE, Utils.parseJSExpression("false     \t"));
		assertEquals(Double.valueOf(0d), Utils.parseJSExpression("0"));
		assertEquals(Double.valueOf(1.000003d), Utils.parseJSExpression("1.000003"));
		assertEquals("truex", Utils.parseJSExpression("'truex'"));
		assertEquals("true", Utils.parseJSExpression("'true'"));
		assertNull(Utils.parseJSExpression("'true"));
		assertEquals("true", Utils.parseJSExpression("\"true\""));
		assertNull(Utils.parseJSExpression("'bla\""));
		assertNull(Utils.parseJSExpression("\"bla'"));

		// test 2 param version of parseJSExpression
		assertEquals("hello world", Utils.parseJSExpression("'hello world'", Types.VARCHAR));
		assertEquals("hello world", Utils.parseJSExpression("'hello world'   ", IColumnTypes.TEXT));
		assertNull(Utils.parseJSExpression("hello world", IColumnTypes.TEXT));
		assertEquals("3", Utils.parseJSExpression("'3'", IColumnTypes.TEXT));
		assertNull(Utils.parseJSExpression("'3'", IColumnTypes.MEDIA));
		assertNull(Utils.parseJSExpression("01.01.2013", IColumnTypes.DATETIME));
		assertEquals(Double.valueOf(0.1d), Utils.parseJSExpression("0.1", IColumnTypes.NUMBER));
		assertNull(Utils.parseJSExpression("0.1", IColumnTypes.INTEGER));
		assertEquals(Boolean.FALSE, Utils.parseJSExpression("false", Types.BOOLEAN));
		assertNull(Utils.parseJSExpression("1", Types.BOOLEAN));
		assertEquals(Boolean.FALSE, Utils.parseJSExpression("false", IColumnTypes.INTEGER));

	}

	@Test
	public void testGetDotQualitfied()
	{
		assertEquals(Utils.getDotQualitfied("a"), "a");
		assertEquals(Utils.getDotQualitfied("a", "b"), "a.b");
		assertEquals(Utils.getDotQualitfied("a", "b", "c"), "a.b.c");
	}

	@Test
	public void testFormatDate()
	{
		Locale loc = Locale.getDefault();
		TimeZone tz = TimeZone.getDefault();
		try
		{
			Locale.setDefault(new Locale("en"));
			TimeZone.setDefault(TimeZone.getTimeZone("CET"));
/*
 * If formatDate fails, it should return null, but it doesn't
 *
 * assertEquals(Utils.formatDate("", "dd/mm/yyyy").toString(),null); assertEquals(Utils.formatDate(null, "dd/mm/yyyy").toString(),null);
 */
			assertEquals(172732080000l, Utils.parseDate("23-06-1975 6:08 AM", "dd-MM-yyyy hh:mm a").getTime());
			assertEquals(172710000000l, Utils.parseDate("23-06-1975", "dd-MM-yyyy").getTime());
			assertEquals(-62135773200000l, Utils.parseDate("1-%%-1-%%-1", "dd-%%-MM-%%-yyyy").getTime());
		}
		finally
		{
			Locale.setDefault(loc);
			TimeZone.setDefault(tz);
		}

	}

	@Test
	public void testStringReplaceExact()
	{
		assertEquals("b jan blok is b programmer b", Utils.stringReplaceExact("a jan blok is a programmer a", "a", "b"));
		assertEquals("Set Field [Specify (Field)] [globals.g_LastName] ['']",
			Utils.stringReplaceExact("Set Field [Specify (Field)] [g_LastName] ['']", "g_LastName", "globals.g_LastName"));
	}

	@Test
	public void testStringReplace()
	{
		assertEquals(Utils.stringReplace("", "a", "b"), "");
		assertEquals(Utils.stringReplace("", "", "b"), "");
		assertEquals(Utils.stringReplace(null, "", "b"), null);
		assertEquals(Utils.stringReplace("this is a test", "", "b"), "this is a test");
		assertEquals(Utils.stringReplace("this is a test", null, "b"), "this is a test");
		assertEquals(Utils.stringReplace("this is a test", "a", null), "this is null test");

		assertEquals(Utils.stringReplace("a jan blok is a programmer a", "a", "b"), "b jbn blok is b progrbmmer b");
		assertEquals(Utils.stringReplace("A jan blok is a progrAmmer a", "A", "b"), "b jan blok is a progrbmmer a");
		assertEquals(Utils.stringReplace("a jan blok is a programmer a", " ", ""), "ajanblokisaprogrammera");
		assertEquals(Utils.stringReplace("a jan blok is a programmer a", " blok is ", " "), "a jan a programmer a");

		assertEquals(Utils.stringReplace("aaa", "a", "b", 0), "baa");
		assertEquals(Utils.stringReplace("this is a test", "s", "<ex-s>", 1), "this i<ex-s> a test");
		assertEquals("bar", Utils.stringReplace("foo/bar", "foo/", ""));
	}

	@Test
	public void testStringReplaceCaseInsensitiveSearch()
	{
		assertEquals(Utils.stringReplace("a jan blok is a programmer a", "a", "b"), "b jbn blok is b progrbmmer b");
		assertEquals(Utils.stringReplaceCaseInsensitiveSearch("A jan blok is a progrAmmer a", "A", "b"), "b jbn blok is b progrbmmer b");
	}

	@Test
	public void testStringReplaceRecursive()
	{
		assertEquals(Utils.stringReplaceRecursive("abbbbbb", "ab", "ba"), "bbbbbba");
	}

	@Test
	@SuppressWarnings("deprecation")
	public void testAscToHtml()
	{
		assertEquals(Utils.escapeMarkup(null), null);
		assertEquals(Utils.escapeMarkup("").toString(), "");
		assertEquals(Utils.escapeMarkup("\"").toString(), "&quot;");
		assertEquals(Utils.escapeMarkup("&quot;").toString(), "&amp;quot;");
	}

	@Test
	public void testGetAsFloat()
	{
		assertTrue(Utils.getAsFloat("") == (float)0.0);
		assertTrue(Utils.getAsFloat(null) == (float)0.0);
		assertTrue(Utils.getAsFloat("1") == (float)1.0);
	}

	@Test
	public void testCountNumbers()
	{
		assertEquals(Utils.countNumbers(null), 0);
		assertEquals(Utils.countNumbers(""), 0);
		assertEquals(Utils.countNumbers("123"), 1);
		assertEquals(Utils.countNumbers("1 b2b 3"), 3);
		assertEquals(Utils.countNumbers("1,2"), 1);
		assertEquals(Utils.countNumbers("1.2"), 1);
		assertEquals(Utils.countNumbers("abc"), 0);
		//assertEquals(Utils.countNumbers("1.3E3"),1);
	}

	@Test
	public void testFindLastNumber()
	{
		assertEquals(Utils.findLastNumber(null), null);
		assertEquals(Utils.findLastNumber(""), "");
		assertEquals(Utils.findLastNumber("1 b22b"), "22");
		//assertEquals(Utils.findLastNumber("1.2E2"),"1.2E2");
	}

	@Test
	public void testFindNumber()
	{
		assertEquals(Utils.findNumber(null), null);
		assertEquals(Utils.findNumber(""), "");
		assertEquals(Utils.findNumber("1"), "1");
		assertEquals(Utils.findNumber("a122a"), "122");
		assertEquals(Utils.findNumber("aa"), "");
		assertEquals(Utils.findNumber("1 2 3"), "1");
		//assertEquals(Utils.findNumber("1.3E3"),"1.3E3");
	}

	@Test
	public void testArrayInsert()
	{
		String[] array = new String[] { "aap", "noot", "mies" };
		assertNull(Utils.arrayInsert(null, null, 0, 0));
		assertEquals(12, Utils.arrayInsert(array, null, 5, 7).length);
		assertEquals(12, Utils.arrayInsert(null, array, 5, 7).length);
		assertTrue(Utils.arrayInsert(null, array, 5, 7) instanceof String[]);
		assertNotNull(Utils.arrayInsert(array, null, 5, 7));
		assertNull(Utils.arrayInsert(array, new String[] { "piet", "klaas" }, 5, 1)[3]);
		assertEquals("mies", Utils.arrayInsert(array, new String[] { "piet", "klaas" }, 5, 1)[2]);
		assertEquals("klaas", Utils.arrayInsert(array, new String[] { "piet", "klaas" }, 5, 2)[6]);
		assertEquals("mies", Utils.arrayInsert(array, new String[] { "piet", "klaas" }, 0, 2)[4]);
		assertEquals("klaas", Utils.arrayInsert(array, new String[] { "piet", "klaas" }, 3, 2)[4]);
		assertEquals("piet", Utils.arrayInsert(array, new String[] { "piet", "klaas" }, 3, 1)[3]);
		assertEquals("aap", Utils.arrayInsert(array, new String[] { "piet", "klaas" }, 3, 2)[0]);
	}

	@Test
	public void testArrayJoin()
	{
		String[] array = new String[] { "aap", "noot", "mies" };

		assertThat(Utils.arrayJoin(array, new String[] { "piet", "klaas" }), equalTo(new String[] { "aap", "noot", "mies", "piet", "klaas" }));
		assertThat(Utils.arrayJoin(array, new String[] { }), equalTo(new String[] { "aap", "noot", "mies" }));
		assertThat(Utils.arrayJoin(new String[] { }, array), equalTo(new String[] { "aap", "noot", "mies" }));
		assertThat(Utils.arrayJoin(array, null), equalTo(new String[] { "aap", "noot", "mies" }));
		assertThat(Utils.arrayJoin(null, array), equalTo(new String[] { "aap", "noot", "mies" }));

	}

	@Test
	public void testArrayAdd()
	{
		assertEquals(1, Utils.arrayAdd(null, "noot", false).length);
		assertEquals("noot", Utils.arrayAdd(null, "noot", false)[0]);
		assertEquals(String.class, Utils.arrayAdd(null, "noot", false).getClass().getComponentType());
		assertEquals(1, Utils.arrayAdd(null, "noot", true).length);
		assertEquals("noot", Utils.arrayAdd(null, "noot", true)[0]);
		assertEquals(String.class, Utils.arrayAdd(null, "noot", true).getClass().getComponentType());
		assertEquals(3, Utils.arrayAdd(new String[] { "aap", "noot" }, "mies", true).length);
		assertEquals(String.class, Utils.arrayAdd(new String[] { "aap", "noot" }, "mies", true).getClass().getComponentType());
		assertEquals("aap", Utils.arrayAdd(new String[] { "aap", "noot" }, "mies", true)[0]);
		assertEquals("mies", Utils.arrayAdd(new String[] { "aap", "noot" }, "mies", true)[2]);
		assertEquals(3, Utils.arrayAdd(new String[] { "aap", "noot" }, "mies", false).length);
		assertEquals(String.class, Utils.arrayAdd(new String[] { "aap", "noot" }, "mies", false).getClass().getComponentType());
		assertEquals("mies", Utils.arrayAdd(new String[] { "aap", "noot" }, "mies", false)[0]);
		assertEquals("noot", Utils.arrayAdd(new String[] { "aap", "noot" }, "mies", false)[2]);
	}

	@Test
	public void testArrayRemoveElement()
	{
		String[] array = new String[] { "aap", "noot", "mies" };

		assertThat(Utils.arrayRemoveElement(array, 0), equalTo(new String[] { "noot", "mies" }));
		assertThat(Utils.arrayRemoveElement(array, 1), equalTo(new String[] { "aap", "mies" }));
		assertThat(Utils.arrayRemoveElement(array, 2), equalTo(new String[] { "aap", "noot" }));
	}

	@Test
	public void testAsSortedIterator()
	{
		List<String> lst = Arrays.asList("b", "a");
		Iterator<String> it = Utils.asSortedIterator(lst.iterator(), new Comparator<String>()
		{
			public int compare(String o1, String o2)
			{
				return o1.compareTo(o2);
			}
		});
		assertEquals("a", it.next());
	}

	@Test
	public void testStripXMLComment()
	{
		assertNull(XMLUtils.stripXMLComment(null));
		assertEquals("<mydoc/>", XMLUtils.stripXMLComment("<mydoc/>"));
		assertEquals("<mydoc>  </mydoc>", XMLUtils.stripXMLComment("<mydoc> <!-- comment\nline inside comment\n --> </mydoc>"));
		assertEquals("<mydoc>  important  </mydoc>", XMLUtils.stripXMLComment("<mydoc> <!-- comment1 --> important <!-- comment2 --> </mydoc>"));
	}

	@Test
	public void testConvertToString()
	{
		assertEquals("null", Utils.convertToString(null));
		assertEquals("test", Utils.convertToString("test"));
		assertEquals("test.0", Utils.convertToString("test.0"));
		assertEquals("42.0", Utils.convertToString("42.0"));
		assertEquals("7", Utils.convertToString(Integer.valueOf(7)));
		assertEquals("7", Utils.convertToString(Double.valueOf(7.0)));
		assertEquals("7.1", Utils.convertToString(Double.valueOf(7.1)));
		assertEquals("1234567", Utils.convertToString(Double.valueOf(1234567)));
		assertEquals("7", Utils.convertToString(new BigInteger("7")));
		assertEquals("7", Utils.convertToString(new BigDecimal("7")));
		assertEquals("7", Utils.convertToString(new BigDecimal("7.0")));
		assertEquals("7.1", Utils.convertToString(new BigDecimal("7.1")));
		assertEquals("7.1", Utils.convertToString(new BigDecimal("7.1")));
	}

	@Test
	public void testUUID()
	{
		assertNull(Utils.getAsUUID(null, false));
		UUID uuid = UUID.randomUUID();
		assertEquals(uuid, Utils.getAsUUID(uuid, false));
		assertEquals(uuid, Utils.getAsUUID(uuid.toString(), false));
		assertEquals(uuid, Utils.getAsUUID(uuid.toBytes(), false));
		byte[] bytes = uuid.toBytes();
		assertNotNull(bytes);
		assertEquals(16, bytes.length);
		UUID uuid2 = new UUID(bytes);
		assertEquals(uuid, uuid2);
		String str = "f81d4fae-7dec-11d0-a765-00a0c91e6bf6";
		UUID uuid3 = UUID.fromString(str);
		assertEquals(0xf8, uuid3.toBytes()[0] & 0xff);
		assertEquals(0xf6, uuid3.toBytes()[15] & 0xff);
	}

	/**
	 * A generated uuid renders UPPERCASE: that is the Servoy convention for stored uuids (SVY-10002/SVY-9666), and the
	 * dialects write and read back native uuid columns in uppercase. A uuid built from bytes read from the database
	 * keeps the canonical lowercase casing, and fromString keeps whatever casing it was given. The casings must not
	 * leak into each other, since a uuid stored in a text column is compared as a string (SVY-21371).
	 */
	@Test
	public void testUUIDCasing()
	{
		String generated = UUID.randomUUID().toString();
		assertEquals(generated.toUpperCase(), generated, "a generated uuid must render uppercase");

		// a uuid built from bytes renders uppercase, like in 2026.09
		UUID fromBytes = new UUID(UUID.randomUUID().toBytes());
		assertEquals(fromBytes.toString().toUpperCase(), fromBytes.toString(), "a byte-built uuid must render uppercase");

		// fromString keeps the casing it was given, in both directions
		String lower = "f81d4fae-7dec-11d0-a765-00a0c91e6bf6";
		assertEquals(lower, UUID.fromString(lower).toString());
		assertEquals(lower.toUpperCase(), UUID.fromString(lower.toUpperCase()).toString());

		// casing is a rendering concern only: the same bits stay equal whatever the casing
		assertEquals(UUID.fromString(lower), UUID.fromString(lower.toUpperCase()));
		assertEquals(UUID.fromString(lower).hashCode(), UUID.fromString(lower.toUpperCase()).hashCode());
		assertEquals(0, UUID.fromString(lower).compareTo(UUID.fromString(lower.toUpperCase())));
	}

	/**
	 * A generated uuid and the same uuid rebuilt from its bytes hold the same value and both render uppercase (2026.09
	 * behavior); only an explicit asLowerCase() renders lowercase.
	 */
	@Test
	public void testUUIDCasingSurvivesAByteRoundTrip()
	{
		UUID generated = UUID.randomUUID();
		UUID rebuilt = new UUID(generated.toBytes());

		// same value
		assertEquals(generated, rebuilt);
		assertEquals(generated.hashCode(), rebuilt.hashCode());
		assertArrayEquals(generated.toBytes(), rebuilt.toBytes());

		// same rendering
		assertEquals(generated.toString().toUpperCase(), generated.toString());
		assertEquals(generated.toString(), rebuilt.toString());

		// a generated uuid is a version 4 (random) uuid, and generating twice gives two different values
		assertEquals(4, generated.version());
		assertNotEquals(generated, UUID.randomUUID());
	}

	/**
	 * Utils.equalObjects compares a UUID against a 36 character String case-insensitively (SVY-21892), independent of
	 * the ignoreCase flag. Before that the comparison was case-sensitive (toString().equals(..)), which was the mechanism
	 * behind SVY-10002 ("Relation with UUID relation item does not find records in case of lowercase UUID's"): a uuid
	 * stored in a text column only matched when both sides used the same casing.
	 */
	@Test
	public void testUUIDComparedWithAStringIgnoresCase()
	{
		UUID generated = UUID.randomUUID();
		String asStored = generated.toString();

		assertTrue(Utils.equalObjects(generated, asStored), "a uuid must match its own string form");
		assertTrue(Utils.equalObjects(generated, asStored.toLowerCase()), "the uuid/string comparison ignores case");

		// comparing against the byte form goes through UUID.equals instead, which ignores casing
		assertTrue(Utils.equalObjects(generated, generated.toBytes()));
		assertTrue(Utils.equalObjects(generated, new UUID(generated.toBytes())));

		// the uuid branch of equalObjects returns before ignoreCase is consulted, and is always case-insensitive
		assertTrue(Utils.equalObjects(generated, asStored.toLowerCase(), true), "ignoreCase=true must also match");
	}

	@Test
	public void testUUIDAndStringMatchInBothOrdersAndAllOverloads()
	{
		UUID uuid = UUID.randomUUID();
		String upper = uuid.toString().toUpperCase();
		String lower = uuid.toString().toLowerCase();

		for (String s : new String[] { upper, lower })
		{
			assertAll(s,
				() -> assertTrue(Utils.equalObjects(uuid, s), "uuid,string"),
				() -> assertTrue(Utils.equalObjects(s, uuid), "string,uuid"),
				() -> assertTrue(Utils.equalObjects(uuid, s, false), "uuid,string,ignoreCase=false"),
				() -> assertTrue(Utils.equalObjects(s, uuid, false), "string,uuid,ignoreCase=false"),
				() -> assertTrue(Utils.equalObjects(uuid, s, true), "uuid,string,ignoreCase=true"),
				() -> assertTrue(Utils.equalObjects(s, uuid, true), "string,uuid,ignoreCase=true"),
				() -> assertTrue(Utils.equalObjects(uuid, s, 0.0, false), "uuid,string,double,ignoreCase=false"),
				() -> assertTrue(Utils.equalObjects(s, uuid, 0.0, false), "string,uuid,double,ignoreCase=false"),
				() -> assertTrue(Utils.equalObjects(uuid, s, 0.0, true), "uuid,string,double,ignoreCase=true"),
				() -> assertTrue(Utils.equalObjects(s, uuid, 0.0, true), "string,uuid,double,ignoreCase=true"));
		}
	}

	@Test
	public void testUUIDAndStringOfADifferentUUIDDoNotMatch()
	{
		UUID uuid = UUID.randomUUID();
		String other = UUID.randomUUID().toString();

		for (String s : new String[] { other.toUpperCase(), other.toLowerCase() })
		{
			for (boolean ignoreCase : new boolean[] { false, true })
			{
				assertFalse(Utils.equalObjects(uuid, s, ignoreCase), "uuid,string ignoreCase=" + ignoreCase);
				assertFalse(Utils.equalObjects(s, uuid, ignoreCase), "string,uuid ignoreCase=" + ignoreCase);
			}
			assertFalse(Utils.equalObjects(uuid, s));
			assertFalse(Utils.equalObjects(s, uuid));
		}
	}

	@Test
	public void testUUIDAndNonUUIDStringsDoNotMatchAndDoNotThrow()
	{
		UUID uuid = UUID.randomUUID();
		// 36 characters but not a uuid
		String notAUuid = "zzzzzzzz-zzzz-zzzz-zzzz-zzzzzzzzzzzz";
		assertEquals(36, notAUuid.length());
		// other lengths
		String tooShort = uuid.toString().substring(1);
		String tooLong = uuid.toString() + "0";

		for (String s : new String[] { notAUuid, tooShort, tooLong, "" })
		{
			for (boolean ignoreCase : new boolean[] { false, true })
			{
				assertFalse(Utils.equalObjects(uuid, s, ignoreCase), "uuid vs '" + s + "' ignoreCase=" + ignoreCase);
				assertFalse(Utils.equalObjects(s, uuid, ignoreCase), "'" + s + "' vs uuid ignoreCase=" + ignoreCase);
			}
		}
	}

	@Test
	public void testStringStringComparisonStillHonoursIgnoreCase()
	{
		String lower = "f81d4fae-7dec-11d0-a765-00a0c91e6bf6";
		String upper = lower.toUpperCase();

		assertFalse(Utils.equalObjects(lower, upper, false));
		assertTrue(Utils.equalObjects(lower, upper, true));
	}

	/**
	 * Utils.getAsUUID is the conversion used throughout the product (scripting, column conversion, dialects). It keeps
	 * the casing of a string it is given, and renders a byte array uppercase (as in 2026.09).
	 */
	@Test
	public void testGetAsUUIDCasing()
	{
		String lower = "f81d4fae-7dec-11d0-a765-00a0c91e6bf6";
		String upper = lower.toUpperCase();

		assertEquals(lower, Utils.getAsUUID(lower, false).toString());
		assertEquals(upper, Utils.getAsUUID(upper, false).toString());
		assertEquals(Utils.getAsUUID(lower, false), Utils.getAsUUID(upper, false));

		UUID fromBytes = Utils.getAsUUID(Utils.getAsUUID(upper, false).toBytes(), false);
		assertEquals(upper, fromBytes.toString(), "a uuid built from bytes renders uppercase");

		// a generated uuid passed through getAsUUID is returned as-is, so it keeps its uppercase rendering
		UUID generated = UUID.randomUUID();
		assertSame(generated, Utils.getAsUUID(generated, false));
		assertEquals(generated.toString().toUpperCase(), Utils.getAsUUID(generated, false).toString());
	}

	@Test
	public void testCharSequenceBuffer()
	{
		assertNull(Utils.getDotQualitfied((Object[])null));
		assertEquals("", Utils.getDotQualitfied(new Object[0]));
		assertEquals(0, Utils.getDotQualitfied(new Object[0]).length());
		assertEquals("aap", Utils.getDotQualitfied("aap"));
		assertEquals(3, Utils.getDotQualitfied("aap").length());
		assertEquals(Utils.getDotQualitfied("aap", "noot"), "aap.noot");
		assertEquals(8, Utils.getDotQualitfied("aap", "noot").length());
		assertEquals(Utils.getDotQualitfied("aap", "noot", "mies"), "aap.noot.mies");
		assertEquals(13, Utils.getDotQualitfied("aap", "noot", "mies").length());
		assertEquals(Utils.getDotQualitfied("aap", "noot", "mies", Integer.valueOf(42)), "aap.noot.mies.42");
		assertEquals(16, Utils.getDotQualitfied("aap", "noot", "mies", Integer.valueOf(42)).length());
	}

	@Test
	public void testDataSourceUtils()
	{
		assertNull(DataSourceUtils.createDBTableDataSource(null, null));
		assertEquals("db:/srv/", DataSourceUtils.createDBTableDataSource("srv", null));
		assertEquals("db://tab", DataSourceUtils.createDBTableDataSource(null, "tab"));
		assertEquals("db:/srv/tab", DataSourceUtils.createDBTableDataSource("srv", "tab"));
		assertNull(DataSourceUtils.createInmemDataSource(null));
		assertEquals("mem:tmp", DataSourceUtils.createInmemDataSource("tmp"));

		assertNull(DataSourceUtilsBase.getDBServernameTablename(null));
		assertNull(DataSourceUtilsBase.getDBServernameTablename("mem:tmp"));
		assertNull(DataSourceUtilsBase.getDBServernameTablename("xxx:/srv/tab"));
		assertEquals("srv", DataSourceUtilsBase.getDBServernameTablename("db:/srv/")[0]);
		assertNull(DataSourceUtilsBase.getDBServernameTablename("db:/srv/")[1]);
		assertNull(DataSourceUtilsBase.getDBServernameTablename("db://tab")[0]);
		assertEquals("tab", DataSourceUtilsBase.getDBServernameTablename("db://tab")[1]);
		assertEquals("srv", DataSourceUtilsBase.getDBServernameTablename("db:/srv/tab")[0]);
		assertEquals("tab", DataSourceUtilsBase.getDBServernameTablename("db:/srv/tab")[1]);

		assertTrue(DataSourceUtilsBase.isCompleteDBbServerTable(DataSourceUtilsBase.getDBServernameTablename("db:/srv/tab")));
		assertFalse(DataSourceUtilsBase.isCompleteDBbServerTable(DataSourceUtilsBase.getDBServernameTablename("xxx:/srv/tab")));
		assertFalse(DataSourceUtilsBase.isCompleteDBbServerTable(DataSourceUtilsBase.getDBServernameTablename("mem:tmp")));
		assertFalse(DataSourceUtilsBase.isCompleteDBbServerTable(DataSourceUtilsBase.getDBServernameTablename("db://tab")));
		assertFalse(DataSourceUtilsBase.isCompleteDBbServerTable(DataSourceUtilsBase.getDBServernameTablename("db:/srv/")));
		assertFalse(DataSourceUtilsBase.isCompleteDBbServerTable(null));
		assertFalse(DataSourceUtilsBase.isCompleteDBbServerTable(new String[] { "srv", "" }));
		assertFalse(DataSourceUtilsBase.isCompleteDBbServerTable(new String[] { "", "tbl" }));
		assertFalse(DataSourceUtilsBase.isCompleteDBbServerTable(new String[] { "srv", "tbl", "x" }));

		assertNull(DataSourceUtils.getDataSourceServerName(null));
		assertNull(DataSourceUtils.getDataSourceServerName("garbage"));
		assertEquals("srv", DataSourceUtils.getDataSourceServerName("db:/srv/tab"));
		assertEquals("tab", DataSourceUtils.getDataSourceTableName("db:/srv/tab"));
		assertEquals("_sv_inmem", DataSourceUtils.getDataSourceServerName("mem:tmp"));
		assertEquals("tmp", DataSourceUtils.getDataSourceTableName("mem:tmp"));
	}

	@Test
	public void testIsValidEmailAddress()
	{
		assertTrue(Utils.isValidEmailAddress("me@example.com"));
		assertTrue(Utils.isValidEmailAddress("me__Me@ExAmple-COM.com"));
		assertTrue(Utils.isValidEmailAddress("me.you-we@example.com"));
		assertTrue(Utils.isValidEmailAddress("me.you+we@example.com"));
		assertTrue(Utils.isValidEmailAddress("me.youwe@example.info"));
		assertTrue(Utils.isValidEmailAddress("harjo@kompagnie.amsterdam"));
		assertTrue(Utils.isValidEmailAddress("o'neill@example.com"));

		assertFalse(Utils.isValidEmailAddress("must.be.wrong@too.loooooooooooooong"));
		assertFalse(Utils.isValidEmailAddress("me@example..com"));
		assertFalse(Utils.isValidEmailAddress("me-example.com"));
		assertFalse(Utils.isValidEmailAddress("me@.com"));
		assertFalse(Utils.isValidEmailAddress("me@com"));
		assertFalse(Utils.isValidEmailAddress("me@example.com "));
		assertFalse(Utils.isValidEmailAddress(" me@example.com"));
		assertFalse(Utils.isValidEmailAddress(" me@example.com "));
		assertFalse(Utils.isValidEmailAddress("@example.com"));
		assertFalse(Utils.isValidEmailAddress("example.com@"));
		assertFalse(Utils.isValidEmailAddress("null"));
		assertFalse(Utils.isValidEmailAddress(""));
		assertFalse(Utils.isValidEmailAddress(" "));
		assertFalse(Utils.isValidEmailAddress(null));
		assertFalse(Utils.isValidEmailAddress("me@o'neill.com"));
	}

	@Test
	public void testCharsIndexOf()
	{
		assertEquals(0, Utils.firstIndexOf("null test", new char[] { 't', ' ', 'n' }));
		assertEquals(4, Utils.firstIndexOf("null test", new char[] { 't', ' ' }));
		assertEquals(-1, Utils.firstIndexOf("null test", new char[] { 'a' }));
		assertEquals(4, Utils.firstIndexOf("null test", new char[] { 't', ' ', 'n' }, 1));
		assertEquals(8, Utils.firstIndexOf("null test", new char[] { 't', ' ' }, 6));
		assertEquals(-1, Utils.firstIndexOf("null test", new char[] { 'a' }, -1));

		assertEquals(4, Utils.firstIndexOf("null\t test", new char[] { 'a', '\t', ' ' }, 0));
	}

	@Test
	public void testAliasKeyMap()
	{
		// alias map: string key, double alias, integer value
		AliasKeyMap<String, Double, Pair<String, Integer>> aliasKeyMap = new AliasKeyMap<String, Double, Pair<String, Integer>>(
			new LinkedHashMap<String, Pair<String, Integer>>(), new AliasGetter<Double, Pair<String, Integer>>()
			{
				public Double getAlias(Pair<String, Integer> value)
				{
					// no alias for values < 4
					return (value == null || value.getRight().intValue() < 4) ? null : Double.valueOf(value.getRight().doubleValue());
				}
			});

		assertTrue(aliasKeyMap.isEmpty());
		Pair<String, Integer> pair1, pair2, pair4, pair5;
		aliasKeyMap.put("one", pair1 = new Pair<String, Integer>("un", Integer.valueOf(1)));
		aliasKeyMap.put("three", new Pair<String, Integer>("trous", Integer.valueOf(3)));
		aliasKeyMap.put("two", pair2 = new Pair<String, Integer>("deux", Integer.valueOf(2)));
		aliasKeyMap.put("five", pair5 = new Pair<String, Integer>("cinq", Integer.valueOf(5)));
		aliasKeyMap.put("four", pair4 = new Pair<String, Integer>("quatre", Integer.valueOf(4)));

		// check ordering consistency of underlying linked hashmap
		Iterator<Entry<String, Pair<String, Integer>>> iterator = aliasKeyMap.entrySet().iterator();
		assertEquals(1, iterator.next().getValue().getRight().intValue());
		assertEquals(3, iterator.next().getValue().getRight().intValue());
		assertEquals(2, iterator.next().getValue().getRight().intValue());
		assertEquals(5, iterator.next().getValue().getRight().intValue());
		assertEquals(4, iterator.next().getValue().getRight().intValue());

		// get some values by name or alias
		assertFalse(aliasKeyMap.containsKey("ten"));
		assertNull(aliasKeyMap.get("ten"));
		assertNull(aliasKeyMap.get(Double.valueOf(10d)));

		// pair1 has no alias
		assertTrue(aliasKeyMap.containsKey("one"));
		assertEquals(Integer.valueOf(1), aliasKeyMap.get("one").getRight());
		assertNull(aliasKeyMap.get(Double.valueOf(1d)));

		// pair4 has an alias
		assertTrue(aliasKeyMap.containsKey("four"));
		assertEquals(4, aliasKeyMap.get("four").getRight().intValue());
		assertEquals(4, aliasKeyMap.get(Double.valueOf(4d)).getRight().intValue());

		// update a value
		// pair1 has no alias, update to non-alias
		pair1.setRight(Integer.valueOf(-1));
		// update by regular key
		aliasKeyMap.updateAlias("one");
		assertTrue(aliasKeyMap.containsKey("one"));
		assertEquals(-1, aliasKeyMap.get("one").getRight().intValue());
		assertNull(aliasKeyMap.get(Double.valueOf(-1d)));
		assertNull(aliasKeyMap.get(Double.valueOf(1d)));

		// pair2 has no alias, update to alias
		pair2.setRight(Integer.valueOf(22));
		// update by regular key
		aliasKeyMap.updateAlias("two");
		assertTrue(aliasKeyMap.containsKey("two"));
		assertEquals(22, aliasKeyMap.get("two").getRight().intValue());
		assertEquals(22, aliasKeyMap.get(Double.valueOf(22d)).getRight().intValue());
		assertNull(aliasKeyMap.get(Double.valueOf(2d)));

		// pair4 has an alias, update to another alias
		pair4.setRight(Integer.valueOf(44));
		// update by regular key
		aliasKeyMap.updateAlias("four");
		assertTrue(aliasKeyMap.containsKey("four"));
		assertEquals(44, aliasKeyMap.get("four").getRight().intValue());
		assertEquals(44, aliasKeyMap.get(Double.valueOf(44d)).getRight().intValue());
		assertNull(aliasKeyMap.get(Double.valueOf(4d)));

		// pair5 has an alias, update to no alias
		pair5.setRight(Integer.valueOf(-5));
		// update by regular key
		aliasKeyMap.updateAlias("five");
		assertTrue(aliasKeyMap.containsKey("five"));
		assertEquals(-5, aliasKeyMap.get("five").getRight().intValue());
		assertNull(aliasKeyMap.get(Double.valueOf(-5d)));
		assertNull(aliasKeyMap.get(Double.valueOf(5d)));

		// set back pair 5 alias
		pair5.setRight(Integer.valueOf(5));
		aliasKeyMap.updateAlias("five");
		pair5.setRight(Integer.valueOf(6));
		// update by re-putting value
		aliasKeyMap.put("five", pair5);
		assertTrue(aliasKeyMap.containsKey("five"));
		assertEquals(6, aliasKeyMap.get("five").getRight().intValue());
		assertNull(aliasKeyMap.get(Double.valueOf(-5d)));
		assertNull(aliasKeyMap.get(Double.valueOf(5d)));
		assertEquals(6, aliasKeyMap.get(Double.valueOf(6d)).getRight().intValue());
	}

	@Test
	public void testNullKeyHashMap()
	{
		doTestNullKeyMap(new HashMap<String, Integer>());
	}

	@Test
	public void testNullKeyConcurrentHashMap()
	{
		doTestNullKeyMap(new ConcurrentHashMap<String, Integer>());
	}

	/**
	 * Test AllowNullMap: map with null key and/or values
	 * @param baseMap
	 */
	private void doTestNullKeyMap(Map<String, Integer> baseMap)
	{
		Map<String, Integer> map = new AllowNullMap<String, Integer>(baseMap);

		assertTrue(map.isEmpty());

		map.put("aap", Integer.valueOf(1));

		assertTrue(map.containsKey("aap"));
		assertFalse(map.containsKey(null));

		map.put(null, Integer.valueOf(2));
		map.put("mies", null);

		assertTrue(map.containsKey(null));
		assertTrue(map.containsKey("mies"));
		assertFalse(map.containsKey("Mies"));

		assertEquals(1, map.get("aap").intValue());
		assertNull(map.get("noot"));
		assertEquals(2, map.get(null).intValue());
		assertNull(map.get("mies"));

		assertEquals(3, map.size());
		assertFalse(map.isEmpty());


		// check iterator: keys
		Iterator<String> keys = map.keySet().iterator();
		int n = 0;
		while (keys.hasNext())
		{
			String next = keys.next();
			if (next != null && !"aap".equals(next) && !"mies".equals(next)) fail("unexpected key:" + next);
			n++;
		}
		assertEquals(3, n);

		// check iterator: values
		Iterator<Integer> values = map.values().iterator();
		n = 0;
		while (values.hasNext())
		{
			Integer next = values.next();
			if (next != null && next.intValue() != 1 && next.intValue() != 2) fail("unexpected value:" + next);
			n++;
		}
		assertEquals(3, n);

		// check iterator: entries
		Iterator<Entry<String, Integer>> entries = map.entrySet().iterator();
		n = 0;
		while (entries.hasNext())
		{
			Entry<String, Integer> next = entries.next();
			if (//
			/**/("aap".equals(next.getKey()) && next.getValue().intValue() == 1) || //
				(next.getKey() == null && next.getValue().intValue() == 2) || //
				("mies".equals(next.getKey()) && next.getValue() == null)//
			)
			{
				n++;
			}
			else
			{
				fail("unexpected entry:" + next);
			}
		}
		assertEquals(3, n);

		// check concurrency
		entries = map.entrySet().iterator();
		assertTrue(entries.hasNext());
		assertNotNull(entries.next());
		assertTrue(entries.hasNext());

		map.put("noot", Integer.valueOf(42));

		if (baseMap instanceof ConcurrentHashMap)
		{
			assertNotNull(entries.next());
			assertTrue(entries.hasNext());
			assertNotNull(entries.next());
			// new entry may or may not be included
		}

		// check update entry
		n = 0;
		for (Entry<String, Integer> entry : map.entrySet())
		{
			if ("aap".equals(entry.getKey()))
			{
				assertEquals(1, entry.setValue(null).intValue());
				n++;
			}
			else if ("mies".equals(entry.getKey()))
			{
				assertNull(entry.setValue(Integer.valueOf(1999)));
				n++;
			}
			else if (entry.getKey() == null)
			{
				assertEquals(2, entry.setValue(Integer.valueOf(0)).intValue());
				n++;
			}
		}
		assertEquals(3, n);

		entries = map.entrySet().iterator();
		n = 0;
		while (entries.hasNext())
		{
			Entry<String, Integer> next = entries.next();
			if (//
			/**/("aap".equals(next.getKey()) && next.getValue() == null) || //
				(next.getKey() == null && next.getValue().intValue() == 0) || //
				("noot".equals(next.getKey()) && next.getValue().intValue() == 42) || //
				("mies".equals(next.getKey()) && next.getValue().intValue() == 1999)//
			)
			{
				n++;
			}
			else
			{
				fail("unexpected entry:" + next);
			}
		}
		assertEquals(4, n);

		// all nulls:
		map.put(null, null);

		assertEquals(4, map.size());
		assertNull(map.get(null));

		// remove
		map.remove(null);
		assertEquals(3, map.size());

		assertNull(map.get(null));

		// remove from key iterator
		keys = map.keySet().iterator();
		assertTrue(keys.hasNext());
		if ("aap".equals(keys.next())) keys.remove();
		assertTrue(keys.hasNext());
		if ("aap".equals(keys.next())) keys.remove();
		assertTrue(keys.hasNext());
		if ("aap".equals(keys.next())) keys.remove();
		assertFalse(keys.hasNext());

		assertEquals(2, map.size());

		// remove from values iterator
		values = map.values().iterator();
		assertTrue(values.hasNext());
		if (Integer.valueOf(1999).equals(values.next())) values.remove();
		assertTrue(values.hasNext());
		if (Integer.valueOf(1999).equals(values.next())) values.remove();
		assertFalse(values.hasNext());

		assertEquals(1, map.size());

		// remove from entries iterator
		entries = map.entrySet().iterator();
		assertTrue(entries.hasNext());
		assertNotNull(entries.next());
		entries.remove();
		assertFalse(entries.hasNext());

		assertEquals(0, map.size());
	}

	@Test
	public void testEncodingBase64()
	{
		final String data = "testdata";
		String result = Utils.encodeBASE64(data.getBytes());
		assertEquals(new String(Utils.decodeBASE64(result)).trim(), data);

		final String bigData = "1962653F-1CB2-4C52-85F8-5E55A6D7BAB2,A4EFF7E1-514F-4DE7-ABD1-ACE87D5B152F";
		result = Utils.encodeBASE64(bigData.getBytes());
		assertEquals(new String(Base64.encodeBase64(bigData.getBytes())).trim(), result); //test for unexpected linebreaks
		assertEquals(new String(Utils.decodeBASE64(result)).trim(), bigData);
	}

	@Test
	public void testStringEscapeQuote()
	{
		assertNull(Utils.stringEscapeQuote(null, '"'));
		String str;
		assertSame(str = "abc", Utils.stringEscapeQuote(str, '"'));
		assertEquals("c:\\\\", Utils.stringEscapeQuote("c:\\", '"'));
		assertEquals("\\'abc\\'", Utils.stringEscapeQuote("'abc'", '\''));
		assertEquals("\\\"abc\\\"", Utils.stringEscapeQuote("\"abc\"", '"'));
		// same as prev test, but without using the double-quote escaping from java
		assertEquals(new String(new char[] { '\\', '"', 'a', 'b', 'c', '\\', '"' }),
			Utils.stringEscapeQuote(new String(new char[] { '"', 'a', 'b', 'c', '"' }), '"'));
		assertEquals(new String(new char[] { '\\', '"', 'a', '\\', '\\', '\\', '"', 'b', 'c', '\\', '"' } /* \"a\\\"bc\" */),
			Utils.stringEscapeQuote(new String(new char[] { '"', 'a', '\\', '"', 'b', 'c', '"' } /* "a\"bc" */), '"'));
	}

	@Test
	public void testMapByValye()
	{
		Map<String, String> map = new HashMap<String, String>();
		map.put("name1", "val1");
		map.put("name2", null);
		String name1 = Utils.mapGetKeyByValue(map, "val1");
		assertEquals("name1", name1);
		String name2 = Utils.mapGetKeyByValue(map, null);
		assertEquals("name2", name2);

		Set<String> list = Utils.mapGetKeysByValue(map, null);
		assertTrue(list.size() == 1);
		assertEquals("name2", (list.toArray()[0]));

		String ret = Utils.mapRemoveByValue(null, map);
		assertEquals("name2", ret);
		assertEquals(map.size(), 1);
	}

	@Test
	public void testArrayMap()
	{
		Function<String, String> mapper = (str) -> "test".equals(str) ? "TEST" : str;
		String[] empty = new String[0];

		assertEquals(Utils.arrayMap(null, mapper), null);
		assertSame(Utils.arrayMap(empty, mapper), empty);

		String[] shouldNotChange = new String[] { "aap", "noot", null };
		assertSame(Utils.arrayMap(shouldNotChange, mapper), shouldNotChange);

		String[] ashouldChange = new String[] { "aap", "test", null };
		String[] mapped = Utils.arrayMap(ashouldChange, mapper);
		assertNotSame(mapped, ashouldChange);
		assertTrue(mapped instanceof String[]);
		assertTrue(Utils.equalObjects(mapped, new String[] { "aap", "TEST", null }));
	}


	@Test
	public void testRemoveFromCollection()
	{
		assertFalse(Utils.removeFromCollection(null, null));
		assertFalse(Utils.removeFromCollection(null, Boolean.TRUE));

		Collection<Boolean> collection = new ArrayList<>(asList(Boolean.TRUE, Boolean.FALSE, Boolean.TRUE));
		assertTrue(Utils.removeFromCollection(collection, Boolean.FALSE));
		assertThat(collection, is(asList(Boolean.TRUE, Boolean.TRUE)));

		// remove first only
		collection = new ArrayList<>(asList(Boolean.TRUE, Boolean.FALSE, Boolean.TRUE));
		assertTrue(Utils.removeFromCollection(collection, Boolean.TRUE));
		assertThat(collection, is(asList(Boolean.FALSE, Boolean.TRUE)));

		// not found
		collection = new ArrayList<>(asList(Boolean.TRUE, Boolean.TRUE));
		assertFalse(Utils.removeFromCollection(collection, Boolean.FALSE));
		assertThat(collection, is(asList(Boolean.TRUE, Boolean.TRUE)));

		// remove same, not equals - intentionally uses new Boolean() for identity test
		// (Boolean.valueOf(true) returns the cached Boolean.TRUE which would match by identity)
		collection = new ArrayList<>(asList(Boolean.TRUE, Boolean.FALSE, Boolean.TRUE));
		@SuppressWarnings("removal")
		Boolean notSameInstance = new Boolean(true);
		assertFalse(Utils.removeFromCollection(collection, notSameInstance));
		assertThat(collection, is(asList(Boolean.TRUE, Boolean.FALSE, Boolean.TRUE)));

	}
}