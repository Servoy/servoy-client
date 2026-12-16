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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Deleting a record with related records: a relation that does not allow the
 * delete of a parent with related records refuses it, a relation that deletes
 * the related records deletes them along, and with
 * servoy.foundset.deleteWithAutosaveOff the delete statements are sent at once.
 */
@SuppressWarnings("nls")
class FoundSetDeleteWithRelationsTest {
	private static final String RELATION = "orders_to_lines";

	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Relation relation;
	private final List<ISQLStatement> sent = new ArrayList<>();

	private void start(Properties settings) throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects(), settings);
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "customer" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		orders.addRow(new Object[] { Integer.valueOf(1), "acme" });
		orders.addRow(new Object[] { Integer.valueOf(2), "globex" });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		BufferedDataSet lines = new BufferedDataSet(new String[] { "linepk", "orderpk", "product" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.TEXT });
		lines.addRow(new Object[] { Integer.valueOf(10), Integer.valueOf(1), "bolt" });
		lines.addRow(new Object[] { Integer.valueOf(11), Integer.valueOf(1), "nut" });
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		relation = solution.createNewRelation(DummyValidator.INSTANCE, RELATION, "mem:orders", "mem:lines", INNER_JOIN);
		relation.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:orders")).getColumn("pk"),
				IBaseSQLCondition.EQUALS_OPERATOR, ((Table) fsm.getTable("mem:lines")).getColumn("orderpk"));
		fixture.answerUpdatesWith(statements -> {
			sent.addAll(List.of(statements));
			return statements;
		});
	}

	@AfterEach
	void tearDown() {
		if (fixture != null)
			fixture.close();
		Context.exit();
	}

	private FoundSet orders() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:orders"));
		foundSet.loadAllRecords();
		return foundSet;
	}

	private String linesTable() throws Exception {
		return fsm.getTable("mem:lines").getName();
	}

	@Test
	void aParentWithRelatedRecordsIsNotDeletedWhenTheRelationDoesNotAllowIt() throws Exception {
		start(new Properties());
		relation.setAllowParentDeleteWhenHavingRelatedRecords(false);
		FoundSet orders = orders();
		IRecordInternal first = orders.getRecord(0);
		assertEquals(2, first.getRelatedFoundSet(RELATION).getSize(), "the related foundset is loaded");

		ServoyException e = assertThrows(ServoyException.class, () -> orders.deleteRecord(0));
		assertEquals(ServoyException.NO_PARENT_DELETE_WITH_RELATED_RECORDS, e.getErrorCode());
		assertEquals(2, orders.getSize());
		assertTrue(sent.isEmpty());
	}

	@Test
	void aParentWithoutRelatedRecordsIsDeletedAlsoWhenTheRelationDoesNotAllowItWithRelatedRecords() throws Exception {
		start(new Properties());
		relation.setAllowParentDeleteWhenHavingRelatedRecords(false);
		FoundSet orders = orders();
		IRecordInternal second = orders.getRecord(1);
		assertEquals(0, second.getRelatedFoundSet(RELATION).getSize());
		orders.deleteRecord(1);
		assertEquals(1, orders.getSize());
		assertEquals(1, sent.size());
		assertEquals(ISQLActionTypes.DELETE_ACTION, sent.get(0).getAction());
	}

	@Test
	void theRelatedRecordsAreDeletedAlongWhenTheRelationSaysSo() throws Exception {
		start(new Properties());
		relation.setDeleteRelatedRecords(true);
		FoundSet orders = orders();
		IFoundSetInternal lines = orders.getRecord(0).getRelatedFoundSet(RELATION);
		assertEquals(2, lines.getSize());

		String linesTable = linesTable();
		orders.deleteRecord(0);
		assertEquals(1, orders.getSize());
		assertEquals(0, lines.getSize(), "the related records are gone");
		assertTrue(
				sent.stream().anyMatch(
						s -> s.getAction() == ISQLActionTypes.DELETE_ACTION && s.getTableName().equals(linesTable)),
				"a delete of the lines is sent");
	}

	@Test
	void withDeleteWithAutosaveOffARecordIsDeletedAtOnce() throws Exception {
		Properties settings = new Properties();
		settings.setProperty("servoy.foundset.deleteWithAutosaveOff", "true");
		start(settings);
		FoundSet orders = orders();
		fsm.getEditRecordList().setAutoSave(false);
		orders.deleteRecord(1);
		assertEquals(1, orders.getSize());
		assertEquals(1, sent.size(), "the delete is sent although auto save is off");
		assertEquals(ISQLActionTypes.DELETE_ACTION, sent.get(0).getAction());
	}

	@Test
	void withDeleteWithAutosaveOffAllRecordsAreDeletedWithOneStatement() throws Exception {
		Properties settings = new Properties();
		settings.setProperty("servoy.foundset.deleteWithAutosaveOff", "true");
		start(settings);
		FoundSet orders = orders();
		orders.getRecord(1);
		orders.deleteAllRecords();
		assertEquals(0, orders.getSize());
		assertEquals(1, sent.size());
		assertEquals(2, sent.get(0).getPKs().getRowCount(), "all loaded pks in one statement");
	}
}
