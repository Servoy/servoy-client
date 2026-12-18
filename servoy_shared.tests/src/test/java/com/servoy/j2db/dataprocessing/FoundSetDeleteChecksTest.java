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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.base.query.IQueryConstants;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.persistence.TableNode;
import com.servoy.j2db.query.ISQLSelect;
import com.servoy.j2db.query.QueryColumnValue;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.util.SafeArrayList;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.Utils;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The checks before a record is deleted ({@link FoundSet#deleteRecord(int)}):
 * without delete access the delete is refused, a related foundset that is not
 * loaded is checked with a query for one related row, and with
 * servoy.foundset.deleteWithAutosaveOff the onDelete trigger is asked first and
 * a false answer or an error refuses the delete.
 */
@SuppressWarnings("nls")
class FoundSetDeleteChecksTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;
	private Relation relation;
	private final List<ISQLStatement> sent = new ArrayList<>();

	private void start(Properties settings) throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects(), settings);
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "customer" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		orders.addRow(new Object[] { Integer.valueOf(1), "acme" });
		orders.addRow(new Object[] { Integer.valueOf(2), "globex" });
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
		relation = solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "mem:orders", "mem:lines",
				IQueryConstants.INNER_JOIN);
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

	private static IDataSet oneRowQueried(boolean found) {
		return BufferedDataSetInternal.createBufferedDataSet(null, null, new SafeArrayList<Object[]>(0), found);
	}

	@Test
	void withoutDeleteAccessTheDeleteIsRefused() throws Exception {
		start(new Properties());
		ITable table = fsm.getTable("mem:orders");
		Map<String, Integer> tableAccess = new HashMap<>();
		tableAccess.put(Utils.getDotQualitfied(table.getServerName(), table.getName(), "pk"),
				Integer.valueOf(IRepository.READ));
		fsm.getApplication().getFlattenedSolution().overrideSecurityAccess(tableAccess, new HashMap<>());
		fsm.getEditRecordList().clearSecuritySettings();
		FoundSet orders = orders();
		ServoyException refused = assertThrows(ServoyException.class, () -> orders.deleteRecord(1));
		assertEquals(ServoyException.NO_DELETE_ACCESS, refused.getErrorCode());
		assertEquals(2, orders.getSize());
		assertTrue(sent.isEmpty());
	}

	@Test
	void aRelatedFoundSetThatIsNotLoadedIsCheckedWithAQueryForOneRow() throws Exception {
		start(new Properties());
		relation.setAllowParentDeleteWhenHavingRelatedRecords(false);
		List<ISQLSelect> asked = new ArrayList<>();
		fixture.answerQueryWith(select -> {
			if (select instanceof QuerySelect query && query.getColumns().size() == 1
					&& query.getColumns().get(0) instanceof QueryColumnValue
					&& "mem:lines".equals(query.getTable().getDataSource())) {
				asked.add(select);
				return oneRowQueried(asked.size() == 1);
			}
			return null;
		});
		FoundSet orders = orders();
		ServoyException refused = assertThrows(ServoyException.class, () -> orders.deleteRecord(0));
		assertEquals(ServoyException.NO_PARENT_DELETE_WITH_RELATED_RECORDS, refused.getErrorCode());
		assertEquals(1, asked.size(), "one query instead of loading the related foundset");
		assertEquals(false, orders.getRecord(0).isRelatedFoundSetLoaded("orders_to_lines", null));

		orders.deleteRecord(1);
		assertEquals(2, asked.size());
		assertEquals(1, orders.getSize(), "the query found no related row");
	}

	private TableNode onDelete(String body) throws Exception {
		TableNode node = solution.getOrCreateTableNode("mem:orders");
		ScriptMethod method = node.createNewFoundsetMethod(DummyValidator.INSTANCE, "beforeDelete", null);
		method.setDeclaration("function beforeDelete(record) { " + body + " }");
		node.setOnDeleteMethodID(method.getUUID().toString());
		fixture.useRealScriptEngine();
		return node;
	}

	private static Properties deleteWithAutosaveOff() {
		Properties settings = new Properties();
		settings.setProperty("servoy.foundset.deleteWithAutosaveOff", "true");
		return settings;
	}

	@Test
	void withDeleteWithAutosaveOffAFalseOnDeleteRefusesTheDelete() throws Exception {
		start(deleteWithAutosaveOff());
		onDelete("return record.customer != 'acme';");
		FoundSet orders = orders();
		ServoyException refused = assertThrows(ServoyException.class, () -> orders.deleteRecord(0));
		assertEquals(ServoyException.DELETE_NOT_GRANTED, refused.getErrorCode());
		assertTrue(sent.isEmpty());
		orders.deleteRecord(1);
		assertEquals(1, orders.getSize(), "globex may be deleted");
		assertEquals(1, sent.size());
	}

	@Test
	void withDeleteWithAutosaveOffAnErrorOfOnDeleteRefusesTheDeleteAndFailsTheRecord() throws Exception {
		start(deleteWithAutosaveOff());
		onDelete("throw 'no';");
		FoundSet orders = orders();
		IRecordInternal acme = orders.getRecord(0);
		ServoyException refused = assertThrows(ServoyException.class, () -> orders.deleteRecord(0));
		assertEquals(ServoyException.DELETE_NOT_GRANTED, refused.getErrorCode());
		assertNotNull(acme.getRawData().getLastException());
		assertEquals(1, fsm.getEditRecordList().getFailedRecords().length);
		assertEquals(2, orders.getSize());
	}
}
