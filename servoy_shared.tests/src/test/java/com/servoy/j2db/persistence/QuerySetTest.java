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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * A {@link QuerySet}, the sql the data server runs for one call: prepare,
 * select, update and cleanup statements, only one select, and another query set
 * added with its updates becoming prepares.
 */
@SuppressWarnings("nls")
class QuerySetTest {
	private static QueryString sql(String text) {
		return new QueryString(text, false);
	}

	@Test
	void anEmptySetHasNothing() {
		QuerySet set = new QuerySet();
		assertNull(set.getSelect());
		assertNull(set.getPrepares());
		assertNull(set.getUpdates());
		assertNull(set.getCleanups());
		assertFalse(set.hasUpdates());
		assertNotEquals(new QuerySet().getSessionUUID(), set.getSessionUUID());
		assertTrue(set.toString().startsWith("QuerySet { prepares = "), set.toString());
	}

	@Test
	void theStatementsAreKeptInOrder() {
		QuerySet set = new QuerySet();
		QueryString select = sql("select 1");
		QueryString prepare1 = sql("create temp");
		QueryString prepare2 = sql("insert temp");
		QueryString cleanup = sql("drop temp");
		set.setSelect(select);
		set.addPrepare(prepare1);
		set.addPrepare(prepare2);
		set.addCleanup(cleanup);
		set.setUpdate(sql("update t"));
		assertSame(select, set.getSelect());
		assertArrayEquals(new QueryString[] { prepare1, prepare2 }, set.getPrepares());
		assertArrayEquals(new QueryString[] { cleanup }, set.getCleanups());
		assertTrue(set.hasUpdates());
		assertTrue(set.toString().contains("select = ") && set.toString().contains("update = "), set.toString());

		set.setUpdate(null);
		assertFalse(set.hasUpdates());
		set.setUpdates(List.of(sql("a"), sql("b")));
		assertTrue(set.getUpdates().length == 2);
		set.setUpdates(null);
		assertNull(set.getUpdates());
	}

	@Test
	void onlyOneSelect() {
		QuerySet set = new QuerySet();
		set.setSelect(sql("select 1"));
		assertThrows(IllegalArgumentException.class, () -> set.setSelect(sql("select 2")));
		set.clearSelect();
		set.setSelect(sql("select 2"));
		assertTrue(set.getSelect().toString().contains("select 2"));
	}

	@Test
	void anotherSetIsAddedWithItsUpdatesAsPrepares() {
		QuerySet other = new QuerySet();
		QueryString select = sql("select x");
		QueryString prepare = sql("prepare");
		QueryString update = sql("update");
		QueryString cleanup = sql("cleanup");
		other.setSelect(select);
		other.addPrepare(prepare);
		other.setUpdate(update);
		other.addCleanup(cleanup);

		QuerySet set = new QuerySet();
		set.addQuerySet(other);
		set.addQuerySet(null);
		assertSame(select, set.getSelect());
		assertArrayEquals(new QueryString[] { prepare, update }, set.getPrepares(),
				"the updates of the other set run before");
		assertArrayEquals(new QueryString[] { cleanup }, set.getCleanups());
		assertFalse(set.hasUpdates());

		QuerySet onlyPrepares = new QuerySet();
		onlyPrepares.addPrepare(sql("p2"));
		onlyPrepares.addCleanup(sql("c2"));
		set.addQuerySet(onlyPrepares);
		assertTrue(set.getPrepares().length == 3 && set.getCleanups().length == 2);
	}
}
