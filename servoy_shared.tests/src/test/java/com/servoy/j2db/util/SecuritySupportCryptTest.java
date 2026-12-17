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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

/**
 * The encryption of {@link SecuritySupport} that settings and urls use: a value
 * is encrypted and decrypted again with the key of the jar, the same value
 * always gives the same text, the url safe form has no characters that need
 * escaping, and the key is read again after it was cleared.
 */
@SuppressWarnings("nls")
class SecuritySupportCryptTest {
	@Test
	void aValueIsDecryptedToItself() throws Exception {
		String encrypted = SecuritySupport.encrypt("secret password");
		assertNotEquals("secret password", encrypted);
		assertEquals("secret password", SecuritySupport.decrypt(encrypted));
		assertEquals(encrypted, SecuritySupport.encrypt("secret password"), "the same value gives the same text");
		assertNotEquals(encrypted, SecuritySupport.encrypt("other password"));
	}

	@Test
	void nullStaysNull() throws Exception {
		assertNull(SecuritySupport.encrypt(null));
		assertNull(SecuritySupport.decrypt(null));
		assertNull(SecuritySupport.encryptUrlSafe(null));
	}

	@Test
	void theUrlSafeFormNeedsNoEscaping() throws Exception {
		for (String value : new String[] { "a", "some longer value?&=", "\u00e9\u00e8 text with accents" }) {
			String safe = SecuritySupport.encryptUrlSafe(value);
			assertFalse(safe.contains("+") || safe.contains("/") || safe.contains("="), safe);
		}
	}

	@Test
	void theKeyIsReadAgainAfterItWasCleared() throws Exception {
		java.security.Key key = SecuritySupport.getCryptKey();
		assertNotNull(key);
		assertSame(key, SecuritySupport.getCryptKey(), "kept");
		String encrypted = SecuritySupport.encrypt("value");
		SecuritySupport.clearCryptKey();
		assertEquals("value", SecuritySupport.decrypt(encrypted), "the same key from the jar");
		assertEquals(key, SecuritySupport.getCryptKey());
	}
}
