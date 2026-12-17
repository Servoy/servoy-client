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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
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
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.querybuilder.impl.QBSelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Server and query calls of the {@link FoundSetManager}: a table found by its
 * sql name in the server of a datasource, partitions and views asked from the
 * server, a dataset or pages of datasets by a query builder query, which needs
 * a server, and the client registered as user of the tables it loaded.
 */
@SuppressWarnings("nls")
class FoundSetManagerServerCallsTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private IServer server;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet ds = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		ds.addRow(new Object[] { Integer.valueOf(1), "bolt" });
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

	@Test
	void aTableIsResolvedBySqlNameInTheServerOfADatasource() throws Exception {
		Table other = new Table("_sv_inmem", "mem_other", true, ITable.TABLE, null, null);
		other.setDataSource("mem:other");
		when(server.getTableBySqlname("mem_other")).thenReturn(other);
		assertEquals("mem:other", fsm.resolveDataSource("mem:items", "mem_other"));
		assertNull(fsm.resolveDataSource("mem:items", "unknown"), "no such table in the server");
		assertNull(fsm.resolveDataSource("mem:missing", "mem_other"), "no such datasource");
	}

	@Test
	void partitionsAndViewsAreAskedFromTheServer() throws Exception {
		when(Boolean.valueOf(server.isTablePartitioned("orders"))).thenReturn(Boolean.TRUE);
		when(server.getPartitionNames("orders")).thenReturn(List.of("orders_2024", "orders_2025"));
		when(server.getViewNames(false)).thenReturn(List.of("totals"));
		assertTrue(fsm.isPartitionedTable("_sv_inmem", "orders"));
		assertFalse(fsm.isPartitionedTable("_sv_inmem", "items"));
		assertFalse(fsm.isPartitionedTable("_sv_inmem", ""));
		assertFalse(fsm.isPartitionedTable(null, "orders"));
		assertFalse(fsm.isPartitionedTable("unknown", "orders"));
		assertArrayEquals(new String[] { "orders_2024", "orders_2025" }, fsm.getPartitionNames("_sv_inmem", "orders"));
		assertArrayEquals(new String[0], fsm.getPartitionNames("_sv_inmem", null));
		assertArrayEquals(new String[] { "totals" }, fsm.getViewNames("_sv_inmem"));
		assertNull(fsm.getViewNames("unknown"));

		when(server.getPartitionNames("broken")).thenThrow(new IllegalStateException("broken"));
		assertArrayEquals(new String[0], fsm.getPartitionNames("_sv_inmem", "broken"), "an error gives no partitions");
	}

	@Test
	void aQueryGivesItsDataset() throws Exception {
		BufferedDataSet answer = new BufferedDataSet(new String[] { "name" }, new int[] { IColumnTypes.TEXT });
		answer.addRow(new Object[] { "bolt" });
		fixture.answerCustomQueryWith(args -> answer);
		QBSelect query = (QBSelect) fsm.getQueryFactory().createSelect("mem:items");
		query.result().add("name");
		assertSame(answer, fsm.getDataSetByQuery(query, true, 10));
		assertSame(answer, fsm.getDataSetByQuery(query, false, 10, 5));

		QBSelect unknown = (QBSelect) fsm.getQueryFactory().createSelect("db:/nothere/table");
		assertThrows(RuntimeException.class, () -> fsm.getDataSetByQuery(unknown, true, 10), "no server");
	}

	@Test
	void pagesOfAQueryGoToTheHandler() throws Exception {
		QBSelect query = (QBSelect) fsm.getQueryFactory().createSelect("mem:items");
		query.result().add("name");
		List<IDataSet> pages = new ArrayList<>();
		DatasetHandler handler = pages::add;
		fsm.loadDataSetsByQuery(query, 0, 50, handler);
		verify(fsm.getApplication().getDataServer()).loadCustomQuery(org.mockito.ArgumentMatchers.eq("testclient"),
				org.mockito.ArgumentMatchers.eq("_sv_inmem"), org.mockito.ArgumentMatchers.eq("<user_query>"),
				org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
				org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(0),
				org.mockito.ArgumentMatchers.eq(50), org.mockito.ArgumentMatchers.same(handler));

		when(Boolean.valueOf(fsm.getApplication().haveRepositoryAccess())).thenReturn(Boolean.FALSE);
		fsm.loadDataSetsByQuery(query, 0, 50, handler);
		assertEquals(1, pages.size(), "not logged in: one empty dataset");
		assertEquals(0, pages.get(0).getRowCount());
		assertNull(fsm.getDataSetByQuery(query, true, 10), "not logged in: nothing");
	}

	@Test
	void theClientIsRegisteredAgainForTheTablesOfAServer() throws Exception {
		IDataServer dataServer = fsm.getApplication().getDataServer();
		fsm.getNewFoundSet("mem:items").loadAllRecords();
		verify(dataServer, org.mockito.Mockito.times(1)).addClientAsTableUser("testclient", "_sv_inmem", "mem_items");
		fsm.registerClientTables(null);
		verify(dataServer, org.mockito.Mockito.times(2)).addClientAsTableUser("testclient", "_sv_inmem", "mem_items");
		fsm.registerClientTables("_sv_inmem");
		verify(dataServer, org.mockito.Mockito.times(3)).addClientAsTableUser("testclient", "_sv_inmem", "mem_items");
		fsm.registerClientTables("other");
		verify(dataServer, org.mockito.Mockito.times(3)).addClientAsTableUser("testclient", "_sv_inmem", "mem_items");
	}
}
