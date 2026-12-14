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

package com.servoy.j2db.server.ngclient;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.EditRecordList;
import com.servoy.j2db.dataprocessing.IDataServer;
import com.servoy.j2db.dataprocessing.IFoundSetManagerInternal;
import com.servoy.j2db.dataprocessing.IRecordInternal;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.IValidateName;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.query.ISQLSelect;
import com.servoy.j2db.query.QuerySelect;

/**
 * Tests of {@link ColumnBasedValueList}: a real {@link Table} with a column, the server, data server and foundset manager mocked.
 */
@SuppressWarnings("nls")
class ColumnBasedValueListTest
{
	private static final IValidateName VALIDATOR = (name, skip, ctx, sqlRelated) -> {
	};

	private IApplication application;
	private IDataServer dataServer;
	private IRecordInternal record;
	private ColumnBasedValueList valueList;

	@BeforeEach
	void setUp() throws Exception
	{
		Table table = new Table("srv", "customers", true, ITable.TABLE, null, null);
		table.createNewColumn(VALIDATOR, "city", ColumnType.getInstance(java.sql.Types.VARCHAR, 50, 0));
		IServer server = mock(IServer.class);
		when(server.getTable("customers")).thenReturn(table);
		Solution solution = mock(Solution.class);
		when(solution.getServer("srv")).thenReturn(server);

		application = mock(IApplication.class);
		when(application.getSolution()).thenReturn(solution);
		when(application.isEventDispatchThread()).thenReturn(true);
		when(application.getClientID()).thenReturn("client1");
		IFoundSetManagerInternal foundSetManager = mock(IFoundSetManagerInternal.class);
		when(application.getFoundSetManager()).thenReturn(foundSetManager);
		when(foundSetManager.getEditRecordList()).thenReturn(mock(EditRecordList.class));
		dataServer = mock(IDataServer.class);
		when(application.getDataServer()).thenReturn(dataServer);

		record = mock(IRecordInternal.class);
		valueList = new ColumnBasedValueList(application, "srv", "customers", "city");
	}

	private void queryReturns(Object... values) throws Exception
	{
		BufferedDataSet ds = new BufferedDataSet(new String[] { "city" }, new int[] { java.sql.Types.VARCHAR });
		for (Object value : values)
		{
			ds.addRow(new Object[] { value });
		}
		when(dataServer.performQuery(anyString(), anyString(), any(), any(ISQLSelect.class), any(), any(), anyBoolean(), anyInt(), anyInt(), anyInt(), any()))
			.thenReturn(ds);
	}

	private QuerySelect lastQuery() throws Exception
	{
		ArgumentCaptor<ISQLSelect> query = ArgumentCaptor.forClass(ISQLSelect.class);
		verify(dataServer, org.mockito.Mockito.atLeastOnce()).performQuery(eq("client1"), eq("srv"), any(), query.capture(), any(), any(), anyBoolean(),
			eq(0), eq(100), eq(IDataServer.VALUELIST_QUERY), any());
		return (QuerySelect)query.getValue();
	}

	@Test
	void fillLoadsTheDistinctNonEmptyColumnValues() throws Exception
	{
		queryReturns("Amsterdam", "", null, "Berlin");
		List<ListDataEvent> events = new ArrayList<>();
		valueList.addListDataListener(new ListDataListener()
		{
			@Override
			public void intervalAdded(ListDataEvent e)
			{
				events.add(e);
			}

			@Override
			public void intervalRemoved(ListDataEvent e)
			{
				events.add(e);
			}

			@Override
			public void contentsChanged(ListDataEvent e)
			{
				events.add(e);
			}
		});

		valueList.fill(record);

		assertAll(
			() -> assertEquals(2, valueList.getSize()),
			() -> assertEquals("Amsterdam", valueList.getElementAt(0)),
			() -> assertEquals("Berlin", valueList.getRealElementAt(1)),
			() -> assertEquals(1, valueList.indexOf("Berlin")),
			() -> assertEquals(0, valueList.realValueIndexOf("Amsterdam")),
			() -> assertEquals(-1, valueList.indexOf("Paris")),
			() -> assertEquals(1, events.size()),
			() -> assertEquals(ListDataEvent.INTERVAL_ADDED, events.get(0).getType()),
			() -> assertTrue(lastQuery().isDistinct()));
	}

	@Test
	void firstFillIgnoresTheRecordValueAndLaterFillsFilterOnIt() throws Exception
	{
		queryReturns("Amsterdam");
		when(record.getValue("city")).thenReturn("am");

		valueList.fill(record);
		String firstQuery = lastQuery().toString();
		valueList.fill(record);
		String secondQuery = lastQuery().toString();

		assertAll(
			() -> assertFalse(firstQuery.contains("AM%"), firstQuery),
			() -> assertTrue(secondQuery.contains("AM%"), secondQuery));
	}

	@Test
	void listenersCanBeRemovedOnlyOnce()
	{
		ListDataListener listener = mock(ListDataListener.class);
		valueList.addListDataListener(listener);

		assertAll(
			() -> assertTrue(valueList.removeListDataListenerIfNeeded(listener)),
			() -> assertFalse(valueList.removeListDataListenerIfNeeded(listener)));
	}

	@Test
	void valueListHasNoNameRelationOrRealValues()
	{
		assertAll(
			() -> assertNull(valueList.getName()),
			() -> assertNull(valueList.getRelationName()),
			() -> assertNull(valueList.getValueList()),
			() -> assertNull(valueList.getFallbackValueList()),
			() -> assertNull(valueList.getDependedDataProviders()),
			() -> assertFalse(valueList.hasRealValues()),
			() -> assertTrue(valueList.getAllowEmptySelection()),
			() -> assertEquals(0, valueList.getSize()));
	}

	@Test
	void unknownTableGivesAnEmptyListWithoutQuery() throws Exception
	{
		ColumnBasedValueList unknown = new ColumnBasedValueList(application, "srv", "nothere", "city");

		unknown.fill(record);

		assertAll(
			() -> assertEquals(0, unknown.getSize()),
			() -> verify(dataServer, org.mockito.Mockito.never()).performQuery(anyString(), anyString(), any(), any(ISQLSelect.class), any(), any(),
				anyBoolean(), anyInt(), anyInt(), anyInt(), any()));
	}
}
