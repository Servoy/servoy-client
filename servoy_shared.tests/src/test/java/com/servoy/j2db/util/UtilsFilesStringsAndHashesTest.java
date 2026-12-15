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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.print.PageFormat;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import javax.print.attribute.Size2DSyntax;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.servoy.base.query.TypeInfo;
import com.servoy.j2db.query.ColumnType;

import de.rtner.security.auth.spi.PBKDF2Engine;
import de.rtner.security.auth.spi.PBKDF2HexFormatter;
import de.rtner.security.auth.spi.PBKDF2Parameters;

/**
 * The parts of {@link Utils} that {@link UtilsTest} does not reach: reading and
 * writing files, streams and urls, the string helpers, the hashes and cookie
 * values, json and number comparisons, arrays, the conversion of query
 * parameters and page formats.
 */
@SuppressWarnings("nls")
class UtilsFilesStringsAndHashesTest {
	@TempDir
	Path dir;

	@Nested
	class FilesAndStreams {
		@Test
		void aWrittenTextFileIsReadBackInItsCharset() throws Exception {
			File file = dir.resolve("text.txt").toFile();

			assertTrue(Utils.writeTXTFile(file, "caf\u00e9", StandardCharsets.ISO_8859_1));

			assertEquals(4, file.length(), "one byte per character in ISO-8859-1");
			assertEquals("caf\u00e9", Utils.getTXTFileContent(file, StandardCharsets.ISO_8859_1));
			assertTrue(Utils.writeTXTFile(file, "plain"));
			assertEquals("plain", Utils.getTXTFileContent(file));
		}

		@Test
		void withoutAFileNothingIsWrittenOrRead() {
			assertFalse(Utils.writeTXTFile(null, "x", StandardCharsets.UTF_8));
			assertFalse(Utils.writeFile(null, new byte[] { 1 }));
			assertNull(Utils.getTXTFileContent((File) null, StandardCharsets.UTF_8));
			assertNull(Utils.getTXTFileContent(dir.resolve("missing.txt").toFile(), StandardCharsets.UTF_8));
			assertNull(Utils.readFile(null, 10));
			assertNull(Utils.readFile(dir.resolve("missing.bin").toFile(), 10));
		}

		@Test
		void aBinaryFileIsWrittenInNewFoldersAndReadInFullOrInPart() throws Exception {
			File file = dir.resolve("a/b/data.bin").toFile();

			assertTrue(Utils.writeFile(file, "hello".getBytes(StandardCharsets.US_ASCII)),
					"the missing parent folders are created");

			assertEquals("hel", new String(Utils.readFile(file, 3), StandardCharsets.US_ASCII));
			assertEquals("hello", new String(Utils.readFile(file, -1), StandardCharsets.US_ASCII),
					"a negative size reads all");
			assertEquals("hello", new String(Utils.readFile(file, 100), StandardCharsets.US_ASCII),
					"never more than the file has");
		}

		@Test
		void aTextStreamIsReadLineByLineWithoutTheLastNewline() {
			ByteArrayInputStream in = new ByteArrayInputStream("first\r\nsecond\n".getBytes(StandardCharsets.UTF_8));

			assertEquals("first\nsecond", Utils.getTXTFileContent(in, StandardCharsets.UTF_8));
			assertEquals("", Utils.getTXTFileContent(new ByteArrayInputStream(new byte[0]), null));
		}

		@Test
		void aStreamCopyCountsTheBytesAndReportsProgressPerBlock() throws Exception {
			byte[] data = new byte[300];
			Arrays.fill(data, (byte) 7);
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			List<String> progress = new ArrayList<>();

			int copied = Utils.streamCopy(new ByteArrayInputStream(data), out, e -> progress.add(e.getActionCommand()),
					100);

			assertEquals(300, copied);
			assertArrayEquals(data, out.toByteArray());
			assertEquals(List.of("streamCopy", "streamCopy"), progress,
					"the data comes in blocks of 128 bytes: after 128 and after 256 bytes");
			assertEquals(0, Utils.streamCopy(null, out));
			assertEquals(0, Utils.streamCopy(new ByteArrayInputStream(data), (OutputStream) null));
		}

