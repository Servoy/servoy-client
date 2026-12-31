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

package com.servoy.j2db.util;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Types;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

import com.servoy.j2db.query.ColumnType;

/**
 * Tests for {@link XMLUtils}.
 */
@SuppressWarnings("nls")
class XMLUtilsTest
{
	private static Document parse(String xml) throws Exception
	{
		return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
	}

	// ---------------------------------------------------------------- DOM helpers

	@Test
	void childNodesAreFoundByNameIgnoringCase() throws Exception
	{
		Node root = parse("<root><item>a</item><ITEM>b</ITEM><other>c</other></root>").getDocumentElement();

		NodeList items = XMLUtils.getChildNodesByName(root, "item");

		assertEquals(2, items.getLength());
		assertEquals("a", XMLUtils.getNodeValue(items.item(0)));
		assertEquals("b", XMLUtils.getNodeValue(items.item(1)));
		assertEquals(0, XMLUtils.getChildNodesByName(root, "missing").getLength());
		assertNull(XMLUtils.getChildNodesByName(null, "item"));
	}

	@Test
	void theFirstChildNodeIsFoundByName() throws Exception
	{
		Node root = parse("<root><item>a</item><item>b</item></root>").getDocumentElement();

		assertEquals("a", XMLUtils.getNodeValue(XMLUtils.getChildNodeByName(root, "ITEM")));
		assertNull(XMLUtils.getChildNodeByName(root, "missing"));
		assertNull(XMLUtils.getChildNodeByName(null, "item"));
	}

	@Test
	void nodeValueOfAnElementIsItsTextAndOfATextNodeItself() throws Exception
	{
		Node root = parse("<root><text>hello</text><empty/></root>").getDocumentElement();
		Node text = XMLUtils.getChildNodeByName(root, "text");

		assertEquals("hello", XMLUtils.getNodeValue(text));
		assertEquals("hello", XMLUtils.getNodeValue(text.getFirstChild()));
		assertNull(XMLUtils.getNodeValue(XMLUtils.getChildNodeByName(root, "empty")));
		assertNull(XMLUtils.getNodeValue(null));
	}

	@Test
	void nodeAttribute() throws Exception
	{
		Node item = parse("<item name=\"x\" size=\"3\"/>").getDocumentElement();

		assertEquals("x", XMLUtils.getNodeAttribute(item, "name"));
		assertEquals("3", XMLUtils.getNodeAttribute(item, "size"));
		assertNull(XMLUtils.getNodeAttribute(item, "missing"));
		assertNull(XMLUtils.getNodeAttribute(null, "name"));
	}

	// ---------------------------------------------------------------- toPCDATA

	@Test
	void toPCDATAEscapesTheMarkupCharacters()
	{
		assertEquals("a &lt;b&gt; &amp; c", XMLUtils.toPCDATA("a <b> & c"));
		assertEquals("quotes \" and ' are kept", XMLUtils.toPCDATA("quotes \" and ' are kept"));
		assertNull(XMLUtils.toPCDATA(null));
		assertEquals("", XMLUtils.toPCDATA(""));
	}

	@Test
	void toPCDATAKeepsValidWhitespaceAndUnicode()
	{
		assertEquals("tab\tnewline\ncr\r", XMLUtils.toPCDATA("tab\tnewline\ncr\r"));
		assertEquals("\u00e9\u20ac", XMLUtils.toPCDATA("\u00e9\u20ac"));
		String emoji = new StringBuilder().appendCodePoint(0x1F600).toString();
		assertEquals("smile " + emoji, XMLUtils.toPCDATA("smile " + emoji), "a supplementary character is valid XML");
	}

	@Test
	void toPCDATADropsCharactersThatAreNotValidXml()
	{
		assertEquals("ab", XMLUtils.toPCDATA("a\u0000b"));
		assertEquals("ab", XMLUtils.toPCDATA("a\u0001b"));
	}

	// ---------------------------------------------------------------- checks

