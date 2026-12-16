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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.query.CompareCondition;
import com.servoy.j2db.query.ISQLCondition;
import com.servoy.j2db.query.QueryColumn;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.query.SetCondition;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The search condition {@link SQLGenerator} builds from the {@link FindState}
 * of a foundset in find mode, as found in the query of the current state, and
 * the find mode a search ends.
 */
@SuppressWarnings("nls")
class FoundSetSearchConditionTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet ds = new BufferedDataSet(new String[] { "pk", "name", "amount" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.INTEGER });
		ds.addRow(new Object[] { Integer.valueOf(1), "bolt", Integer.valueOf(5) });
		ds.addRow(new Object[] { Integer.valueOf(2), "nut", Integer.valueOf(10) });
		fsm.insertToDataSource("items", ds, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private FoundSet inFind(String dataProvider, Object value) throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		assertTrue(foundSet.find());
		foundSet.getRecord(0).setValue(dataProvider, value);
		return foundSet;
	}

	private static ISQLCondition searchCondition(FoundSet foundSet) throws Exception {
		QuerySelect query = foundSet.getCurrentStateQuery(true, true);
		List<ISQLCondition> conditions = query.getConditions(SQLGenerator.CONDITION_SEARCH);
		assertEquals(1, conditions.size(), String.valueOf(conditions));
		return conditions.get(0);
	}

	private static CompareCondition compare(FoundSet foundSet, String column, int operator) throws Exception {
		CompareCondition condition = assertInstanceOf(CompareCondition.class, searchCondition(foundSet));
		assertEquals(operator, condition.getOperator() & IBaseSQLCondition.OPERATOR_MASK, condition.toString());
		assertEquals(column, ((QueryColumn) condition.getOperand1()).getName());
		return condition;
	}

	@Test
	void aPlainValueSearchesForEquality() throws Exception {
		assertEquals("bolt", compare(inFind("name", "bolt"), "name", IBaseSQLCondition.EQUALS_OPERATOR).getOperand2());
	}

	@Test
	void aPercentSearchesWithLike() throws Exception {
		assertEquals("bo%", compare(inFind("name", "bo%"), "name", IBaseSQLCondition.LIKE_OPERATOR).getOperand2());
	}

	@Test
	void aGreaterThanOnANumberIsParsedToANumber() throws Exception {
		assertEquals(Integer.valueOf(7),
				compare(inFind("amount", ">7"), "amount", IBaseSQLCondition.GT_OPERATOR).getOperand2());
	}

	@Test
	void aRangeOnANumberSearchesBetweenBothValues() throws Exception {
		Object operand = compare(inFind("amount", "5...10"), "amount", IBaseSQLCondition.BETWEEN_OPERATOR)
				.getOperand2();
		assertArrayEquals(new Object[] { Integer.valueOf(5), Integer.valueOf(10) }, (Object[]) operand);
	}

	@Test
	void aCaretSearchesForNull() throws Exception {
		assertNull(compare(inFind("name", "^"), "name", IBaseSQLCondition.EQUALS_OPERATOR).getOperand2());
	}

	@Test
	void anArraySearchesForAnyOfTheValues() throws Exception {
		SetCondition condition = assertInstanceOf(SetCondition.class,
				searchCondition(inFind("amount", new Object[] { Integer.valueOf(5), Integer.valueOf(10) })));
		assertEquals("amount", ((QueryColumn) condition.getKeys()[0]).getName());
		assertArrayEquals(new Object[][] { { Integer.valueOf(5), Integer.valueOf(10) } },
				(Object[][]) condition.getValues());
	}

	@Test
	void anEmptyFindStateGivesNoSearchCondition() throws Exception {
		List<ISQLCondition> conditions = inFind("name", null).getCurrentStateQuery(true, true)
				.getConditions(SQLGenerator.CONDITION_SEARCH);
		assertNull(conditions, String.valueOf(conditions));
	}

	@Test
	void aSearchEndsFindModeAndKeepsTheCondition() throws Exception {
		FoundSet foundSet = inFind("name", "bolt");
		assertTrue(foundSet.isInFindMode());
		foundSet.search();
		assertFalse(foundSet.isInFindMode());
		assertTrue(foundSet.js_hasConditions(), "the search condition is kept on the foundset");
		assertFalse(foundSet.getRecord(0) instanceof FindState, "the records are no longer find states");
	}
}
