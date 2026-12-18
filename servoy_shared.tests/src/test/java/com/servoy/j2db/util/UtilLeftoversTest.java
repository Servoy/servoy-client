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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.EcmaError;
import org.mozilla.javascript.Scriptable;

/**
 * Small leftovers of the util classes: the time fields of a version 1 uuid,
 * pairs that compare left then right, json that is merged and deep cloned, the
 * merge of the json of a web component with the json of its super component,
 * cookie values, file helpers, html helpers, booleans and floats from text, and
 * the script stack of a servoy exception.
 */
@SuppressWarnings("nls")
class UtilLeftoversTest {
	@TempDir
	Path dir;

	@Test
	void aVersionOneUuidHasItsTimeFields() {
		// version 1, variant 2: time_low 0x12345678, time_mid 0x9abc, time_hi 0x1def,
		// clock sequence 0x2bcd, node 0x0123456789ab
		UUID uuid = new UUID(0x123456789abc1defL, 0xabcd0123456789abL);
		assertEquals(1, uuid.version());
		assertEquals(2, uuid.variant());
		assertEquals(0x0def9abc12345678L, uuid.timestamp(), "time_hi without the version nibble, time_mid, time_low");
		assertEquals(0x2bcd, uuid.clockSequence());
		assertEquals(0x0123456789abL, uuid.node());

		UUID random = UUID.randomUUID();
		assertEquals(4, random.version());
		assertThrows(UnsupportedOperationException.class, random::timestamp);
		assertThrows(UnsupportedOperationException.class, random::clockSequence);
		assertThrows(UnsupportedOperationException.class, random::node);
		assertEquals(0, new UUID(0L, 0L).variant(), "the NCS variant");
		assertEquals(7, new UUID(0L, 0xE000000000000000L).variant(), "the reserved variant");
	}

	@Test
	void pairsCompareLeftThenRight() {
		assertTrue(new Pair<>("a", Integer.valueOf(2)).compareTo(new Pair<>("b", Integer.valueOf(1))) < 0);
		assertTrue(new Pair<>("a", Integer.valueOf(2)).compareTo(new Pair<>("a", Integer.valueOf(1))) > 0);
		assertEquals(0, new Pair<>("a", Integer.valueOf(1)).compareTo(new Pair<>("a", Integer.valueOf(1))));
		assertEquals("[a, 1]", new Pair<>("a", Integer.valueOf(1)).toString());
		assertEquals("[null, null]", new Pair<>(null, null).toString());
	}

	@Test
	void jsonIsMergedAndDeepCloned() {
		JSONObject source = new JSONObject("{a: 1, nested: {x: 'y'}, list: [1, {z: 2}]}");
		JSONObject destination = new JSONObject("{b: 2, nested: {keep: true}, list: 'replaced'}");
		JSONObject merged = ServoyJSONObject.mergeAndDeepCloneJSON(source, destination);
		assertSame(destination, merged);
		assertEquals(1, merged.getInt("a"));
		assertEquals(2, merged.getInt("b"));
		assertEquals("y", merged.getJSONObject("nested").getString("x"));
		assertTrue(merged.getJSONObject("nested").getBoolean("keep"), "a nested object is merged");
		assertEquals(2, merged.getJSONArray("list").getJSONObject(1).getInt("z"));

		JSONObject clone = (JSONObject) ServoyJSONObject.deepCloneJSONArrayOrObj(source);
		assertNotSame(source.getJSONObject("nested"), clone.getJSONObject("nested"));
		clone.getJSONObject("nested").put("x", "changed");
		assertEquals("y", source.getJSONObject("nested").getString("x"), "the source is not changed");
		JSONArray arrayClone = (JSONArray) ServoyJSONObject.deepCloneJSONArrayOrObj(new JSONArray("[{a: 1}, 2]"));
		assertEquals(1, arrayClone.getJSONObject(0).getInt("a"));
		assertEquals("text", ServoyJSONObject.deepCloneJSONArrayOrObj("text"));
	}

