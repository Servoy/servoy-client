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
import java.nio.charset.StandardCharsets;
import java.sql.Types;
import java.util.List;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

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
		assertEquals("ab", XMLUtils.toPCDATA("a\uFFFEb"));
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
