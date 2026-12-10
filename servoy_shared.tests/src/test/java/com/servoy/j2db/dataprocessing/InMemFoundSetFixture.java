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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.rmi.RemoteException;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.mockito.Answers;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IPersistIndex;
import com.servoy.j2db.J2DBGlobals;
import com.servoy.j2db.PersistIndexCache;
import com.servoy.j2db.persistence.AbstractRepository;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.ContentSpec;
import com.servoy.j2db.persistence.IItemChangeListener;
import com.servoy.j2db.persistence.IPersist;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IRootObject;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.QuerySet;
import com.servoy.j2db.persistence.QueryString;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.persistence.RootObjectMetaData;
import com.servoy.j2db.persistence.ServerSettings;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.StaticContentSpecLoader;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.query.ISQLCondition;
import com.servoy.j2db.query.ISQLSelect;
import com.servoy.j2db.query.Placeholder;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.query.SetCondition;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.SolutionScope;
import com.servoy.j2db.util.SafeArrayList;
import com.servoy.j2db.util.UUID;

/**
 * A real {@link FoundSetManager} on in memory data, without a client: the application is a mock that answers what the foundset code asks (the
 * solution, the flattened solution, the client id, a script engine with a solution scope, the event thread) and the data server keeps the in memory
 * datasets in a map and answers the queries from it, like the test client of the ngclient tests did. Call {@link #close()} when done.
 *
 * @author Servoy
 */
@SuppressWarnings("nls")
final class InMemFoundSetFixture
{
	private final Map<String, IDataSet> dataSets = new HashMap<>();
	private final FoundSetManager foundSetManager;

	/**
	 * @param solution a solution of {@link #newSolution(String)}, filled with what the test needs before the foundset manager starts
	 * @param topLevel the top level scope of the script engine, the parent of the solution scope
	 */
	InMemFoundSetFixture(Solution solution, Scriptable topLevel) throws RemoteException
	{
		FlattenedSolution flattened = new FlattenedSolution()
		{
			{
				setSolutionAndModules(solution.getName(), new Solution[] { solution });
			}
		};
		// like a client after it loaded the solution: relations and tables created later reach the persist index
		IPersistIndex index = PersistIndexCache.getPersistIndex(solution, null);
		solution.getChangeHandler().addIPersistListener((IItemChangeListener<IPersist>)index);

		IExecutingEnviroment scriptEngine = mock(IExecutingEnviroment.class);
		when(scriptEngine.getSolutionScope()).thenReturn(new SolutionScope(topLevel));

		IApplication application = mock(IApplication.class);
		when(application.getSolution()).thenReturn(solution);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		when(application.getClientID()).thenReturn("testclient");
		when(application.getScriptEngine()).thenReturn(scriptEngine);
		when(application.getSettings()).thenReturn(new Properties());
		when(application.haveRepositoryAccess()).thenReturn(Boolean.TRUE);
		when(application.getDataServer()).thenReturn(newDataServer());
		// the test thread is the event thread: what a foundset queues with invokeLater runs at once
		when(application.isEventDispatchThread()).thenReturn(Boolean.TRUE);
		doAnswer(invocation -> {
			((Runnable)invocation.getArgument(0)).run();
			return null;
		}).when(application).invokeLater(any(Runnable.class));

		foundSetManager = new FoundSetManager(application, new FoundSetManagerConfig(new Properties()), new SwingFoundSetFactory());
		when(application.getFoundSetManager()).thenReturn(foundSetManager);
		foundSetManager.init();
		// the flattened solution finds the tables of in memory datasources through the service provider
		J2DBGlobals.setServiceProvider(application);
	}

	/** a new empty solution in an in memory repository, whose create-new methods work */
	static Solution newSolution(String name) throws RepositoryException
	{
		Repository repository = new Repository();
		Solution solution = (Solution)repository.createNewRootObject(name, IRepository.SOLUTIONS, UUID.randomUUID());
		solution.setChangeHandler(new ChangeHandler(repository));
		return solution;
	}

	/** the server of the in memory datasources, as a server proxy of the solution */
	static IServer inMemServer() throws RemoteException, RepositoryException
	{
		IServer server = mock(IServer.class);
		when(server.getSettings()).thenReturn(ServerSettings.DEFAULT);
		when(server.isValid()).thenReturn(Boolean.TRUE);
		when(server.getProcedures()).thenReturn(Collections.emptySet());
		when(server.getTenantColumns()).thenReturn(Collections.emptyList());
		return server;
	}

	FoundSetManager getFoundSetManager()
	{
		return foundSetManager;
	}

	void close()
	{
		J2DBGlobals.setServiceProvider(null);
	}

	/** answers the calls the foundset code makes on the data server; any other call gets Mockito's default */
	private IDataServer newDataServer()
	{
		return mock(IDataServer.class, invocation -> {
			Object[] args = invocation.getArguments();
			switch (invocation.getMethod().getName())
			{
				case "insertDataSet" :
					return insertDataSet((IDataSet)args[1], (String)args[2], (String)args[3], (String[])args[7]);
				case "performUpdates" :
					return args[1];
				case "getSQLQuerySet" :
					QuerySet querySet = new QuerySet();
					querySet.setSelect(new QueryString("select from test", false));
					return querySet;
				case "performQuery" :
					return performQuery(args, invocation.getMethod().getParameterTypes());
				default :
					return Answers.RETURNS_DEFAULTS.answer(invocation);
			}
		});
	}

