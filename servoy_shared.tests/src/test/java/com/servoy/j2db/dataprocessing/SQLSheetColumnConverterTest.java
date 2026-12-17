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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.persistence.ColumnInfo;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.plugins.PluginManager;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The column converters of a {@link SQLSheet}: a value read from a column with
 * a converter is converted to the object a script sees and back when it is set,
 * with the properties of the column info; a converter that is not installed or
 * fails gives a clear error.
 */
@SuppressWarnings("nls")
class SQLSheetColumnConverterTest {
	/**
	 * stores text in upper case with the configured prefix and shows it in lower
	 * case
	 */
	static class CaseConverter implements IColumnConverter {
		public Object convertToObject(Map<String, String> props, int input_type, Object input) {
			return input == null ? null : ((String) input).substring(props.get("prefix").length()).toLowerCase();
		}

		public Object convertFromObject(Map<String, String> props, int input_type, Object converted) {
			if ("fail".equals(converted))
				throw new IllegalStateException("cannot store");
			return converted == null ? null : props.get("prefix") + ((String) converted).toUpperCase();
		}

		public Map<String, String> getDefaultProperties() {
			return Map.of("prefix", "");
		}

		public String getName() {
			return "case";
		}

		public int[] getSupportedColumnTypes() {
			return new int[] { IColumnTypes.TEXT };
		}
	}

	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private BufferedDataSet items;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		items.addRow(new Object[] { Integer.valueOf(1), "X:BOLT" });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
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

	private void useConverter(String converterName, boolean installed) throws Exception {
		ColumnInfo info = new ColumnInfo(true);
		info.setConverterName(converterName);
		info.setConverterProperties("{\"prefix\":\"X:\"}");
		((Table) fsm.getTable("mem:items")).getColumn("name").setColumnInfo(info);
		PluginManager.ConverterManager<IColumnConverter> converters = new PluginManager.ConverterManager<>();
		if (installed)
			converters.registerConvertor(new CaseConverter());
		fsm.setColumnManangers(new PluginManager.ColumnValidatorManager(), converters,
				new PluginManager.ConverterManager<>());
	}

	private IRecordInternal item() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		return foundSet.getRecord(0);
	}

	@Test
	void aValueIsConvertedWhenReadAndWhenSet() throws Exception {
		useConverter("case", true);
		IRecordInternal record = item();
		assertEquals("bolt", record.getValue("name"), "converted with the properties of the column");
		assertEquals("X:BOLT", record.getRawData().getRawValue("name"));

		assertTrue(record.startEditing());
		record.setValue("name", "nut");
		assertEquals("X:NUT", record.getRawData().getRawValue("name"), "stored converted");
		assertEquals("nut", record.getValue("name"));
	}

	@Test
	void aConverterThatFailsGivesAnErrorForTheDataprovider() throws Exception {
		useConverter("case", true);
		IRecordInternal record = item();
		assertTrue(record.startEditing());
		assertThrows(IllegalArgumentException.class, () -> record.setValue("name", "fail"));
	}

	@Test
	void aMissingConverterCannotReadOrStoreAValue() throws Exception {
		useConverter("missing", false);
		IRecordInternal record = item();
		assertThrows(IllegalArgumentException.class, () -> record.getValue("name"), "the converter is not installed");
		assertTrue(record.startEditing());
		assertThrows(IllegalStateException.class, () -> record.setValue("name", "nut"));
	}
}
