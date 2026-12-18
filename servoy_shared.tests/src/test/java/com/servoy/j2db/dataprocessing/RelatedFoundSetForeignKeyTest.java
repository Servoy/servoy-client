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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.base.query.IQueryConstants;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Whether a new or changed row falls in a related foundset, by its foreign key
 * value and the operator of the relation item
 * ({@link RelatedFoundSet#checkForeignKeyValue}): equality, the greater and
 * less than operators on numbers and text, like with wildcards, not, a value in
 * an array of values, and the or null modifier.
 */
@SuppressWarnings("nls")
class RelatedFoundSetForeignKeyTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private RelatedFoundSet related;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		FoundSetManager fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk" }, new int[] { IColumnTypes.INTEGER });
		orders.addRow(new Object[] { Integer.valueOf(1) });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		BufferedDataSet lines = new BufferedDataSet(new String[] { "linepk", "orderpk" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER });
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "mem:orders",
				"mem:lines", IQueryConstants.INNER_JOIN);
		relation.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:orders")).getColumn("pk"),
				IBaseSQLCondition.EQUALS_OPERATOR, ((Table) fsm.getTable("mem:lines")).getColumn("orderpk"));
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:orders"));
		foundSet.loadAllRecords();
		related = assertInstanceOf(RelatedFoundSet.class, foundSet.getRecord(0).getRelatedFoundSet("orders_to_lines"));
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private boolean falls(Object foreignValue, Object primaryValue, int operator) {
		return related.checkForeignKeyValue(foreignValue, primaryValue, operator);
	}

	private static Integer i(int value) {
		return Integer.valueOf(value);
	}

	@Test
	void anEqualValueFallsInForTheOperatorsThatAllowEquality() {
		assertTrue(falls(i(3), i(3), IBaseSQLCondition.EQUALS_OPERATOR));
		assertTrue(falls(i(3), i(3), IBaseSQLCondition.GTE_OPERATOR));
		assertTrue(falls(i(3), i(3), IBaseSQLCondition.LTE_OPERATOR));
		assertTrue(falls("abc", "abc", IBaseSQLCondition.LIKE_OPERATOR));
		assertFalse(falls(i(3), i(3), IBaseSQLCondition.GT_OPERATOR));
		assertFalse(falls(i(3), i(3), IBaseSQLCondition.LT_OPERATOR));
		assertFalse(falls(i(3), i(3), IBaseSQLCondition.NOT_OPERATOR));
		assertFalse(falls(i(4), i(3), IBaseSQLCondition.EQUALS_OPERATOR));
	}

	@Test
	void greaterAndLessThanCompareThePrimaryValueWithTheForeignValue() {
		assertTrue(falls(i(3), i(5), IBaseSQLCondition.GT_OPERATOR), "primary 5 > foreign 3");
		assertFalse(falls(i(7), i(5), IBaseSQLCondition.GT_OPERATOR));
		assertTrue(falls(i(7), i(5), IBaseSQLCondition.LT_OPERATOR));
		assertFalse(falls(i(3), i(5), IBaseSQLCondition.LT_OPERATOR));
		assertTrue(falls(Long.valueOf(3), i(5), IBaseSQLCondition.GT_OPERATOR), "numbers of different types");
		assertTrue(falls("apple", "Banana", IBaseSQLCondition.GT_OPERATOR), "text is compared without case");
		assertFalse(falls(new Object(), i(5), IBaseSQLCondition.GT_OPERATOR), "a value that cannot be compared");
	}

	@Test
	void likeMatchesWithWildcardsWithoutCase() {
		assertTrue(falls("Bolt", "bo%", IBaseSQLCondition.LIKE_OPERATOR));
		assertTrue(falls("big bolt", "%bolt", IBaseSQLCondition.LIKE_OPERATOR));
		assertTrue(falls("big red bolt", "big%bolt", IBaseSQLCondition.LIKE_OPERATOR));
		assertTrue(falls("anything", "%", IBaseSQLCondition.LIKE_OPERATOR));
		assertFalse(falls("nut", "bo%", IBaseSQLCondition.LIKE_OPERATOR));
		assertFalse(falls(null, "bo%", IBaseSQLCondition.LIKE_OPERATOR));
	}

	@Test
	void notArraysAndOrNull() {
		assertTrue(falls(i(4), i(3), IBaseSQLCondition.NOT_OPERATOR), "a different value falls in a not relation");
		assertTrue(falls(i(2), new Object[] { i(1), i(2) }, IBaseSQLCondition.EQUALS_OPERATOR), "a value of the array");
		assertFalse(falls(i(2), new Object[] { i(1), i(2) }, IBaseSQLCondition.GT_OPERATOR));
		assertFalse(falls(i(9), new Object[] { i(1), i(2) }, IBaseSQLCondition.EQUALS_OPERATOR));
		assertTrue(falls(null, i(3), IBaseSQLCondition.EQUALS_OPERATOR | IBaseSQLCondition.ORNULL_MODIFIER), "or null");
		assertFalse(falls(null, i(3), IBaseSQLCondition.EQUALS_OPERATOR));
	}
}
