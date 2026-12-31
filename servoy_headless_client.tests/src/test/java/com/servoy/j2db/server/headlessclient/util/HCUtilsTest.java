/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2015 Servoy BV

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

package com.servoy.j2db.server.headlessclient.util;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import com.servoy.j2db.util.HtmlUtils;

import jakarta.servlet.http.HttpServletRequest;


/**
 * @author rgansevles
 *
 */
@ExtendWith(MockitoExtension.class)
public class HCUtilsTest
{
	@Mock
	private HttpServletRequest request;

	/**
	 * HCUtils.replaceForwardedHost always calls all forwarding header/attribute
	 * combinations. Lenient defaults here prevent Mockito strict-stub failures in
	 * tests that only stub a subset; individual tests override as needed.
	 */
	@BeforeEach
	public void stubForwardingDefaults()
	{
		Mockito.lenient().when(request.getHeader("X-Forwarded-Host")).thenReturn(null);
		Mockito.lenient().when(request.getHeader("X-Forwarded-Proto")).thenReturn(null);
		Mockito.lenient().when(request.getHeader("X-Forwarded-Scheme")).thenReturn(null);
		Mockito.lenient().when(request.getHeader("Forwarded")).thenReturn(null);
	}

	@Test
	public void sanitizeNull()
	{
		assertNull(HCUtils.sanitize(null));
	}

