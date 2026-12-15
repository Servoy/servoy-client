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

package com.servoy.j2db.util.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.net.http.HttpHeaders;
import java.net.http.HttpResponse.ResponseInfo;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The multipart form data body of a http request, with text fields and files,
 * and the handler that reads a text response in the charset of its content
 * type.
 */
@SuppressWarnings("nls")
class MultipartFormDataAndStringBodyTest {
	@TempDir
	Path dir;

	/** the body the publisher gives to a http client */
	private static String bodyOf(MultipartFormDataBodyPublisher publisher) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		CompletableFuture<Void> done = new CompletableFuture<>();
		publisher.subscribe(new Flow.Subscriber<ByteBuffer>() {
			@Override
			public void onSubscribe(Flow.Subscription subscription) {
				subscription.request(Long.MAX_VALUE);
			}

			@Override
			public void onNext(ByteBuffer item) {
				byte[] bytes = new byte[item.remaining()];
				item.get(bytes);
				out.writeBytes(bytes);
			}

			@Override
			public void onError(Throwable throwable) {
				done.completeExceptionally(throwable);
			}

			@Override
			public void onComplete() {
				done.complete(null);
			}
		});
		done.get(10, TimeUnit.SECONDS);
		return out.toString(StandardCharsets.UTF_8);
	}

	private static String boundary(MultipartFormDataBodyPublisher publisher) {
		return publisher.contentType().substring("multipart/form-data; boundary=".length());
	}

	@Test
	void textFieldsAndFilesAreEachAPartBetweenBoundaries() throws Exception {
		Path file = Files.writeString(dir.resolve("report.txt"), "file content");
		MultipartFormDataBodyPublisher publisher = new MultipartFormDataBodyPublisher().add("name", "anna")
				.addFile("upload", file).addFile("data", file, "text/plain");
		String b = boundary(publisher);

		assertEquals("--" + b + "\r\n" + //
				"Content-Disposition: form-data; name=\"name\"\r\n\r\n" + //
				"anna\r\n" + //
				"--" + b + "\r\n" + //
				"Content-Disposition: form-data; name=\"upload\"; filename=\"report.txt\"\r\n" + //
				"Content-Type: application/octet-stream\r\n\r\n" + //
				"file content\r\n" + //
				"--" + b + "\r\n" + //
				"Content-Disposition: form-data; name=\"data\"; filename=\"report.txt\"\r\n" + //
				"Content-Type: text/plain\r\n\r\n" + //
				"file content\r\n" + //
				"--" + b + "--\r\n", bodyOf(publisher));
	}

	@Test
	void theFieldValuesAreWrittenInTheCharsetOfThePublisher() throws Exception {
		String body = bodyOf(new MultipartFormDataBodyPublisher(StandardCharsets.UTF_8).add("city", "K\u00f6ln"));

		assertTrue(body.contains("K\u00f6ln"), body);
	}

	@Test
	void anEmptyBodyIsTheClosingBoundaryOnly() throws Exception {
		MultipartFormDataBodyPublisher publisher = new MultipartFormDataBodyPublisher();

		assertEquals("--" + boundary(publisher) + "--\r\n", bodyOf(publisher));
		assertEquals(-1, publisher.contentLength(), "the length is not known in advance");
	}

	@Test
	void everyPublisherHasItsOwnBoundary() {
		assertFalse(
				boundary(new MultipartFormDataBodyPublisher()).equals(boundary(new MultipartFormDataBodyPublisher())));
	}

	@Test
	void theChannelOfTheBodyIsClosedAndHasNoHeadersWithoutAPart() throws Exception {
		MultipartFormDataChannel channel = new MultipartFormDataChannel("b", List.of(), StandardCharsets.UTF_8);

		assertTrue(channel.isOpen());
		assertThrows(IllegalStateException.class, channel::currentHeaders);
		channel.close();
		assertFalse(channel.isOpen());
	}

	/** a response with the content type; the jdk's http types cannot be mocked */
	private static ResponseInfo response(String contentType) {
		HttpHeaders headers = HttpHeaders
				.of(contentType == null ? Map.of() : Map.of("Content-Type", List.of(contentType)), (a, b) -> true);
		return new ResponseInfo() {
			@Override
			public int statusCode() {
				return 200;
			}

			@Override
			public HttpHeaders headers() {
				return headers;
			}

			@Override
			public java.net.http.HttpClient.Version version() {
				return java.net.http.HttpClient.Version.HTTP_1_1;
			}
		};
	}

	private static String read(ResponseInfo info, byte[] content) throws Exception {
		StringBodyHandler<String> handler = new StringBodyHandler<>() {
			@Override
			public String handleResponse(ResponseInfo responseInfo, String text) {
				return "handled: " + text;
			}
		};
		var subscriber = handler.apply(info);
		subscriber.onSubscribe(new Flow.Subscription() {
			@Override
			public void request(long n) {
			}

			@Override
			public void cancel() {
			}
		});
		subscriber.onNext(List.of(ByteBuffer.wrap(content)));
		subscriber.onComplete();
		return subscriber.getBody().toCompletableFuture().get(10, TimeUnit.SECONDS);
	}

	@Test
	void aTextResponseIsReadInTheCharsetOfItsContentType() throws Exception {
		byte[] latin1 = "K\u00f6ln".getBytes(StandardCharsets.ISO_8859_1);

		assertEquals("handled: K\u00f6ln", read(response("text/plain; charset=ISO-8859-1"), latin1));
		assertEquals("handled: K\u00f6ln", read(response("text/plain;CHARSET=iso-8859-1"), latin1),
				"the parameter name ignores case");
	}

	@Test
	void withoutACharsetTheResponseIsUtf8() {
		byte[] utf8 = "K\u00f6ln".getBytes(StandardCharsets.UTF_8);

		assertEquals("handled: K\u00f6ln", assertDoesNotThrowRead(response("application/json"), utf8));
		assertEquals("handled: K\u00f6ln", assertDoesNotThrowRead(response(null), utf8));
	}

	private static String assertDoesNotThrowRead(ResponseInfo info, byte[] content) {
		return org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> read(info, content));
	}
}
