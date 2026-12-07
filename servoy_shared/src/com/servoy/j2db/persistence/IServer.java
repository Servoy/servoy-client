/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2010 Servoy BV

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
package com.servoy.j2db.persistence;


import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import com.servoy.j2db.dataprocessing.datasource.JSConnectionDefinition;

/**
 * Remote interface to a database server
 *
 * @author jblok
 */
public interface IServer extends Remote
{
	public static final String REPOSITORY_SERVER = "repository_server"; //$NON-NLS-1$
	public static final String INMEM_SERVER = "_sv_inmem"; //$NON-NLS-1$
	public static final String SERVOY_UPPERCASE_PREFIX = "SERVOY";
	public static final String VIEW_SERVER = "_sv_view"; //$NON-NLS-1$

	public ITable getTable(String tableName) throws RepositoryException, RemoteException;

	public ITable getTableBySqlname(String tableSQLName) throws RepositoryException, RemoteException;

	public List<String> getTableAndViewNames(boolean hideTemporary) throws RepositoryException, RemoteException;

	/**
	 * Get tables (including partition tables) with or without temporary tables.
	 */
	public List<String> getTableNames(boolean hideTempTables) throws RepositoryException, RemoteException;

	/**
	 * Get tables (excluding partition tables in case of PostgreSQL) with or without temporary tables.
	 */
	default public List<String> getTableNamesWithoutPartitions(boolean hideTempTables) throws RepositoryException, RemoteException
	{
		return getTableNames(hideTempTables);
	}

	/**
	 * Only for PostgreSQL: tells if the table is a partitioned (parent) table.
	 */
	public default boolean isTablePartitioned(String tableName) throws RepositoryException, RemoteException
	{
		return false;
	}

	/**
	 * Only for PostgreSQL: the names of the direct partitions of a partitioned table, sorted. Empty when the table is not partitioned.
	 * With multi-level partitioning the caller has to recurse.
	 */
	public default List<String> getPartitionNames(String tableName) throws RepositoryException, RemoteException
	{
		return Collections.emptyList();
	}

	/**
	 * Only for PostgreSQL: the name of the direct parent table when the table is a partition, otherwise null.
	 */
	public default String getPartitionParentName(String tableName) throws RepositoryException, RemoteException
	{
		return null;
	}

	public List<ColumnName> getTenantColumns() throws RepositoryException, RemoteException;

	public Collection<Procedure> getProcedures() throws RepositoryException, RemoteException;

	/**
	 * @param name
	 * @param args
	 * @return
	 */
	public Procedure getProcedure(String name, Object[] args) throws RepositoryException, RemoteException;


	public Map<String, ITable> getInitializedTables() throws RepositoryException, RemoteException;

	public List<String> getViewNames(boolean hideTempViews) throws RepositoryException, RemoteException;

	public int getTableType(String tableName) throws RepositoryException, RemoteException;

	public String getName() throws RemoteException;

	public boolean isValid() throws RemoteException;

	public void flagValid() throws RemoteException;

	public String getDatabaseProductName() throws RepositoryException, RemoteException;

	public String getDatabaseType() throws RepositoryException, RemoteException;

	/**
	 * Get quoted identifier according to the server dialect when needed, return original when no quoting is needed. When both args are used , the qualified
	 * name is returned.
	 *
	 * @param tableSqlName table or column name
	 * @param columnSqlName column name when qualified with quoted table name, otherwise null
	 * @throws RepositoryException
	 * @throws RemoteException
	 */
	public String getQuotedIdentifier(String tableSqlName, String columnSqlName) throws RepositoryException, RemoteException;

	public String[] getDataModelClonesFrom() throws RemoteException;

	/**
	 * @param definition
	 */
	public boolean createClientDatasource(JSConnectionDefinition definition) throws RemoteException;

	/**
	 * @param definition
	 */
	public void dropClientDatasource(String clientId) throws RemoteException;

	public ServerSettings getSettings() throws RemoteException;

}
