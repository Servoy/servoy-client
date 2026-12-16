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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.persistence.ColumnName;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The kinds of foundsets that the {@link FoundSetManager} hands out: one per
 * form that wants a separate foundset, one shared foundset per datasource, a
 * named foundset, and the empty foundset of a form without a table; the count
 * of a loaded foundset, and the tenant value that becomes a table filter on
 * every tenant column.
 */
@SuppressWarnings("nls")
class FoundSetManagerFoundSetKindsTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;
	private IServer server;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet ds = new BufferedDataSet(new String[] { "pk", "name", "tenant" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.TEXT });
		ds.addRow(new Object[] { Integer.valueOf(1), "a", "acme" });
		ds.addRow(new Object[] { Integer.valueOf(2), "b", "globex" });
		fsm.insertToDataSource("items", ds, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		server = InMemFoundSetFixture.inMemServer();
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", server);
		solution.setServerProxies(serverProxies);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private static IFoundSetListener listener(String dataSource, String sharedName) {
		return new IFoundSetListener() {
			@Override
			public ITable getTable() {
				return null;
			}

			@Override
			public String getDataSource() {
				return dataSource;
			}

			@Override
			public void newValue(FoundSetEvent e) {
			}

			@Override
			public String getTableName() {
				return null;
			}

			@Override
			public String getServerName() {
				return null;
			}

			@Override
			public List<SortColumn> getDefaultSortColumns() {
				return null;
			}

			@Override
			public boolean wantSharedFoundSet() {
				return false;
			}

			@Override
			public String getGlobalRelationNamedFoundset() {
				return null;
			}

			@Override
			public String getSharedFoundsetName() {
				return sharedName;
			}
		};
	}

	@Test
	void everyListenerThatWantsASeparateFoundSetGetsItsOwn() throws Exception {
		IFoundSetListener first = listener("mem:items", null);
		IFoundSetListener second = listener("mem:items", null);
		IFoundSetInternal firstFoundSet = fsm.getSeparateFoundSet(first, null);
		assertSame(firstFoundSet, fsm.getSeparateFoundSet(first, null), "kept per listener");
		assertNotSame(firstFoundSet, fsm.getSeparateFoundSet(second, null));
		assertEquals("mem:items", firstFoundSet.getDataSource());
	}

	@Test
	void aListenerWithASharedNameGetsTheNamedFoundSet() throws Exception {
		IFoundSetInternal named = fsm.getSeparateFoundSet(listener("mem:items", "orders_fs"), null);
		assertSame(named, fsm.getNamedFoundSet("orders_fs", "mem:items"));
		assertSame(named, fsm.getSeparateFoundSet(listener("mem:items", "orders_fs"), null),
				"the same name gives the same foundset");
		assertEquals("orders_fs", fsm.getFoundSetName(named));
		assertNull(fsm.getFoundSetName(fsm.getSharedFoundSet("mem:items")), "a shared foundset has no name");
	}

	@Test
	void aNamedFoundSetNeedsADatasource() throws Exception {
		assertNull(fsm.getNamedFoundSet("unknown", null), "no form defines it and no datasource is given");
		assertThrows(RuntimeException.class, () -> fsm.getNamedFoundSet(null, "mem:items"));
	}

	@Test
	void aListenerWithoutADatasourceGetsTheFoundSetWithoutATable() throws Exception {
		IFoundSetInternal noTable = fsm.getSeparateFoundSet(listener(null, null), null);
		assertNull(noTable.getTable());
		assertSame(noTable, fsm.getNewFoundSet((String) null, null, null), "one foundset without a table");
	}

	@Test
	void theSharedFoundSetIsOnePerDatasource() throws Exception {
		IFoundSetInternal shared = fsm.getSharedFoundSet("mem:items");
		assertSame(shared, fsm.getSharedFoundSet("mem:items"));
		assertNotSame(shared, fsm.getNewFoundSet("mem:items"));
		assertNull(fsm.getSharedFoundSet(null).getTable(), "no datasource gives the foundset without a table");
	}

	@Test
	void theCountOfAFullyLoadedFoundSetIsItsSize() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		assertEquals(2, fsm.getFoundSetCount(foundSet));
		assertEquals(-1, fsm.getFoundSetCount(fsm.getSharedFoundSet(null)), "a foundset without a table has no count");
	}

	@Test
	void aTenantValueBecomesAFilterOnEveryTenantColumn() throws Exception {
		when(server.getTenantColumns()).thenReturn(List.of(new ColumnName("items", "tenant")));
		ITable items = fsm.getTable("mem:items");
		when(server.getTable("items")).thenReturn(items);
		when(server.getName()).thenReturn("_sv_inmem");

		fsm.setTenantValue(solution, "acme");
		assertEquals("acme", fsm.getRawTenantValue());
		assertNotNull(fsm.getTenantValue());
		assertEquals("acme", fsm.getTenantValue()[0]);

		fsm.setTenantValue(solution, null);
		assertNull(fsm.getRawTenantValue());
		assertNull(fsm.getTenantValue(), "clearing the value removes the filter");
	}

	@Test
	void withoutTenantColumnsTheValueIsOnlyKept() throws Exception {
		fsm.setTenantValue(solution, "acme");
		assertEquals("acme", fsm.getRawTenantValue());
		assertNull(fsm.getTenantValue(), "no column to filter on");
		fsm.setRawTenantValue("other");
		assertEquals("other", fsm.getRawTenantValue());
	}
}
