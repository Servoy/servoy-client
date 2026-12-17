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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Types;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.dataprocessing.ValueFactory.ArrayValue;
import com.servoy.j2db.dataprocessing.ValueFactory.BlobMarkerValue;
import com.servoy.j2db.dataprocessing.ValueFactory.DbIdentValue;
import com.servoy.j2db.dataprocessing.ValueFactory.NullValue;
import com.servoy.j2db.query.ColumnType;

/**
 * The special values of {@link ValueFactory}: a typed null that is shared per
 * type, the value of a database identity column before and after save, the
 * marker of a blob that is not loaded, with its cached data, an array value and
 * the table flush value.
 */
@SuppressWarnings("nls")
class ValueFactoryTest {
	@Test
	void aTypedNullIsSharedPerType() {
		NullValue integer = ValueFactory.createNullValue(Types.INTEGER);
		assertSame(integer, ValueFactory.createNullValue(Types.INTEGER));
		assertNotSame(integer, ValueFactory.createNullValue(Types.VARCHAR));
		assertEquals(Types.INTEGER, integer.getType());
		assertNull(integer.unwrap());
		assertEquals("NullValue with type: 4", integer.toString());
	}

	@Test
	void aDbIdentValueGetsItsPkOnSave() {
		DbIdentValue value = ValueFactory.createDbIdentValue();
		assertNotSame(value, ValueFactory.createDbIdentValue());
		assertNull(value.getPkValue());
		assertTrue(value.toString().startsWith("DbIdentValue"), value.toString());
		value.setPkValue(Integer.valueOf(7));
		assertEquals(Integer.valueOf(7), value.getPkValue());
		assertEquals("DbIdentValue[7]", value.toString());
		assertSame(value, value.setRow(null));
		assertNull(value.getRow());
	}

	@Test
	void aBlobMarkerKeepsItsDataInACache() {
		assertSame(ValueFactory.createBlobMarkerValue(), ValueFactory.createBlobMarkerValue());
		assertNull(ValueFactory.createBlobMarkerValue().getCachedData());
		byte[] data = { 1, 2 };
		BlobMarkerValue cached = ValueFactory.createBlobMarkerValue(data);
		assertSame(data, cached.getCachedData());
		assertEquals(cached, cached);
		assertEquals(cached, ValueFactory.createBlobMarkerValue(data), "the same cached data");
		assertNotEquals(cached, ValueFactory.createBlobMarkerValue(new byte[] { 1, 2 }), "other data");
		assertEquals(new BlobMarkerValue(), ValueFactory.createBlobMarkerValue(), "both without data");
		assertNotEquals(new BlobMarkerValue(), cached);
		assertNotEquals(cached, "x");
	}

	@Test
	void anArrayValueHasItsElementsAndType() {
		ColumnType type = ColumnType.getInstance(Types.INTEGER, 0, 0);
		ArrayValue array = ValueFactory.createArrayValue(new Object[] { Integer.valueOf(1), Integer.valueOf(2) }, type);
		assertArrayEquals(new Object[] { Integer.valueOf(1), Integer.valueOf(2) }, array.getElements());
		assertSame(type, array.getColumnType());
		assertEquals("ArrayValue[1, 2]", array.toString());
		assertEquals(array,
				ValueFactory.createArrayValue(new Object[] { Integer.valueOf(1), Integer.valueOf(2) }, null));
		assertNotEquals(array, ValueFactory.createArrayValue(new Object[] { Integer.valueOf(1) }, type));
		assertNotEquals(array, "x");

		Object[] many = new Object[120];
		for (int i = 0; i < many.length; i++) {
			many[i] = Integer.valueOf(i);
		}
		String text = ValueFactory.createArrayValue(many, type).toString();
		assertTrue(text.endsWith(", ... ]") && text.contains("\n") && !text.contains("110"),
				"the first 100 elements, 10 per line");
	}

	@Test
	void theTableFlushValueIsShared() {
		assertSame(ValueFactory.createTableFlushValue(), ValueFactory.createTableFlushValue());
	}
}
