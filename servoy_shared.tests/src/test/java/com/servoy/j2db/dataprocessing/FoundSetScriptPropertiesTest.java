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
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.NativeJavaArray;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * What a script reads from a {@link FoundSet} by name: the multi select flag,
 * all data providers, a column of the selected record, the records and the
 * selection for the debugger, a cached function, and nothing for an unknown
 * name.
 */
@SuppressWarnings("nls")
class FoundSetScriptPropertiesTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet ds = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		ds.addRow(new Object[] { Integer.valueOf(1), "a" });
		ds.addRow(new Object[] { Integer.valueOf(2), "b" });
		ds.addRow(new Object[] { Integer.valueOf(3), "c" });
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

	private FoundSet items() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		return foundSet;
	}

	@Test
	void theMultiSelectFlagAndAllDataProviders() throws Exception {
		FoundSet foundSet = items();
		assertEquals(Boolean.FALSE, foundSet.get("multiSelect", foundSet));
		foundSet.setMultiSelect(true);
		assertEquals(Boolean.TRUE, foundSet.get("multiSelect", foundSet));
		Object[] names = (Object[]) assertInstanceOf(NativeJavaArray.class, foundSet.get("alldataproviders", foundSet))
				.unwrap();
		assertEquals(Arrays.asList(foundSet.alldataproviders()), Arrays.asList(names));
	}

	@Test
	void aColumnIsTheValueOfTheSelectedRecord() throws Exception {
		FoundSet foundSet = items();
		foundSet.setSelectedIndex(1);
		assertEquals("b", ((org.mozilla.javascript.Wrapper) foundSet.get("name", foundSet)).unwrap());
		assertSame(Scriptable.NOT_FOUND, foundSet.get("unknown", foundSet));
	}

	@Test
	void theRecordsAndTheSelectionForTheDebugger() throws Exception {
		FoundSet foundSet = items();
		Scriptable records = (Scriptable) foundSet.get("_records_", foundSet);
		assertEquals(3, ((Number) records.get("length", records)).intValue());
		assertSame(foundSet.getRecord(0), records.get(0, records));

		foundSet.setSelectedIndex(1);
		assertEquals(Integer.valueOf(2), foundSet.get("_selection_", foundSet), "one based");
		foundSet.setMultiSelect(true);
		foundSet.setSelectedIndexes(new int[] { 0, 2 });
		assertEquals("[1, 3]", foundSet.get("_selection_", foundSet));
		FoundSet empty = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		assertEquals(Integer.valueOf(0), empty.get("_selection_", empty), "nothing selected");
	}

	@Test
	void aFunctionIsTheSameEachTime() throws Exception {
		FoundSet foundSet = items();
		Object function = foundSet.get("getSize", foundSet);
		assertSame(function, foundSet.get("getSize", foundSet), "cached");
	}
}
