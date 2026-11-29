/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2017 Servoy BV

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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import com.servoy.base.query.BaseQueryTable;
import com.servoy.j2db.IServiceProvider;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.query.QueryColumn;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.query.QueryUpdate;
import com.servoy.j2db.util.DataSourceUtils;


/**
 * @author rgansevles
 *
 */
public class ValidatingDelegateDataServerTest
{
	// plain Mockito.mock instead of the MockitoExtension: mockito-junit-jupiter only accepts JUnit 5 ([5.13,6)),
	// which conflicts with the JUnit 6 wiring of this fragment in the OSGi test runtime
	private IDataServer dataserverMock;
	private IServiceProvider serviceProviderMock;

	private ValidatingDelegateDataServer validatingDelegateDataServer;

	@BeforeEach
	public void setup()
	{
		dataserverMock = Mockito.mock(IDataServer.class);
		serviceProviderMock = Mockito.mock(IServiceProvider.class);
		System.err.println("setting up" + dataserverMock + serviceProviderMock);
		validatingDelegateDataServer = new ValidatingDelegateDataServer(dataserverMock, serviceProviderMock);
	}

	@Test
	public void validateSingleServer() throws Exception
	{
		QuerySelect sqlSelect = createQuery(DataSourceUtils.createDBTableDataSource("srv", "tab1"), DataSourceUtils.createDBTableDataSource("srv", "tab2"));
		validatingDelegateDataServer.performQuery(null, null, null, sqlSelect, null, null, false, 0, 0);
	}

	@Test
	public void validateMultiServer() throws Exception
	{
		QuerySelect sqlSelect = createQuery(DataSourceUtils.createDBTableDataSource("srv1", "tab"), DataSourceUtils.createDBTableDataSource("srv2", "tab"));

		validatingDelegateDataServer.performQuery(null, null, null, sqlSelect, null, null, false, 0, 0);

		Mockito.verify(serviceProviderMock).reportJSError(ArgumentMatchers.eq("Cannot perform multiserver-query 'srv1'/'srv2'"), ArgumentMatchers.any());
	}

	@Test
	public void validateTripleServer() throws Exception
	{
		QuerySelect sqlSelect = createQuery(DataSourceUtils.createDBTableDataSource("srv0", "tab"), DataSourceUtils.createDBTableDataSource("srv1", "tab"),
			DataSourceUtils.createDBTableDataSource("srv2", "tab"));

		validatingDelegateDataServer.performQuery(null, null, null, sqlSelect, null, null, false, 0, 0);

		Mockito.verify(serviceProviderMock).reportJSError(ArgumentMatchers.eq("Cannot perform multiserver-query 'srv1'/'srv2'"), ArgumentMatchers.any());
	}

	@Test
	public void validateSingleServerInmem() throws Exception
	{
		QuerySelect sqlSelect = createQuery(DataSourceUtils.createInmemDataSource("bla1"), DataSourceUtils.createInmemDataSource("bla2"));
		validatingDelegateDataServer.performQuery(null, null, null, sqlSelect, null, null, false, 0, 0);
	}

	@Test
	public void validateMultiServerWithInmem() throws Exception
	{
		QuerySelect sqlSelect = createQuery(DataSourceUtils.createDBTableDataSource("srv", "tab"), DataSourceUtils.createInmemDataSource("bla"));

		validatingDelegateDataServer.performQuery(null, null, null, sqlSelect, null, null, false, 0, 0);
		Mockito.verify(serviceProviderMock).reportJSError(ArgumentMatchers.eq("Cannot perform multiserver-query '_sv_inmem'/'srv'"), ArgumentMatchers.any());
	}

	@Test
	public void validateQueryDatasSingleServerPerQueryData() throws Exception
	{
		QueryData qd1 = new QueryData(
			createQuery(DataSourceUtils.createDBTableDataSource("srv1", "tab"), DataSourceUtils.createDBTableDataSource("srv1", "tab")), null, false, 0, 0, 0,
			null);
		QueryData qd2 = new QueryData(
			createQuery(DataSourceUtils.createDBTableDataSource("srv2", "tab"), DataSourceUtils.createDBTableDataSource("srv2", "tab")), null, false, 0, 0, 0,
			null);
		validatingDelegateDataServer.performQuery(null, null, null, new QueryData[] { qd1, qd2 });
	}

	@Test
	public void validateQueryDatasMultiServer() throws Exception
	{
		QueryData qd = new QueryData(
			createQuery(DataSourceUtils.createDBTableDataSource("srv1", "tab"), DataSourceUtils.createDBTableDataSource("srv2", "tab")), null, false, 0, 0, 0,
			null);

		validatingDelegateDataServer.performQuery(null, null, null, new QueryData[] { qd });

		Mockito.verify(serviceProviderMock).reportJSError(ArgumentMatchers.eq("Cannot perform multiserver-query 'srv1'/'srv2'"), ArgumentMatchers.any());
	}

	@Test
	public void validateStatementsSingleServer() throws Exception
	{
		SQLStatement stat1 = new SQLStatement(0, null, null, null,
			createUpdate(DataSourceUtils.createDBTableDataSource("srv1", "tab"), DataSourceUtils.createDBTableDataSource("srv1", "tab")));
		SQLStatement stat2 = new SQLStatement(0, null, null, null,
			createUpdate(DataSourceUtils.createDBTableDataSource("srv2", "tab"), DataSourceUtils.createDBTableDataSource("srv2", "tab")));

		validatingDelegateDataServer.performUpdates(null, new ISQLStatement[] { stat1, stat2 });
	}

	@Test
	public void validateStatementsultiServer() throws Exception
	{
		SQLStatement stat1 = new SQLStatement(0, null, null, null,
			createUpdate(DataSourceUtils.createDBTableDataSource("srv1", "tab"), DataSourceUtils.createDBTableDataSource("srv2", "tab")));
		SQLStatement stat2 = new SQLStatement(0, null, null, null,
			createUpdate(DataSourceUtils.createDBTableDataSource("srv2", "tab"), DataSourceUtils.createDBTableDataSource("srv1", "tab")));

		validatingDelegateDataServer.performUpdates(null, new ISQLStatement[] { stat1, stat2 });

		Mockito.verify(serviceProviderMock, Mockito.times(2)).reportJSError(ArgumentMatchers.eq("Cannot perform multiserver-query 'srv1'/'srv2'"),
			ArgumentMatchers.any());

	}

	private static QuerySelect createQuery(String... datasources)
	{
		QuerySelect sqlSelect = new QuerySelect(new BaseQueryTable("test", datasources[0], null, null));
		for (String datasource : datasources)
		{
			sqlSelect.addColumn(new QueryColumn(new BaseQueryTable("test", datasource, null, null), "col", ColumnType.UNKNOWN, null, 0, false));
		}
		return sqlSelect;
	}

	private static QueryUpdate createUpdate(String... datasources)
	{
		QueryUpdate sqlUpdate = new QueryUpdate(new BaseQueryTable("test", datasources[0], null, null));
		for (String datasource : datasources)
		{
			sqlUpdate.addValue(new QueryColumn(new BaseQueryTable("test", datasource, null, null), "col", ColumnType.UNKNOWN, null, 0, false), null);
		}
		return sqlUpdate;
	}
}
