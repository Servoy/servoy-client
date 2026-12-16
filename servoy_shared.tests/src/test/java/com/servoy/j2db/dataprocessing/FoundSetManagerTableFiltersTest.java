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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.dataprocessing.FoundSetManager.TableFilterRequest;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The table filters of a {@link FoundSetManager}: the filter definition made
 * from a dataprovider, operator and value, adding, replacing and removing named
 * filters per server, the filters found per table and per name, and the filters
 * that apply to a query.
 */
@SuppressWarnings("nls")
class FoundSetManagerTableFiltersTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private ITable items;
	private String server;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet ds = new BufferedDataSet(new String[] { "pk", "status" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		ds.addRow(new Object[] { Integer.valueOf(1), "open" });
		fsm.insertToDataSource("items", ds, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		items = fsm.getTable("mem:items");
		server = items.getServerName();
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private TableFilterRequest request(String dataprovider, String operator, Object value) throws Exception {
		return new TableFilterRequest(items,
				fsm.createDataproviderTableFilterdefinition(items, dataprovider, operator, value), false);
	}

	@Test
	void aFilterDefinitionNeedsAKnownColumnAndOperator() throws Exception {
		DataproviderTableFilterdefinition definition = fsm.createDataproviderTableFilterdefinition(items, "status", "=",
				"open");
		assertEquals("status", definition.getDataprovider());
		assertEquals(IBaseSQLCondition.EQUALS_OPERATOR, definition.getOperator());
		assertEquals("open", definition.getValue());
		assertEquals(Integer.valueOf(3),
				fsm.createDataproviderTableFilterdefinition(items, "pk", ">", Integer.valueOf(3)).getValue());

		assertNull(fsm.createDataproviderTableFilterdefinition(items, "missing", "=", "open"), "an unknown column");
		assertNull(fsm.createDataproviderTableFilterdefinition(items, "status", "~~", "open"), "an unknown operator");
		assertNull(fsm.createDataproviderTableFilterdefinition(items, null, "=", "open"));
		assertNull(fsm.createDataproviderTableFilterdefinition(items, "status", null, "open"));
		assertEquals("unconverted",
				fsm.createDataproviderTableFilterdefinition(null, "anything", "=", "unconverted").getValue(),
				"without a table the value is kept");
	}

	@Test
	void namedFiltersAreKeptPerServerAndFoundByTableAndName() throws Exception {
		assertFalse(fsm.hasTableFilter(server, items.getName()));
		fsm.setTableFilters("onlyOpen", server, List.of(request("status", "=", "open")), true, false);

		assertTrue(fsm.hasTableFilter(server, items.getName()));
		assertFalse(fsm.hasTableFilter(server, "other"));
		assertFalse(fsm.hasTableFilter(null, items.getName()));
		List<TableFilter> filters = fsm.getTableFilters(server, items.getName());
		assertEquals(1, filters.size());
		assertEquals("onlyOpen", filters.get(0).getName());
		assertEquals(filters, fsm.getTableFilters("onlyOpen"));
		assertTrue(fsm.getTableFilters("other").isEmpty());

		Object[][] params = fsm.getTableFilterParams(server, "onlyOpen");
		assertEquals(1, params.length);
		assertEquals(items.getName(), params[0][0]);
		assertEquals("status", params[0][1]);
		assertEquals("=", params[0][2]);
		assertEquals("open", params[0][3]);
		assertEquals("onlyOpen", params[0][4]);
		assertEquals(0, fsm.getTableFilterParams(server, "other").length);
	}

	@Test
	void settingAFilterWithRemoveOldReplacesTheOldOneOfThatName() throws Exception {
		fsm.setTableFilters("byStatus", server, List.of(request("status", "=", "open")), true, false);
		fsm.setTableFilters("byPk", server, List.of(request("pk", ">", Integer.valueOf(0))), true, false);
		fsm.setTableFilters("byStatus", server, List.of(request("status", "=", "closed")), true, false);

		List<TableFilter> byStatus = fsm.getTableFilters("byStatus");
		assertEquals(1, byStatus.size(), "the old filter of that name is replaced");
		assertEquals("closed",
				((DataproviderTableFilterdefinition) byStatus.get(0).getTableFilterdefinition()).getValue());
		assertEquals(1, fsm.getTableFilters("byPk").size(), "a filter with another name is kept");

		fsm.setTableFilters("byStatus", server, List.of(request("status", "=", "new")), false, false);
		assertEquals(2, fsm.getTableFilters("byStatus").size(), "without removeOld the filters are added");
	}

	@Test
	void aFilterIsRemovedByNameAndCanBeUpdated() throws Exception {
		fsm.setTableFilters("byStatus", server, List.of(request("status", "=", "open")), true, false);
		assertTrue(fsm.updateTableFilterParam(server, "byStatus", items,
				fsm.createDataproviderTableFilterdefinition(items, "status", "=", "closed")));
		assertEquals("closed",
				((DataproviderTableFilterdefinition) fsm.getTableFilters("byStatus").get(0).getTableFilterdefinition())
						.getValue());
		assertFalse(fsm.updateTableFilterParam(server, "missing", items, null));
		assertFalse(fsm.updateTableFilterParam(server, null, items, null));

		assertTrue(fsm.removeTableFilterParam(server, "byStatus"));
		assertFalse(fsm.removeTableFilterParam(server, "byStatus"), "already removed");
		assertFalse(fsm.hasTableFilter(server, items.getName()));
		assertFalse(fsm.removeTableFilterParam("unknown_server", "byStatus"));

		fsm.setTableFilters("byStatus", server, List.of(request("status", "=", "open")), true, false);
		fsm.setTableFilters("byStatus", server, null, true, false);
		assertTrue(fsm.getTableFilters("byStatus").isEmpty(), "no new filters with removeOld removes them");
	}

	@Test
	void theFiltersOfTheTablesInAQueryApplyToIt() throws Exception {
		QuerySelect select = new QuerySelect(items.queryTable());
		assertNull(fsm.getTableFilterParams(server, select), "no filters");

		fsm.setTableFilters("byStatus", server, List.of(request("status", "=", "open")), true, false);
		List<TableFilter> applied = fsm.getTableFilterParams(server, select);
		assertEquals(1, applied.size());
		assertSame(fsm.getTableFilters("byStatus").get(0), applied.get(0));
		assertNull(fsm.getTableFilterParams(server, select, List.of("byStatus")), "an ignored filter");
		assertFalse(fsm.hasTableFiltersWithJoins(server, select), "a dataprovider filter has no joins");
		assertFalse(fsm.hasTableFiltersWithJoins("unknown_server", select));
	}

	@Test
	void aFilterOnAllTablesAppliesToEachTableWithThatColumn() throws Exception {
		DataproviderTableFilterdefinition onAll = fsm.createDataproviderTableFilterdefinition(null, "status", "=",
				"open");
		fsm.setTableFilters("everywhere", server, List.of(new TableFilterRequest(null, onAll, false)), true, false);
		assertTrue(fsm.getTableFilters(server, items.getName()).isEmpty(), "the filter has no table of its own");

		List<TableFilter> applied = fsm.getTableFilterParams(server, new QuerySelect(items.queryTable()));
		assertEquals(1, applied.size());
		assertEquals(items.getName(), applied.get(0).getTableName(), "filled in with the table of the query");
		assertEquals("everywhere", applied.get(0).getName());
		assertInstanceOf(DataproviderTableFilterdefinition.class, applied.get(0).getTableFilterdefinition());
	}
}
