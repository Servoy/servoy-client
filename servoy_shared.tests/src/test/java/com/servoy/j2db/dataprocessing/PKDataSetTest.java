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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Comparator;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.persistence.IColumnTypes;

/**
 * The {@link PKDataSet} of a foundset: it passes everything to the dataset of
 * the pks, keeps a sorted cache of them to find a pk fast that follows the
 * changes, and compares pks of numbers, texts and mixed values.
 */
@SuppressWarnings("nls")
class PKDataSetTest {
	private static PKDataSet pks(Object... values) {
		BufferedDataSet set = new BufferedDataSet(new String[] { "pk" }, new int[] { IColumnTypes.INTEGER });
		for (Object value : values) {
			set.addRow(new Object[] { value });
		}
		return new PKDataSet(set);
	}

	@Test
	void thePksAreThoseOfTheDataset() {
		PKDataSet pks = pks(Integer.valueOf(1), Integer.valueOf(2));
		assertEquals(2, pks.getRowCount());
		assertEquals(1, pks.getColumnCount());
		assertArrayEquals(new String[] { "pk" }, pks.getColumnNames());
		assertArrayEquals(new int[] { IColumnTypes.INTEGER }, pks.getColumnTypes());
		assertArrayEquals(new Object[] { Integer.valueOf(2) }, pks.getRow(1));
		assertEquals(2, pks.getRows().size());
		assertFalse(pks.hadMoreRows());
		PKDataSet clone = pks.clone();
		assertNotSame(pks.getDelegate(), clone.getDelegate());
		assertEquals(2, clone.getRowCount());
		assertThrows(NullPointerException.class, () -> new PKDataSet(null));
	}

	@Test
	void theCacheFindsAPkAndFollowsTheChanges() {
		PKDataSet pks = pks(Integer.valueOf(1), Integer.valueOf(2));
		assertFalse(pks.hasPKCache());
		assertTrue(pks.containsPk(new Object[] { Integer.valueOf(2) }));
		assertTrue(pks.hasPKCache(), "made on the first lookup");
		assertFalse(pks.containsPk(new Object[] { Integer.valueOf(3) }));

		pks.addRow(new Object[] { Integer.valueOf(3) });
		assertTrue(pks.containsPk(new Object[] { Integer.valueOf(3) }));
		pks.removeRow(0);
		assertFalse(pks.containsPk(new Object[] { Integer.valueOf(1) }));
		pks.setRow(0, new Object[] { Integer.valueOf(9) });
		assertFalse(pks.containsPk(new Object[] { Integer.valueOf(2) }));
		assertTrue(pks.containsPk(new Object[] { Integer.valueOf(9) }));
		assertEquals(2, pks.getRowCount());

		pks.clearHadMoreRows();
		assertFalse(pks.hasPKCache(), "no longer needed");
		pks.createPKCache();
		assertTrue(pks.hasPKCache());
		pks.addColumn(1, "extra", IColumnTypes.TEXT);
		assertFalse(pks.hasPKCache(), "a column change drops the cache");
		pks.createPKCache();
		pks.removeColumn(1);
		assertFalse(pks.hasPKCache());
		pks.setColumnName(0, "id");
		assertEquals("id", pks.getColumnNames()[0]);
	}

	@Test
	void thePksCanBeSorted() {
		PKDataSet pks = pks(Integer.valueOf(2), Integer.valueOf(1), Integer.valueOf(3));
		pks.sort(0, true);
		assertEquals(Integer.valueOf(1), pks.getRow(0)[0]);
		pks.sort(Comparator.comparing((Object[] row) -> (Integer) row[0]).reversed());
		assertEquals(Integer.valueOf(3), pks.getRow(0)[0]);
	}

	@Test
	void theComparatorOrdersPksOfAllKinds() {
		Comparator<Object[]> cmp = PKDataSet.PK_COMPARATOR;
		Object[] one = { Integer.valueOf(1) };
		assertEquals(0, cmp.compare(one, one));
		assertTrue(cmp.compare(one, null) > 0);
		assertTrue(cmp.compare(null, one) < 0);
		assertTrue(cmp.compare(new Object[] { "a" }, new Object[] { "a", "b" }) < 0, "fewer values first");
		assertTrue(cmp.compare(new Object[] { null }, one) < 0);
		assertTrue(cmp.compare(one, new Object[] { null }) > 0);
		assertTrue(cmp.compare(new Object[] { Integer.valueOf(1) }, new Object[] { Integer.valueOf(2) }) > 0,
				"numbers: the bigger first");
		assertTrue(cmp.compare(new Object[] { Long.valueOf(5) }, new Object[] { Long.valueOf(4) }) < 0);
		assertTrue(cmp.compare(new Object[] { "a" }, new Object[] { "b" }) < 0, "texts by their order");
		assertTrue(cmp.compare(new Object[] { "b" }, new Object[] { new StringBuilder("a") }) > 0,
				"otherwise by their text");
		assertTrue(cmp.compare(new Object[] { Integer.valueOf(1), "a" }, new Object[] { Integer.valueOf(1), "b" }) < 0,
				"the next value decides");
	}
}
