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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.base.query.IQueryConstants;
import com.servoy.j2db.persistence.ColumnInfo;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The values a new or duplicated record gets from its sql sheet
 * ({@link SQLSheet}): a new record of a related foundset gets the foreign key
 * of its parent, a custom auto enter value is filled in, a duplicated record
 * copies the values but gets a new auto enter value, a lookup value is copied
 * from the related record, and the default sort is on the pk columns.
 */
@SuppressWarnings("nls")
class SQLSheetNewRowDataTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "customer" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		orders.addRow(new Object[] { Integer.valueOf(1), "acme" });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		BufferedDataSet lines = new BufferedDataSet(new String[] { "linepk", "orderpk", "status", "customer" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.TEXT });
		lines.addRow(new Object[] { Integer.valueOf(10), Integer.valueOf(1), "done", "acme" });
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Table lineTable = (Table) fsm.getTable("mem:lines");
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "mem:orders",
				"mem:lines", IQueryConstants.INNER_JOIN);
		relation.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:orders")).getColumn("pk"),
				IBaseSQLCondition.EQUALS_OPERATOR, lineTable.getColumn("orderpk"));
		relation.setAllowCreationRelatedRecords(true);
		Relation toOrder = solution.createNewRelation(DummyValidator.INSTANCE, "lines_to_orders", "mem:lines",
				"mem:orders", IQueryConstants.INNER_JOIN);
		toOrder.createNewRelationItem(fsm, lineTable.getColumn("orderpk"), IBaseSQLCondition.EQUALS_OPERATOR,
				((Table) fsm.getTable("mem:orders")).getColumn("pk"));

		ColumnInfo status = new ColumnInfo(true);
		status.setAutoEnterType(ColumnInfo.CUSTOM_VALUE_AUTO_ENTER);
		status.setDefaultValue("open");
		lineTable.getColumn("status").setColumnInfo(status);
		ColumnInfo customer = new ColumnInfo(true);
		customer.setAutoEnterType(ColumnInfo.LOOKUP_VALUE_AUTO_ENTER);
		customer.setLookupValue("lines_to_orders.customer");
		lineTable.getColumn("customer").setColumnInfo(customer);
		fsm.flushSQLSheet("mem:lines");
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private FoundSet foundSet(String dataSource) throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet(dataSource));
		foundSet.loadAllRecords();
		return foundSet;
	}

	@Test
	void aNewRelatedRecordGetsTheForeignKeyOfItsParentAndTheAutoEnterValues() throws Exception {
		IFoundSetInternal lines = foundSet("mem:orders").getRecord(0).getRelatedFoundSet("orders_to_lines");
		IRecordInternal line = lines.getRecord(lines.newRecord(0, true));
		assertEquals(1, ((Number) line.getValue("orderpk")).intValue(), "the foreign key of the parent order");
		assertEquals("open", line.getValue("status"), "the custom auto enter value");
		assertEquals("acme", line.getValue("customer"), "the lookup value through the relation");
	}

	@Test
	void aDuplicatedRecordCopiesTheValuesButGetsANewPk() throws Exception {
		FoundSet lines = foundSet("mem:lines");
		IRecordInternal original = lines.getRecord(0);
		IRecordInternal copy = lines.getRecord(lines.duplicateRecord(0, 1));
		assertEquals("done", copy.getValue("status"), "a value of the original, not the auto enter value");
		assertEquals(1, ((Number) copy.getValue("orderpk")).intValue());
		assertNotEquals(original, copy);
	}

	@Test
	void aNewRecordOfAFoundSetThatIsNotRelatedHasOnlyTheAutoEnterValues() throws Exception {
		FoundSet lines = foundSet("mem:lines");
		IRecordInternal line = lines.getRecord(lines.newRecord(0, true));
		assertNull(line.getValue("orderpk"));
		assertEquals("open", line.getValue("status"));
		assertNull(line.getValue("customer"), "no order to look up the customer");
	}

	@Test
	void theDefaultSortIsOnThePkColumns() throws Exception {
		SQLSheet sheet = foundSet("mem:lines").getSQLSheet();
		List<SortColumn> sort = sheet.getDefaultPKSort();
		assertEquals(1, sort.size());
		assertEquals("linepk", sort.get(0).getDataProviderID());
		assertTrue(sort == sheet.getDefaultPKSort(), "made once");
	}
}
