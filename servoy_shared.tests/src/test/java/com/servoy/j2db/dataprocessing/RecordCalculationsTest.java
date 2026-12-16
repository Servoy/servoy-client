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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;

import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IScriptProvider;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.ScriptCalculation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.TableNode;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.TableScope;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Calculations of an in memory datasource, run by Rhino through a real
 * {@link TableScope} (the script engine compiles and executes the calculation
 * source like the client does): an unstored calculation is computed from the
 * record, cached on the row until a value it uses changes, a stored calculation
 * is a column whose value is computed, and a failing calculation gives no
 * value.
 */
@SuppressWarnings("nls")
class RecordCalculationsTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;
	private ScriptableObject topLevel;
	private final AtomicInteger executions = new AtomicInteger();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		topLevel = cx.initStandardObjects();
		solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, topLevel);
		fsm = fixture.getFoundSetManager();
		BufferedDataSet ds = new BufferedDataSet(new String[] { "pk", "name", "qty", "total" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.INTEGER, IColumnTypes.INTEGER });
		ds.addRow(new Object[] { Integer.valueOf(1), "bolt", Integer.valueOf(3), null });
		ds.addRow(new Object[] { Integer.valueOf(2), "nut", Integer.valueOf(5), null });
		fsm.insertToDataSource("items", ds, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		runCalculationsWithRhino();
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	/**
	 * the mocked script engine gets a real table scope and compiles and runs the
	 * calculation source with Rhino
	 */
	private void runCalculationsWithRhino() {
		IExecutingEnviroment engine = fsm.getApplication().getScriptEngine();
		Map<ITable, Scriptable> tableScopes = new HashMap<>();
		when(engine.getTableScope(any(ITable.class)))
				.thenAnswer(invocation -> tableScopes.computeIfAbsent(invocation.getArgument(0),
						table -> new TableScope(engine.getSolutionScope(), engine, table,
								fsm.getApplication().getFlattenedSolution(),
								new com.servoy.j2db.persistence.ISupportScriptProviders() {
									public java.util.Iterator<? extends IScriptProvider> getScriptMethods(
											boolean sort) {
										return fsm.getApplication().getFlattenedSolution().getScriptCalculations(table,
												false);
									}

									public java.util.Iterator<com.servoy.j2db.persistence.ScriptVariable> getScriptVariables(
											boolean b) {
										return java.util.Collections.emptyIterator();
									}

									public com.servoy.j2db.persistence.ScriptMethod getScriptMethod(
											com.servoy.j2db.util.UUID uuid) {
										return null;
									}
								})));
		try {
			when(engine.compileFunction(any(IScriptProvider.class), any(Scriptable.class))).thenAnswer(invocation -> {
				IScriptProvider sp = invocation.getArgument(0);
				return Context.getCurrentContext().compileFunction(invocation.getArgument(1), sp.getDeclaration(),
						sp.getDataProviderID(), 1, null);
			});
			when(engine.executeFunction(any(Function.class), any(Scriptable.class), any(Scriptable.class), any(),
					anyBoolean(), anyBoolean())).thenAnswer(invocation -> {
						executions.incrementAndGet();
						Object[] args = invocation.getArgument(3);
						return ((Function) invocation.getArgument(0)).call(Context.getCurrentContext(),
								invocation.getArgument(1), invocation.getArgument(2),
								args == null ? new Object[0] : args);
					});
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	private ScriptCalculation calculation(String name, String body) throws Exception {
		TableNode node = solution.getTableNodes("mem:items").hasNext() ? solution.getTableNodes("mem:items").next()
				: solution.createNewTableNode("mem:items");
		ScriptCalculation calculation = node.createNewScriptCalculation(DummyValidator.INSTANCE, name, null,
				fsm.getTable("mem:items"));
		calculation.setDeclaration("function " + name + "() { " + body + " }");
		return calculation;
	}

	private FoundSet items() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		return foundSet;
	}

	@Test
	void anUnstoredCalculationIsComputedFromTheRecord() throws Exception {
		calculation("label", "return name + ' x' + qty;");
		FoundSet foundSet = items();
		assertTrue(foundSet.containsCalculation("label"));
		assertEquals("bolt x3", foundSet.getRecord(0).getValue("label"));
		assertEquals("nut x5", foundSet.getRecord(1).getValue("label"), "per record");
	}

	@Test
	void anUnstoredCalculationIsCachedUntilAValueItUsesChanges() throws Exception {
		calculation("label", "return name + '!';");
		IRecordInternal record = items().getRecord(0);
		assertEquals("bolt!", record.getValue("label"));
		int computed = executions.get();
		assertEquals("bolt!", record.getValue("label"));
		assertEquals(computed, executions.get(), "the cached value is used");

		fsm.getEditRecordList().startEditing(record, false);
		record.setValue("name", "screw");
		assertEquals("screw!", record.getValue("label"), "recomputed after name changed");
		assertTrue(executions.get() > computed);
	}

	@Test
	void aStoredCalculationIsAColumnWithAComputedValue() throws Exception {
		calculation("total", "return qty * 10;");
		FoundSet foundSet = items();
		assertTrue(foundSet.getSQLSheet().getStoredCalculationNames().contains("total"));
		assertFalse(foundSet.getSQLSheet().getUnStoredCalculationNames().contains("total"));
		assertEquals(Integer.valueOf(30), foundSet.getRecord(0).getValue("total"));
	}

	@Test
	void aFailingCalculationGivesNoValue() throws Exception {
		calculation("broken", "throw 'calc error';");
		IRecordInternal record = items().getRecord(0);
		assertNull(record.getValue("broken"));
	}

	@Test
	void theTableScopeListsTheRelationsOfTheTable() throws Exception {
		Scriptable scope = fsm.getApplication().getScriptEngine().getTableScope(fsm.getTable("mem:items"));
		assertInstanceOf(TableScope.class, scope);
		assertTrue(((TableScope) scope).getClassName().contains("mem:items"));
		Object relations = scope.get("allrelations", scope);
		assertEquals(0, ((Object[]) Context.jsToJava(relations, Object[].class)).length);
	}

	@Test
	void aCalculationOnAnAggregateIsComputedAgainWhenTheAggregatesChange() throws Exception {
		solution.createNewAggregateVariable(com.servoy.j2db.persistence.DummyValidator.INSTANCE,
				fsm.getTable("mem:items"), "total_qty", com.servoy.j2db.query.QueryAggregate.SUM, "qty");
		int[] sum = { 8 };
		fixture.answerQueryWith(select -> {
			if (select instanceof com.servoy.j2db.query.QuerySelect querySelect && querySelect.getColumns() != null
					&& !querySelect.getColumns().isEmpty()
					&& querySelect.getColumns().get(0) instanceof com.servoy.j2db.query.QueryAggregate aggregate
					&& "total_qty".equals(aggregate.getAlias())) {
				BufferedDataSet result = new BufferedDataSet(new String[] { "total_qty" },
						new int[] { IColumnTypes.INTEGER });
				result.addRow(new Object[] { Integer.valueOf(sum[0]) });
				return result;
			}
			return null;
		});
		calculation("sumlabel", "return 'sum ' + total_qty;");
		FoundSet foundSet = items();
		IRecordInternal record = foundSet.getRecord(0);
		assertEquals("sum 8", record.getValue("sumlabel"));

		sum[0] = 10;
		assertEquals("sum 8", record.getValue("sumlabel"), "cached while the aggregate did not change");
		foundSet.fireAggregateChangeWithEvents(null);
		assertEquals("sum 10", record.getValue("sumlabel"), "computed again after the aggregates changed");
	}

	@Test
	void aCalculationOnARelatedFoundSetIsComputedAgainWhenItGetsARecord() throws Exception {
		BufferedDataSet parts = new BufferedDataSet(new String[] { "partpk", "itempk" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER });
		parts.addRow(new Object[] { Integer.valueOf(100), Integer.valueOf(1) });
		fsm.insertToDataSource("parts", parts, null, new WrappedObjectReference<String[]>(new String[] { "partpk" }),
				true, false);
		com.servoy.j2db.persistence.Relation relation = solution.createNewRelation(
				com.servoy.j2db.persistence.DummyValidator.INSTANCE, "item_parts", "mem:items", "mem:parts",
				com.servoy.base.query.IQueryConstants.INNER_JOIN);
		relation.createNewRelationItem(fsm,
				((com.servoy.j2db.persistence.Table) fsm.getTable("mem:items")).getColumn("pk"),
				com.servoy.base.query.IBaseSQLCondition.EQUALS_OPERATOR,
				((com.servoy.j2db.persistence.Table) fsm.getTable("mem:parts")).getColumn("itempk"));
		relation.setAllowCreationRelatedRecords(true);
		calculation("partcount", "return 'parts ' + item_parts.getSize();");
		IRecordInternal record = items().getRecord(0);
		assertEquals("parts 1", record.getValue("partcount"));

		IFoundSetInternal related = record.getRelatedFoundSet("item_parts");
		int index = related.newRecord(0, true);
		related.getRecord(index).setValue("partpk", Integer.valueOf(101));
		assertEquals("parts 2", record.getValue("partcount"), "the new related record flags the calculation");
	}
}
