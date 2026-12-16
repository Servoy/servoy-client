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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * What a {@link FoundSet} does with the records it has as a whole: deleting all
 * of them with one statement, loading them with a sql query, inverting them,
 * copying the foundset or taking over another one, its multi select pinning,
 * the names a script can ask for and the foundset filters that are set in one
 * go.
 */
@SuppressWarnings("nls")
class FoundSetWholeOperationsTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private final List<Integer> statementActions = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet ds = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		ds.addRow(new Object[] { Integer.valueOf(1), "a" });
		ds.addRow(new Object[] { Integer.valueOf(2), "b" });
		ds.addRow(new Object[] { Integer.valueOf(3), "c" });
		fsm.insertToDataSource("items", ds, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		BufferedDataSet other = new BufferedDataSet(new String[] { "id" }, new int[] { IColumnTypes.INTEGER });
		other.addRow(new Object[] { Integer.valueOf(1) });
		fsm.insertToDataSource("others", other, null, new WrappedObjectReference<String[]>(new String[] { "id" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		fixture.answerUpdatesWith(statements -> {
			for (com.servoy.j2db.dataprocessing.ISQLStatement statement : statements) {
				statementActions.add(Integer.valueOf(((SQLStatement) statement).getAction()));
			}
			return statements;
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
	void allRecordsAreDeletedWithOneStatement() throws Exception {
		FoundSet foundSet = items();
		List<FoundSetEvent> events = new ArrayList<>();
		foundSet.addFoundSetEventListener(events::add);
		foundSet.deleteAllRecords();
		assertEquals(0, foundSet.getSize());
		assertEquals(List.of(Integer.valueOf(ISQLActionTypes.DELETE_ACTION)), statementActions,
				"one delete statement for all records");
		assertFalse(events.isEmpty());
		assertEquals(FoundSetEvent.CHANGE_DELETE, events.get(events.size() - 1).getChangeType());
	}

	@Test
	void deletingAllRecordsOfADisposedFoundSetIsRefused() throws Exception {
		FoundSet foundSet = items();
		assertTrue(foundSet.dispose());
		assertTrue(foundSet.isDisposed());
		assertThrows(com.servoy.j2db.util.ServoyException.class, () -> foundSet.deleteAllRecords());
		assertTrue(statementActions.isEmpty());
	}

	@Test
	void aSqlSelectIsKeptAsASearchConditionOnThePks() throws Exception {
		FoundSet foundSet = items();
		assertTrue(foundSet.loadByQuery("select items.pk from items where items.pk > 1", null));
		assertTrue(
				foundSet.getQuerySelectForReading().toString()
						.contains("select items.pk from items where items.pk > 1"),
				foundSet.getQuerySelectForReading().toString());
		assertEquals(3, foundSet.getSize(), "the in memory data server does not run the condition");
	}

	@Test
	void aSqlSelectWithAnOrderByIsSplitInConditionAndSort() throws Exception {
		FoundSet foundSet = items();
		assertTrue(foundSet.loadByQuery("select items.pk from items where items.pk > ? order by items.name",
				new Object[] { Integer.valueOf(1) }));
		assertEquals(1, foundSet.getQuerySelectForReading().getSorts().size());
		assertTrue(foundSet.getQuerySelectForReading().toString().contains("items.pk > ?"),
				foundSet.getQuerySelectForReading().toString());
	}

	@Test
	void aSqlQueryThatIsNotASelectOrIsEmptyIsNotLoaded() throws Exception {
		FoundSet foundSet = items();
		assertFalse(foundSet.loadByQuery((String) null, null));
		assertThrows(IllegalArgumentException.class, () -> foundSet.loadByQuery("delete from items", null));
		assertEquals(3, foundSet.getSize());
	}

	@Test
	void invertingAFoundSetWithASearchNegatesTheSearch() throws Exception {
		FoundSet foundSet = items();
		assertTrue(foundSet.find());
		foundSet.js_setDataProviderValue("name", "a");
		foundSet.search();
		String before = foundSet.getQuerySelectForReading().getCondition(SQLGenerator.CONDITION_SEARCH).toString();
		foundSet.invert();
		assertNotEquals(before,
				foundSet.getQuerySelectForReading().getCondition(SQLGenerator.CONDITION_SEARCH).toString());
	}

	@Test
	void invertingAFoundSetWithoutAnyConditionGivesAnEmptyFoundSet() throws Exception {
		FoundSet foundSet = items();
		foundSet.invert();
		assertEquals(0, foundSet.getSize());
	}

	@Test
	void aCopyKeepsTheQueryTheSelectionAndTheMultiSelect() throws Exception {
		FoundSet foundSet = items();
		foundSet.setSelectedIndex(2);
		FoundSet copy = (FoundSet) foundSet.copy(true);
		assertNotSame(foundSet, copy);
		assertEquals(3, copy.getSize());
		assertEquals(2, copy.getSelectedIndex());

		foundSet.setMultiSelect(true);
		foundSet.setSelectedIndexes(new int[] { 0, 2 });
		FoundSet multi = (FoundSet) foundSet.copy(false);
		assertTrue(multi.isMultiSelect());
		assertTrue(Arrays.equals(new int[] { 0, 2 }, multi.getSelectedIndexes()));

		assertTrue(foundSet.find());
		assertThrows(RuntimeException.class, () -> foundSet.copy(false), "a foundset in find mode cannot be copied");
	}

	@Test
	void aFoundSetTakesOverTheRecordsOfAnotherFoundSetOfTheSameTable() throws Exception {
		FoundSet target = items();
		FoundSet source = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		BufferedDataSet pks = new BufferedDataSet(new String[] { "pk" }, new int[] { IColumnTypes.INTEGER });
		pks.addRow(new Object[] { Integer.valueOf(2) });
		assertTrue(source.loadExternalPKList(pks));
		assertEquals(1, source.getSize());

		assertTrue(target.copyFrom(source));
		assertEquals(1, target.getSize());
		assertEquals("b", target.getRecord(0).getValue("name"));

		assertFalse(target.copyFrom(null));
		assertFalse(target.copyFrom(target), "not from itself");
	}

	@Test
	void multiSelectIsPinnedByTheFormThatNeedsItMost() throws Exception {
		FoundSet foundSet = items();
		foundSet.js_setMultiSelect(true);
		assertTrue(foundSet.js_isMultiSelect());

		foundSet.pinMultiSelectIfNeeded(false, "formB", 5);
		assertFalse(foundSet.isMultiSelect(), "a form pins the mode");
		foundSet.setMultiSelect(true);
		assertFalse(foundSet.isMultiSelect(), "a script cannot change a pinned mode");
		foundSet.pinMultiSelectIfNeeded(true, "formC", 1);
		assertTrue(foundSet.isMultiSelect(), "a visible form takes over");
		foundSet.pinMultiSelectIfNeeded(false, "formA", 1);
		assertFalse(foundSet.isMultiSelect(), "same level: the lowest name wins");
		foundSet.pinMultiSelectIfNeeded(true, "formZ", 1);
		assertFalse(foundSet.isMultiSelect());
		foundSet.unpinMultiSelectIfNeeded("formA");
		foundSet.setMultiSelect(true);
		assertTrue(foundSet.isMultiSelect(), "the script may change it again once unpinned");
	}

	@Test
	void theNamesAScriptCanAskForAreTheColumns() throws Exception {
		FoundSet foundSet = items();
		List<String> names = Arrays.asList(foundSet.alldataproviders());
		assertTrue(names.contains("pk"), names.toString());
		assertTrue(names.contains("name"), names.toString());
		assertFalse(foundSet.containsDataProvider("name"),
				"only globals and aggregates are shared dataproviders of a foundset");
		assertFalse(foundSet.containsDataProvider("missing"));
	}

	@Test
	void theRecordsCanBeExportedAsTabSeparatedText() throws Exception {
		FoundSet foundSet = items();
		String one = foundSet.getAsTabSeparated(0);
		assertEquals("1\ta", one.trim());
		String all = foundSet.getAsTabSeparated(-1);
		assertTrue(all.contains("2\tb") && all.contains("3\tc"), all);
	}

	@Test
	void flushingTheCachedItemsKeepsTheRecords() throws Exception {
		FoundSet foundSet = items();
		foundSet.getRecord(1);
		foundSet.flushAllCachedItems();
		assertEquals(3, foundSet.getSize());
		assertEquals("b", foundSet.getRecord(1).getValue("name"));
		assertTrue(foundSet.isRecordEditable(0));
	}

	@Test
	void foundSetFiltersAreSetAndRemovedAsAGroup() throws Exception {
		FoundSet foundSet = items();
		JSTableFilter byName = foundSet.js_createTableFilterParam("name", "=", "a");
		JSTableFilter byPk = foundSet.js_createTableFilterParam("pk", ">", Integer.valueOf(0));
		assertTrue(foundSet.js_setFoundSetFilters("group", new JSTableFilter[] { byName, byPk }));
		assertEquals(2, foundSet.js_getFoundSetFilterParams("group").length);
		assertEquals(2, foundSet.js_getFoundSetFilterParams().length);
		assertTrue(foundSet.js_removeFoundSetFilterParam("group"));
		assertEquals(0, foundSet.js_getFoundSetFilterParams("group").length);
		assertFalse(foundSet.js_removeFoundSetFilterParam("group"), "already removed");
	}
}
