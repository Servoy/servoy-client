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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * A foundset loads its pks in chunks (servoy.foundset.config.pkChunkSize): the
 * next chunk is read when a record near the end is asked for, it continues
 * after the last pk of the previous chunk, rows added in front of it since the
 * first chunk are skipped, and when the last pk is gone the whole pk set is
 * read again without duplicates.
 */
@SuppressWarnings("nls")
class FoundSetPkChunksTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private BufferedDataSet items;
	private FoundSet foundSet;
	private final List<FoundSetEvent> events = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		Properties settings = new Properties();
		settings.setProperty("servoy.foundset.config.pkChunkSize", "2");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects(), settings);
		FoundSetManager fsm = fixture.getFoundSetManager();
		items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		for (int pk = 1; pk <= 7; pk++) {
			items.addRow(new Object[] { Integer.valueOf(pk), "item" + pk });
		}
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		foundSet.addFoundSetEventListener(events::add);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private List<Object> loadedPks() {
		List<Object> pks = new ArrayList<>();
		IDataSet set = foundSet.getPksAndRecords().getPks();
		for (int i = 0; i < set.getRowCount(); i++) {
			pks.add(set.getRow(i)[0]);
		}
		return pks;
	}

	@Test
	void onlyTheFirstChunkIsLoaded() {
		assertEquals(List.of(1, 2), loadedPks());
		assertTrue(foundSet.hadMoreRows());
	}

	@Test
	void aRecordAtTheEndLoadsTheNextChunk() {
		assertEquals("item2", foundSet.getRecord(1).getValue("name"));
		assertTrue(loadedPks().size() > 2, "more pks are read");
		assertEquals(loadedPks().subList(0, 4), List.of(1, 2, 3, 4), "it continues after the last pk");
		assertTrue(events.stream().anyMatch(e -> e.getChangeType() == FoundSetEvent.CHANGE_INSERT),
				"the foundset tells it grew");
	}

	@Test
	void allChunksLoadUntilThereAreNoMoreRows() {
		for (int i = 0; foundSet.hadMoreRows() && i < 10; i++) {
			foundSet.getRecord(foundSet.getSize() - 1);
		}
		assertFalse(foundSet.hadMoreRows());
		assertEquals(List.of(1, 2, 3, 4, 5, 6, 7), loadedPks());
	}

	@Test
	void rowsAddedInFrontSinceTheFirstChunkAreSkipped() {
		items.addRow(0, new Object[] { Integer.valueOf(0), "new first" });
		foundSet.getRecord(1);
		List<Object> pks = loadedPks();
		assertEquals(List.of(1, 2, 3), pks.subList(0, 3), "the next chunk starts after pk 2, the new row 0 is ignored");
		assertFalse(pks.contains(Integer.valueOf(0)));
	}

	@Test
	void whenTheLastPkIsGoneAllPksAreReadAgainWithoutDuplicates() {
		items.removeRow(1); // pk 2, the last pk of the first chunk
		for (int i = 0; foundSet.hadMoreRows() && i < 10; i++) {
			foundSet.getRecord(foundSet.getSize() - 1);
		}
		List<Object> pks = loadedPks();
		assertEquals(pks.size(), pks.stream().distinct().count(), "no pk twice: " + pks);
		assertTrue(pks.containsAll(List.of(1, 3, 4, 5, 6, 7)), pks.toString());
	}
}