	@Test
	void theJsonOfAChildIsMergedWithThatOfItsSuper() {
		JSONObject merged = PersistHelper.mergeJSONObjects(new JSONObject("{a: 1, b: {x: 1, y: 2}, list: [{p: 1}, 5]}"),
				new JSONObject("{b: {y: 3}, c: 4, list: [{q: 2}, 6, 7]}"));
		assertEquals(1, merged.getInt("a"));
		assertEquals(1, merged.getJSONObject("b").getInt("x"));
		assertEquals(3, merged.getJSONObject("b").getInt("y"), "the child wins");
		assertEquals(4, merged.getInt("c"));
		JSONArray list = merged.getJSONArray("list");
		assertEquals(3, list.length());
		assertEquals(1, list.getJSONObject(0).getInt("p"));
		assertEquals(2, list.getJSONObject(0).getInt("q"));
		assertEquals(6, list.getInt(1));
		assertEquals(7, list.getInt(2));

		assertNull(PersistHelper.mergePersistBasedValue(null, new JSONObject()));
		assertEquals("child", PersistHelper.mergePersistBasedValue("child", "super"));
		JSONObject object = (JSONObject) PersistHelper.mergePersistBasedValue(new JSONObject("{a: 2}"),
				new JSONObject("{a: 1, b: 1}"));
		assertEquals(2, object.getInt("a"));
		assertEquals(1, object.getInt("b"));

		String superUuid = UUID.randomUUID().toString();
		JSONArray superArray = new JSONArray()
				.put(new JSONObject().put("svyUUID", superUuid).put("text", "super").put("size", 1));
		JSONArray childArray = new JSONArray().put(new JSONObject().put("extendsID", superUuid).put("text", "child"))
				.put(new JSONObject().put("text", "own")).put("plain");
		JSONArray mergedArray = (JSONArray) PersistHelper.mergePersistBasedValue(childArray, superArray);
		assertEquals("child", mergedArray.getJSONObject(0).getString("text"));
		assertEquals(1, mergedArray.getJSONObject(0).getInt("size"), "merged with the element it extends");
		assertEquals("own", mergedArray.getJSONObject(1).getString("text"));
		assertFalse(mergedArray.getJSONObject(1).has("size"));
		assertEquals("plain", mergedArray.getString(2));
	}

	@Test
	void aCookieValueIsEncodedAndDecoded() {
		String encoded = Utils.encodeCookieValue("näme=1;x");
		assertTrue(encoded.startsWith("B64p_"), encoded);
		assertEquals("näme=1;x", Utils.decodeCookieValue(encoded));
		assertEquals("plain", Utils.decodeCookieValue("plain"));
		assertNull(Utils.decodeCookieValue(null));
	}

	@Test
	void filesAreWrittenAndRead() throws IOException {
		File text = dir.resolve("text.txt").toFile();
		assertTrue(Utils.writeTXTFile(text, "héllo"));
		assertEquals("héllo", Utils.getTXTFileContent(text));
		assertEquals("héllo", Utils.getTXTFileContent(text, StandardCharsets.UTF_8));
		File bytes = dir.resolve("bytes.bin").toFile();
		assertTrue(Utils.writeFile(bytes, new byte[] { 1, 2, 3 }));
		assertArrayEquals(new byte[] { 1, 2, 3 }, Utils.getFileContent(bytes));
		assertArrayEquals(new byte[] { 1, 2 }, Utils.readFile(bytes, 2));
		assertNull(Utils.getFileContent(dir.resolve("missing").toFile()));
		try (InputStream in = Utils.getUTF8EncodedStream("é")) {
			assertArrayEquals("é".getBytes(StandardCharsets.UTF_8), in.readAllBytes());
		}
		assertNull(Utils.getTXTFileContent((File) null));
	}

