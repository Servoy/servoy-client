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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.dataprocessing.RowManager.CalculationDependency;
import com.servoy.j2db.dataprocessing.RowManager.RelationDependency;
import com.servoy.j2db.dataprocessing.RowManager.RowFireNotifyChange;
import com.servoy.j2db.dataprocessing.RowManager.RowReference;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.query.ISQLSelect;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Blob values and the value classes of the row manager ({@link RowManager}): a
 * blob that is not loaded with its row is read with a query on the pk of the
 * row and kept, and the dependencies, row references and notifications of the
 * row manager are equal by their values and name those values.
 */
@SuppressWarnings("nls")
class RowManagerBlobsAndValuesTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "image" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.MEDIA });
		items.addRow(new Object[] { Integer.valueOf(1), new ValueFactory.BlobMarkerValue() });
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

	@Test
	void aBlobThatIsNotLoadedIsReadOnThePkOfItsRowAndKept() throws Exception {
		List<ISQLSelect> asked = new ArrayList<>();
		IDataServer dataServer = fsm.getApplication().getDataServer();
		when(dataServer.getBlob(anyString(), anyString(), any(ISQLSelect.class), any(), isNull()))
				.thenAnswer(invocation -> {
					asked.add(invocation.getArgument(2));
					return new Blob(new byte[] { 7, 8 });
				});
		FoundSet foundSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:items"));
		foundSet.loadAllRecords();
		IRecordInternal record = foundSet.getRecord(0);
		assertArrayEquals(new byte[] { 7, 8 }, (byte[]) record.getValue("image"));
		assertEquals(1, asked.size());
		QuerySelect blobSelect = assertInstanceOf(QuerySelect.class, asked.get(0));
		assertEquals(1, blobSelect.getColumns().size(), "only the blob column");
		assertTrue(blobSelect.toString().contains("blobselect"), blobSelect.toString());
		record.getValue("image");
		assertEquals(1, asked.size(), "a small blob is kept in the row");
	}

	@Test
	void theDependenciesAndNotificationsAreEqualByTheirValues() {
		RelationDependency relation = new RelationDependency("orders_to_lines", "hash");
		assertEquals(relation, new RelationDependency("orders_to_lines", "hash"));
		assertEquals(relation.hashCode(), new RelationDependency("orders_to_lines", "hash").hashCode());
		assertNotEquals(relation, new RelationDependency("orders_to_lines", "other"));
		assertNotEquals(relation, new RelationDependency(null, "hash"));
		assertNotEquals(relation, "orders_to_lines");
		assertEquals(new RelationDependency(null, null), new RelationDependency(null, null));

		RowFireNotifyChange fire = new RowFireNotifyChange(null, null, "total", Integer.valueOf(3));
		assertEquals(fire, new RowFireNotifyChange(null, null, "total", Integer.valueOf(3)));
		assertEquals(fire.hashCode(), new RowFireNotifyChange(null, null, "total", Integer.valueOf(3)).hashCode());
		assertNotEquals(fire, new RowFireNotifyChange(null, null, "total", Integer.valueOf(4)));
		assertNotEquals(fire, new RowFireNotifyChange(null, null, "other", Integer.valueOf(3)));
		assertNotEquals(fire, new RowFireNotifyChange(null, null, null, Integer.valueOf(3)));
		assertNotEquals(fire, null);
	}

	@Test
	void theDependenciesAndReferencesNameTheirValues() {
		assertEquals("CalculationDependency [calc=total, dataSource=mem:items, pkHashKey=1.]",
				new CalculationDependency("mem:items", "1.", "total").toString());
		assertEquals("RowReference [dataSource=mem:items, dataproviderId=qty, pkHashKey=1.]",
				new RowReference("mem:items", "qty", "1.").toString());
	}
}
