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

package com.servoy.j2db.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.util.xmlxport.TableDef;

/**
 * SVY-21770 - reading the optional {@code visiblePartitions} array of a table .dbi file.
 */
class DatabaseUtilsVisiblePartitionsTest
{
	private static String dbi(String extraProperties)
	{
		return "{\"name\":\"orders\",\"tableType\":" + ITable.TABLE + (extraProperties.isEmpty() ? "" : "," + extraProperties) + ",\"columns\":[]}";
	}

	@Test
	@DisplayName("visiblePartitions are read in the order they are written")
	void readsVisiblePartitions() throws Exception
	{
		TableDef tableDef = DatabaseUtils.deserializeTableInfo(dbi("\"visiblePartitions\":[\"orders_2026\",\"orders_2025\"]"));

		assertEquals("orders", tableDef.name);
		assertEquals(Arrays.asList("orders_2026", "orders_2025"), tableDef.visiblePartitions);
	}

	@Test
	@DisplayName("a .dbi without visiblePartitions gives an empty list, never null")
	void absentGivesEmptyList() throws Exception
	{
		TableDef tableDef = DatabaseUtils.deserializeTableInfo(dbi(""));

		assertNotNull(tableDef.visiblePartitions);
		assertTrue(tableDef.visiblePartitions.isEmpty());
	}

	@Test
	@DisplayName("an empty visiblePartitions array gives an empty list")
	void emptyArrayGivesEmptyList() throws Exception
	{
		TableDef tableDef = DatabaseUtils.deserializeTableInfo(dbi("\"visiblePartitions\":[]"));

		assertNotNull(tableDef.visiblePartitions);
		assertTrue(tableDef.visiblePartitions.isEmpty());
	}

	@ParameterizedTest
	@ValueSource(strings = { "\"visiblePartitions\":\"orders_2025\"", "\"visiblePartitions\":42", "\"visiblePartitions\":{\"a\":\"b\"}", "\"visiblePartitions\":null" })
	@DisplayName("a visiblePartitions value that is not an array is ignored: empty list, no exception")
	void malformedGivesEmptyList(String property) throws Exception
	{
		TableDef tableDef = DatabaseUtils.deserializeTableInfo(dbi(property));

		assertNotNull(tableDef.visiblePartitions);
		assertTrue(tableDef.visiblePartitions.isEmpty(), "got " + tableDef.visiblePartitions);
	}

	@Test
	@DisplayName("null entries inside visiblePartitions are skipped, the valid ones are kept")
	void nullEntriesSkipped() throws Exception
	{
		TableDef tableDef = DatabaseUtils.deserializeTableInfo(dbi("\"visiblePartitions\":[\"orders_2025\",null,\"orders_2026\"]"));

		assertEquals(Arrays.asList("orders_2025", "orders_2026"), tableDef.visiblePartitions);
	}

	@Test
	@DisplayName("visiblePartitions do not influence the other table settings")
	void otherSettingsUntouched() throws Exception
	{
		TableDef tableDef = DatabaseUtils.deserializeTableInfo(dbi("\"hiddenInDeveloper\":true,\"isMetaData\":true,\"visiblePartitions\":[\"orders_2025\"]"));

		assertTrue(tableDef.hiddenInDeveloper);
		assertTrue(Boolean.TRUE.equals(tableDef.isMetaData));
		assertEquals(Arrays.asList("orders_2025"), tableDef.visiblePartitions);
	}

	@Test
	@DisplayName("a new TableDef has an empty, modifiable visiblePartitions list")
	void newTableDefHasEmptyList()
	{
		TableDef tableDef = new TableDef();

		assertNotNull(tableDef.visiblePartitions);
		assertTrue(tableDef.visiblePartitions.isEmpty());
		tableDef.visiblePartitions.add("orders_2025");
		assertEquals(Arrays.asList("orders_2025"), tableDef.visiblePartitions);
	}
}
