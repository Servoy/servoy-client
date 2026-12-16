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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.query.QueryAggregate;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.query.QuerySelectCountFrom;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The queries a foundset manager runs itself: the count of a foundset that is
 * not fully loaded and the count of a table go to the database, and a
 * datasource made from a query holds the result of that query; making it again
 * with the same name empties the old one first.
 */
@SuppressWarnings("nls")
class FoundSetManagerQueriesTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private final List<ISQLStatement> sent = new ArrayList<>();
	private QuerySelect sourceSelect;
	private BufferedDataSet queryResult;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		Properties settings = new Properties();
		settings.setProperty("servoy.foundset.config.pkChunkSize", "2");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects(), settings);
		fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		for (int pk = 1; pk <= 5; pk++) {
			items.addRow(new Object[] { Integer.valueOf(pk), "item" + pk });
		}
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		sourceSelect = new QuerySelect(fsm.getTable("mem:items").queryTable());
		fixture.answerQueryWith(select -> {
			if (select instanceof QuerySelectCountFrom || (select instanceof QuerySelect querySelect
					&& querySelect.getColumns() != null && !querySelect.getColumns().isEmpty()
					&& querySelect.getColumns().get(0) instanceof QueryAggregate aggregate
					&& aggregate.getType() == QueryAggregate.COUNT)) {
				BufferedDataSet count = new BufferedDataSet(new String[] { "n" }, new int[] { IColumnTypes.INTEGER });
				count.addRow(new Object[] { Integer.valueOf(5) });
				return count;
			}
			return sourceSelect.equals(select) ? queryResult : null;
		});
		fixture.answerUpdatesWith(statements -> {
			sent.addAll(List.of(statements));
			return statements;
		});
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private static BufferedDataSet rows(String... names) {
		BufferedDataSet set = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		for (int i = 0; i < names.length; i++) {
			set.addRow(new Object[] { Integer.valueOf(i + 1), names[i] });
		}
		return set;
	}

	private String createFromQuery() throws Exception {
		return fsm.createDataSourceFromQuery("copy", "_sv_inmem", sourceSelect, false, -1,
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT }, new String[] { "pk" });
	}

	private List<Object> names(String dataSource) throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet(dataSource));
		foundSet.loadAllRecords();
		List<Object> names = new ArrayList<>();
		for (int i = 0; i < foundSet.getSize(); i++) {
			names.add(foundSet.getRecord(i).getValue("name"));
		}
		return names;
	}

	@Test
	void theCountOfAFoundSetThatIsNotFullyLoadedIsAskedFromTheDatabase() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		assertTrue(foundSet.hadMoreRows());
		assertEquals(2, foundSet.getSize(), "only the first chunk is loaded");
		assertEquals(5, fsm.getFoundSetCount(foundSet));
	}

	@Test
	void theCountOfATableIsAskedFromTheDatabase() throws Exception {
		assertEquals(5, fsm.getTableCount(fsm.getTable("mem:items")));
		assertEquals(-1, fsm.getTableCount(null));
	}

	@Test
	void aDataSourceFromAQueryHoldsTheResultOfTheQuery() throws Exception {
		queryResult = rows("first", "second");
		assertEquals("mem:copy", createFromQuery());
		ITable table = fsm.getTable("mem:copy");
		assertEquals("mem:copy", table.getDataSource());
		assertEquals(List.of("first", "second"), names("mem:copy"));
		assertTrue(sent.isEmpty(), "a new datasource has nothing to empty");
	}

	@Test
	void aDataSourceFromAQueryMadeAgainIsEmptiedFirst() throws Exception {
		queryResult = rows("first", "second");
		createFromQuery();
		queryResult = rows("third");
		assertEquals("mem:copy", createFromQuery());
		assertEquals(1, sent.size());
		assertEquals(ISQLActionTypes.DELETE_ACTION, sent.get(0).getAction(), "the old rows are deleted");
		assertEquals(List.of("third"), names("mem:copy"));
	}

	@Test
	void aDataSourceFromAQueryWithoutResultTableOrNameIsNull() throws Exception {
		assertNull(fsm.createDataSourceFromQuery(null, "_sv_inmem", sourceSelect, false, -1, null, null));
		queryResult = null;
		assertNull(createFromQuery(), "the data server did not make a table");
	}
}