	@Test
	public void sanitizeSimpleHtmlWithSpaces()
	{
		String html = "Hello <span    class= \"myclass\" >World\t</span>";
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase(html, HCUtils.sanitize(html)));
	}

	@Test
	public void sanitizeUnknownHtml()
	{
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase("aap mies", HCUtils.sanitize("aap <noot \n>mies</noot>")));
	}

	@Test
	public void sanitizeInvalidHtml()
	{
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase("noot", HCUtils.sanitize("<aap>noot</mies>")));
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase("Hello", HCUtils.sanitize("Hello <aap class=\"bla>noot</aap>")));
	}

	@Test
	public void sanitizeScript()
	{
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase("XSSStored", HCUtils.sanitize("XSSStored<script>alert(1)</script>")));
	}

	@Test
	public void sanitizeAllowClasses()
	{
		String html = "<div class=\"abc\">Hi</div>";
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase(html, HCUtils.sanitize(html)));
	}

	@Test
	public void sanitizeAllowStyleOnElement()
	{
		String html = "<div style=\"color:#0000FF\"> <h3>This is a heading</h3> <p>This is a paragraph.</p></div>";
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase(html, HCUtils.sanitize(html)));
	}

	@Test
	public void sanitizeAllowInlineStyle()
	{
		String html = "<html><head>" + //
			"<style>" + //
			"body {" + //
			"    background-color: linen;" + //
			"}" + //

			"h1 {" + //
			"    color: maroon;" + //
			"    margin-left: 40px;" + //
			"} " + //
			"</style>" + //
			"</head>" + //
			"<body>XXX</body>" + //
			"</html>";

		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase(html, HCUtils.sanitize(html)));
	}

	@Test
	public void sanitizeAllowAnchorRelativeHref()
	{
		String html = "<a href=\"details\">details</a>";
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase(html, HCUtils.sanitize(html)));
	}

	@Test
	@Disabled("single quotes are transformed to double quotes and tbody is inserted in table")
	public void testComplexSafeHtml()
	{
		String html = "<html><head><style type=\"text/css\">.header " + //
			"{font-family: Tahoma, Verdana, Helvetica, sans-serif;font-size: 10pt;" + //
			"font-weight: bold;background-color: #7289AB ;" + //
			"text-decoration: none;cellpadding:\"3\"}." + //
			"body {font-family:  Tahoma, Verdana, Helvetica, sans-serif; font-size: 10t;" + //
			" color: #000000 ;    text-decoration: none;}    .wordBreak{    word-wrap: break-word;" + //
			"    word-break: break-all;}    " + //
			"table.body tr, table.body td {    borderwidth: 8px;}</style>" + //
			"</head><body>" + //
			"<table border=\"0\" class=\"body\" width=\"100%\" >" + //
			"<tr class=\"header\">" + //
			"<td width=\"2%\"><a href=\"javascript:gotoAction(42)\" title=\"Show Details\">" + //
			"<img src=\"media:///16p_arrow_right_green.png\" /></a></td>" + //
			"<td width=\"2%\" ></td><td align=\"left\">Fri Sep 16, 2016  13:31</td><td >Created by The test</td></tr>" + //
			"<tr class=\"body\"><td class=\"wordBreak\" colspan=\"4\">Hello <em>world</em></td></tr>" + //
			"</table></body></html>";
		CharSequence sanitized = HCUtils.sanitize(html);
		assertTrue(HtmlUtils.equalsIgnoreWhitespaceAndCase(html, sanitized));
	}

	@Test
	public void shouldNotReplaceWithoutForwardedHeaders()
	{
		Mockito.when(request.getHeader("Host")).thenReturn("localhost:8080");
		Mockito.when(request.getScheme()).thenReturn("http");

		assertEquals("http://localhost:8080/test", HCUtils.replaceForwardedHost("http://localhost:8080/test", request));
	}

	@Test
	public void shouldIgnoreForwardedHostWithPathUserInfoOrScheme()
	{
		Mockito.when(request.getHeader("Host")).thenReturn("localhost:8080");
		Mockito.when(request.getScheme()).thenReturn("http");

		for (String bad : new String[] { "evil.com/path", "user@evil.com", "evil.com\r\nX: 1", "http://evil.com", "evil.com:port", "ev il.com", "" })
		{
			Mockito.when(request.getHeader("X-Forwarded-Host")).thenReturn(bad);
			assertEquals("http://localhost:8080/test", HCUtils.replaceForwardedHost("http://localhost:8080/test", request), bad);
		}
	}

	@Test
	public void shouldIgnoreForwardedSchemeThatIsNotHttp()
	{
		Mockito.when(request.getHeader("Host")).thenReturn("localhost:8080");
		Mockito.when(request.getScheme()).thenReturn("http");

		for (String bad : new String[] { "javascript", "ftp", "https://evil.com" })
		{
			Mockito.when(request.getHeader("X-Forwarded-Proto")).thenReturn(bad);
			assertEquals("http://localhost:8080/test", HCUtils.replaceForwardedHost("http://localhost:8080/test", request), bad);
		}
	}

	@Test
	public void shouldAcceptHostWithPortAndIpv6()
	{
		Mockito.when(request.getHeader("Host")).thenReturn("localhost:8080");
		Mockito.when(request.getScheme()).thenReturn("http");

		Mockito.when(request.getHeader("X-Forwarded-Host")).thenReturn("www.servoy.com:8443");
		assertEquals("http://www.servoy.com:8443/test", HCUtils.replaceForwardedHost("http://localhost:8080/test", request));
		Mockito.when(request.getHeader("X-Forwarded-Host")).thenReturn("[::1]:8443");
		assertEquals("http://[::1]:8443/test", HCUtils.replaceForwardedHost("http://localhost:8080/test", request));
	}

	@Test
	public void shouldReplaceXForwardedHost()
	{
		Mockito.when(request.getHeader("Host")).thenReturn("localhost:8080");
		Mockito.when(request.getScheme()).thenReturn("http");
		Mockito.when(request.getHeader("X-Forwarded-Host")).thenReturn("www.servoy.com");

		assertEquals("http://www.servoy.com/test", HCUtils.replaceForwardedHost("http://localhost:8080/test", request));
	}

	@Test
	public void shouldReplaceXForwardedHostByAttribute()
	{
		Mockito.when(request.getHeader("Host")).thenReturn("localhost:8080");
		Mockito.when(request.getScheme()).thenReturn("http");
		Mockito.when(request.getAttribute("X-Forwarded-Host")).thenReturn("www.servoy.com");
		Mockito.lenient().when(request.getAttribute("X-Forwarded-Proto")).thenReturn(null);

		assertEquals("http://www.servoy.com/test", HCUtils.replaceForwardedHost("http://localhost:8080/test", request));
	}

	@Test
	public void shouldReplaceXForwardedHostMultiple()
	{
		Mockito.when(request.getHeader("Host")).thenReturn("localhost:8080");
		Mockito.when(request.getScheme()).thenReturn("http");
		Mockito.when(request.getHeader("X-Forwarded-Host")).thenReturn("www.servoy.com, www.proxy.com");

		assertEquals("http://www.servoy.com/test", HCUtils.replaceForwardedHost("http://localhost:8080/test", request));
	}

	@Test
	public void shouldReplaceXForwardedProto()
	{
		Mockito.when(request.getHeader("Host")).thenReturn("localhost:8080");
		Mockito.when(request.getScheme()).thenReturn("http");
		Mockito.when(request.getHeader("X-Forwarded-Proto")).thenReturn("https");

		assertEquals("https://www.servoy.com/test", HCUtils.replaceForwardedHost("http://www.servoy.com/test", request));
	}

	@Test
	public void shouldReplaceXForwardedProtoWithAttribute()
	{
		Mockito.when(request.getHeader("Host")).thenReturn("localhost:8080");
		Mockito.when(request.getScheme()).thenReturn("http");
		Mockito.lenient().when(request.getAttribute("X-Forwarded-Host")).thenReturn(null);
		Mockito.when(request.getAttribute("X-Forwarded-Proto")).thenReturn("https");

		assertEquals("https://www.servoy.com/test", HCUtils.replaceForwardedHost("http://www.servoy.com/test", request));
	}

	@Test
	public void shouldReplaceXForwardedScheme()
	{
		Mockito.when(request.getHeader("Host")).thenReturn("localhost:8080");
		Mockito.when(request.getScheme()).thenReturn("http");
		Mockito.when(request.getHeader("X-Forwarded-Scheme")).thenReturn("https");

		assertEquals("https://www.servoy.com/test", HCUtils.replaceForwardedHost("http://www.servoy.com/test", request));
	}

	@Test
	public void shouldReplaceForwarded_host()
	{
		Mockito.when(request.getHeader("Host")).thenReturn("localhost:8080");
		Mockito.when(request.getScheme()).thenReturn("http");
		Mockito.when(request.getHeader("Forwarded")).thenReturn("for=192.0.2.43, for=198.51.100.17;by=203.0.113.60;proto=http;host=www.servoy.com");

		assertEquals("http://www.servoy.com/test", HCUtils.replaceForwardedHost("http://localhost:8080/test", request));
	}

	@Test
	public void shouldReplaceForwarded_hostMultiple()
	{
		Mockito.when(request.getHeader("Host")).thenReturn("localhost:8080");
		Mockito.when(request.getScheme()).thenReturn("http");
		Mockito.when(request.getHeader("Forwarded")).thenReturn(
			"for=192.0.2.43, for=198.51.100.17;by=203.0.113.60;proto=http;host=www.servoy.com, host=www.proxy.com");

		assertEquals("http://www.servoy.com/test", HCUtils.replaceForwardedHost("http://localhost:8080/test", request));
	}

	@Test
	public void shouldReplaceForwarded_proto()
	{
		Mockito.when(request.getHeader("Host")).thenReturn("localhost:8080");
		Mockito.when(request.getScheme()).thenReturn("http");
		Mockito.when(request.getHeader("Forwarded")).thenReturn("for=192.0.2.43, for=198.51.100.17;by=203.0.113.60;proto=https");

		assertEquals("https://www.servoy.com/test", HCUtils.replaceForwardedHost("http://www.servoy.com/test", request));
	}

	@Test
	public void shouldReplaceForwarded_protoMultiple()
	{
		Mockito.when(request.getHeader("Host")).thenReturn("localhost:8080");
		Mockito.when(request.getScheme()).thenReturn("http");
		Mockito.when(request.getHeader("Forwarded")).thenReturn("for=192.0.2.43, for=198.51.100.17;by=203.0.113.60;proto=https, proto=http");

		assertEquals("https://www.servoy.com/test", HCUtils.replaceForwardedHost("http://www.servoy.com/test", request));
	}

	@Test
	public void supportsContentSecurityPolicyLevel3()
	{
		assertTrue(HCUtils.supportsContentSecurityPolicyLevel3(
			"Mozilla/5.0 (iPhone; CPU iPhone OS 18_6_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.4 Mobile/15E148 Safari/604.1"));
		// Some examples from https://explore.whatismybrowser.com/useragents/explore/software_name/cordova-based-app/
		assertFalse(HCUtils.supportsContentSecurityPolicyLevel3(
			"Mozilla/5.0 AppleWebKit/603.1.30 (KHTML, like Gecko) Version/10.0 Mobile/14E5239e Safari/602.1 cordova"));
		assertFalse(HCUtils.supportsContentSecurityPolicyLevel3(
			"Mozilla/5.0 (iPhone; CPU iPhone OS 17_5_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148/mx_dark app/tencent_wemeet product_id/TM_Product_SDK app_version/3.21.200.108 app_lang/en-us app_instance_id/4/mideaConnect MissonWebKit/240624002/en/com.midea.connect (ServiceNO)/MissonWKCordova"));
	}
}
