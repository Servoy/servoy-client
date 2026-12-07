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


import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.locks.ReentrantReadWriteLock;

import com.servoy.base.persistence.IBaseColumn;
import com.servoy.j2db.dataprocessing.IndexInfo;
import com.servoy.j2db.util.DataSourceUtils;
import com.servoy.j2db.util.UUID;
import com.servoy.j2db.util.Utils;
import com.servoy.j2db.util.keyword.Ident;

/**
 * A database table
 *
 * @author jblok
 */
public class Table extends AbstractTable implements ITable, Serializable, ISupportUpdateableName
{
	public static final long serialVersionUID = -5229736429539207132L;

	private final ReentrantReadWriteLock rwLock = new ReentrantReadWriteLock();

/*
 * _____________________________________________________________ Declaration of attributes
 */
	private final String serverName;
	private boolean existInDB;
	private String plainSQLName;
	private final int tableType;

	private volatile boolean hiddenInDeveloper = false;
	private volatile boolean invalidBecauseNoPk = false;

	// PostgreSQL partitioning info, set by the server when tables are loaded
	private volatile boolean partitioned = false;
	private volatile String partitionParentName = null;

	/**
	 * Flag to mark this table as meta data, meta data will be included in export files
	 */
	private volatile boolean isMetaData = false;

	// retrieved from driver
	private String catalog;
	private String schema;

	private String dataSource;

	private List<IndexInfo> indexes;

/*
 * _____________________________________________________________ Declaration and definition of constructors
 */
	/**
	 * Constructor
	 *
	 * @param theSQLName as returned by the db driver (can be camelcasing)
	 * @param qualifiedName can be null if same as plainSQLName
	 */
	public Table(String serverName, String theSQLName, boolean existInDB, int tableType, String catalog, String schema)
	{
		this.serverName = serverName;
		this.existInDB = existInDB;
		this.plainSQLName = theSQLName;
		this.tableType = tableType;
		this.catalog = catalog;
		this.schema = schema;
	}


	public void acquireReadLock()
	{
		rwLock.readLock().lock();
	}

	public void releaseReadLock()
	{
		rwLock.readLock().unlock();
	}

	public void acquireWriteLock()
	{
		rwLock.writeLock().lock();
	}

	public void releaseWriteLock()
	{
		rwLock.writeLock().unlock();
	}

/*
 * _____________________________________________________________ The methods below override methods from superclass <classname>
 */

	@Override
	public boolean equals(Object o)
	{
		if (o instanceof Table)
		{
			Table other = (Table)o;
			if (other.serverName.equals(serverName) && other.plainSQLName.equalsIgnoreCase(plainSQLName))
			{
				return true;
			}
		}
		return false;
	}

	@Override
	public int hashCode()
	{
		return (serverName.hashCode() / 2) + (plainSQLName.toLowerCase().hashCode() / 2);
	}

/*
 * _____________________________________________________________ The methods below belong to interface <interfacename>
 */


/*
 * _____________________________________________________________ The methods below belong to this class
 */

	private transient String name = null;//temp var

	/**
	 * Get the identifiying name of this table
	 */
	public String getName()
	{
		if (name == null)
		{
			name = Ident.generateNormalizedNonReservedOSName(plainSQLName);
		}
		return name;
	}

	/**
	 * String representation
	 */
	@Override
	public String toString()
	{
		return plainSQLName;
	}

	/**
	 * String SQL representation name (as retrieved from db)
	 */
	public String getSQLName()
	{
		return plainSQLName;
	}

	/**
	 * @return the tableType
	 */
	public int getTableType()
	{
		return this.tableType;
	}

	/**
	 * NOTE: use {@link IServerInternal#isTableMarkedAsHiddenInDeveloper(String)} if you do not want to load (init) table columns from DB by getting the Table object.<br><br>
	 *
	 * Only used in developer. Some tables should be hidden from use if specified.<BR>
	 * Solutions might want to deprecate certain tables or just not use the whole data model.
	 */
	public boolean isMarkedAsHiddenInDeveloper()
	{
		return hiddenInDeveloper;
	}

	/**
	 * Use {@link IServerInternal#setTableMarkedAsHiddenInDeveloper(Table, boolean)} instead.
	 * This should not be called directly, but be managed by the server object.
	 */
	public void setMarkedAsHiddenInDeveloperInternal(boolean hidden)
	{
		hiddenInDeveloper = hidden;
	}

	@Override
	public boolean isPartitioned()
	{
		return partitioned;
	}

	@Override
	public boolean isPartition()
	{
		return partitionParentName != null;
	}

	@Override
	public String getPartitionParentName()
	{
		return partitionParentName;
	}

	/**
	 * This should not be called directly, it is managed by the server object when it loads the tables.
	 */
	public void setPartitionedInternal(boolean partitioned)
	{
		this.partitioned = partitioned;
	}

	/**
	 * This should not be called directly, it is managed by the server object when it loads the tables.
	 *
	 * @param partitionParentName the name of the direct parent (partitioned) table, null when this table is not a partition.
	 */
	public void setPartitionParentNameInternal(String partitionParentName)
	{
		this.partitionParentName = partitionParentName;
	}

	public boolean isTableInvalidInDeveloperBecauseNoPk()
	{
		return invalidBecauseNoPk;
	}

	public void setTableInvalidInDeveloperBecauseNoPk(boolean b)
	{
		invalidBecauseNoPk = b;
	}

