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

import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.TableNode;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The next chunk method of an in memory datasource
 * ({@link FoundSet#getRecord(int)}): when the last loaded record is reached the
 * method is asked for more rows, which are added to the foundset; once it gives
 * no rows it is not asked again.
 */
@SuppressWarnings("nls")
class FoundSetNextChunkTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;
	private TableNode node;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "calls", IColumnTypes.INTEGER)
				.setDefaultValue("0");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		items.addRow(new Object[] { Integer.valueOf(1), "first" });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		node = solution.getOrCreateTableNode("mem:items");
		ScriptMethod method = node.createNewFoundsetMethod(DummyValidator.INSTANCE, "nextChunk", null);
		method.setDeclaration("function nextChunk(name, count) { scopes.globals.calls++; "
				+ "var ds = databaseManager.createEmptyDataSet(0, ['pk', 'name']); "
				+ "if (scopes.globals.calls == 1) { ds.addRow([2, 'second']); ds.addRow([3, 'third']); } return ds; }");
		node.setOnFoundsetNextChunkMethodID(method.getUUID().toString());
		fixture.useRealScriptEngine();
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private int calls() {
		Scriptable globals = fsm.getApplication().getScriptEngine().getScopesScope().getGlobalScope("globals");
		return ((Number) Context.jsToJava(globals.get("calls", globals), Number.class)).intValue();
	}

	@Test
	void theMethodGivesMoreRowsUntilItGivesNone() throws Exception {
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		assertEquals(3, foundSet.getSize(),
				"loading reaches the last loaded record, so the two rows of the method were added");
		assertEquals(1, calls(), "enough rows for the record asked: not asked again");
		assertEquals("third", foundSet.getRecord(2).getValue("name"));
		assertEquals(2, calls(), "the last record was reached: asked again, and it gave no rows");
		foundSet.getRecord(2);
		assertEquals(2, calls(), "once it gave no rows it is not asked again");
		assertEquals(3, foundSet.getSize());
	}

	@Test
	void aChunkWithoutThePkColumnIsRefusedAndAskedAgainNextTime() throws Exception {
		ScriptMethod noPk = node.createNewFoundsetMethod(DummyValidator.INSTANCE, "noPk", null);
		noPk.setDeclaration("function noPk(name, count) { scopes.globals.calls++; "
				+ "var ds = databaseManager.createEmptyDataSet(0, ['name']); ds.addRow(['nameless']); return ds; }");
		node.setOnFoundsetNextChunkMethodID(noPk.getUUID().toString());
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		IllegalArgumentException refused = org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
				foundSet::loadAllRecords);
		assertEquals("onFoundsetNextChunkMethod: Not all pk columns are in the dataset, missing dataproviders: [pk]",
				refused.getMessage());
		org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> foundSet.getRecord(0));
		assertEquals(2, calls(), "after an error the method is asked again");
	}
}
