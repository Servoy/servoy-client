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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Tests for {@link MimeTypes}: content type detection from the first bytes (magic numbers) and from the file name.
 */
@SuppressWarnings("nls")
class MimeTypesTest
{
	private static byte[] bytes(int... values)
	{
		byte[] result = new byte[values.length];
		for (int i = 0; i < values.length; i++)
		{
			result[i] = (byte)values[i];
		}
		return result;
	}

	private static byte[] ascii(String s)
	{
		return s.getBytes(StandardCharsets.ISO_8859_1);
	}

	private static byte[] withHeader(byte[] header, int totalLength)
	{
		// real files are longer than the 12 bytes that are inspected
		byte[] data = new byte[totalLength];
		System.arraycopy(header, 0, data, 0, header.length);
		for (int i = header.length; i < totalLength; i++)
		{
			data[i] = 'x';
		}
		return data;
	}

	@Test
	void nullDataHasNoContentType()
	{
		assertNull(MimeTypes.getContentType(null));
		assertNull(MimeTypes.getContentType(null, "a.png"));
	}

	@Test
	void images()
	{
		assertEquals("image/png", MimeTypes.getContentType(withHeader(bytes(137, 80, 78, 71, 13, 10, 26, 10), 40)));
		assertEquals("image/gif", MimeTypes.getContentType(withHeader(ascii("GIF89a"), 40)));
		assertEquals("image/bmp", MimeTypes.getContentType(withHeader(ascii("BM"), 40)));
		assertEquals("image/tiff", MimeTypes.getContentType(withHeader(bytes(0x49, 0x49, 0x2a, 0x00), 40)), "little endian");
		assertEquals("image/tiff", MimeTypes.getContentType(withHeader(bytes(0x4D, 0x4D, 0x00, 0x2a), 40)), "big endian");
		assertEquals("image/photoshop", MimeTypes.getContentType(withHeader(bytes(0x38, 0x42, 0x50, 0x53, 0x00, 0x01), 40)));
		assertEquals("image/x-bitmap", MimeTypes.getContentType(withHeader(ascii("#define x_width 16"), 40)));
		assertEquals("image/x-pixmap", MimeTypes.getContentType(withHeader(ascii("! XPM2"), 40)));
		assertEquals("image/webp", MimeTypes.getContentType(withHeader(ascii("RIFF\0\0\0\0WEBPVP8 "), 40)));
	}

	@Test
	void jpegVariants()
	{
		assertEquals("image/jpeg", MimeTypes.getContentType(withHeader(bytes(0xFF, 0xD8, 0xFF, 0xE0), 40)), "JFIF");
		assertEquals("image/jpeg",
			MimeTypes.getContentType(withHeader(bytes(0xFF, 0xD8, 0xFF, 0xE1, 0x00, 0x10, 'E', 'x', 'i', 'f', 0x00), 40)), "Exif");
	}

	@ParameterizedTest
	@CsvSource({ "ftypheic", "ftypHEIC", "ftypmif1" })
	void heif(String brand)
	{
		byte[] header = new byte[12];
		System.arraycopy(ascii(brand), 0, header, 4, 8);

		assertEquals("image/heif", MimeTypes.getContentType(withHeader(header, 40)));
	}

	@Test
	void documentsAndArchives()
	{
		assertEquals("application/pdf", MimeTypes.getContentType(withHeader(ascii("%PDF-1.7"), 40)));
		assertEquals("application/postscript", MimeTypes.getContentType(withHeader(ascii("%!PS-Adobe-3.0"), 40)));
		assertEquals("application/zip", MimeTypes.getContentType(withHeader(bytes('P', 'K', 3, 4), 40)));
		assertEquals("application/acad", MimeTypes.getContentType(withHeader(bytes('A', 'C', '1', '0', '1', '8', 0, 0, 0, 0, 0), 40)));
	}

	@Test
	void javaFormats()
	{
		assertEquals("application/java-vm", MimeTypes.getContentType(withHeader(bytes(0xCA, 0xFE, 0xBA, 0xBE), 40)));
		assertEquals("application/x-java-serialized-object", MimeTypes.getContentType(withHeader(bytes(0xAC, 0xED, 0x00, 0x05), 40)));
	}

