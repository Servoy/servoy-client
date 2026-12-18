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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.NativeObject;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Copying matching fields into a record from a script object or a java object
 * ({@link JSDatabaseManager#copyMatchingFields}): a value of a js object or of
 * a getter of a java object goes to the column of the same name, converted to
 * the column type, and the pk of a record that has one is not overwritten; a
 * datasource gives its server and table name.
 */
@SuppressWarnings("nls")
class JSDatabaseManagerCopyFieldsTest {
	/** a java object with getters named after the columns */
	public static final class Order {
		public String getCustomer() {
			return "initech";
		}

		public String getAmount() {
			return "42";
		}

		public Integer getPk() {
			return Integer.valueOf(77);
		}
	}

	private Context cx;
	private Scriptable scope;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private JSDatabaseManager databaseManager;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		scope = cx.initStandardObjects();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, scope);
		fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "customer", "amount" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.INTEGER });
		orders.addRow(new Object[] { Integer.valueOf(1), "acme", Integer.valueOf(10) });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		databaseManager = new JSDatabaseManager((IApplication) fsm.getApplication());
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private FoundSet orders() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:orders"));
		foundSet.loadAllRecords();
		return foundSet;
	}

	@Test
	void theValuesOfAScriptObjectAreCopiedToTheColumnsOfTheSameName() throws Exception {
		IRecordInternal record = orders().getRecord(0);
		NativeObject source = (NativeObject) cx.newObject(scope);
		ScriptableObject.putProperty(source, "customer", "globex");
		ScriptableObject.putProperty(source, "amount", "25");
		ScriptableObject.putProperty(source, "other", "ignored");
		assertTrue(databaseManager.copyMatchingFields(source, record, true, null));
		assertEquals("globex", record.getValue("customer"));
		assertEquals(25, ((Number) record.getValue("amount")).intValue(), "converted to the integer column");
		assertEquals(1, ((Number) record.getValue("pk")).intValue(), "the pk of an existing record is kept");
	}

	@Test
	void theGettersOfAJavaObjectAreCopiedToTheColumnsOfTheSameName() throws Exception {
		IRecordInternal record = orders().getRecord(0);
		assertTrue(databaseManager.copyMatchingFields(new Order(), record, true, null));
		assertEquals("initech", record.getValue("customer"));
		assertEquals(42, ((Number) record.getValue("amount")).intValue());
		assertEquals(1, ((Number) record.getValue("pk")).intValue());
	}

	@Test
	void withoutOverwriteOnlyEmptyColumnsAreFilled() throws Exception {
		FoundSet foundSet = orders();
		IRecordInternal record = foundSet.getRecord(foundSet.newRecord(0, true));
		record.setValue("customer", "kept");
		assertTrue(databaseManager.copyMatchingFields(new Order(), record, false, null));
		assertEquals("kept", record.getValue("customer"));
		assertEquals(42, ((Number) record.getValue("amount")).intValue(), "the empty column is filled");
		assertEquals(77, ((Number) record.getValue("pk")).intValue(), "an empty pk is filled too");
	}

	@Test
	void aDataSourceGivesItsServerAndTableName() throws Exception {
		assertEquals("crm", databaseManager.getDataSourceServerName("db:/crm/orders"));
		assertEquals("orders", databaseManager.getDataSourceTableName("db:/crm/orders"));
		assertNull(databaseManager.getDataSourceServerName("not a datasource"));
		assertNull(databaseManager.js_getNextSequence("not a datasource", "pk"));
	}
}
