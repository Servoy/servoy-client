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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.util.UUID;

/**
 * The {@link MessagesResourceBundle} that the NG client index page and the
 * application server use for i18n texts: the messages of the application server
 * loader first, then those of the jar, a mark for a key that is not there, and
 * the bundle written and read again.
 */
@SuppressWarnings("nls")
class MessagesResourceBundleTest {
	private final List<Object[]> loads = new ArrayList<>();
	private final UUID solution = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		MessagesResourceBundle.setApplicationServerLoader((messages, locale, solutionUUID, column, values, fm) -> {
			loads.add(new Object[] { locale, solutionUUID, column });
			messages.put("crm.title", "Klanten");
			messages.put("servoy.button.ok", "Goed");
		});
	}

	@AfterEach
	void tearDown() {
		MessagesResourceBundle.setApplicationServerLoader(null);
	}

	private MessagesResourceBundle bundle() {
		return new MessagesResourceBundle(null, new Locale("nl"), "lang", new String[] { "nl" }, solution);
	}

	@Test
	void theLoadedMessagesComeBeforeThoseOfTheJar() {
		MessagesResourceBundle bundle = bundle();
		assertEquals("Klanten", bundle.getString("crm.title"));
		assertEquals("Goed", bundle.getString("servoy.button.ok"), "the loaded text wins");
		assertEquals("Annuleren", bundle.getString("servoy.button.cancel"),
				"from the jar in the language of the bundle");
		assertEquals(1, loads.size(), "loaded once");
		assertEquals(new Locale("nl"), loads.get(0)[0]);
		assertEquals(solution, loads.get(0)[1]);
		assertEquals("lang", loads.get(0)[2]);
		assertEquals(new Locale("nl"), bundle.getLocale());
	}

	@Test
	void aKeyThatIsNotThereIsMarked() {
		assertEquals("!no.such.key!", bundle().getString("no.such.key"));
	}

	@Test
	void theKeysAreThoseLoadedAndThoseOfTheJar() {
		List<String> keys = Collections.list(bundle().getKeys()).stream().map(String::valueOf).toList();
		assertTrue(keys.contains("crm.title"));
		assertTrue(keys.contains("servoy.button.cancel"));
	}

	@Test
	void withoutALoaderOnlyTheJarMessagesAreThere() {
		MessagesResourceBundle.setApplicationServerLoader(null);
		assertEquals("!crm.title!", bundle().getString("crm.title"));
		assertEquals("OK", bundle().getString("servoy.button.ok"));
	}

	@Test
	void theBundleIsWrittenAndReadAgain() throws Exception {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
			out.writeObject(bundle());
		}
		MessagesResourceBundle copy;
		try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
			copy = (MessagesResourceBundle) in.readObject();
		}
		assertEquals(new Locale("nl"), copy.getLocale());
		assertEquals("Klanten", copy.getString("crm.title"));
		assertEquals(solution, loads.get(0)[1], "the solution came along");
	}
}
