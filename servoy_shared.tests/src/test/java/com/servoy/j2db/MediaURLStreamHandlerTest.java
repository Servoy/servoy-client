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

package com.servoy.j2db;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.Media;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The media: urls of a client ({@link MediaURLStreamHandler}): a media of the
 * solution is read with its type and an etag that tells when it is not changed,
 * an unknown media is not found, and a blob loader url gives the bytes of a
 * column of a record, its mime type and file name.
 */
@SuppressWarnings("nls")
class MediaURLStreamHandlerTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private IApplication application;
	private MediaURLStreamHandler handler;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		Media logo = solution.createNewMedia(DummyValidator.INSTANCE, "logo.txt");
		logo.setPermMediaData("hello".getBytes(StandardCharsets.UTF_8));
		logo.setMimeType("text/plain");
		BufferedDataSet files = new BufferedDataSet(new String[] { "pk", "data", "note" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.MEDIA, IColumnTypes.TEXT });
		files.addRow(new Object[] { Integer.valueOf(1), new byte[] { 1, 2, 3 }, "as text" });
		fixture.getFoundSetManager().insertToDataSource("files", files, null,
				new WrappedObjectReference<String[]>(new String[] { "pk" }), true, false);
		java.util.concurrent.ConcurrentHashMap<String, com.servoy.j2db.persistence.IServer> serverProxies = new java.util.concurrent.ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		application = (IApplication) fixture.getFoundSetManager().getApplication();
		handler = new MediaURLStreamHandler(application);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private URL url(String spec) throws IOException {
		return new URL(null, spec, handler);
	}

	@Test
	void aMediaOfTheSolutionIsReadWithItsTypeAndEtag() throws IOException {
		HttpURLConnection connection = (HttpURLConnection) url("media:///logo.txt?x=1").openConnection();
		connection.connect();
		assertEquals(HttpURLConnection.HTTP_OK, connection.getResponseCode());
		assertEquals("text/plain", connection.getHeaderField("content-type"));
		assertEquals("5", connection.getHeaderField("content-length"));
		assertEquals("HTTP/1.1 200 OK", connection.getHeaderField(0));
		try (InputStream in = connection.getInputStream()) {
			assertEquals("hello", new String(in.readAllBytes(), StandardCharsets.UTF_8));
		}
		String etag = connection.getHeaderFields().get("ETag").get(0);
		assertEquals("no-cache", connection.getHeaderFields().get("Cache-Control").get(0));
		assertFalse(connection.usingProxy());
		assertTrue(connection.toString().startsWith("MediaURL:"), connection.toString());

		HttpURLConnection again = (HttpURLConnection) url("media:///logo.txt").openConnection();
		again.setRequestProperty("If-None-Match", etag);
		again.connect();
		assertEquals(HttpURLConnection.HTTP_NOT_MODIFIED, again.getResponseCode(), "not changed since the etag");
		assertEquals("0", again.getHeaderField("content-length"));
		try (InputStream in = again.getInputStream()) {
			assertEquals(-1, in.read());
		}
		again.disconnect();
	}

	@Test
	void anUnknownMediaIsNotFound() throws IOException {
		HttpURLConnection connection = (HttpURLConnection) url("media:///missing.png").openConnection();
		connection.connect();
		assertEquals(HttpURLConnection.HTTP_NOT_FOUND, connection.getResponseCode());
		assertNull(connection.getHeaderField("content-type"));
		assertEquals("0", connection.getHeaderField("content-length"));
		try (InputStream in = connection.getInputStream()) {
			assertEquals(0, in.available());
			assertEquals(-1, in.read());
		}
		assertNull(handler.getMedia("logo.txt", null), "no client: no media");
	}

	@Test
	void aBlobLoaderUrlGivesTheValueOfAColumnOfARecord() throws IOException {
		URLConnection connection = url(
				"media:///servoy_blobloader?datasource=mem:files&dataprovider=data&rowid=1&mimetype=image/x-test")
				.openConnection();
		connection.connect();
		assertEquals("3", connection.getHeaderField("content-length"));
		assertEquals("image/x-test", connection.getHeaderField("content-type"));
		try (InputStream in = connection.getInputStream()) {
			assertArrayEquals(new byte[] { 1, 2, 3 }, in.readAllBytes());
		}
		assertTrue(connection.toString().startsWith("MediaURL:"), connection.toString());

		assertArrayEquals("as text".getBytes(StandardCharsets.UTF_8), MediaURLStreamHandler
				.getBlobLoaderMedia(application, "datasource=mem:files&dataprovider=note&rowid1=1"), "a text column");
		assertNull(MediaURLStreamHandler.getBlobLoaderMedia(application,
				"datasource=mem:files&dataprovider=data&rowid=99"), "no such record");
		assertNull(MediaURLStreamHandler.getBlobLoaderMedia(application, null));
		IOException e = assertThrows(IOException.class, () -> MediaURLStreamHandler.getBlobLoaderMedia(application,
				"datasource=mem:missing&dataprovider=data&rowid=1"));
		assertTrue(e.getMessage() != null);
	}

	@Test
	void aBlobLoaderUrlWithoutRecordGivesAnEmptyStream() throws IOException {
		URLConnection connection = url("media:///servoy_blobloader?datasource=mem:files&dataprovider=data&rowid=99")
				.openConnection();
		connection.connect();
		assertEquals("0", connection.getHeaderField("content-length"));
		try (InputStream in = connection.getInputStream()) {
			assertEquals(0, in.available());
			assertEquals(-1, in.read());
		}
	}

	@Test
	void theMimeTypeAndFileNameComeFromTheQuery() {
		assertEquals("image/png",
				MediaURLStreamHandler.getBlobLoaderMimeType("datasource=x&mimetype=image/png&filename=a.png"));
		assertEquals("a.png",
				MediaURLStreamHandler.getBlobLoaderFileName("datasource=x&mimetype=image/png&filename=a.png"));
		assertNull(MediaURLStreamHandler.getBlobLoaderMimeType("datasource=x"));
		assertNull(MediaURLStreamHandler.getBlobLoaderFileName("datasource=x"));
		assertNull(MediaURLStreamHandler.getBlobLoaderMimeType(null));
		assertNull(MediaURLStreamHandler.getBlobLoaderFileName(null));
	}
}
