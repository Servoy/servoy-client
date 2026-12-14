/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2026 Servoy BV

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

package com.servoy.j2db.server.ngclient;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONObject;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.sablo.websocket.WebsocketSessionKey;

import com.servoy.j2db.EncryptionHandler;
import com.servoy.j2db.FlattenedSolution;

/**
 * Behaviour tests for {@link HTMLTagsConverter}: inline javascript and media:// url rewriting in html content and the
 * decryption of the inline script that the client sends back.
 */
@SuppressWarnings("nls")
class HTMLTagsConverterTest
{
	private static final Pattern INLINE_SCRIPT = Pattern.compile("executeInlineScript\\('([^']*)', '([^']*)', (\\{[^}]*\\})\\);return false;");

	private EncryptionHandler encryptionHandler;
	private FlattenedSolution flattenedSolution;
	private IServoyDataConverterContext context;

	@BeforeEach
	void setUp()
	{
		encryptionHandler = new EncryptionHandler();
		flattenedSolution = mock(FlattenedSolution.class);
		when(flattenedSolution.getEncryptionHandler()).thenReturn(encryptionHandler);
		when(flattenedSolution.getName()).thenReturn("mySolution");

		IWebFormController form = mock(IWebFormController.class);
		when(form.getName()).thenReturn("myForm");

		INGClientWebsocketSession wsSession = mock(INGClientWebsocketSession.class);
		when(wsSession.getSessionKey()).thenReturn(new WebsocketSessionKey("httpSessionId", 3));
		INGApplication application = mock(INGApplication.class);
		when(application.getWebsocketSession()).thenReturn(wsSession);

		context = mock(IServoyDataConverterContext.class);
		when(context.getSolution()).thenReturn(flattenedSolution);
		when(context.getForm()).thenReturn(form);
		when(context.getApplication()).thenReturn(application);
	}

	private static Element firstElement(String html, String tag)
	{
		return Jsoup.parse(html).body().getElementsByTag(tag).first();
	}

	private static Matcher matchInlineScript(String attributeValue)
	{
		Matcher matcher = INLINE_SCRIPT.matcher(attributeValue);
		assertTrue(matcher.matches(), "not an executeInlineScript call: " + attributeValue);
		return matcher;
	}

	@Nested
	class Convert
	{
		@Test
		void returnsTheSameInstanceWhenNothingHasToBeConverted()
		{
			String html = "<html><body><a href=\"https://www.servoy.com\" title=\"x\">link</a><img src=\"images/a.png\"></body></html>";
			assertSame(html, HTMLTagsConverter.convert(html, context, true));
		}

		@Test
		void leavesInlineJavascriptAloneWhenConversionIsNotRequested()
		{
			String html = "<a href=\"javascript:doIt()\">link</a>";
			assertSame(html, HTMLTagsConverter.convert(html, context, false));
		}

		@Test
		void replacesJavascriptHrefByHashAndAnEncryptedOnclick() throws Exception
		{
			String converted = HTMLTagsConverter.convert("<a href=\"javascript:doIt()\">link</a>", context, true);

			Element a = firstElement(converted, "a");
			Matcher matcher = matchInlineScript(a.attr("onclick"));
			assertAll(
				() -> assertEquals("#", a.attr("href")),
				() -> assertEquals("myForm", matcher.group(1)),
				() -> assertEquals("doIt()", encryptionHandler.decryptScript(matcher.group(2)), "the script must be encrypted with the solution handler"),
				() -> assertEquals("{}", matcher.group(3)));
		}

		@Test
		void externalCallHrefOnlyLosesTheExternalCallMarker()
		{
			String converted = HTMLTagsConverter.convert("<a href=\"javascript:doIt()\" externalcall=\"true\">link</a>", context, true);

			Element a = firstElement(converted, "a");
			assertAll(
				() -> assertFalse(a.hasAttr("externalcall")),
				() -> assertFalse(a.hasAttr("onclick")),
				() -> assertEquals("javascript:doIt()", a.attr("href")));
		}

		@Test
		void eventAttributeGetsBrowserArgumentsMap() throws Exception
		{
			String converted = HTMLTagsConverter.convert("<div onclick=\"javascript:doIt(browser:x, browser:y)\">a</div>", context, true);

			Matcher matcher = matchInlineScript(firstElement(converted, "div").attr("onclick"));
			assertAll(
				() -> assertEquals("{'x' : x, 'y' : y}", matcher.group(3)),
				() -> assertEquals("doIt(browser:x, browser:y)", encryptionHandler.decryptScript(matcher.group(2))));
		}

		@Test
		void encryptionFailureWritesAnEmptyScript()
		{
			when(flattenedSolution.getEncryptionHandler()).thenThrow(new IllegalStateException("no encryption"));

			String converted = HTMLTagsConverter.convert("<button onclick=\"javascript:doIt()\">a</button>", context, true);

			assertEquals("executeInlineScript('myForm', '', {});return false;", firstElement(converted, "button").attr("onclick"));
		}

		@Test
		void browserArgumentWithoutEndDoesNotBreakTheConversion()
		{
			// the browser argument runs until the end of the script, so its end cannot be found; the argument is skipped
			String converted = HTMLTagsConverter.convert("<div onclick=\"javascript:x=browser:abc\">a</div>", context, true);

			assertEquals("{}", matchInlineScript(firstElement(converted, "div").attr("onclick")).group(3));
		}

		@Test
		void mediaUrlIsRewrittenToTheFlattenedSolutionResource()
		{
			String converted = HTMLTagsConverter.convert("<img src=\"media:///images/logo.png\">", context, true);

			assertEquals("resources/fs/mySolution/images/logo.png?clientnr=3", firstElement(converted, "img").attr("src"));
		}

		@Test
		void deprecatedBlobloaderMediaUrlIsStripped()
		{
			String converted = HTMLTagsConverter.convert(
				"<img src=\"media:///servoy_blobloader?servername=example&tablename=t&dataprovider=d\">", context, true);

			assertEquals("", firstElement(converted, "img").attr("src"));
		}
	}

	@Nested
	class DecryptInlineScript
	{
		@Test
		void replacesBrowserArgumentsWithTheParameters() throws Exception
		{
			String encrypted = encryptionHandler.encryptScript("doIt(browser:text, browser:nr)");
			JSONObject params = new JSONObject();
			params.put("text", "hello");
			params.put("nr", 5);

			assertEquals("doIt('hello', 5)", HTMLTagsConverter.decryptInlineScript(encrypted, params, flattenedSolution));
		}

		@Test
		void scriptWithoutBrowserArgumentsIsReturnedAsIs() throws Exception
		{
			String encrypted = encryptionHandler.encryptScript("doIt()");

			assertEquals("doIt()", HTMLTagsConverter.decryptInlineScript(encrypted, new JSONObject(), flattenedSolution));
		}

		@Test
		void invalidEncryptedScriptReturnsNull()
		{
			assertNull(HTMLTagsConverter.decryptInlineScript("not-encrypted", new JSONObject(), flattenedSolution));
		}
	}
}
