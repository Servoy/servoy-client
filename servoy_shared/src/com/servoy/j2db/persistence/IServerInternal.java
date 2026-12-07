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

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import com.servoy.j2db.dataprocessing.TableFilter;
import com.servoy.j2db.query.ISQLQuery;
import com.servoy.j2db.query.QueryColumn;
import com.servoy.j2db.util.ITransactionConnection;


/**
 * IServer with internal features (only accessible from application server).
 * @author rgansevles
 *
 */
public interface IServerInternal
{
	void flushTables(List<ITable> tabelList) throws RepositoryException;

	ITable createNewTable(IValidateName validator, String tableName) throws RepositoryException;

	ITable createNewTable(IValidateName validator, String nm, boolean testSQL) throws RepositoryException;

	ITable createNewTable(IValidateName validator, String nm, boolean testSQL, boolean fireTableAdded) throws RepositoryException;

	ITable createNewTable(IValidateName validator, ITable otherServerTable) throws RepositoryException;

	void reloadTables() throws RepositoryException;

	boolean hasTable(String tableName) throws RepositoryException;

	String[] syncTableObjWithDB(ITable table, boolean createMissingServoySequences, boolean createMissingDBSequences) throws RepositoryException, SQLException;

	/**
	 * @param table
	 * @param connection
	 * @param createMissingDBSequences
	 */
	String[] syncTableObjWithDB(Table table, Connection connection, boolean createMissingDBSequences) throws SQLException, RepositoryException;

	void syncWithExternalTable(String tableName, Table externalTable) throws RepositoryException;

	void syncColumnSequencesWithDB(ITable t) throws RepositoryException;

	String getServerURL();

	ServerConfig getConfig();

	ServerSettings getSettings();

	String[] removeTable(ITable t) throws SQLException, RepositoryException;

	public String[] removeTable(Table t, Connection connection) throws SQLException, RepositoryException;

	boolean dropTable(Table t) throws SQLException, RepositoryException;

	void removeTable(String tableName) throws SQLException, RepositoryException;

	void testConnection(int i) throws Exception;

	void flagValid();

	void flagInvalid();

	int getState();

	void fireStateChanged(int oldState, int state);

	boolean checkIfTableExistsInDatabase(Connection connection, String tableName);

	boolean updateColumnInfo(QueryColumn queryColumn) throws RepositoryException;

	void updateAllColumnInfo(ITable table) throws RepositoryException;

	void refreshTable(String name) throws RepositoryException;

	void removeTableListener(ITableListener tableListener);

	void addTableListener(ITableListener tableListener);

	Object getNextSequence(String tableName, String columnName) throws RepositoryException;

	boolean supportsSequenceType(int i, Column column) throws Exception;

	String toHTML();

	IServerManagerInternal getServerManager();

	String getName();

	List<String> getViewNames(boolean hideTempViews) throws RepositoryException;

	List<String> getTableNames(boolean hideTempTables) throws RepositoryException;

	/**
	 * SVY-21466: overload that can exclude database system tables (e.g. H2 2.x INFORMATION_SCHEMA tables) from the
	 * result. Servoy-managed tables are always normal user-schema tables, so callers that only care about real user
	 * tables should pass skipSysTables = true. The default ignores the flag; server implementations backed by a real
	 * JDBC database (which can surface system tables) override this.
	 */
	default List<String> getTableNames(boolean hideTempTables, boolean skipSysTables) throws RepositoryException
	{
		return getTableNames(hideTempTables);
	}

	/**
	 * Same as {@link #getTableNames(boolean)} but with explicit control over partitions.
	 * <p>
	 * {@link #getTableNames(boolean)} and {@link #getTableAndViewNames(boolean)} always include the partitions of a (PostgreSQL) partitioned table
	 * (partitions are normal tables that can be used by name); this method can leave them out.
	 * Implementations that have no partitions (like in-memory servers) return the same list either way, only real PostgreSQL database servers are
	 * currently aware of which tables are partitions.
	 *
	 * @param hideTempTables if true, temporary tables are not returned.
	 * @param includePartitions if true, the partitions of partitioned tables are returned as well; if false, only the tables that are not
	 *            a partition are returned.
	 * @return the sorted table names; views are not included.
	 */
	default List<String> getTableNames(boolean hideTempTables, boolean skipSysTables, boolean includePartitions) throws RepositoryException
	{
		return getTableNames(hideTempTables);
	}

	List<String> getTableAndViewNames(boolean hideTemporary) throws RepositoryException;

	ITable getTable(String tableName) throws RepositoryException;

	String getTableDatasource(String tableName) throws RepositoryException;

	IRepository createRepositoryTables() throws RepositoryException;

	Table getRepositoryTable(String name) throws RepositoryException;

	ITable createNewTable(IValidateName nameValidator, ITable selectedTable, String tableName) throws RepositoryException;

	boolean isTableListLoaded();

	boolean isTableLoaded(String tableName);

	void reloadTableColumnInfo(ITable t) throws RepositoryException;

	void reloadServerInfo();

	boolean isValid();