	@Test
	void aZipFileIsValidWhenItHasReadableEntries() throws IOException {
		File zip = dir.resolve("a.zip").toFile();
		try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
			out.putNextEntry(new ZipEntry("one.txt"));
			out.write("1".getBytes(StandardCharsets.UTF_8));
			out.closeEntry();
		}
		assertTrue(Utils.isValidZipFile(zip));
		File empty = dir.resolve("empty.zip").toFile();
		try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(empty))) {
			out.setComment("no entries");
		}
		assertFalse(Utils.isValidZipFile(empty), "a zip without entries");
		File broken = dir.resolve("broken.zip").toFile();
		Files.writeString(broken.toPath(), "not a zip");
		assertFalse(Utils.isValidZipFile(broken));
	}

	@Test
	void textHelpers() {
		assertEquals("Hello Big World", Utils.stringInitCap("hELLO big wORLD"));
		assertEquals("", Utils.stringInitCap(null));
		assertTrue(Utils.stringContainsIgnoreCase("Hello World", "WORLD"));
		assertFalse(Utils.stringContainsIgnoreCase("Hello", "x"));
		assertFalse(Utils.stringContainsIgnoreCase(null, "x"));
		assertFalse(Utils.stringContainsIgnoreCase("Hello", ""));
		assertTrue(java.util.List.of("linux", "mac", "windows", "other").contains(Utils.getPlatformAsString()));
	}

	@Test
	void booleansAndFloatsFromText() {
		assertTrue(Utils.getAsBoolean(Boolean.TRUE));
		assertTrue(Utils.getAsBoolean(Integer.valueOf(2)));
		assertFalse(Utils.getAsBoolean(Integer.valueOf(0)));
		assertFalse(Utils.getAsBoolean((Object) null));
		assertTrue(Utils.getAsBoolean((Object) "true"));
		assertTrue(Utils.getAsBoolean(null, true), "the default");
		assertFalse(Utils.getAsBoolean("false", true));
		assertEquals(1.5f, Utils.getAsFloat("1,5"));
		assertEquals(0f, Utils.getAsFloat((String) null));
		assertEquals(0f, Utils.getAsFloat("abc", false));
		assertThrows(RuntimeException.class, () -> Utils.getAsFloat("abc", true));
		assertEquals(2.5f, Utils.getAsFloat(Double.valueOf(2.5)));
	}

	@Test
	void htmlHelpers() {
		assertTrue(HtmlUtils.startsWithHtml("<html><body>x</body></html>"));
		assertTrue(HtmlUtils.startsWithHtml((Object) "  <HTML>x"));
		assertFalse(HtmlUtils.startsWithHtml((Object) Integer.valueOf(1)));
		assertFalse(HtmlUtils.startsWithHtml((CharSequence) null));
		assertTrue(HtmlUtils.hasUsefulHtmlContent("<html><body><b>text</b></body></html>"));
		assertTrue(HtmlUtils.hasUsefulHtmlContent("<html>text</html>"));
		assertFalse(HtmlUtils.hasUsefulHtmlContent("<html><body>   </body></html>"));
		assertFalse(HtmlUtils.hasUsefulHtmlContent("no html"));
		assertFalse(HtmlUtils.hasUsefulHtmlContent(null));
		assertTrue(HtmlUtils.hasHtmlTag("a <b>bold</b> word"));
		assertFalse(HtmlUtils.hasHtmlTag("a < b"));
		assertEquals("a\nb\nc\nbold", HtmlUtils.stripHTML("a<br />b<br/>c<br><b>bold</b>"));
	}

	@Test
	void aServoyExceptionTakesTheScriptStackOfItsCause() {
		Context cx = Context.enter();
		try {
			Scriptable scope = cx.initStandardObjects();
			EcmaError error = assertThrows(EcmaError.class,
					() -> cx.evaluateString(scope, "\nnull.x", "script.js", 1, null));
			ServoyException exception = new ServoyException();
			exception.initCause(error);
			assertSame(error, exception.getCause());
			assertTrue(exception.getScriptStackTrace().contains("script.js:2"), exception.getScriptStackTrace());
			assertEquals(error.toString(), exception.getMessage(), "without code and message: the cause");

			ServoyException withCode = new ServoyException(ServoyException.InternalCodes.CUSTOM_REPOSITORY_ERROR,
					new Object[] { "custom" });
			assertEquals("custom", withCode.getMessage());
			withCode.fillScriptStack();
			assertInstanceOf(String.class, withCode.getScriptStackTrace());
		} finally {
			Context.exit();
		}
	}

	@Test
	void theServoyExceptionMessagesWithValues() {
		assertEquals("Connection pool for server crm exhausted",
				new ServoyException(ServoyException.InternalCodes.CONNECTION_POOL_EXHAUSTED, new Object[] { "crm" })
						.getMessage());
		assertEquals("Update/insert failed, unexpected nr of records affected: expected 1, actual 0",
				new ServoyException(ServoyException.UNEXPECTED_UPDATE_COUNT,
						new Object[] { Integer.valueOf(1), Integer.valueOf(0) }).getMessage());
		assertTrue(
				new ServoyException(ServoyException.InternalCodes.ERROR_OLD_REPOSITORY_IN_DB, new Object[] { "1", "2" })
						.getMessage().contains("Repository version: 1, software version: 2"));
		assertEquals("Checksum failure",
				new ServoyException(ServoyException.InternalCodes.CHECKSUM_FAILURE).getMessage());
		assertEquals("Bad SQL syntax", new ServoyException(ServoyException.BAD_SQL_SYNTAX).getMessage());
		assertEquals("Operation cancelled",
				new ServoyException(ServoyException.InternalCodes.OPERATION_CANCELLED).getMessage());
	}
}
