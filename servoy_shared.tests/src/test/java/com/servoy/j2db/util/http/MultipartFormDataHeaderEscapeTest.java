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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A name or file name with a quote or a line break must stay inside its quoted header value: it must not end the value or start a new header
 * line or part of the multipart body (CWE-74).
 */
@SuppressWarnings("nls")
class MultipartFormDataHeaderEscapeTest
{
	@TempDir
	Path dir;

	private static String bodyOf(MultipartFormDataBodyPublisher publisher) throws Exception
	{
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		CompletableFuture<Void> done = new CompletableFuture<>();
		publisher.subscribe(new Flow.Subscriber<ByteBuffer>()
		{
			@Override
			public void onSubscribe(Flow.Subscription subscription)
			{
				subscription.request(Long.MAX_VALUE);
			}

			@Override
			public void onNext(ByteBuffer item)
			{
				byte[] bytes = new byte[item.remaining()];
				item.get(bytes);
				out.writeBytes(bytes);
			}

			@Override
			public void onError(Throwable throwable)
			{
				done.completeExceptionally(throwable);
			}

			@Override
			public void onComplete()
			{
				done.complete(null);
			}
		});
		done.get(10, TimeUnit.SECONDS);
		return out.toString(StandardCharsets.UTF_8);
	}

	@Test
	void aQuoteInTheNameDoesNotEndTheQuotedValue() throws Exception
	{
		String body = bodyOf(new MultipartFormDataBodyPublisher().add("a\"b", "v"));

		assertTrue(body.contains("name=\"a%22b\"\r\n"), body);
	}

	@Test
	void lineBreaksInTheNameCannotStartANewHeaderLine() throws Exception
	{
		String body = bodyOf(new MultipartFormDataBodyPublisher().add("a\r\nX-Injected: 1", "v"));

		assertFalse(body.contains("\r\nX-Injected"), body);
		assertTrue(body.contains("name=\"a%0D%0AX-Injected: 1\"\r\n"), body);
	}

	@Test
	void theFileNameIsEscapedToo() throws Exception
	{
		Path file = Files.writeString(dir.resolve("report.txt"), "content");
		MultipartFormDataBodyPublisher publisher = new MultipartFormDataBodyPublisher().addFile("up", file, "text/plain\r\nX-Injected: 1");
		String body = bodyOf(publisher);

		assertFalse(body.contains("\r\nX-Injected"), body);
		assertEquals(1, body.split("Content-Type: ", -1).length - 1, body);
	}
}