	@Test
	void checkElement()
	{
		assertDoesNotThrow(() -> XMLUtils.checkElement("table", "table"));
		SAXException e = assertThrows(SAXException.class, () -> XMLUtils.checkElement("column", "table"));
		assertTrue(e.getMessage().contains("'table'"), e.getMessage());
	}

	@Test
	void checkAttributeNotNull()
	{
		assertDoesNotThrow(() -> XMLUtils.checkAttributeNotNull("v", "name", "table"));
		SAXException e = assertThrows(SAXException.class, () -> XMLUtils.checkAttributeNotNull(null, "name", "table"));
		assertTrue(e.getMessage().contains("'name'") && e.getMessage().contains("'table'"), e.getMessage());
	}

	@Test
	void checkVersions()
	{
		assertDoesNotThrow(() -> XMLUtils.checkXMLVersion("5", 5, "root"));
		assertThrows(SAXException.class, () -> XMLUtils.checkXMLVersion("4", 5, "root"));
		assertThrows(SAXException.class, () -> XMLUtils.checkXMLVersion(null, 5, "root"));
		assertThrows(SAXException.class, () -> XMLUtils.checkXMLVersion("x", 5, "root"));

		assertDoesNotThrow(() -> XMLUtils.checkRepositoryVersion("60", 60, "root"));
		assertThrows(SAXException.class, () -> XMLUtils.checkRepositoryVersion("59", 60, "root"));
		assertThrows(SAXException.class, () -> XMLUtils.checkRepositoryVersion(null, 60, "root"));
	}

	@Test
	void parseIntWrapsTheNumberFormatException() throws Exception
	{
		assertEquals(42, XMLUtils.parseInt("42"));
		SAXException e = assertThrows(SAXException.class, () -> XMLUtils.parseInt("forty two"));
		assertTrue(e.getException() instanceof NumberFormatException);
	}

	@Test
	void createXMLReader() throws Exception
	{
		assertNotNull(XMLUtils.createXMLReader());
	}

