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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.persistence.ColumnInfo;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.plugins.PluginManager;
import com.servoy.j2db.querybuilder.impl.QBSelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Tables, filter values and view foundsets of the foundset manager
 * ({@link FoundSetManager}): the table of a db datasource comes from its server
 * and a datasource without a table name or without a solution gives nothing; a
 * filter value is converted by the converter of its column, also every value of
 * a list, but a sql value is left as a subquery; a typed converter decides the
 * type of a column; and a view foundset needs columns in its query.
 */
@SuppressWarnings("nls")
class FoundSetManagerTablesAndFiltersTest {
	/** stores a number as text with a prefix and tells it gives numbers */
	static final class NumberTextConverter implements ITypedColumnConverter {
		public Object convertToObject(Map<String, String> props, int input_type, Object input) {
			return input == null ? null : Integer.valueOf(((String) input).substring(1));
		}

		public Object convertFromObject(Map<String, String> props, int input_type, Object converted) {
			return converted == null ? null : "#" + converted;
		}

		public Map<String, String> getDefaultProperties() {
			return Map.of();
		}

		public String getName() {
			return "numbertext";
		}

		public int[] getSupportedColumnTypes() {
			return new int[] { IColumnTypes.TEXT };
		}

		public int getToObjectType(Map<String, String> props) {
			return IColumnTypes.INTEGER;
		}
	}

	private Context cx;
	private Solution solution;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Table crmOrders;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "code" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		items.addRow(new Object[] { Integer.valueOf(1), "#5" });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		crmOrders = new Table("crm", "orders", true, ITable.TABLE, null, null);
		IServer crm = mock(IServer.class);
		when(crm.getTable("orders")).thenReturn(crmOrders);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		serverProxies.put("crm", crm);
		solution.setServerProxies(serverProxies);
		ColumnInfo info = new ColumnInfo(true);
		info.setConverterName("numbertext");
		((Table) fsm.getTable("mem:items")).getColumn("code").setColumnInfo(info);
		PluginManager.ConverterManager<IColumnConverter> converters = new PluginManager.ConverterManager<>();
		converters.registerConvertor(new NumberTextConverter());
		fsm.setColumnManangers(new PluginManager.ColumnValidatorManager(), converters,
				new PluginManager.ConverterManager<>());
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void theTableOfADbDatasourceComesFromItsServer() throws Exception {
		assertSame(crmOrders, fsm.getTable("db:/crm/orders"));
		assertNull(fsm.getTable("db:/crm"), "no table name");
		assertNull(fsm.getTable((String) null));
	}

	@Test
	void withoutASolutionThereIsNoTable() throws Exception {
		when(fsm.getApplication().getSolution()).thenReturn(null);
		assertNull(fsm.getTable("mem:items"));
	}

	@Test
	void aFilterValueIsConvertedByTheConverterOfItsColumn() throws Exception {
		Table table = (Table) fsm.getTable("mem:items");
		assertEquals("#5", fsm.convertFilterValue(table, table.getColumn("code"), Integer.valueOf(5)));
		assertArrayEquals(new Object[] { "#1", "#2" }, (Object[]) fsm.convertFilterValue(table, table.getColumn("code"),
				new Object[] { Integer.valueOf(1), Integer.valueOf(2) }));
		assertArrayEquals(new Object[] { "#3" },
				(Object[]) fsm.convertFilterValue(table, table.getColumn("code"), List.of(Integer.valueOf(3))));
		assertEquals("select code from items",
				fsm.convertFilterValue(table, table.getColumn("code"), "select code from items"),
				"a sql value is a subquery");
		assertEquals(Integer.valueOf(9), fsm.convertFilterValue(table, table.getColumn("pk"), Integer.valueOf(9)),
				"no converter");
	}

	@Test
	void aTypedConverterDecidesTheTypeOfAColumn() throws Exception {
		Table table = (Table) fsm.getTable("mem:items");
		assertEquals(IColumnTypes.INTEGER, fsm.getConvertedTypeForColumn(table.getColumn("code"), true));
		assertEquals(IColumnTypes.INTEGER, fsm.getConvertedTypeForColumn(table.getColumn("pk"), true));
		assertEquals(IColumnTypes.TEXT, table.getColumn("code").getDataProviderType(), "the column itself is text");
	}

	@Test
	void aViewFoundSetNeedsColumnsInItsQuery() throws Exception {
		QBSelect empty = (QBSelect) fsm.getQueryFactory().createSelect("mem:items");
		RuntimeException refused = assertThrows(RuntimeException.class,
				() -> fsm.getViewFoundSet("noColumns", empty, false));
		assertTrue(refused.getMessage().startsWith("Can't create a ViewFoundset with name: noColumns"),
				refused.getMessage());
	}
}
