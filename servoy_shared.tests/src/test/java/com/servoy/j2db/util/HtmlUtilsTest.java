package com.servoy.j2db.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class HtmlUtilsTest
{
	@Test
	public void testHtmlContent()
	{
		assertTrue(HtmlUtils.hasUsefulHtmlContent("<html>blabla"));
		assertTrue(HtmlUtils.hasUsefulHtmlContent("<html><body>blabla"));
		assertTrue(HtmlUtils.hasUsefulHtmlContent("<html><body>blabla</body>"));
		assertTrue(HtmlUtils.hasUsefulHtmlContent("<html><body>blabla</body></html>"));
		assertTrue(HtmlUtils.hasUsefulHtmlContent("<html><head></head><body>blabla</body></html>"));
		assertTrue(HtmlUtils.hasUsefulHtmlContent("<HTML><head></HEAD><body>blabla</BOdy></htML>"));
		assertTrue(HtmlUtils.hasUsefulHtmlContent("<html><head><body><b>This</b> is the <font color=\"red\">tooltip!</font><body></html>"));

		assertFalse(HtmlUtils.hasUsefulHtmlContent("<HTML   ><head  ></  HEAD  ><body align=\"left\"   ></  	  BOdy></   htML>"));
		assertFalse(HtmlUtils.hasUsefulHtmlContent(null));
		assertFalse(HtmlUtils.hasUsefulHtmlContent(""));
		assertFalse(HtmlUtils.hasUsefulHtmlContent("<html>"));
		assertFalse(HtmlUtils.hasUsefulHtmlContent("<html><body></body>"));
		assertFalse(HtmlUtils.hasUsefulHtmlContent("<html> </body>   </  html>"));
		assertFalse(HtmlUtils.hasUsefulHtmlContent(
			"<html lang=\"en-US\" xml=\"#DEFAULT\" xmlns=\"http://www.w3.org/1999/xhtml\"> <head> <title align=\"right\"> Some title </title> </head> <body>"));
	}

	@Test
	public void testEqualsIgnoreWhitespaceAndCase()
	{
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase(null, null));
		assertFalse(HtmlUtils.equalsIgnoreWhitespaceAndCase("abc", null));
		assertFalse(HtmlUtils.equalsIgnoreWhitespaceAndCase(null, "abc"));
		assertFalse(HtmlUtils.equalsIgnoreWhitespaceAndCase("", null));
		assertFalse(HtmlUtils.equalsIgnoreWhitespaceAndCase(null, ""));

		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase("", ""));
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase(" ", ""));
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase("", " "));
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase("    ", "            "));

		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase("abc", "abc"));
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase(" abc", "abc"));
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase("abc", "abc "));
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase("abc  \t", "abc \n"));
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase("a  bc", "abc"));
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase("aBc", "a bc"));
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase("abc", "a Bc"));

		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase("abc", "ab \t\r\nc"));

		assertFalse(HtmlUtils.equalsIgnoreWhitespaceAndCase("abc", "abcd"));
		assertFalse(HtmlUtils.equalsIgnoreWhitespaceAndCase("abc", "abc d"));
		assertFalse(HtmlUtils.equalsIgnoreWhitespaceAndCase("abc ", "abcd"));
		assertFalse(HtmlUtils.equalsIgnoreWhitespaceAndCase(" abc ", "abcd"));
		assertFalse(HtmlUtils.equalsIgnoreWhitespaceAndCase("abcd", "abc"));
		assertFalse(HtmlUtils.equalsIgnoreWhitespaceAndCase("abc d", "abc"));
		assertFalse(HtmlUtils.equalsIgnoreWhitespaceAndCase("abcd", "abc "));
		assertFalse(HtmlUtils.equalsIgnoreWhitespaceAndCase("abcd", " abc "));
		assertFalse(HtmlUtils.equalsIgnoreWhitespaceAndCase("xabc", "yabc"));
		assertFalse(HtmlUtils.equalsIgnoreWhitespaceAndCase("abcx", "abcy"));

		assertFalse(HtmlUtils.equalsIgnoreWhitespaceAndCase("abc", "abCd"));
		assertFalse(HtmlUtils.equalsIgnoreWhitespaceAndCase("abC", "abcd"));
	}

