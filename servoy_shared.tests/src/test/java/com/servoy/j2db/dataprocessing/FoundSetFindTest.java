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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.query.AndCondition;
import com.servoy.j2db.query.AndCondition;
import com.servoy.j2db.query.ISQLCondition;
import com.servoy.j2db.query.OrCondition;
import com.servoy.j2db.query.OrCondition;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Find mode of a {@link FoundSet}: a find record holds the search values,
 * performFind runs the search query with them and loads the found pks, an empty
 * result clears the foundset or keeps the old records, a search can be reduced
 * or extended from the last result, and a cancelled find comes back without
 * records.
 */
@SuppressWarnings("nls")
class FoundSetFindTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSet foundSet;
	private final List<QuerySelect> searches = new ArrayList<>();
	private int[] answer = { 2 };

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		FoundSetManager fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		items.addRow(new Object[] { Integer.valueOf(1), "bolt" });
		items.addRow(new Object[] { Integer.valueOf(2), "nut" });
		items.addRow(new Object[] { Integer.valueOf(3), "nail" });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		// a pk select with a search condition is a find: answer the pks of the answer
		// array
		fixture.answerQueryWith(select -> {
			if (select instanceof QuerySelect querySelect
					&& querySelect.getCondition(SQLGenerator.CONDITION_SEARCH) != null
					&& querySelect.getColumns() != null && querySelect.getColumns().size() == 1) {
				searches.add(querySelect);
				BufferedDataSet pks = new BufferedDataSet(new String[] { "pk" }, new int[] { IColumnTypes.INTEGER });
				for (int pk : answer) {
					pks.addRow(new Object[] { Integer.valueOf(pk) });
				}
				return pks;
			}
			return null;
		});
		foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private void searchFor(String name) {
		foundSet.setFindMode();
		assertTrue(foundSet.isInFindMode());
		IRecordInternal findRecord = foundSet.getRecord(0);
		assertInstanceOf(FindState.class, findRecord);
		findRecord.setValue("name", name);
	}

	private List<Object> pks() {
		List<Object> pks = new ArrayList<>();
		for (int i = 0; i < foundSet.getSize(); i++) {
			pks.add(foundSet.getRecord(i).getPK()[0]);
		}
		return pks;
	}

	private String lastSearch() {
		ISQLCondition condition = searches.get(searches.size() - 1).getCondition(SQLGenerator.CONDITION_SEARCH);
		assertNotNull(condition);
		return condition.toString().toLowerCase();
	}

	@Test
	void aFindLoadsTheFoundPks() throws Exception {
		searchFor("nut");
		assertEquals(1, foundSet.performFind(true, true, true, false, null));
		assertFalse(foundSet.isInFindMode());
		assertEquals(List.of(2), pks());
		assertEquals("nut", foundSet.getRecord(0).getValue("name"));
		String search = lastSearch();
		assertTrue(search.contains("name") && search.contains("nut"), search);
		assertEquals(0, foundSet.getSelectedIndex());
	}

	@Test
	void aFindWithoutResultClearsTheFoundSetWhenAsked() throws Exception {
		answer = new int[0];
		searchFor("none");
		assertEquals(0, foundSet.performFind(true, true, true, false, null));
		assertEquals(0, foundSet.getSize());
		assertEquals(-1, foundSet.getSelectedIndex());
	}

	@Test
	void aFindWithoutResultKeepsTheFindRecordOtherwise() throws Exception {
		answer = new int[0];
		searchFor("none");
		assertEquals(0, foundSet.performFind(true, true, false, false, null));
		assertEquals(1, foundSet.getSize(), "the find record stays, so the search can be changed");
		assertInstanceOf(FindState.class, foundSet.getRecord(0));
		assertEquals("none", foundSet.getRecord(0).getValue("name"));
	}

	@Test
	void aReducedSearchIsCombinedWithTheLastResult() throws Exception {
		searchFor("n%");
		answer = new int[] { 2, 3 };
		foundSet.performFind(true, true, true, false, null);
		searchFor("nut");
		answer = new int[] { 2 };
		foundSet.performFind(false, true, true, false, null);
		String search = lastSearch();
		assertTrue(search.contains("n%") && search.contains("nut"), "both conditions: " + search);
		assertInstanceOf(AndCondition.class,
				searches.get(searches.size() - 1).getCondition(SQLGenerator.CONDITION_SEARCH));
		assertEquals(List.of(2), pks());
	}

	@Test
	void anExtendedSearchIsAddedToTheLastResult() throws Exception {
		searchFor("nut");
		foundSet.performFind(true, true, true, false, null);
		searchFor("nail");
		answer = new int[] { 2, 3 };
		foundSet.performFind(false, false, true, false, null);
		String search = lastSearch();
		assertTrue(search.contains("nail") && search.contains("nut"), "both conditions: " + search);
		assertInstanceOf(OrCondition.class,
				searches.get(searches.size() - 1).getCondition(SQLGenerator.CONDITION_SEARCH));
		assertEquals(List.of(2, 3), pks());
	}

	@Test
	void aCancelledFindIgnoresTheFindRecords() throws Exception {
		searchFor("nut");
		assertEquals(3, foundSet.performFind(true, true, true, true, null));
		assertFalse(foundSet.isInFindMode());
		assertTrue(searches.isEmpty(), "the query has no search condition from the find record");
		assertEquals(List.of(1, 2, 3), pks());
	}
}
