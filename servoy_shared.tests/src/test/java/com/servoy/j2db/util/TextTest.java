package com.servoy.j2db.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import com.servoy.base.util.ITagResolver;

//import com.servoy.j2db.util.ITagResolver;

/**
 * @author joas
 *
 */
public class TextTest
{

	class TestITagResolver implements ITagResolver
	{

		public String getStringValue(String tagname)
		{
			if (tagname.equals("br")) {
				return "<break>";
			}
			if (tagname.equals("script")) {
				return "<script>";
			}
			return null;
		}
	}

	class TestITagResolver2 implements ITagResolver
	{

		public String getStringValue(String tagname)
		{
			if (tagname.equals("br")) {
				return "<break>";
			}
			if (tagname.equals("script")) {
				return "<script>";
			}
			return tagname;
		}
	}

	@Test
	public void testProcessTags()
	{
		String s;
		ITagResolver resolver = new TestITagResolver();
		ITagResolver resolver2 = new TestITagResolver2();

		assertEquals(Text.processTags(null, null), null);
		assertEquals(Text.processTags("", null), "");
		assertEquals(Text.processTags(null, resolver), null);

		s = "";
		assertEquals(Text.processTags(s, resolver), "");

		s = "%%br%%";
		assertEquals(Text.processTags(s, resolver), "<break>");

		s = "%%  br %%";
		assertEquals(Text.processTags(s, resolver), "<break>");

		s = "%%%%%%br%%";
		assertEquals(Text.processTags(s, resolver), "%%%%<break>");

		s = "%%br";
		assertEquals("%%br", Text.processTags(s, resolver));

		s = "%%br%";
		assertEquals(Text.processTags(s, resolver), "%%br%");

		s = "test%%unknowntag%%test";
		assertEquals("testtest", Text.processTags(s, resolver));
		assertEquals("testunknowntagtest", Text.processTags(s, resolver2));

		s = "test%%br%%%%script%%ok";
		assertEquals(Text.processTags(s, resolver), "test<break><script>ok");

		s = "test%%br%%%%script%ok";
		assertEquals(Text.processTags(s, resolver), "test<break>%%script%ok");

		s = "test%br%%%%script%%ok";
		assertEquals(Text.processTags(s, resolver), "test%br%%<script>ok");
	}
}