		@Test
		void onlyAZipWithEntriesIsAValidZip() throws Exception {
			File zip = dir.resolve("ok.zip").toFile();
			try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip.toPath()))) {
				out.putNextEntry(new ZipEntry("a.txt"));
				out.write("a".getBytes(StandardCharsets.UTF_8));
				out.closeEntry();
			}
			File empty = dir.resolve("empty.zip").toFile();
			new ZipOutputStream(Files.newOutputStream(empty.toPath())).close();
			File notAZip = Files.writeString(dir.resolve("text.zip"), "not a zip").toFile();

			assertTrue(Utils.isValidZipFile(zip));
			assertFalse(Utils.isValidZipFile(empty));
			assertFalse(Utils.isValidZipFile(notAZip));
		}

		@Test
		void theContentOfAFileOrAJarEntryUrlIsRead() throws Exception {
			Path text = Files.writeString(dir.resolve("page.txt"), "from a file");
			Path jar = dir.resolve("lib.jar");
			try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
				out.putNextEntry(new JarEntry("doc/entry.txt"));
				out.write("from a jar".getBytes(StandardCharsets.UTF_8));
				out.closeEntry();
			}

			assertEquals("from a file", Utils.getURLContent(text.toUri().toURL()));
			assertEquals("from a jar", Utils.getURLContent(new URL("jar:" + jar.toUri() + "!/doc/entry.txt")));
			assertEquals("fallback", Utils.getURLContent(dir.resolve("missing.txt").toUri().toURL(), "fallback"));
			assertEquals("from a file",
					new String(Utils.getURLContent(text.toUri().toString()), StandardCharsets.UTF_8));
			assertNull(Utils.getURLContent("no-protocol:/x"));
		}
	}

	@Nested
	class Strings {
		@Test
		void everyWordStartsWithACapital() {
			assertEquals("Hello World Foo", Utils.stringInitCap("hello WORLD fOO"));
			assertEquals("A B", Utils.stringInitCap("a  b"), "the words are separated by one space");
			assertEquals("", Utils.stringInitCap(null));
		}

		@Test
		void tagsAreRemovedAlsoWhenNested() {
			assertEquals("bold text", Utils.stringRemoveTags("<b>bold</b> text<br/>"));
			assertEquals("ac", Utils.stringRemoveTags("a<<b>>c"));
			assertNull(Utils.stringRemoveTags(null));
		}

		@Test
		void singleNewlinesBecomeBreaksAndEmptyLinesParagraphs() {
			assertEquals("<p>a<br/>b</p><p>c<br/></p>", Utils.toMultilineMarkup("a\nb\n\nc\r\n").toString());
			assertEquals("<p>a</p><p></p>", Utils.toMultilineMarkup("a\n\n").toString());
			assertNull(Utils.toMultilineMarkup(null));
		}

		@Test
		void aStringIsSplitOnEveryOccurrenceOfASingleCharacterSeparator() {
			assertArrayEquals(new String[] { "a", "b", "", "c" }, Utils.stringSplit("a,b,,c", ","));
			assertArrayEquals(new String[] { "a", "" }, Utils.stringSplit("a,", ","));
			assertArrayEquals(new String[] { "abc" }, Utils.stringSplit("abc", ","));
			assertArrayEquals(new String[0], Utils.stringSplit(null, ","));
		}

		@Test
		void aStringIsSplitOnTheFirstSeparatorThatIsNotEscaped() {
			assertArrayEquals(new String[] { "a|b", "c" }, Utils.stringSplit("a\\|b|c", '|', '\\'));
			assertArrayEquals(new String[] { "abc", null }, Utils.stringSplit("abc", '|', '\\'));
		}

		@Test
		void tokensAreTrimmedOnRequestAndEmptyTokensSkipped() {
			assertArrayEquals(new String[] { "a", "b", "c" }, Utils.getTokenElements("a, b,,c", ",", true));
			assertArrayEquals(new String[] { "a", " b", "c" }, Utils.getTokenElements("a, b,,c", ",", false));
			assertArrayEquals(new String[0], Utils.getTokenElements(null, ",", true));
			assertEquals(List.of("a", "b"), Utils.getTokenElementsAsList(" a ; b ", ";", true));
			assertEquals(List.of(" a ", " b "), Utils.getTokenElementsAsList(" a ; b ", ";", false));
			assertEquals(Collections.emptyList(), Utils.getTokenElementsAsList(null, ";", true));
		}

		@Test
		void aJoinLeavesTheSeparatorsOfNullElements() {
			assertEquals("a,,b", Utils.stringJoin(Arrays.asList("a", null, "b").iterator(), ','));
			assertEquals("a |  | b", Utils.stringJoin(Arrays.asList("a", null, "b").iterator(), " | "));
			assertEquals("1-2", Utils.stringJoin(new Object[] { Integer.valueOf(1), Integer.valueOf(2) }, '-'));
			assertEquals("x::y", Utils.stringJoin(new Object[] { "x", "y" }, "::"));
			assertNull(Utils.stringJoin((Object[]) null, ','));
			assertNull(Utils.stringJoin((java.util.Iterator<?>) null, ","));
		}

		@Test
		void aFindValueForTwoValuesMatchesThemInEveryPositionOfAMultiValueField() {
			assertEquals("a\nb||a\nb\n%||%\na\nb\n%||%\na\nb||a\n%\nb||a\n%\nb\n%||%\na\n%\nb\n%||%\na\n%\nb",
					Utils.getFindModeValueForMultipleValues(List.of("a", "b")));
			assertEquals("a||a\n%||%\na\n%||%\na", Utils.getFindModeValueForMultipleValues(List.of("a")));
		}

		@Test
		void aFindValueForMoreThanSixValuesFallsBackToALikeOfEachValue() {
			assertEquals("%a%||%b%||%c%||%d%||%e%||%f%||%g%",
					Utils.getFindModeValueForMultipleValues(List.of("a", "b", "c", "d", "e", "f", "g")));
		}

		@Test
		void aClassFileNameBecomesTheClassName() {
			assertEquals("com.servoy.Foo", Utils.changeFileNameToClassName("com/servoy/Foo.class"));
			assertEquals("a.b", Utils.changeFileNameToClassName("a\\b.CLASS"));
			assertNull(Utils.changeFileNameToClassName("notes.txt"));
			assertThrows(IllegalArgumentException.class, () -> Utils.changeFileNameToClassName(null));
		}
	}

	@Nested
	class HashesAndCookies {
		@Test
		void theMd5HashIsGivenAs32HexDigitsWithLeadingZerosOrInBase64() {
			assertEquals("f2695cf50b40919cffd33a0d9355b233", Utils.calculateMD5HashBase16("servoy"));
			assertEquals("00411460f7c92d2124a67ea0f4cb5f85", Utils.calculateMD5HashBase16("363"),
					"padded to 32 digits");
			assertEquals("8mlc9QtAkZz/0zoNk1WyMw==", Utils.calculateMD5HashBase64("servoy"));
		}

		@Test
		void aPbkdf2HashValidatesOnlyItsOwnPassword() {
			String hash = Utils.calculatePBKDF2("secret", 1000);

			assertTrue(hash.length() > 65, "a SHA256 hash: " + hash);
			assertTrue(Utils.validatePBKDF2Hash("secret", hash));
			assertFalse(Utils.validatePBKDF2Hash("Secret", hash));
			assertFalse(Utils.validatePBKDF2Hash(null, hash));
			assertFalse(Utils.validatePBKDF2Hash("secret", null));
			assertTrue(Utils.validatePrefixedPBKDF2Hash("secret", "PBKDF2:" + hash));
			assertFalse(Utils.validatePrefixedPBKDF2Hash("secret", hash),
					"without its prefix the hash is not a PBKDF2 hash");
		}

		@Test
		void anOlderSha1Pbkdf2HashIsStillValidated() {
			PBKDF2Parameters parameters = new PBKDF2Parameters("HmacSHA1", "ISO-8859-1",
					new byte[] { 1, 2, 3, 4, 5, 6, 7, 8 }, 1000);
			parameters.setDerivedKey(new PBKDF2Engine(parameters).deriveKey("secret"));
			String hash = new PBKDF2HexFormatter().toString(parameters);

			assertTrue(hash.length() <= 65, "a SHA1 hash: " + hash);
			assertTrue(Utils.validatePBKDF2Hash("secret", hash));
			assertFalse(Utils.validatePBKDF2Hash("other", hash));
		}

		@Test
		void aCookieValueSurvivesItsBase64Encoding() {
			String encoded = Utils.encodeCookieValue("h\u00e9llo; w\u00f6rld=1");

			assertTrue(encoded.startsWith("B64p_"), encoded);
			assertFalse(encoded.contains(";"), "safe to put in a cookie: " + encoded);
			assertEquals("h\u00e9llo; w\u00f6rld=1", Utils.decodeCookieValue(encoded));
			assertEquals("plain", Utils.decodeCookieValue("plain"), "a value that was not encoded is given as it is");
			assertNull(Utils.decodeCookieValue(null));
		}
	}

	@Nested
	class Comparisons {
		@Test
		void jsonValuesAreEqualByContentWhateverTheOrderOfTheirKeys() {
			JSONObject one = new JSONObject("{a:1,b:{c:[1,2]}}");
			JSONObject other = new JSONObject("{b:{c:[1,2]},a:1}");

			assertTrue(Utils.areJSONEqual(one, other));
			assertFalse(Utils.areJSONEqual(one, new JSONObject("{a:1,b:{c:[2,1]}}")), "the order in an array matters");
			assertTrue(Utils.areJSONEqual(new JSONObject("{a:1,_id:1}"), new JSONObject("{a:1,_id:2}"), "_.*"),
					"ignored keys are skipped");
			assertTrue(Utils.areJSONEqual(new JSONArray("[1,{x:2}]"), new JSONArray("[1,{x:2}]")));
			assertTrue(Utils.equalObjects(one, other), "equalObjects compares json by content too");
		}

		@Test
		void numbersAndTheirTextAreEqual() {
			assertTrue(Utils.equalObjects(Integer.valueOf(5), "5"));
			assertTrue(Utils.equalObjects("5.0", Integer.valueOf(5)));
			assertFalse(Utils.equalObjects(Integer.valueOf(5), "five"));
			assertFalse(Utils.equalObjects("five", Integer.valueOf(5)));
		}

		@ParameterizedTest
		@ValueSource(strings = { "long", "double", "integer", "float" })
		void aBigDecimalEqualsTheSameValueOfAnotherNumberType(String type) {
			Number two = switch (type) {
			case "long" -> Long.valueOf(2);
			case "double" -> Double.valueOf(2.0);
			case "integer" -> Integer.valueOf(2);
			default -> Float.valueOf(2.0f);
			};
			Number three = switch (type) {
			case "long" -> Long.valueOf(3);
			case "double" -> Double.valueOf(3.0);
			case "integer" -> Integer.valueOf(3);
			default -> Float.valueOf(3.0f);
			};

			assertTrue(Utils.equalObjects(new BigDecimal("2.00"), two));
			assertTrue(Utils.equalObjects(two, new BigDecimal("2.00")));
			assertFalse(Utils.equalObjects(new BigDecimal("2.00"), three));
			assertFalse(Utils.equalObjects(three, new BigDecimal("2.00")));
		}

		@Test
		void numbersAreEqualWithinThePrecision() {
			assertTrue(Utils.equalObjects(Double.valueOf(1.0), Double.valueOf(1.00000001)));
			assertFalse(Utils.equalObjects(Double.valueOf(1.0), Double.valueOf(1.001)));
			assertTrue(Utils.equalObjects(Double.valueOf(1.0), Double.valueOf(1.001), 0.01));
			assertFalse(Utils.equalObjects(Long.valueOf(Long.MAX_VALUE), Long.valueOf(Long.MAX_VALUE - 1)),
					"longs are not compared as doubles");
		}

		@Test
		void arraysAreEqualElementByElement() {
			assertTrue(Utils.equalObjects(new int[] { 1, 2 }, new long[] { 1, 2 }));
			assertFalse(Utils.equalObjects(new int[] { 1, 2 }, new int[] { 1, 3 }));
			assertFalse(Utils.equalObjects(new int[] { 1, 2 }, new int[] { 1, 2, 3 }));
			assertTrue(Utils.equalObjects(new String[] { "A" }, new String[] { "a" }, true));
		}
	}

	@Nested
	class ArraysAndValues {
		@Test
		void aMergeFillsTheShorterUpperArrayFromTheLowerOne() {
			String[] upper = { "a", "b" };
			String[] lower = { "x", "y", "z", "w" };

			assertArrayEquals(new String[] { "a", "b", "z", "w" }, Utils.arrayMerge(upper, lower));
			assertSame(lower, Utils.arrayMerge(null, lower));
			assertSame(upper, Utils.arrayMerge(upper, new String[] { "x" }));
			assertSame(upper, Utils.arrayMerge(upper, null));
		}

		@Test
		void aValueBecomesAnArray() {
			String[] values = { "a", "b" };
			Object[] copy = Utils.toArray(values);

			assertArrayEquals(values, copy);
			assertFalse(copy == (Object) values, "a copy");
			assertArrayEquals(new Object[] { "single" }, Utils.toArray("single"));
			assertNull(Utils.toArray(null));
		}

		@Test
		void aUuidIsReadFromItsBytesItsTextOrItself() {
			UUID uuid = UUID.randomUUID();

			assertEquals(uuid, Utils.getAsUUID(uuid.toBytes(), false));
			assertEquals(uuid, Utils.getAsUUID(uuid.toString(), false));
			assertSame(uuid, Utils.getAsUUID(uuid, false));
			assertNull(Utils.getAsUUID(null, true));
			assertNull(Utils.getAsUUID("not a uuid", false));
			assertNull(Utils.getAsUUID(Integer.valueOf(1), false));
			assertThrows(IllegalArgumentException.class, () -> Utils.getAsUUID("not a uuid", true));
			RuntimeException e = assertThrows(RuntimeException.class, () -> Utils.getAsUUID(Integer.valueOf(1), true));
			assertTrue(e.getMessage().contains("java.lang.Integer"), e.getMessage());
		}

		@Test
		void onlyTheParametersOfBooleanColumnsBecomeBooleans() {
			TypeInfo bool = new TypeInfo(ColumnType.getInstance(Types.BOOLEAN, 0, 0), "bool");
			TypeInfo bit = new TypeInfo(ColumnType.getInstance(Types.BIT, 0, 0), "bit");
			TypeInfo text = new TypeInfo(ColumnType.getInstance(Types.VARCHAR, 10, 0), "varchar");
			Object[] params = { Integer.valueOf(1), "0", "1", "keep" };

			Object[] cast = Utils.castParametersToColumnType(params, new TypeInfo[] { bool, bit, text, null });

			assertArrayEquals(new Object[] { Boolean.TRUE, Boolean.FALSE, "1", "keep" }, cast);
			assertEquals(Integer.valueOf(1), params[0], "the parameters themselves are left alone");
			assertNull(Utils.castParametersToColumnType(null, new TypeInfo[] { bool }));
			assertSame(params, Utils.castParametersToColumnType(params, null));
		}
	}

	@Nested
	class PageFormats {
		@ParameterizedTest
		@ValueSource(ints = { PageFormat.PORTRAIT, PageFormat.LANDSCAPE, PageFormat.REVERSE_LANDSCAPE })
		void theMarginsOfThePageAreKeptInEveryOrientation(int orientation) {
			PageFormat format = Utils.createPageFormat(8.5, 11, 0.5, 1, 0.25, 0.75, orientation, Size2DSyntax.INCH);

			assertEquals(orientation, format.getOrientation());
			assertEquals(612, format.getPaper().getWidth(), 0.01, "8.5 inch of 72 points");
			assertEquals(792, format.getPaper().getHeight(), 0.01);
			assertEquals(36, format.getImageableX(), 0.01, "left margin");
			assertEquals(18, format.getImageableY(), 0.01, "top margin");
			assertEquals(72, format.getWidth() - format.getImageableX() - format.getImageableWidth(), 0.01,
					"right margin");
			assertEquals(54, format.getHeight() - format.getImageableY() - format.getImageableHeight(), 0.01,
					"bottom margin");
		}

		@Test
		void millimetresAreConvertedToPoints() {
			PageFormat format = Utils.createPageFormat(210, 297, 10, 10, 10, 10, PageFormat.PORTRAIT, Size2DSyntax.MM);

			assertEquals(595.3, format.getPaper().getWidth(), 0.1, "A4 width");
			assertEquals(28.35, format.getImageableX(), 0.01, "10 mm");
		}
	}
}
