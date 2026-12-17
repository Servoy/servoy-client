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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The key checks of a {@link Relation} on in memory tables: a relation from a
 * pk to a foreign key is a pk-fk relation, other operators or columns are not,
 * the foreign columns of the equals conditions, and the key type check that
 * allows text to number and integer to number and refuses other type
 * combinations.
 */
@SuppressWarnings("nls")
class RelationKeyChecksTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;
	private FlattenedSolution flattened;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "code", "created", "amount" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.DATETIME, IColumnTypes.NUMBER });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		BufferedDataSet lines = new BufferedDataSet(new String[] { "linepk", "orderpk", "ordercode", "price" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.NUMBER });
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		flattened = fsm.getApplication().getFlattenedSolution();
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private Column column(String dataSource, String name) throws Exception {
		return ((Table) fsm.getTable(dataSource)).getColumn(name);
	}

	private Relation relation(String name, String primary, int operator, String foreign) throws Exception {
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, name, "mem:orders", "mem:lines",
				INNER_JOIN);
		relation.createNewRelationItem(fsm, column("mem:orders", primary), operator, column("mem:lines", foreign));
		return relation;
	}

	@Test
	void aRelationFromThePkIsAPkFkRelation() throws Exception {
		Relation relation = relation("pk_fk", "pk", IBaseSQLCondition.EQUALS_OPERATOR, "orderpk");
		assertTrue(relation.hasPKFKCondition(flattened));
		assertEquals(List.of("orderpk"),
				relation.getForeignColumnsForEqualConditions(flattened).stream().map(Column::getName).toList());
	}

	@Test
	void anotherColumnOrOperatorIsNoPkFkRelation() throws Exception {
		assertFalse(
				relation("by_code", "code", IBaseSQLCondition.EQUALS_OPERATOR, "ordercode").hasPKFKCondition(flattened),
				"not the pk");
		Relation greater = relation("greater", "pk", IBaseSQLCondition.GT_OPERATOR, "orderpk");
		assertFalse(greater.hasPKFKCondition(flattened), "not equals");
		assertTrue(greater.getForeignColumnsForEqualConditions(flattened).isEmpty());
	}

	@Test
	void matchingAndCastableKeyTypesAreAccepted() throws Exception {
		assertNull(relation("same", "pk", IBaseSQLCondition.EQUALS_OPERATOR, "orderpk").checkKeyTypes(flattened));
		assertNull(
				relation("text_to_int", "code", IBaseSQLCondition.EQUALS_OPERATOR, "orderpk").checkKeyTypes(flattened),
				"text and integer");
		assertNull(
				relation("int_to_text", "pk", IBaseSQLCondition.EQUALS_OPERATOR, "ordercode").checkKeyTypes(flattened));
		assertNull(
				relation("int_to_number", "pk", IBaseSQLCondition.EQUALS_OPERATOR, "price").checkKeyTypes(flattened));
		assertNull(relation("number_to_int", "amount", IBaseSQLCondition.EQUALS_OPERATOR, "orderpk")
				.checkKeyTypes(flattened));
	}

	@Test
	void aDateToANumberIsRefused() throws Exception {
		String error = relation("date_to_number", "created", IBaseSQLCondition.EQUALS_OPERATOR, "price")
				.checkKeyTypes(flattened);
		assertTrue(error != null && error.contains("created") && error.contains("price"), String.valueOf(error));
	}
}
