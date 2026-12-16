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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The foundsets a {@link FoundSetManager} hands out for an in memory datasource
 * (shared, new, separate, by id), the sort columns it resolves from a sort
 * string, the in memory datasources it knows and removes, and starting,
 * committing and rolling back a transaction.
 */
@SuppressWarnings("nls")
class FoundSetManagerFoundSetsTest {
	private static final String ITEMS = "mem:items";

	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet ds = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		ds.addRow(new Object[] { Integer.valueOf(1), "b" });
		ds.addRow(new Object[] { Integer.valueOf(2), "a" });
		fsm.insertToDataSource("items", ds, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void theSharedFoundSetIsOnePerDatasource() throws Exception {
		IFoundSetInternal shared = fsm.getSharedFoundSet(ITEMS);
		assertSame(shared, fsm.getSharedFoundSet(ITEMS));
		assertTrue(fsm.isShared(shared));
		assertFalse(fsm.isNew(shared));
		assertEquals(ITEMS, shared.getDataSource());

		IFoundSet fresh = fsm.getNewFoundSet(ITEMS);
		assertNotSame(shared, fresh);
		assertTrue(fsm.isNew(fresh));
		assertFalse(fsm.isShared(fresh));
		assertFalse(fsm.isShared(null));
		assertFalse(fsm.isNew(null));
		assertNotSame(fresh, fsm.getNewFoundSet(ITEMS), "a new foundset every time");
	}

	@Test
	void aFoundSetIsFoundByItsId() throws Exception {
		IFoundSetInternal foundSet = (IFoundSetInternal) fsm.getNewFoundSet(ITEMS);
		assertSame(foundSet, fsm.findFoundset(foundSet.getIDInternal()));
		assertNull(fsm.findFoundset(-12345));
		int next = fsm.getNextFoundSetID();
		assertEquals(next + 1, fsm.getNextFoundSetID(), "ids count up");
	}

	@Test
	void withoutADatasourceAFoundSetWithoutTableIsGiven() throws Exception {
		IFoundSetInternal noTable = fsm.getNewFoundSet((String) null, null, null);
		assertNotNull(noTable);
		assertNull(noTable.getTable());
		assertSame(noTable, fsm.getSharedFoundSet(null), "the same foundset without table");
	}

	@Test
	void theSortStringIsResolvedToSortColumns() throws Exception {
		ITable table = fsm.getTable(ITEMS);
		List<SortColumn> sort = fsm.getSortColumns(table, "name desc, pk");
		assertEquals(2, sort.size());
		assertEquals("name", sort.get(0).getDataProviderID());
		assertEquals(SortColumn.DESCENDING, sort.get(0).getSortOrder());
		assertEquals("pk", sort.get(1).getDataProviderID());
		assertEquals(SortColumn.ASCENDING, sort.get(1).getSortOrder());
		assertEquals("name desc, pk asc", FoundSetManager.getSortColumnsAsString(sort));
		assertEquals("", FoundSetManager.getSortColumnsAsString(null));

		List<SortColumn> fallback = fsm.getSortColumns(ITEMS, "missing");
		assertEquals(1, fallback.size(), "an unknown column falls back to the pk sort");
		assertEquals("pk", fallback.get(0).getDataProviderID());
		assertEquals(fallback.size(), fsm.getDefaultPKSortColumns(ITEMS).size());
		assertTrue(fsm.getSortColumns((ITable) null, "name").isEmpty());
		assertNull(fsm.getSortColumn(table, "unknown_relation.name", false), "the relation does not exist");
	}

	@Test
	void inMemoryDatasourcesAreKnownUntilRemoved() throws Exception {
		assertTrue(fsm.dataSourceExists(ITEMS));
		assertFalse(fsm.dataSourceExists("mem:missing"));
		assertTrue(fsm.getInMemDataSourceNames().contains("items"));
		assertTrue(fsm.hasClientDataSources());
		IFoundSetInternal shared = fsm.getSharedFoundSet(ITEMS);

		assertTrue(fsm.removeDataSource(ITEMS));
		assertFalse(fsm.removeDataSource(ITEMS), "already removed");
		assertFalse(fsm.removeDataSource(null));
		assertFalse(fsm.hasClientDataSources());
		assertFalse(fsm.isShared(shared), "the shared foundset is gone with the datasource");
	}

	@Test
	void aTransactionIsStartedOnceAndEndsWithCommitOrRollback() throws Exception {
		assertFalse(fsm.hasTransaction());
		assertFalse(fsm.commitTransaction(), "nothing to commit");
		fsm.startTransaction();
		assertTrue(fsm.hasTransaction());
		GlobalTransaction transaction = fsm.getGlobalTransaction();
		fsm.startTransaction();
		assertSame(transaction, fsm.getGlobalTransaction(), "a running transaction is kept");
		assertTrue(fsm.commitTransaction());
		assertFalse(fsm.hasTransaction());

		fsm.startTransaction();
		fsm.rollbackTransaction();
		assertFalse(fsm.hasTransaction());
		assertNull(fsm.getGlobalTransaction());
	}

	@Test
	void aNamedFoundSetNeedsAName() throws Exception {
		assertThrows(RuntimeException.class, () -> fsm.getNamedFoundSet(null, ITEMS));
		IFoundSetInternal named = fsm.getNamedFoundSet("selection", ITEMS);
		assertSame(named, fsm.getNamedFoundSet("selection", ITEMS));
		assertEquals("selection", fsm.getFoundSetName(named));
		assertNull(fsm.getFoundSetName(fsm.getNewFoundSet(ITEMS)));
		assertNull(fsm.getNamedFoundSet("unknown", null), "no form and no datasource");
	}
}
