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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.query.QueryAggregate;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The values a {@link FoundSet} has itself (getDataProviderValue /
 * setDataProviderValue): the index names, an aggregate that is queried once and
 * cached, an aggregate of an empty foundset that is not queried, and setting a
 * column value on the selected record.
 */
@SuppressWarnings("nls")
class FoundSetDataProviderValuesTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private final AtomicInteger aggregateQueries = new AtomicInteger();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name", "qty" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.INTEGER });
		items.addRow(new Object[] { Integer.valueOf(1), "bolt", Integer.valueOf(3) });
		items.addRow(new Object[] { Integer.valueOf(2), "nut", Integer.valueOf(5) });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		solution.createNewAggregateVariable(DummyValidator.INSTANCE, fsm.getTable("mem:items"), "total_qty",
				QueryAggregate.SUM, "qty");
		fixture.answerQueryWith(select -> {
			if (select instanceof QuerySelect querySelect && querySelect.getColumns() != null
					&& !querySelect.getColumns().isEmpty()
					&& querySelect.getColumns().get(0) instanceof QueryAggregate aggregate
					&& "total_qty".equals(aggregate.getAlias())) {
				aggregateQueries.incrementAndGet();
				BufferedDataSet result = new BufferedDataSet(new String[] { "total_qty" },
						new int[] { IColumnTypes.INTEGER });
				result.addRow(new Object[] { Integer.valueOf(8) });
				return result;
			}
			return null;
		});
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private FoundSet items() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		return foundSet;
	}

	@Test
	void theIndexNamesGiveTheSelectionAndTheSize() throws Exception {
		FoundSet foundSet = items();
		foundSet.setSelectedIndex(1);
		assertEquals(Integer.valueOf(2), foundSet.getDataProviderValue("selectedIndex"), "1-based");
		assertEquals(Integer.valueOf(2), foundSet.getDataProviderValue("recordIndex"));
		assertEquals(Integer.valueOf(2), foundSet.getDataProviderValue("maxRecordIndex"));
		assertEquals(Integer.valueOf(2), foundSet.getDataProviderValue("lazyMaxRecordIndex"));
		assertEquals(Integer.valueOf(2), foundSet.setDataProviderValue("selectedIndex", Integer.valueOf(1)),
				"an index cannot be set");
		assertEquals(1, foundSet.getSelectedIndex());
	}

	@Test
	void anAggregateIsQueriedOnceAndCached() throws Exception {
		FoundSet foundSet = items();
		assertTrue(foundSet.containsAggregate("total_qty"));
		assertEquals(Integer.valueOf(8), foundSet.getDataProviderValue("total_qty"));
		assertEquals(Integer.valueOf(8), foundSet.getDataProviderValue("total_qty"));
		assertEquals(1, aggregateQueries.get(), "the second time from the cache");
		assertEquals(Integer.valueOf(8), foundSet.getRecord(0).getValue("total_qty"),
				"a record has the aggregate of its foundset");
	}

	@Test
	void anAggregateOfAnEmptyFoundSetIsNotQueried() throws Exception {
		FoundSet foundSet = items();
		foundSet.clear();
		assertNull(foundSet.getDataProviderValue("total_qty"));
		assertEquals(0, aggregateQueries.get());
	}

	@Test
	void anAggregateIsNotSet() throws Exception {
		FoundSet foundSet = items();
		assertNull(foundSet.setDataProviderValue("total_qty", Integer.valueOf(1)));
		assertFalse(foundSet.getRecord(0).isEditing());
	}

	@Test
	void aColumnValueIsSetOnTheSelectedRecordInEdit() throws Exception {
		FoundSet foundSet = items();
		foundSet.setSelectedIndex(1);
		assertEquals("nut", foundSet.setDataProviderValue("name", "big nut"), "the old value");
		IRecordInternal nut = foundSet.getRecord(1);
		assertEquals("big nut", nut.getValue("name"));
		assertTrue(nut.isEditing());
		assertEquals("big nut", foundSet.setDataProviderValue("name", "big nut"), "the same value changes nothing");
		assertNull(foundSet.getDataProviderValue("name"), "a column is not a value of the foundset itself");
	}

	@Test
	void withoutARecordAColumnValueIsNotSet() throws Exception {
		FoundSet foundSet = items();
		foundSet.clear();
		assertNull(foundSet.setDataProviderValue("name", "x"));
		assertEquals(0, foundSet.getSize(), "no record is created without a relation that allows it");
	}
}