	ITransactionConnection getConnection() throws SQLException, RepositoryException;

	ITransactionConnection getUnmanagedConnection() throws SQLException, RepositoryException;

	QuerySet getSQLQuerySet(ISQLQuery sqlQuery, ArrayList<TableFilter> filters, int startRow, int rowsToRetrieve, boolean forceQualifyColumns,
		boolean disableUseArrayForIn)
		throws RepositoryException;

	String[] getMissingDBSequences(ITable table) throws SQLException, RepositoryException;

	String[] createMissingDBSequences(ITable table) throws SQLException, RepositoryException;

	String getDialectClassName();

	DataSource getDataSource() throws Exception;

	String getIndexDropString(ITable t, String indexName) throws SQLException, RepositoryException;

	String getIndexCreateString(ITable t, String indexName, Column[] indexColumns, boolean unique) throws SQLException, RepositoryException;

	Connection getRawConnection() throws SQLException, RepositoryException;

	/**
	 * Marks a table as being 'hidden' (or not) in developer.
	 * Hidden tables will not be suggested to the developer and warning problem markers will be created if they are used.
	 * @param tableName the name of the table.
	 * @param hiddenInDeveloper if it should be hidden or not.
	 */
	void setTableMarkedAsHiddenInDeveloper(ITable t, boolean hiddenInDeveloper);

	void setTableMarkedAsHiddenInDeveloper(ITable t, boolean hiddenInDeveloper, boolean fireTableHidden);

	/**
	 * Tells if a table is marked as 'hidden' in developer.
	 * If the table's structure has not yet been read from DB this will not need to load it.
	 *
	 * @param tableName the name of the table
	 * @return if it is hidden or not.
	 */
	boolean isTableMarkedAsHiddenInDeveloper(String tableName);

	/**
	 * Tells if a table is a partition of a (PostgreSQL) partitioned table.
	 * If the table's structure has not yet been read from DB this will not need to load it.
	 *
	 * @param tableName the name of the table
	 * @return true if the table is a partition.
	 */
	default boolean isTableMarkedAsPartition(String tableName)
	{
		return false;
	}

	/**
	 * Returns the table object without initializing it (so without reading its columns from the database), when the implementation can do that.
	 * The default implementation delegates to {@link #getTable(String)} (which initializes the table); implementations that can avoid
	 * initializing the columns (like the Server implementation) override this.
	 *
	 * @param tableName the name of the table
	 * @return the (possibly not yet initialized) table, or null if there is no such table.
	 */
	default ITable getTableUninitialized(String tableName) throws RepositoryException
	{
		return getTable(tableName);
	}

	/**
	 * Tells if a table is marked as 'metadata' in developer.
	 * If the table's structure has not yet been read from DB this will not need to load it.
	 *
	 * @param tableName the name of the table
	 * @return if it is a metadata table or not.
	 */
	boolean isTableMarkedAsMetaData(String tableName);

	/**
	 * Tells if a table can be marked as invalid in developer, because it has no primary keys.
	 * If the table's structure has not yet been read from DB this will not need to load it.
	 *
	 * @param tableName the name of the table
	 * @return if it is flagged as without pks.
	 */
	boolean isTableInvalidInDeveloperBecauseNoPk(String tableName);

	List<String> getTableAndViewNames(boolean hideTempTables, boolean hideHiddenInDeveloper) throws RepositoryException;

	/**
	 * Same as {@link #getTableAndViewNames(boolean, boolean)} but with explicit control over the partitions of (PostgreSQL) partitioned tables.
	 * <p>
	 * {@link #getTableAndViewNames(boolean)} and {@link #getTableAndViewNames(boolean, boolean)} always include the partitions (partitions are
	 * normal tables that can be used by name); this method can leave them out. Views are always part of the result.
	 * The default implementation ignores includePartitions: implementations that have no partitions (like in-memory servers) return the
	 * same list either way, servers that can have partitions override this.
	 *
	 * @param hideTempTables if true, temporary tables and views are not returned.
	 * @param hideHiddenInDeveloper if true, tables and views that are hidden in developer are not returned. This is independent of
	 *            includePartitions: a partition that is shown in developer is still left out when includePartitions is false, and a hidden
	 *            partition is left out when hideHiddenInDeveloper is true, even if includePartitions is true.
	 * @param includePartitions if true, the partitions of partitioned tables are returned as well; if false, only the tables and views that are
	 *            not a partition are returned (partitioned parent tables, plain tables and legacy inheritance children are kept).
	 * @return the sorted table and view names.
	 */
	default List<String> getTableAndViewNames(boolean hideTempTables, boolean hideHiddenInDeveloper, boolean includePartitions)
		throws RepositoryException
	{
		return getTableAndViewNames(hideTempTables, hideHiddenInDeveloper);
	}

	Table getLogTable() throws RepositoryException;

	Table createLogTable() throws RepositoryException;

	Table getClientStatsTable() throws RepositoryException;

	Table createClientStatsTable() throws RepositoryException;

	String createIndex(ITable table, String indexName, Column[] indexColumns, boolean unique) throws RepositoryException;
}