	/**
	 * Parses the xml with a reader from {@link XMLUtils#createXMLReader()} and returns the character data and the names of the elements that were seen.
	 */
	private static String parseText(String xml, boolean validate) throws Exception
	{
		XMLReader reader = XMLUtils.createXMLReader();
		if (validate) reader.setFeature("http://xml.org/sax/features/validation", true);
		StringBuilder text = new StringBuilder();
		reader.setContentHandler(new DefaultHandler()
		{
			@Override
			public void startElement(String uri, String localName, String qName, org.xml.sax.Attributes attributes)
			{
				text.append('<').append(qName).append('>');
			}

			@Override
			public void characters(char[] ch, int start, int length)
			{
				text.append(ch, start, length);
			}
		});
		// same as the import engines: validation errors are fatal
		reader.setErrorHandler(new DefaultHandler()
		{
			@Override
			public void error(org.xml.sax.SAXParseException e) throws SAXException
			{
				throw e;
			}
		});
		reader.parse(new InputSource(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))));
		return text.toString();
	}

	@Test
	void externalGeneralEntityIsNotResolved(@TempDir Path dir) throws Exception
	{
		Path secret = dir.resolve("secret.txt");
		Files.writeString(secret, "TOP-SECRET-CONTENT");
		String xml = "<?xml version=\"1.0\"?>\n<!DOCTYPE root [ <!ENTITY xxe SYSTEM \"" + secret.toUri() + "\"> ]>\n<root>[&xxe;]</root>";

		String text = null;
		try
		{
			text = parseText(xml, false);
		}
		catch (SAXException e)
		{
			// rejecting the document is fine, resolving the entity is not
		}
		if (text != null)
		{
			assertTrue(text.contains("<root>"), text);
			assertTrue(!text.contains("TOP-SECRET-CONTENT"), "the content of the external file was read: " + text);
		}
	}

	/**
	 * Parses the xml (PORT is replaced by a free local port) while a listener on that port records whether anything connected. The listener closes every
	 * connection at once, so a parser that does connect fails fast instead of waiting for an answer.
	 */
	private static boolean parseAndCheckForConnection(String xmlWithPortPlaceholder) throws Exception
	{
		AtomicBoolean connected = new AtomicBoolean();
		try (ServerSocket server = new ServerSocket(0, 5, InetAddress.getLoopbackAddress()))
		{
			Thread listener = new Thread(() -> {
				try
				{
					while (true)
					{
						server.accept().close();
						connected.set(true);
					}
				}
				catch (IOException e)
				{
					// server socket closed, done
				}
			}, "XMLUtilsTest listener");
			listener.setDaemon(true);
			listener.start();
			try
			{
				parseText(xmlWithPortPlaceholder.replace("PORT", Integer.toString(server.getLocalPort())), false);
			}
			catch (SAXException | IOException e)
			{
				// failing is fine, connecting is not
			}
			// give a connection that was just made time to be accepted
			Thread.sleep(200);
		}
		return connected.get();
	}

	@Test
	void externalEntityUrlIsNotFetched() throws Exception
	{
		assertTrue(!parseAndCheckForConnection(
			"<?xml version=\"1.0\"?>\n<!DOCTYPE root [ <!ENTITY xxe SYSTEM \"http://127.0.0.1:PORT/entity\"> ]>\n<root>&xxe;</root>"),
			"the parser connected to the url of the external entity");
	}

	@Test
	void externalDtdIsNotLoaded(@TempDir Path dir) throws Exception
	{
		Path dtd = dir.resolve("evil.dtd");
		Files.writeString(dtd, "<!ENTITY fromdtd \"DTD-WAS-LOADED\">");
		String xml = "<?xml version=\"1.0\"?>\n<!DOCTYPE root SYSTEM \"" + dtd.toUri() + "\">\n<root>[&fromdtd;]</root>";

		String text = null;
		try
		{
			text = parseText(xml, false);
		}
		catch (SAXException e)
		{
			// rejecting the document is fine, loading the dtd is not
		}
		if (text != null)
		{
			assertTrue(!text.contains("DTD-WAS-LOADED"), "the external dtd was loaded: " + text);
		}
	}

	@Test
	void externalDtdUrlIsNotFetched() throws Exception
	{
		assertTrue(!parseAndCheckForConnection("<?xml version=\"1.0\"?>\n<!DOCTYPE root SYSTEM \"http://127.0.0.1:PORT/evil.dtd\">\n<root/>"),
			"the parser connected to the url of the external dtd");
	}

	@Test
	void internalDtdOfAnExportStillValidates() throws Exception
	{
		// same shape as XMLExporter.VERSION_DTD
		String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + "<!DOCTYPE version_info [\n" +
			"  <!ELEMENT version_info (xml_version, repository_version, servoy_version, servoy_build, timestamp)>\n" + "  <!ELEMENT xml_version (#PCDATA)>\n" +
			"  <!ELEMENT repository_version (#PCDATA)>\n" + "  <!ELEMENT servoy_version (#PCDATA)>\n" + "  <!ELEMENT servoy_build (#PCDATA)>\n" +
			"  <!ELEMENT timestamp (#PCDATA)>\n" + "]>\n" +
			"<version_info><xml_version>5</xml_version><repository_version>60</repository_version><servoy_version>2026.3</servoy_version>" +
			"<servoy_build>1</servoy_build><timestamp>123</timestamp></version_info>";

		assertEquals("<version_info><xml_version>5<repository_version>60<servoy_version>2026.3<servoy_build>1<timestamp>123", parseText(xml, true));
	}

	@Test
	void internalDtdStillRejectsAnInvalidDocument() throws Exception
	{
		String xml = "<?xml version=\"1.0\"?>\n<!DOCTYPE version_info [\n  <!ELEMENT version_info (xml_version)>\n  <!ELEMENT xml_version (#PCDATA)>\n]>\n" +
			"<version_info><unknown/></version_info>";
		assertThrows(SAXException.class, () -> parseText(xml, true), "validation must still be active");
	}

	@Test
	void internalEntitiesStillWork() throws Exception
	{
		assertEquals("<root>hello world", parseText("<?xml version=\"1.0\"?>\n<!DOCTYPE root [ <!ENTITY a \"hello world\"> ]>\n<root>&a;</root>", false));
	}

	@Test
	void entityExpansionIsLimited() throws Exception
	{
		StringBuilder xml = new StringBuilder("<?xml version=\"1.0\"?>\n<!DOCTYPE lolz [\n <!ENTITY lol \"lol\">\n");
		String ten = "&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;";
		for (int i = 1; i <= 9; i++)
		{
			String previous = i == 1 ? ten : ten.replace("lol", "lol" + (i - 1));
			xml.append(" <!ENTITY lol").append(i).append(" \"").append(previous).append("\">\n");
		}
		xml.append("]>\n<lolz>&lol9;</lolz>");
		// lol9 would expand to 10^9 times 'lol'
		assertThrows(SAXException.class, () -> parseText(xml.toString(), false));
	}

	// ---------------------------------------------------------------- stripXMLComment

	@Test
	void stripXMLCommentRemovesEveryCommentNonGreedy()
	{
		assertEquals(" <important/> ", XMLUtils.stripXMLComment("<!-- a --> <important/> <!-- b -->"));
		assertEquals("<a/><b/>", XMLUtils.stripXMLComment("<a/><!-- multi\nline\ncomment --><b/>"));
		assertEquals("no comments", XMLUtils.stripXMLComment("no comments"));
		assertNull(XMLUtils.stripXMLComment(null));
	}

	// ---------------------------------------------------------------- column types

	@Test
	void serializeColumnType()
	{
		assertEquals("[12,50,0]", XMLUtils.serializeColumnType(ColumnType.getInstance(Types.VARCHAR, 50, 0)));
		assertEquals("[2003,0,0,4]", XMLUtils.serializeColumnType(ColumnType.getInstance(Types.ARRAY, 0, 0, Types.INTEGER)), "the sub type is only written when set");
		assertNull(XMLUtils.serializeColumnType(null));
	}

	@Test
	void serializeColumnTypeArray()
	{
		List<ColumnType> types = List.of(ColumnType.getInstance(Types.INTEGER, 0, 0), ColumnType.getInstance(Types.NUMERIC, 10, 2));

		assertEquals("[[4,0,0],[2,10,2]]", XMLUtils.serializeColumnTypeArray(types));
		assertNull(XMLUtils.serializeColumnTypeArray(null));
		assertNull(XMLUtils.serializeColumnTypeArray(List.of()));
	}

	@Test
	void parseColumnTypeArray()
	{
		List<ColumnType> types = XMLUtils.parseColumnTypeArray("[[4,0,0],[2,10,2],[2003,0,0,4]]");

		assertEquals(3, types.size());
		assertSame(ColumnType.getInstance(Types.INTEGER, 0, 0), types.get(0), "column types are interned");
		assertEquals(ColumnType.getInstance(Types.NUMERIC, 10, 2), types.get(1));
		assertEquals(Types.INTEGER, types.get(2).getSubType());
	}

	@Test
	void parseAndSerializeRoundTrip()
	{
		List<ColumnType> types = List.of(ColumnType.getInstance(Types.VARCHAR, 255, 0), ColumnType.getInstance(Types.ARRAY, 0, 0, Types.VARCHAR));

		assertEquals(types, XMLUtils.parseColumnTypeArray(XMLUtils.serializeColumnTypeArray(types)));
	}

	@Test
	void parseColumnTypeArrayOfNothingOrGarbage()
	{
		assertNull(XMLUtils.parseColumnTypeArray(null));
		assertNull(XMLUtils.parseColumnTypeArray("[]"));
		assertNull(XMLUtils.parseColumnTypeArray("not json"), "a parse error is logged, not thrown");
	}
}