	/**
	 * Flag to mark this table as meta data.
	 */
	public boolean isMarkedAsMetaData()
	{
		return isMetaData;
	}

	/**
	 * Flag to mark this table as meta data.
	 */
	public void setMarkedAsMetaData(boolean isMetaData)
	{
		this.isMetaData = isMetaData;
	}

	public String getCatalog()
	{
		return catalog;
	}

	public String getSchema()
	{
		return schema;
	}

	/**
	 * @param table_cat
	 * @param table_schem
	 */
	public void updateSqlnameCatalogAndSchema(String table_dbname, String table_cat, String table_schem)
	{
		this.plainSQLName = table_dbname;
		this.catalog = table_cat;
		this.schema = table_schem;
	}

	/**
	 * @param indexes
	 */
	public void setIndexes(List<IndexInfo> indexes)
	{
		this.indexes = indexes;
	}

	/**
	 * @return the indexes
	 */
	@Override
	public List<IndexInfo> getIndexes()
	{
		return indexes == null ? Collections.emptyList() : indexes;
	}

	/**
	 * @see com.servoy.j2db.persistence.ITable#getColumnType(java.lang.String)
	 */
	public int getColumnType(String cname)
	{
		IColumn column = getColumn(cname);
		if (column != null)
		{
			return Column.mapToDefaultType(((Column)column).getType());
		}
		return 0;
	}

	public void setDataSource(String dataSource)
	{
		this.dataSource = dataSource;
	}

	public String getDataSource()
	{
		if (dataSource == null)
		{
			// when dataSource has not been set default to a db-uri
			dataSource = DataSourceUtils.createDBTableDataSource(serverName, getName());
		}
		return dataSource;
	}

	public String getServerName()
	{
		return serverName;
	}

	public int getPKColumnTypeRowIdentCount()
	{
		int retval = 0;
		for (Column c : keyColumns)
		{
			if (c.getRowIdentType() == IBaseColumn.PK_COLUMN)
			{
				retval++;
			}
		}
		return retval;
	}

	/*
	 * (non-Javadoc)
	 *
	 * @see com.servoy.j2db.persistence.AbstractTable#validateNewColumn(com.servoy.j2db.persistence.IValidateName, java.lang.String)
	 */
	@Override
	protected void validateNewColumn(IValidateName validator, String colname) throws RepositoryException
	{
		if (columns.containsKey(Utils.toEnglishLocaleLowerCase(colname)))
		{
			throw new RepositoryException("A column on table " + getName() + "/server " + getServerName() + " with name " + colname + " already exists"); //$NON-NLS-1$ //$NON-NLS-2$ //$NON-NLS-3$ //$NON-NLS-4$
		}
		validator.checkName(colname, null, new ValidatorSearchContext(this, IRepository.COLUMNS), true);
	}


	/**
	 * Called when the dataProviderID of a column might have changed - the special double-keyed map we use should get updated.
	 * For example after an import into the repository, an already initialized table might use new aliases for columns. Or after changing the active solution in developer.
	 */
	public void updateDataproviderIDsIfNeeded()
	{
		columns.updateAliasses();
	}

	private transient List<Column> deleteColumns;

	public void removeColumn(Column c)
	{

		if (existInDB && c.getExistInDB())
		{
			if (deleteColumns == null) deleteColumns = new ArrayList<Column>();
			deleteColumns.add(c);
		}
		keyColumns.remove(c);//just to make sure
		columns.remove(c.getName());
		fireIColumnRemoved(c);
	}

	public void removeColumn(String colname)
	{
		Column c = getColumn(colname);
		if (c != null) removeColumn(c);
	}

	public void removeAllNotInDBCreatedColumns()
	{
		if (existInDB)
		{
			List<Column> notNeededColumns = new ArrayList<Column>();
			for (Column c : columns.values())
			{
				if (!c.getExistInDB())
				{
					notNeededColumns.add(c);
				}
			}

			for (Column c : notNeededColumns)
			{
				keyColumns.remove(c);//just to make sure
				columns.remove(c.getName());
			}
		}
	}

	public boolean hasDeleteColumns()
	{
		return getDeleteColumns().hasNext();
	}

	public Iterator<Column> getDeleteColumns()
	{
		if (deleteColumns == null) deleteColumns = new ArrayList<Column>();
		return deleteColumns.iterator();
	}

	public void setExistInDB(boolean b)
	{
		existInDB = b;
	}

	public boolean getExistInDB()
	{
		return existInDB;
	}

	// How to call these ones?? deletes/changes are not through solution.
	protected void fireIColumnRemoved(IColumn column)
	{
		ColumnChangeHandler.getInstance().fireItemRemoved(this, column);
	}

	public UUID getColumnInfoID(String columnName)
	{
		Column c = getColumn(columnName);
		if (c != null)
		{
			ColumnInfo ci = c.getColumnInfo();
			if (ci != null)
			{
				return ci.getUUID();
			}
		}
		return null;
	}

	public void updateName(IValidateName validator, String newname) throws RepositoryException
	{
		throw new UnsupportedOperationException("table name can't be updated"); //$NON-NLS-1$
	}

	public static String getTableTypeAsString(int tableType)
	{
		switch (tableType)
		{
			case TABLE :
				return "TABLE"; //$NON-NLS-1$
			case VIEW :
				return "VIEW"; //$NON-NLS-1$
			case ALIAS :
				return "ALIAS"; //$NON-NLS-1$
		}
		return "<unknown>"; //$NON-NLS-1$
	}
}
