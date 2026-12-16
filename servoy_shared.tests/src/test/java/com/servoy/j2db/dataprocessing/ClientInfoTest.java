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

package com.servoy.j2db.dataprocessing;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.TimeZone;

import org.junit.jupiter.api.Test;

/**
 * The {@link ClientInfo} of a client: its text (user and host), the extra infos
 * a solution adds, clearing the user at logout and the host info of the local
 * machine.
 */
@SuppressWarnings("nls")
class ClientInfoTest {
	@Test
	void theTextShowsTheUserAndTheHost() {
		ClientInfo info = new ClientInfo();
		// a new client info knows the local host, forget it
		info.setHostName(null);
		info.setHostAddress(null);
		assertEquals("unknown", info.toString());
		info.setHostAddress("10.0.0.1");
		assertEquals("10.0.0.1", info.toString());
		info.setHostName("pc1");
		assertEquals("pc1[10.0.0.1]", info.toString());
		info.setHostPort(8080);
		assertEquals("pc1[10.0.0.1:8080]", info.toString());
		info.setUserUid("u1");
		assertEquals("[u1]@pc1[10.0.0.1:8080]", info.toString(), "without a name the uid");
		info.setUserName("john");
		assertEquals("john@pc1[10.0.0.1:8080]", info.toString());
	}

	@Test
	void theHostNameAloneIsShownWithoutAddress() {
		ClientInfo info = new ClientInfo();
		info.setHostAddress(null);
		info.setHostName("pc1");
		info.setHostPort(8080);
		assertEquals("pc1", info.toString());
	}

	@Test
	void infosAreAddedOnceAndRemoved() {
		ClientInfo info = new ClientInfo();
		info.addInfo("first");
		info.addInfo("second");
		info.addInfo("first");
		assertEquals(List.of("first", "second"), info.getInfos());
		assertTrue(info.removeInfo("first"));
		assertFalse(info.removeInfo("unknown"));
		info.removeAllInfo();
		assertTrue(info.getInfos().isEmpty());
		info.setInfos(List.of("set"));
		assertEquals(List.of("set"), info.getInfos());
	}

	@Test
	void clearingTheUserForgetsTheUserAndItsAuthentication() {
		ClientInfo info = new ClientInfo();
		info.setUserUid("u1");
		info.setUserName("john");
		info.setUserGroups(new String[] { "admins" });
		info.setLastAuthentication("auth", "login", "{}");
		assertEquals("auth", info.getAuthenticatorType());
		assertEquals("login", info.getAuthenticatorMethod());
		assertEquals("{}", info.getJsCredentials());
		assertArrayEquals(new String[] { "admins" }, info.getUserGroups());
		info.setHostName("pc1");

		info.clearUserInfo();
		assertNull(info.getUserUid());
		assertNull(info.getUserName());
		assertNull(info.getUserGroups());
		assertNull(info.getAuthenticatorType());
		assertNull(info.getAuthenticatorMethod());
		assertNull(info.getJsCredentials());
		assertEquals("pc1", info.getHostName(), "the host stays");
	}

	@Test
	void theHostInfoIsThatOfTheLocalMachine() {
		ClientInfo info = new ClientInfo();
		info.initHostInfo();
		assertEquals(TimeZone.getDefault(), info.getTimeZone());
		assertNotNull(info.getHostIdentifier());
		if (info.getHostName() != null) {
			assertEquals(info.getHostName() + '_' + info.getHostAddress(), info.getHostIdentifier());
		} else {
			assertTrue(info.getHostIdentifier().startsWith("Failed "), info.getHostIdentifier());
		}
	}
}