	@Test
	void audio()
	{
		assertEquals("audio/mp3", MimeTypes.getContentType(withHeader(ascii("ID3"), 40)), "with an ID3 tag");
		assertEquals("audio/mp3", MimeTypes.getContentType(withHeader(bytes(0xFF, 0xFB, 0x30), 40)), "a bare mpeg frame");
		assertEquals("audio/x-wav", MimeTypes.getContentType(withHeader(ascii("RIFF\0\0\0\0WAVEfmt "), 40)));
		assertEquals("audio/basic", MimeTypes.getContentType(withHeader(ascii(".snd"), 40)), "big endian au");
		assertEquals("audio/basic", MimeTypes.getContentType(withHeader(ascii("dns."), 40)), "little endian au");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = { //
		"<!DOCTYPE html>", //
		"<html><body>", //
		"<HTML><BODY>", //
		"<head><title>", //
		"<HEAD><TITLE>", //
		"<body>hello", //
		"<BODY>hello" //
	})
	void html(String start)
	{
		assertEquals("text/html", MimeTypes.getContentType(withHeader(ascii(start), 40)));
	}

	@Test
	void xmlInUtf8AndUtf16()
	{
		assertEquals("application/xml", MimeTypes.getContentType(withHeader(ascii("<?xml version=\"1.0\"?>"), 40)));
		assertEquals("application/xml", MimeTypes.getContentType(withHeader(bytes(0xfe, 0xff, 0, '<', 0, '?', 0, 'x'), 40)), "utf-16 big endian");
		assertEquals("application/xml", MimeTypes.getContentType(withHeader(bytes(0xff, 0xfe, '<', 0, '?', 0, 'x', 0), 40)), "utf-16 little endian");
	}

	@Test
	void anOleDocumentUsesTheNameToTellWordExcelAndPowerpointApart()
	{
		byte[] ole = withHeader(bytes(0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1), 40);

		assertEquals("application/msword", MimeTypes.getContentType(ole));
		assertEquals("application/msword", MimeTypes.getContentType(ole, "unknown.zzz"));
		assertEquals("application/vnd.ms-excel", MimeTypes.getContentType(ole, "sheet.xls"));
		assertEquals("application/vnd.ms-powerpoint", MimeTypes.getContentType(ole, "slides.ppt"));
	}

	@Test
	void aZipUsesTheNameForOfficeDocuments()
	{
		byte[] zip = withHeader(bytes('P', 'K', 3, 4), 40);

		assertEquals("application/vnd.openxmlformats-officedocument.wordprocessingml.document", MimeTypes.getContentType(zip, "letter.docx"));
		assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", MimeTypes.getContentType(zip, "sheet.xlsx"));
		assertEquals("application/vnd.oasis.opendocument.text", MimeTypes.getContentType(zip, "letter.odt"));
		assertEquals("application/zip", MimeTypes.getContentType(zip, "archive.zzz"));
	}

	@Test
	void unknownContentFallsBackToTheName()
	{
		byte[] text = withHeader(ascii("just some text"), 40);

		assertNull(MimeTypes.getContentType(text));
		assertEquals("text/plain", MimeTypes.getContentType(text, "notes.txt"));
		assertEquals("text/css", MimeTypes.getContentType(text, "style.css"));
		assertNull(MimeTypes.getContentType(text, "no-extension"));
	}

	@ParameterizedTest
	@CsvSource({ //
		"image.png, image/png", //
		"photo.JPG, image/jpeg", //
		"photo.jpeg, image/jpeg", //
		"doc.pdf, application/pdf", //
		"page.htm, text/html", //
		"style.css, text/css", //
		"script.js, text/javascript", //
		"data.json, application/json", //
		"drawing.svg, image/svg+xml", //
		"dir.with.dots/file.txt, text/plain" //
	})
	void guessContentTypeFromName(String name, String expected)
	{
		assertEquals(expected, MimeTypes.guessContentTypeFromName(name));
	}

	@Test
	void guessContentTypeFromNameWithoutAUsableExtension()
	{
		assertNull(MimeTypes.guessContentTypeFromName(null));
		assertNull(MimeTypes.guessContentTypeFromName("README"));
		assertNull(MimeTypes.guessContentTypeFromName("file.unknownextension"));
		assertNull(MimeTypes.guessContentTypeFromName("trailingdot."));
	}
}
