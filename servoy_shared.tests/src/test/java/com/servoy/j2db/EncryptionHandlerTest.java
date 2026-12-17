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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * The {@link EncryptionHandler} of a client: strings and scripts each have
 * their own random key, a value is decrypted to itself, every encryption of it
 * differs, the url safe form needs no escaping, and another client cannot
 * decrypt it.
 */
@SuppressWarnings("nls")
class EncryptionHandlerTest {
	private final EncryptionHandler handler = new EncryptionHandler();

	@Test
	void aStringIsDecryptedToItself() throws Exception {
		String encrypted = handler.encryptString("servoy_blobloader?x=1");
		assertNotEquals("servoy_blobloader?x=1", encrypted);
		assertEquals("servoy_blobloader?x=1", handler.decryptString(encrypted));
		assertNotEquals(encrypted, handler.encryptString("servoy_blobloader?x=1"), "a new random iv every time");
	}

	@Test
	void theUrlSafeFormNeedsNoEscaping() throws Exception {
		for (int i = 0; i < 20; i++) {
			String safe = handler.encryptString("value " + i + " ?&=/+", true);
			assertFalse(safe.contains("+") || safe.contains("/") || safe.contains("="), safe);
			assertEquals("value " + i + " ?&=/+", handler.decryptString(safe));
		}
	}

	@Test
	void aScriptHasItsOwnKey() throws Exception {
		String script = handler.encryptScript("function x() {}");
		assertEquals("function x() {}", handler.decryptScript(script));
		assertThrows(Exception.class, () -> handler.decryptString(script), "not with the key of the strings");
	}

	@Test
	void anotherClientCannotDecrypt() throws Exception {
		String encrypted = handler.encryptString("secret");
		assertThrows(Exception.class, () -> new EncryptionHandler().decryptString(encrypted));
	}

	@Test
	void nullStaysNull() throws Exception {
		assertNull(handler.encryptString(null));
		assertNull(handler.encryptString(null, true));
		assertNull(handler.decryptString(null));
		assertNull(handler.encryptScript(null));
		assertNull(handler.decryptScript(null));
	}
}
