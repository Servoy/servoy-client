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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.NativeObject;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.querybuilder.impl.QBSelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * More of {@link JSDatabaseManager}: copying matching fields from a script
 * object or a java bean into a record, the deprecated copyMatchingColumns with
 * an overwrite flag or a list of names to skip, the next sequence of a
 * datasource that has no server, and a datasource made by a query builder
 * query.
 */
@SuppressWarnings("nls")
class JSDatabaseManagerCopyAndQueriesTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private JSDatabaseManager databaseManager;
	private IRecordInternal destination;

	/** a bean with getters for some of the columns */
	public static class Order {
		public String getCustomer() {
			return "bean customer";
		}

		public Integer getAmount() {
			return Integer.valueOf(99);
		}
	}

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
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
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:orders"));
		foundSet.loadAllRecords();
		destination = foundSet.getRecord(0);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void theValuesOfAScriptObjectAreCopiedConverted() throws Exception {
		NativeObject source = new NativeObject();
		source.put("customer", source, "script customer");
		source.put("amount", source, "42");
		source.put("pk", source, Integer.valueOf(7));
		assertTrue(databaseManager.copyMatchingFields(source, destination, true, null));
		assertEquals("script customer", destination.getValue("customer"));
		assertEquals(Integer.valueOf(42), destination.getValue("amount"), "converted to the column type");
		assertEquals(Integer.valueOf(1), destination.getValue("pk"), "a pk is not overwritten");
		assertFalse(destination.isEditing(), "the record was not in edit, so the edit is stopped again");
	}

	@Test
	void theGettersOfABeanAreCopied() throws Exception {
		assertTrue(databaseManager.copyMatchingFields(new Order(), destination, true, null));
		assertEquals("bean customer", destination.getValue("customer"));
		assertEquals(Integer.valueOf(99), destination.getValue("amount"));
	}

	@Test
	void withoutOverwriteOnlyEmptyColumnsAreFilled() throws Exception {
		assertTrue(databaseManager.copyMatchingFields(new Order(), destination, false, null));
		assertEquals("acme", destination.getValue("customer"), "it has a value");
	}

	@Test
	void theDeprecatedCopyMatchingColumnsTakesAFlagOrNamesToSkip() throws Exception {
		assertTrue(databaseManager
				.js_copyMatchingColumns(new Object[] { new Order(), destination, new Object[] { "customer" } }));
		assertEquals("acme", destination.getValue("customer"), "a skipped name");
		assertEquals(Integer.valueOf(99), destination.getValue("amount"), "names given: the others are overwritten");

		assertTrue(databaseManager.js_copyMatchingColumns(new Object[] { new Order(), destination, Boolean.TRUE }));
		assertEquals("bean customer", destination.getValue("customer"));
	}

	@Test
	void anInMemoryDatasourceHasNoSequence() throws Exception {
		assertNull(databaseManager.js_getNextSequence("mem:orders", "pk"));
		assertNull(databaseManager.js_getNextSequence("nodatasource", "pk"));
	}

	@Test
	void aQueryOnAnUnknownServerIsRefused() throws Exception {
		QBSelect query = (QBSelect) fsm.getQueryFactory().createSelect("mem:orders");
		query.result().addPk();
		assertNull(databaseManager.js_createDataSourceByQuery(null, query, null), "no name, no datasource");
		QBSelect noServer = (QBSelect) fsm.getQueryFactory().createSelect("noserver");
		assertThrows(RuntimeException.class, () -> databaseManager.js_createDataSourceByQuery("x", noServer, null));
	}
}
