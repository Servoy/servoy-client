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

package com.servoy.j2db.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * The {@link ServerSettings} of a server: values that are not set come from the
 * server config, a change gives a new settings object and no change the same
 * one, and settings are equal by all their values.
 */
@SuppressWarnings("nls")
class ServerSettingsTest {
	private static ServerConfig config(boolean queryProcedures, boolean clientOnlyConnections,
			SortingNullprecedence nullPrecedence) {
		return new ServerConfig("crm", "user", "pw", "jdbc:x", Map.of(), "driver", null, null, 10, 5, 5, 0, null, null,
				true, false, false, queryProcedures, 0, null, null, List.of(), clientOnlyConnections, null,
				nullPrecedence);
	}

	@Test
	void theDefaultsComeFromTheServerConfig() {
		ServerSettings settings = ServerSettings.DEFAULT;
		assertFalse(settings.isSortIgnorecase());
		assertNull(settings.getQueryProcedures());
		assertNull(settings.getClientOnlyConnections());
		assertNull(settings.getSortingNullprecedence());

		ServerSettings filled = settings.withDefaults(config(true, true, SortingNullprecedence.ascNullsFirst));
		assertEquals(Boolean.TRUE, filled.getQueryProcedures());
		assertEquals(Boolean.TRUE, filled.getClientOnlyConnections());
		assertEquals(SortingNullprecedence.ascNullsFirst, filled.getSortingNullprecedence());
	}

	@Test
	void valuesThatAreSetAreKept() {
		ServerSettings set = new ServerSettings(true, SortingNullprecedence.ascNullsLast, Boolean.FALSE, Boolean.FALSE);
		assertSame(set, set.withDefaults(config(true, true, SortingNullprecedence.ascNullsFirst)),
				"nothing to fill in");
		assertTrue(set.isSortIgnorecase());
	}

	@Test
	void aChangeGivesNewSettingsAndNoChangeTheSame() {
		ServerSettings settings = new ServerSettings(false, null, Boolean.TRUE, Boolean.FALSE);
		assertSame(settings, settings.withQueryProcedures(true));
		assertSame(settings, settings.withClientOnlyConnections(false));
		assertSame(settings, settings.withSortingNullprecedence(null));
		ServerSettings changed = settings.withQueryProcedures(false).withClientOnlyConnections(true)
				.withSortingNullprecedence(SortingNullprecedence.databaseDefault);
		assertEquals(Boolean.FALSE, changed.getQueryProcedures());
		assertEquals(Boolean.TRUE, changed.getClientOnlyConnections());
		assertEquals(SortingNullprecedence.databaseDefault, changed.getSortingNullprecedence());
		assertEquals(Boolean.TRUE, settings.getQueryProcedures(), "the original is not changed");
	}

	@Test
	void settingsAreEqualByAllTheirValues() {
		ServerSettings settings = new ServerSettings(true, SortingNullprecedence.ascNullsLast, Boolean.TRUE,
				Boolean.FALSE);
		ServerSettings same = new ServerSettings(true, SortingNullprecedence.ascNullsLast, Boolean.TRUE, Boolean.FALSE);
		assertEquals(settings, same);
		assertEquals(settings.hashCode(), same.hashCode());
		assertEquals(settings, settings);
		assertEquals(ServerSettings.DEFAULT, new ServerSettings(false, null, null, null));
		assertNotEquals(settings,
				new ServerSettings(false, SortingNullprecedence.ascNullsLast, Boolean.TRUE, Boolean.FALSE));
		assertNotEquals(settings, new ServerSettings(true, null, Boolean.TRUE, Boolean.FALSE));
		assertNotEquals(settings, new ServerSettings(true, SortingNullprecedence.ascNullsLast, null, Boolean.FALSE));
		assertNotEquals(settings,
				new ServerSettings(true, SortingNullprecedence.ascNullsLast, Boolean.FALSE, Boolean.FALSE));
		assertNotEquals(settings, new ServerSettings(true, SortingNullprecedence.ascNullsLast, Boolean.TRUE, null));
		assertNotEquals(settings,
				new ServerSettings(true, SortingNullprecedence.ascNullsLast, Boolean.TRUE, Boolean.TRUE));
		assertNotEquals(new ServerSettings(true, null, null, null), new ServerSettings(true, null, Boolean.TRUE, null));
		assertNotEquals(new ServerSettings(true, null, null, null), new ServerSettings(true, null, null, Boolean.TRUE));
		assertNotEquals(settings, null);
		assertNotEquals(settings, "settings");
		assertEquals(
				"ServerSettings [sortIgnorecase=true, sortingNullprecedence=ascNullsLast, queryProcedures=true, clientOnlyConnections=false]",
				settings.toString());
	}
}