//	public void testPattern()
//	{
//		Pattern wantsMonospacedFontHintPattern = Pattern.compile(".*^( *\\S+)+ {2,}\\S+.*", Pattern.DOTALL | Pattern.MULTILINE); //$NON-NLS-1$
//
//		assertFalse(wantsMonospacedFontHintPattern.matcher("a\n   b\n   c").matches());
//		assertTrue(wantsMonospacedFontHintPattern.matcher("a\n   b  D\n   c").matches());
//		assertTrue(wantsMonospacedFontHintPattern.matcher("A bc.\nX y  zz\n.").matches());
//	}

	@Test
	public void testDescriptionMagic()
	{
		// STUFF that is seen as pure HTML, no change needed
		assertEquals("One two three", HtmlUtils.applyDescriptionMagic("One two three"));
		assertEquals("One two  three.", HtmlUtils.applyDescriptionMagic("One two  three."));

		// just one paragraph split on multiple lines should ignore new lines (see it as html)
		assertEquals("One two three. Five\nsix seven.", HtmlUtils.applyDescriptionMagic("One two three. Five\nsix seven."));
		assertEquals("One two three\nfour five six seven.", HtmlUtils.applyDescriptionMagic("One two three\nfour five six seven."));

		// has HTML tags already
		assertEquals("One <b>two</b> three\nfour five six seven.\n\nEight nine ten.",
			HtmlUtils.applyDescriptionMagic("One <b>two</b> three\nfour five six seven.\n\nEight nine ten."));

		// STUFF that is seen as pure text, keep indents and new lines in HTML result
		// things that we assume want monospaced font
		assertEquals("<pre text>One two:\n  - three 3\n  - four  4</pre>", HtmlUtils.applyDescriptionMagic("One two:\n  - three 3\n  - four  4"));
		assertEquals("<pre text>One two: hmm  0\n  - three 3\n  - four 4</pre>", HtmlUtils.applyDescriptionMagic("One two: hmm  0\n  - three 3\n  - four 4"));
		assertEquals("<pre text>One two: hmm  0\n- three 3\n- four 4</pre>", HtmlUtils.applyDescriptionMagic("One two: hmm  0\n- three 3\n- four 4"));

		// things we assume don't need monospaced font
		assertEquals("One two:<br/>&nbsp;&nbsp;- three<br/>&nbsp;&nbsp;- four", HtmlUtils.applyDescriptionMagic("One two:\n  - three\n  - four"));
		assertEquals("One two:<br/>&nbsp;&nbsp;&nbsp;- three<br/>&nbsp;&nbsp;- four", HtmlUtils.applyDescriptionMagic("One two:\n   - three\n  - four"));
		assertEquals("One two:<br/>&nbsp;- three<br/>&nbsp;&nbsp;- four", HtmlUtils.applyDescriptionMagic("One two:\n - three\n  - four"));
		assertEquals("One two<br/>&nbsp;&nbsp;&nbsp;&nbsp;- three<br/>&nbsp;&nbsp;&nbsp;&nbsp;- four",
			HtmlUtils.applyDescriptionMagic("One two\n\t- three\n\t- four"));
		assertEquals("One two three<br/>four five six seven.<br/><br/>Eight nine ten.",
			HtmlUtils.applyDescriptionMagic("One two three\nfour five six seven.\n\nEight nine ten."));

		// it seems to be on purpose a newline after a dot; so probably plain text formatting is expected...
		assertEquals("One two three<br/>four five six seven.<br/>Eight nine ten.",
			HtmlUtils.applyDescriptionMagic("One two three\nfour five six seven.\nEight nine ten."));
	}

	@Test
	public void testDescriptionMagicOnAMonospacedIndententWannabe()
	{
		assertEquals(
			"<pre text> Text fields:\n      #c      (case insensitive condition)\n      = x     (equals a space and 'x')\n      ^=      (is null or empty)\n      %x%     (contains 'x')\n      %x_y%   (contains 'x' followed by any char and 'y')\n      \\%      (contains char '%')\n      \\_      (contains char '_')</pre>",
			HtmlUtils.applyDescriptionMagic(
				" Text fields:\n      #c      (case insensitive condition)\n      = x     (equals a space and 'x')\n      ^=      (is null or empty)\n      %x%     (contains 'x')\n      %x_y%   (contains 'x' followed by any char and 'y')\n      \\%      (contains char '%')\n      \\_      (contains char '_')"));
	}

	@Test
	public void unescapeDecodesTheCommonEntities()
	{
		assertEquals("if (a < b && c > d) x = \"y\" + 'z';",
			HtmlUtils.unescape("if (a &lt; b &amp;&amp; c &gt; d) x = &quot;y&quot; + &#039;z&#039;;"));
		assertNull(HtmlUtils.unescape(null));
		assertEquals("", HtmlUtils.unescape(""));
		assertEquals("plain text", HtmlUtils.unescape("plain text"));
	}

	@Test
	public void unescapeDecodesAnEscapedEntityOnlyOnce()
	{
		// regression: &amp; was replaced before the other entities, so an escaped entity was decoded twice
		assertEquals("&quot;", HtmlUtils.unescape("&amp;quot;"));
		assertEquals("&nbsp;", HtmlUtils.unescape("&amp;nbsp;"));
		assertEquals("&lt;", HtmlUtils.unescape("&amp;lt;"));
		assertEquals("&amp;", HtmlUtils.unescape("&amp;amp;"));
	}

	@Test
	public void unescapeTurnsNonBreakingSpacesIntoNormalSpaces()
	{
		assertEquals("a b    c", HtmlUtils.unescape("a&nbsp;b&nbsp;&nbsp;&nbsp;&nbsp;c"));
	}

	@Test
	public void unescapeDecodesNumericAndOtherNamedEntities()
	{
		assertEquals("'''", HtmlUtils.unescape("&#39;&#x27;&#039;"));
		assertEquals("\u00e9\u20ac\u00a9", HtmlUtils.unescape("&eacute;&euro;&copy;"));
	}

	@Test
	public void escapeMarkupEscapesTheMarkupCharacters()
	{
		assertEquals("&lt;b&gt;a &amp; b&lt;/b&gt;", HtmlUtils.escapeMarkup("<b>a & b</b>", false, false).toString());
		assertNull(HtmlUtils.escapeMarkup(null, false, false));
	}

	@Test
	public void escapeMarkupKeepsANumericEntityAsIs()
	{
		// an ampersand followed by '#' is taken as an existing entity and not escaped again
		assertEquals("&#169; &amp; more", HtmlUtils.escapeMarkup("&#169; & more", false, false).toString());
	}

	@Test
	public void escapeMarkupCanEscapeSpacesAndTabs()
	{
		assertEquals("a&nbsp;b&nbsp;&nbsp;&nbsp;&nbsp;c", HtmlUtils.escapeMarkup("a b\tc", true, false).toString());
		assertEquals("a b\tc", HtmlUtils.escapeMarkup("a b\tc", false, false).toString(), "without escapeSpaces they are kept");
	}

	@Test
	public void escapeMarkupCanConvertNonAsciiToNumericEntities()
	{
		String converted = HtmlUtils.escapeMarkup("caf\u00e9", false, true).toString();

		assertEquals("caf&#233;", converted);
		assertEquals("caf\u00e9", HtmlUtils.escapeMarkup("caf\u00e9", false, false).toString(), "kept as is without the conversion");
		assertEquals("caf\u00e9", HtmlUtils.unescape(converted), "and unescape reads it back");
	}

	@Test
	public void validFontFamilyValueQuotesNamesWithSpecialCharacters()
	{
		assertEquals("Arial", HtmlUtils.getValidFontFamilyValue("Arial"));
		assertEquals("\"Times New Roman\", serif", HtmlUtils.getValidFontFamilyValue("Times New Roman,serif"));
		assertEquals("'Already Quoted', \"Also quoted\", sans-serif", HtmlUtils.getValidFontFamilyValue(" 'Already Quoted' , \"Also quoted\", sans-serif"));
		assertEquals("Font_1, my-font", HtmlUtils.getValidFontFamilyValue("Font_1,my-font"), "letters, digits, underscore and dash need no quotes");
		assertEquals("", HtmlUtils.getValidFontFamilyValue(""));
	}

	@Test
	public void unescapeReversesEscapeMarkup()
	{
		String code = "var s = \"<b>\" + 'x' & y;";

		assertEquals(code, HtmlUtils.unescape(HtmlUtils.escapeMarkup(code, false, false).toString()));
		assertEquals(code, HtmlUtils.unescape(HtmlUtils.escapeMarkup(code, true, false).toString()), "escaped spaces come back as spaces");
	}
}
