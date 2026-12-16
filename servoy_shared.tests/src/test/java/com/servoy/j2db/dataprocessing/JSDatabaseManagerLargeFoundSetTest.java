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

import static com.servoy.base.query.IQueryConstants.INNER_JOIN;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.IQuerySelectValue;
import com.servoy.j2db.query.QueryAggregate;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.query.QuerySelectCountFrom;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The {@link JSDatabaseManager} on a foundset that is larger than a pk chunk:
 * the values of a column and a dataset of columns are read with one query, a
 * small foundset reads its pks or its records, a foundset is converted to the
 * foundset of a relation, the count of a table and the refusals of switching a
 * server.
 */
@SuppressWarnings("nls")
class JSDatabaseManagerLargeFoundSetTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private JSDatabaseManager databaseManager;
	private BufferedDataSet orders;
	private final List<String> columnQueries = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		Properties settings = new Properties();
		settings.setProperty("servoy.foundset.config.pkChunkSize", "2");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects(), settings);
		fsm = fixture.getFoundSetManager();
		orders = new BufferedDataSet(new String[] { "pk", "customer" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		for (int pk = 1; pk <= 5; pk++) {
			orders.addRow(new Object[] { Integer.valueOf(pk), "customer" + pk });
		}
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		BufferedDataSet lines = new BufferedDataSet(new String[] { "linepk", "orderpk" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER });
		lines.addRow(new Object[] { Integer.valueOf(10), Integer.valueOf(1) });
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "mem:orders",
				"mem:lines", INNER_JOIN);
		relation.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:orders")).getColumn("pk"),
				IBaseSQLCondition.EQUALS_OPERATOR, ((Table) fsm.getTable("mem:lines")).getColumn("orderpk"));
		// a select of other columns than the pk of orders answers those columns of all
		// orders
		fixture.answerQueryWith(select -> {
			if (select instanceof QuerySelectCountFrom) {
				BufferedDataSet count = new BufferedDataSet(new String[] { "n" }, new int[] { IColumnTypes.INTEGER });
				count.addRow(new Object[] { Integer.valueOf(orders.getRowCount()) });
				return count;
			}
			if (!(select instanceof QuerySelect querySelect) || querySelect.getColumns() == null
					|| !"mem:orders".equals(querySelect.getTable().getDataSource())) {
				return null;
			}
			List<IQuerySelectValue> columns = querySelect.getColumns();
			if (columns.get(0) instanceof QueryAggregate aggregate && aggregate.getType() == QueryAggregate.COUNT) {
				BufferedDataSet count = new BufferedDataSet(new String[] { "n" }, new int[] { IColumnTypes.INTEGER });
				count.addRow(new Object[] { Integer.valueOf(orders.getRowCount()) });
				return count;
			}
			String[] names = columns.stream().map(IQuerySelectValue::getColumnName).toArray(String[]::new);
			if ((names.length == 1 && "pk".equals(names[0])) || Arrays.equals(names, orders.getColumnNames())) {
				return null; // the pk select or the record select of the foundset
			}
			columnQueries.add(String.join(",", names));
			List<String> all = Arrays.asList(orders.getColumnNames());
			BufferedDataSet result = new BufferedDataSet(names, new int[names.length]);
			for (Object[] row : orders.getRows()) {
				Object[] projected = new Object[names.length];
				for (int i = 0; i < names.length; i++) {
					projected[i] = row[all.indexOf(names[i])];
				}
				result.addRow(projected);
			}
			return result;
		});
		databaseManager = new JSDatabaseManager((IApplication) fsm.getApplication());
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private FoundSet orders() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:orders"));
		foundSet.loadAllRecords();
		return foundSet;
	}

	@Test
	void theValuesOfAColumnOfALargeFoundSetAreReadWithOneQuery() throws Exception {
		FoundSet foundSet = orders();
		assertTrue(foundSet.hadMoreRows());
		Object[] values = databaseManager.js_getFoundSetDataProviderAsArray(foundSet, "customer");
		assertArrayEquals(new Object[] { "customer1", "customer2", "customer3", "customer4", "customer5" }, values);
		assertEquals(List.of("customer"), columnQueries);
	}

	@Test
	void thePkValuesOfASmallFoundSetComeFromItsPks() throws Exception {
		FoundSet foundSet = orders();
		foundSet.getRecord(foundSet.getSize() - 1);
		foundSet.getRecord(foundSet.getSize() - 1);
		assertFalse(foundSet.hadMoreRows());
		foundSet.deleteRecord(0);
		foundSet.deleteRecord(0);
		foundSet.deleteRecord(0);
		assertEquals(2, foundSet.getSize(), "not larger than a chunk any more");
		assertArrayEquals(new Object[] { Integer.valueOf(4), Integer.valueOf(5) },
				databaseManager.js_getFoundSetDataProviderAsArray(foundSet, "pk"));
		assertArrayEquals(new Object[] { "customer4", "customer5" },
				databaseManager.js_getFoundSetDataProviderAsArray(foundSet, "customer"),
				"other columns from the records");
		assertTrue(columnQueries.isEmpty());
	}

	@Test
	void aFoundSetWithEditedRecordsReadsItsRecords() throws Exception {
		FoundSet foundSet = orders();
		IRecordInternal first = foundSet.getRecord(0);
		assertTrue(first.startEditing());
		first.setValue("customer", "changed");
		Object[] values = databaseManager.js_getFoundSetDataProviderAsArray(foundSet, "customer");
		assertEquals("changed", values[0], "the edited value, not the one in the database");
		assertTrue(columnQueries.isEmpty());
	}

	@Test
	void aDatasetOfColumnsOfALargeFoundSetIsReadWithOneQuery() throws Exception {
		FoundSet foundSet = orders();
		JSDataSet dataset = databaseManager.js_convertToDataSet(foundSet,
				new String[] { "customer", "pk", "customer" });
		assertEquals(5, dataset.js_getMaxRowIndex());
		assertEquals("customer4", dataset.js_getValue(4, 1));
		assertEquals(Integer.valueOf(4), dataset.js_getValue(4, 2));
		assertEquals("customer4", dataset.js_getValue(4, 3), "a column asked twice");
		assertEquals(List.of("customer,pk"), columnQueries, "each column once in the query");
	}

	@Test
	void aFoundSetIsConvertedToTheFoundSetOfARelation() throws Exception {
		FoundSet lines = databaseManager.convertFoundSet(orders(), "orders_to_lines");
		assertNotNull(lines);
		assertEquals("mem:lines", lines.getDataSource());
		QuerySelect select = lines.getQuerySelectForReading();
		assertEquals("mem:lines", select.getTable().getDataSource());
		assertEquals(List.of("linepk"), select.getColumns().stream().map(IQuerySelectValue::getColumnName).toList());
		assertTrue(select.getJoins().get(0).getName().startsWith("INVERTED."), "the relation join is inverted");

		assertNull(databaseManager.convertFoundSet(orders(), "unknown"));
		assertNull(databaseManager.convertFoundSet(orders(), Integer.valueOf(1)), "not a relation");
		assertNull(databaseManager.convertFoundSet(fsm.getNewFoundSet("mem:lines"), "orders_to_lines"),
				"the relation does not start at lines");
	}

	@Test
	void theCountOfATableComesFromTheDatabase() throws Exception {
		assertEquals(5, databaseManager.js_getTableCount(orders()));
		assertEquals(5, databaseManager.js_getTableCount("mem:orders"));
		assertEquals(-1, databaseManager.js_getTableCount(Integer.valueOf(1)));
	}

	@Test
	void aServerIsNotSwitchedFromOrToTheRepositoryOrToAnUnknownServer() throws Exception {
		assertFalse(databaseManager.js_switchServer(IServer.REPOSITORY_SERVER, "crm"));
		assertFalse(databaseManager.js_switchServer("crm", IServer.REPOSITORY_SERVER));
		assertFalse(databaseManager.js_switchServer("crm", "unknown"));
	}
}