	private IDataServer.InsertResult insertDataSet(IDataSet set, String dataSource, String serverName, String[] pkNames)
	{
		dataSets.put(dataSource, set);
		Table table = new Table(serverName, serverName, true, ITable.TABLE, null, null);
		table.setDataSource(dataSource);
		for (int i = 0; i < set.getColumnCount(); i++)
		{
			Column column = new Column(table, set.getColumnNames()[i], ColumnType.getInstance(set.getColumnTypes()[i], 50, 50), true);
			table.addColumn(column);
			if (pkNames != null && Arrays.binarySearch(pkNames, column.getName()) >= 0)
			{
				column.setDatabasePK(true);
			}
		}
		return new IDataServer.InsertResult(table, new Object[0]);
	}

	private Object performQuery(Object[] args, Class< ? >[] parameterTypes)
	{
		if (args[3] instanceof QueryData[] queries)
		{
			return performRelatedQueries(queries);
		}
		ISQLSelect sqlSelect = null;
		for (Object arg : args)
		{
			if (arg instanceof ISQLSelect select)
			{
				sqlSelect = select;
			}
		}
		if (sqlSelect == null)
		{
			// a sql string: the datasource is not known, answer the first dataset
			return dataSets.values().iterator().next();
		}
		IDataSet set = dataSets.get(sqlSelect.getTable().getDataSource());
		// performQuery(client, server, transaction, select, types, filters, distinctInMemory, startRow, rowsToRetrieve, type) is the pk select
		boolean pkSelectSignature = parameterTypes.length == 10 && parameterTypes[9] == int.class;
		if (pkSelectSignature && sqlSelect instanceof QuerySelect select && select.getColumns().size() == 1)
		{
			int startRow = ((Integer)args[7]).intValue();
			int rowsToRetrieve = ((Integer)args[8]).intValue();
			int lastRow = Math.min(set.getRowCount(), startRow + rowsToRetrieve);
			BufferedDataSet pks = BufferedDataSetInternal.createBufferedDataSet(null, null, new SafeArrayList<Object[]>(0), lastRow < set.getRowCount());
			for (int i = startRow; i < lastRow; i++)
			{
				pks.addRow(new Object[] { set.getRow(i)[0] });
			}
			return pks;
		}
		return set;
	}

	/** the related foundset queries: the rows of the related dataset whose foreign key columns match the condition */
	private IDataSet[] performRelatedQueries(QueryData[] queries)
	{
		if (queries.length == 0)
		{
			return null;
		}
		IDataSet set = dataSets.get(queries[0].getSqlSelect().getTable().getDataSource());
		if (set == null)
		{
			return null;
		}
		List<String> columnNames = Arrays.asList(set.getColumnNames());
		IDataSet[] result = new IDataSet[queries.length];
		for (int i = 0; i < queries.length; i++)
		{
			result[i] = new BufferedDataSet();
			List<ISQLCondition> conditions = ((QuerySelect)queries[i].getSqlSelect()).getWhere().getAllConditions();
			SetCondition condition = (SetCondition)conditions.get(0);
			Object[][] values = (Object[][])((Placeholder)condition.getValues()).getValue();
			for (int row = 0; row < set.getRowCount(); row++)
			{
				boolean matches = true;
				for (int key = 0; matches && key < condition.getKeys().length; key++)
				{
					int columnIndex = columnNames.indexOf(condition.getKeys()[key].getColumnName());
					matches = set.getRow(row)[columnIndex].equals(values[key][0]);
				}
				if (matches)
				{
					result[i].addRow(set.getRow(row).clone());
				}
			}
		}
		return result;
	}

	/** an in memory repository holding one solution */
	private static final class Repository extends AbstractRepository
	{
		private RootObjectMetaData metaData;
		private IRootObject rootObject;

		Repository()
		{
			super(null);
		}

		@Override
		public IRootObject createNewRootObject(String name, int objectTypeId, UUID uuid) throws RepositoryException
		{
			metaData = createRootObjectMetaData(uuid, name, objectTypeId, 1, 1);
			rootObject = createRootObject(metaData);
			return rootObject;
		}

		@Override
		protected Collection<RootObjectMetaData> loadRootObjectMetaDatas()
		{
			return Arrays.asList(metaData);
		}

		@Override
		protected IRootObject loadRootObject(RootObjectMetaData romd, int releaseNumber)
		{
			return rootObject;
		}

		@Override
		protected ContentSpec loadContentSpec()
		{
			return StaticContentSpecLoader.getContentSpec();
		}

		@Override
		public void setUserProperties(int systemUserId, @SuppressWarnings("rawtypes") Map props)
		{
		}

		@Override
		public void setRootObjectActiveRelease(UUID rootObjectId, int releaseNumber)
		{
		}

		@Override
		public long[] getActiveRootObjectsLastModified(UUID[] rootObjectIds)
		{
			return null;
		}

		@Override
		public byte[] getMediaBlob(int blob_id)
		{
			return null;
		}

		@Override
		public Properties getUserProperties(int user_id)
		{
			return null;
		}

		@Override
		public void restoreObjectToCurrentRelease(IPersist persist)
		{
		}

		@Override
		public void updateRootObject(IRootObject root)
		{
		}
	}
}
