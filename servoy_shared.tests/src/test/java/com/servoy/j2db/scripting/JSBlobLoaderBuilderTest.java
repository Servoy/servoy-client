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

package com.servoy.j2db.scripting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.EncryptionHandler;
import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.INGClientApplication;

/**
 * The {@link JSBlobLoaderBuilder} that makes the url of a blob: a global or a
 * column of a datasource or of a server and table, one or more row ids, the
 * file name and mime type, all encrypted for the client.
 */
@SuppressWarnings("nls")
class JSBlobLoaderBuilderTest {
	private static final String PREFIX = "resources/servoy_blobloader?blob=";

	private EncryptionHandler encryption;
	private INGClientApplication application;

	@BeforeEach
	void setUp() {
		encryption = new EncryptionHandler();
		FlattenedSolution flattened = new FlattenedSolution();
		application = mock(INGClientApplication.class);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		// the flattened solution makes one handler; use it to decrypt what the builder
		// made
		encryption = flattened.getEncryptionHandler();
	}

	private String decrypt(String url, int clientnr) throws Exception {
		assertTrue(url.startsWith(PREFIX), url);
		assertTrue(url.endsWith("&clientnr=" + clientnr), url);
		return encryption
				.decryptString(url.substring(PREFIX.length(), url.length() - ("&clientnr=" + clientnr).length()));
	}

	@Test
	void aGlobalBlob() throws Exception {
		String url = new JSBlobLoaderBuilder(application, "scopes.globals.logo", 3).filename("logo.png")
				.mimetype("image/png").build();
		assertEquals("global=scopes.globals.logo&filename=logo.png&mimetype=image/png&", decrypt(url, 3));
	}

	@Test
	void aColumnOfADatasourceWithOneRowId() throws Exception {
		String url = new JSBlobLoaderBuilder(application, "photo", 1).datasource("db:/crm/people")
				.rowid(Integer.valueOf(7)).build();
		assertEquals("datasource=db:/crm/people&dataprovider=photo&rowid=7&", decrypt(url, 1));
	}

	@Test
	void aColumnOfAServerAndTableWithMoreRowIds() throws Exception {
		String url = new JSBlobLoaderBuilder(application, "doc", 2).serverAndTable("crm", "docs")
				.rowid(new Object[] { "a", Integer.valueOf(2) }).build();
		assertEquals("servername=crm&tablename=docs&dataprovider=doc&rowid0=a&rowid1=2&", decrypt(url, 2));
	}

	@Test
	void onlyAServerWithoutTableIsAGlobal() throws Exception {
		String url = new JSBlobLoaderBuilder(application, "x", 1).serverAndTable("crm", null).build();
		assertEquals("global=x&", decrypt(url, 1));
	}
}
