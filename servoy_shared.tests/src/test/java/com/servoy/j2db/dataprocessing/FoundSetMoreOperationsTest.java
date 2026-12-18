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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.verify;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;

import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.TableNode;
import com.servoy.j2db.scripting.ScriptEngine;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * More operations of a foundset ({@link FoundSet}): a script function sorts the
 * records and a failing one keeps them, a sort is refused while records are
 * edited and a deferred sort only changes the query, a foundset filter of
 * another datasource or a null filter is refused, a foundset filter of an
 * unknown column is not made, an onDelete trigger makes deleting all records go
 * record by record, a copy of another foundset takes its records and filters, a
 * before-selection-change trigger can refuse a multi select, and the script
 * text of a foundset lists the pks of its first records.
 */
@SuppressWarnings("nls")
class FoundSetMoreOperationsTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;
	private ScriptEngine engine;
	private final List<ISQLStatement> sent = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		items.addRow(new Object[] { Integer.valueOf(1), "bolt" });
		items.addRow(new Object[] { Integer.valueOf(2), "nut" });
		items.addRow(new Object[] { Integer.valueOf(3), "axle" });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		BufferedDataSet others = new BufferedDataSet(new String[] { "id" }, new int[] { IColumnTypes.INTEGER });
		fsm.insertToDataSource("others", others, null, new WrappedObjectReference<String[]>(new String[] { "id" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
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

	private FoundSet items() throws Exception {
		if (engine == null)
			engine = fixture.useRealScriptEngine();
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		return foundSet;
	}

	private static List<Object> names(FoundSet foundSet) {
		List<Object> names = new ArrayList<>();
		for (int i = 0; i < foundSet.getSize(); i++) {
			names.add(foundSet.getRecord(i).getValue("name"));
		}
		return names;
	}

	@Test
	void aScriptFunctionSortsTheRecordsAndAFailingOneKeepsThem() throws Exception {
		FoundSet foundSet = items();
		Function byName = cx.compileFunction(engine.getSolutionScope(),
				"function(a, b) { return a.name < b.name ? -1 : a.name > b.name ? 1 : 0; }", "sort", 1, null);
		foundSet.sort(byName);
		assertEquals(List.of("axle", "bolt", "nut"), names(foundSet));
		Function failing = cx.compileFunction(engine.getSolutionScope(), "function(a, b) { throw 'no'; }", "sort", 1,
				null);
		foundSet.sort(failing);
		assertEquals(List.of("axle", "bolt", "nut"), names(foundSet),
				"every comparison failed: equal, the order stays");
	}

	@Test
	void aSortIsRefusedWhileRecordsAreEditedAndADeferredSortOnlyChangesTheQuery() throws Exception {
		FoundSet foundSet = items();
		fsm.getEditRecordList().setAutoSave(false);
		IRecordInternal bolt = foundSet.getRecord(0);
		bolt.startEditing();
		bolt.setValue("name", "changed");
		foundSet.sort(fsm.getSortColumns("mem:items", "name asc"), false);
		verify(fsm.getApplication())
				.reportJSError(contains("Couldn't do a sort because there are edited records on this foundset"), any());
		assertEquals("changed", foundSet.getRecord(0).getValue("name"), "not sorted");

		foundSet.sort(fsm.getSortColumns("mem:items", "name desc"), true);
		assertEquals("changed", foundSet.getRecord(0).getValue("name"), "a deferred sort does not reload");
		assertEquals("name desc", foundSet.getSort());
	}

	@Test
	void aFoundSetFilterOfAnotherDatasourceOrANullFilterIsRefused() throws Exception {
		FoundSet foundSet = items();
		FoundSet others = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:others"));
		JSTableFilter otherFilter = others.js_createTableFilterParam("id", "=", Integer.valueOf(1));
		assertFalse(foundSet.js_setFoundSetFilters("f", new JSTableFilter[] { otherFilter }));
		assertFalse(foundSet.js_setFoundSetFilters("f", new JSTableFilter[] { null }));
		assertEquals(3, foundSet.getSize());
		assertEquals(null, foundSet.js_createTableFilterParam("missing", "=", "x"), "an unknown column");
		verify(fsm.getApplication()).reportJSError(
				contains("Foundset filter not created, column not found in table or operator invalid"), any());
	}

	@Test
	void aFoundSetFilterReloadsTheRecords() throws Exception {
		FoundSet foundSet = items();
		JSTableFilter filter = foundSet.js_createTableFilterParam("pk", ">", Integer.valueOf(1));
		assertNotNull(filter);
		assertTrue(foundSet.js_setFoundSetFilters("f", new JSTableFilter[] { filter }));
		assertEquals(1, foundSet.js_getFoundSetFilterParams("f").length);
		assertTrue(foundSet.js_setFoundSetFilters("f", null), "no filters: removes the named ones");
		assertEquals(0, foundSet.js_getFoundSetFilterParams("f").length);
	}

	@Test
	void anOnDeleteTriggerMakesDeletingAllRecordsGoRecordByRecord() throws Exception {
		TableNode node = solution.getOrCreateTableNode("mem:items");
		ScriptMethod onDelete = node.createNewFoundsetMethod(DummyValidator.INSTANCE, "onDelete", null);
		onDelete.setDeclaration("function onDelete(record) { return true; }");
		node.setOnDeleteMethodID(onDelete.getUUID().toString());
		FoundSet foundSet = items();
		foundSet.deleteAllRecords();
		assertEquals(0, foundSet.getSize());
		assertEquals(3, sent.size(), "one delete per record");
		assertTrue(sent.stream().allMatch(statement -> statement.getAction() == ISQLActionTypes.DELETE_ACTION));
	}

	@Test
	void aCopyOfAnotherFoundSetTakesItsRecordsAndFilters() throws Exception {
		FoundSet source = items();
		assertTrue(source.js_setFoundSetFilters("f",
				new JSTableFilter[] { source.js_createTableFilterParam("pk", ">", Integer.valueOf(0)) }));
		source.getRecord(1).getValue("name");
		FoundSet target = items();
		assertTrue(target.js_setFoundSetFilters("own",
				new JSTableFilter[] { target.js_createTableFilterParam("name", "!=", "x") }));
		assertTrue(target.copyFrom(source));
		assertEquals(names(source), names(target), "the records of the source");
		assertEquals(1, target.js_getFoundSetFilterParams("f").length, "the filters of the source");
		assertEquals(1, target.js_getFoundSetFilterParams("own").length, "and its own");
		assertFalse(target.copyFrom(target), "not itself");
		assertFalse(target.copyFrom(null));
		assertFalse(target.copyFrom(assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:others"))),
				"another table");
	}

	@Test
	void aBeforeSelectionChangeTriggerCanRefuseAMultiSelect() throws Exception {
		TableNode node = solution.getOrCreateTableNode("mem:items");
		ScriptMethod refuse = node.createNewFoundsetMethod(DummyValidator.INSTANCE, "beforeSelection", null);
		refuse.setDeclaration("function beforeSelection(oldRecords, newRecords) { return newRecords.length < 2; }");
		node.setOnFoundSetBeforeSelectionChangeMethodID(refuse.getUUID().toString());
		FoundSet foundSet = items();
		foundSet.setMultiSelect(true);
		foundSet.setSelectedIndex(0);
		assertFalse(foundSet.setSelectedIndexes(new int[] { 1, 2 }), "refused by the trigger");
		assertTrue(foundSet.setSelectedIndexes(new int[] { 2 }));
	}

	@Test
	void theScriptTextOfAFoundSetListsThePksOfItsFirstRecords() throws Exception {
		FoundSet foundSet = items();
		String text = (String) foundSet.getDefaultValue(String.class);
		assertEquals(3, text.split("\n").length);
		assertFalse(text.contains("..."));
		BufferedDataSet many = new BufferedDataSet(new String[] { "pk" }, new int[] { IColumnTypes.INTEGER });
		for (int i = 0; i < 12; i++) {
			many.addRow(new Object[] { Integer.valueOf(100 + i) });
		}
		fsm.insertToDataSource("many", many, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		FoundSet big = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:many"));
		big.loadAllRecords();
		String bigText = (String) big.getDefaultValue(String.class);
		assertEquals(11, bigText.split("\n").length, "the first ten pks and the dots");
		assertTrue(bigText.endsWith("..."), "more than ten records");
	}
}
