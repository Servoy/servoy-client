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
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.rmi.RemoteException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IPersistIndex;
import com.servoy.j2db.J2DBGlobals;
import com.servoy.j2db.PersistIndexCache;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.IItemChangeListener;
import com.servoy.j2db.persistence.IPersist;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.QuerySet;
import com.servoy.j2db.persistence.QueryString;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.persistence.ServerSettings;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.query.ISQLCondition;
import com.servoy.j2db.query.ISQLQuery;
import com.servoy.j2db.query.ISQLSelect;
import com.servoy.j2db.query.Placeholder;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.query.SetCondition;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.SolutionScope;
import com.servoy.j2db.testutils.InMemRepository;
import com.servoy.j2db.util.SafeArrayList;
import com.servoy.j2db.util.ServoyException;

/**
 * A real {@link FoundSetManager} on in memory data, without a client: the
 * application is a mock that answers what the foundset code asks (the solution,
 * the flattened solution, the client id, a script engine with a solution scope,
 * the event thread) and the data server keeps the in memory datasets in a map
 * and answers the queries from it, like the test client of the ngclient tests
 * did. Call {@link #close()} when done.
 *
 * @author Servoy
 */
@SuppressWarnings("nls")
public final class InMemFoundSetFixture {
	private final Map<String, IDataSet> dataSets = new HashMap<>();
	private final java.util.Map<String, Table> tables = new java.util.HashMap<>();
	/**
	 * what performUpdates answers for the statements, by default the statements
	 * themselves (every statement succeeds)
	 */
	private java.util.function.Function<ISQLStatement[], Object[]> updatesAnswer = statements -> statements;
	/** what performCustomQuery answers, by default nothing (null) */
	private java.util.function.Function<Object[], IDataSet> customQueryAnswer = args -> null;
	/**
	 * what performQuery and insertQueryResult answer for a select, null for the
	 * default answer from the in memory datasets
	 */
	private java.util.function.Function<ISQLSelect, IDataSet> queryAnswer = select -> null;
	/**
	 * what acquireLocks answers, given the pk hash keys to lock; by default the
	 * locks are refused (null)
	 */
	private java.util.function.Function<java.util.Set<?>, IDataSet> locksAnswer = ids -> null;
	/** what releaseLocks answers, by default true */
	private boolean releaseLocksAnswer = true;
	private final FoundSetManager foundSetManager;

	/**
	 * @param solution a solution of {@link #newSolution(String)}, filled with what
	 *                 the test needs before the foundset manager starts
	 * @param topLevel the top level scope of the script engine, the parent of the
	 *                 solution scope
	 */
	public InMemFoundSetFixture(Solution solution, Scriptable topLevel) throws RemoteException {
		this(solution, topLevel, new Properties());
	}

	/**
	 * @param settings the settings of the foundset manager configuration, like
	 *                 servoy.foundset.statementBatching
	 */
	public InMemFoundSetFixture(Solution solution, Scriptable topLevel, Properties settings) throws RemoteException {
		FlattenedSolution flattened = new FlattenedSolution() {
			{
				setSolutionAndModules(solution.getName(), new Solution[] { solution });
			}
		};
		// like a client after it loaded the solution: relations and tables created
		// later reach the persist index
		IPersistIndex index = PersistIndexCache.getPersistIndex(solution, null);
		solution.getChangeHandler().addIPersistListener((IItemChangeListener<IPersist>) index);

		IExecutingEnviroment scriptEngine = mock(IExecutingEnviroment.class);
		when(scriptEngine.getSolutionScope()).thenReturn(new SolutionScope(topLevel));

		// the data server is stubbed before it is given to the stubbing of the application
		IDataServer dataServer = newDataServer();
		IApplication application = mock(IApplication.class);
		when(application.getSolution()).thenReturn(solution);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		when(application.getClientID()).thenReturn("testclient");
		when(application.getScriptEngine()).thenReturn(scriptEngine);
		when(application.getSettings()).thenReturn(new Properties());
		when(application.haveRepositoryAccess()).thenReturn(Boolean.TRUE);
		when(application.getDataServer()).thenReturn(dataServer);
		// the test thread is the event thread: what a foundset queues with invokeLater
		// runs at once
		when(application.isEventDispatchThread()).thenReturn(Boolean.TRUE);
		doAnswer(invocation -> {
			((Runnable) invocation.getArgument(0)).run();
			return null;
		}).when(application).invokeLater(any(Runnable.class));

		foundSetManager = new FoundSetManager(application, new FoundSetManagerConfig(settings),
				new SwingFoundSetFactory());
		when(application.getFoundSetManager()).thenReturn(foundSetManager);
		foundSetManager.init();
		// the flattened solution finds the tables of in memory datasources through the
		// service provider
		J2DBGlobals.setServiceProvider(application);
	}

	/**
	 * a new empty solution in an in memory repository, whose create-new methods
	 * work
	 */
	public static Solution newSolution(String name) throws RepositoryException {
		return InMemRepository.newSolution(name);
	}

	/**
	 * the server of the in memory datasources, as a server proxy of the solution
	 */
	public static IServer inMemServer() throws RemoteException, RepositoryException {
		IServer server = mock(IServer.class);
		when(server.getSettings()).thenReturn(ServerSettings.DEFAULT);
		when(server.isValid()).thenReturn(Boolean.TRUE);
		when(server.getProcedures()).thenReturn(Collections.emptySet());
		when(server.getTenantColumns()).thenReturn(Collections.emptyList());
		return server;
	}

	/**
	 * @param answer the dataset the data server answers on performCustomQuery,
	 *               given the arguments of that call
	 */
	void answerCustomQueryWith(java.util.function.Function<Object[], IDataSet> answer) {
		customQueryAnswer = answer;
	}

	/**
	 * @param answer what the data server answers on performUpdates: per statement
	 *               an exception for a failed one, or anything else for a succeeded
	 *               one; it may also throw to fail the whole call
	 */
	/**
	 * @param answer the dataset the data server answers on performQuery and
	 *               insertQueryResult for a select, or null for the default answer
	 */
	void answerQueryWith(java.util.function.Function<ISQLSelect, IDataSet> answer) {
		queryAnswer = answer;
	}

	/**
	 * @param answer the dataset of locked rows the data server answers on
	 *               acquireLocks for the pk hash keys, or null to refuse the locks
	 */
	void answerLocksWith(java.util.function.Function<java.util.Set<?>, IDataSet> answer) {
		locksAnswer = answer;
	}

	/** @param released what the data server answers on releaseLocks */
	void answerReleaseLocksWith(boolean released) {
		releaseLocksAnswer = released;
	}

	public void answerUpdatesWith(java.util.function.Function<ISQLStatement[], Object[]> answer) {
		updatesAnswer = answer;
	}

	/**
	 * Replaces the mocked script engine of the client with a real
	 * {@link com.servoy.j2db.scripting.ScriptEngine}: its solution scope with
	 * application, databaseManager, forms, scopes and the other top level objects,
	 * which compiles and runs the methods of the solution. Call it within a rhino
	 * Context.
	 *
	 * @return the script engine the client now has
	 */
	public com.servoy.j2db.scripting.ScriptEngine useRealScriptEngine() {
		IApplication application = (IApplication) foundSetManager.getApplication();
		when(application.getRuntimeProperties()).thenReturn(new java.util.HashMap<>());
		when(application.isSolutionLoaded()).thenReturn(Boolean.TRUE);
		when(application.getClientInfo()).thenReturn(new ClientInfo());
		when(application.getEventsManager()).thenReturn(new com.servoy.j2db.EventsManager(application));
		com.servoy.j2db.scripting.ScriptEngine engine = new com.servoy.j2db.scripting.ScriptEngine(application);
		when(application.getScriptEngine()).thenReturn(engine);
		return engine;
	}

	public FoundSetManager getFoundSetManager() {
		return foundSetManager;
	}

	public void close() {
		J2DBGlobals.setServiceProvider(null);
	}

	/**
	 * answers the calls the foundset code makes on the data server, each overload
	 * by its signature; any other call gets Mockito's default
	 */
	@SuppressWarnings("unchecked")
	private IDataServer newDataServer() {
		IDataServer server = mock(IDataServer.class);
		try {
			doAnswer(invocation -> {
				if (invocation.getArgument(4) != null && tables.containsKey(invocation.getArgument(2))) {
					// appending to an existing in memory table: add the rows
					return appendDataSet(invocation.getArgument(1), invocation.getArgument(2));
				}
				return insertDataSet(invocation.getArgument(1), invocation.getArgument(2), invocation.getArgument(3),
						invocation.getArgument(7));
			}).when(server).insertDataSet(nullable(String.class), any(IDataSet.class), nullable(String.class),
					nullable(String.class), nullable(String.class), nullable(String.class),
					nullable(ColumnType[].class), nullable(String[].class), nullable(HashMap.class));
			doAnswer(invocation -> locksAnswer.apply(invocation.<java.util.Set<?>> getArgument(3))).when(server)
					.acquireLocks(nullable(String.class), nullable(String.class), nullable(String.class),
							nullable(java.util.Set.class), nullable(QuerySelect.class), nullable(String.class),
							nullable(ArrayList.class), anyInt());
			doAnswer(invocation -> Boolean.valueOf(releaseLocksAnswer)).when(server).releaseLocks(
					nullable(String.class), nullable(String.class), nullable(String.class),
					nullable(java.util.Set.class));
			doAnswer(invocation -> updatesAnswer.apply(invocation.getArgument(1))).when(server)
					.performUpdates(nullable(String.class), nullable(ISQLStatement[].class));
			doAnswer(invocation -> customQueryAnswer.apply(invocation.getArguments())).when(server)
					.performCustomQuery(nullable(String.class), nullable(String.class), nullable(String.class),
							nullable(String.class), nullable(ISQLSelect.class), nullable(ArrayList.class), anyInt(),
							anyInt());
			doAnswer(invocation -> customQueryAnswer.apply(invocation.getArguments())).when(server)
					.performCustomQuery(nullable(String.class), nullable(String.class), nullable(String.class),
							nullable(String.class), nullable(ISQLSelect.class), nullable(ArrayList.class), anyInt(),
							anyInt(), anyInt());
			doAnswer(invocation -> {
				QuerySet querySet = new QuerySet();
				querySet.setSelect(new QueryString("select from test", false));
				return querySet;
			}).when(server).getSQLQuerySet(nullable(String.class), nullable(ISQLQuery.class),
					nullable(ArrayList.class), anyInt(), anyInt(), anyBoolean(), anyBoolean());
			doAnswer(invocation -> {
				IDataSet result = queryAnswer.apply(invocation.getArgument(3));
				return result == null ? null
						: insertDataSet(result, invocation.getArgument(9), invocation.getArgument(10),
								invocation.getArgument(14)).getTable();
			}).when(server).insertQueryResult(nullable(String.class), nullable(String.class), nullable(String.class),
					nullable(ISQLSelect.class), nullable(ArrayList.class), anyBoolean(), anyInt(), anyInt(), anyInt(),
					nullable(String.class), nullable(String.class), nullable(String.class), nullable(String.class),
					nullable(ColumnType[].class), nullable(String[].class));

			// performQuery with a select; only the overload with a type is the pk select
			doAnswer(invocation -> performSelect(invocation.getArgument(3), false, 0, 0)).when(server).performQuery(
					nullable(String.class), nullable(String.class), nullable(String.class), nullable(ISQLSelect.class),
					nullable(ColumnType[].class), nullable(ArrayList.class), anyBoolean(), anyInt(), anyInt());
			doAnswer(invocation -> performSelect(invocation.getArgument(3), true, invocation.<Integer> getArgument(7),
					invocation.<Integer> getArgument(8))).when(server).performQuery(nullable(String.class),
							nullable(String.class), nullable(String.class), nullable(ISQLSelect.class),
							nullable(ColumnType[].class), nullable(ArrayList.class), anyBoolean(), anyInt(), anyInt(),
							anyInt());
			doAnswer(invocation -> performSelect(invocation.getArgument(3), false, 0, 0)).when(server).performQuery(
					nullable(String.class), nullable(String.class), nullable(String.class), nullable(ISQLSelect.class),
					nullable(ColumnType[].class), nullable(ArrayList.class), anyBoolean(), anyInt(), anyInt(),
					anyInt(), nullable(ITrackingSQLStatement.class));
			doAnswer(invocation -> performSelect(invocation.getArgument(3), false, 0, 0)).when(server).performQuery(
					nullable(String.class), nullable(String.class), nullable(String.class), nullable(ISQLSelect.class),
					nullable(ColumnType[].class), nullable(ArrayList.class), anyBoolean(), anyInt(), anyInt(),
					anyBoolean());
			// performQuery with a sql string: the datasource is not known, answer the first dataset
			doAnswer(invocation -> dataSets.values().iterator().next()).when(server).performQuery(
					nullable(String.class), nullable(String.class), nullable(String.class), nullable(String.class),
					nullable(String.class), nullable(Object[].class), anyInt(), anyInt());
			doAnswer(invocation -> dataSets.values().iterator().next()).when(server).performQuery(
					nullable(String.class), nullable(String.class), nullable(String.class), nullable(String.class),
					nullable(String.class), nullable(Object[].class), anyInt(), anyInt(), anyInt());
			doAnswer(invocation -> dataSets.values().iterator().next()).when(server).performQuery(
					nullable(String.class), nullable(String.class), nullable(String.class), nullable(String.class),
					nullable(String.class), nullable(Object[].class), anyInt(), anyInt(), anyBoolean());
			doAnswer(invocation -> performRelatedQueries(invocation.getArgument(3))).when(server).performQuery(
					nullable(String.class), nullable(String.class), nullable(String.class),
					nullable(QueryData[].class));
		} catch (ServoyException e) {
			// stubbing never calls the server, so this cannot happen
			throw new IllegalStateException(e);
		}
		return server;
	}

	private IDataServer.InsertResult appendDataSet(IDataSet set, String dataSource) {
		IDataSet existing = dataSets.get(dataSource);
		for (int i = 0; i < set.getRowCount(); i++) {
			existing.addRow(set.getRow(i));
		}
		return new IDataServer.InsertResult(tables.get(dataSource), new Object[0]);
	}

	private IDataServer.InsertResult insertDataSet(IDataSet set, String dataSource, String serverName,
			String[] pkNames) {
		dataSets.put(dataSource, set);
		// like the real in memory tables, each one has its own name
		Table table = new Table(serverName, "mem_" + dataSource.substring(dataSource.indexOf(':') + 1), true,
				ITable.TABLE, null, null);
		table.setDataSource(dataSource);
		tables.put(dataSource, table);
		for (int i = 0; i < set.getColumnCount(); i++) {
			Column column = new Column(table, set.getColumnNames()[i],
					ColumnType.getInstance(set.getColumnTypes()[i], 50, 50), true);
			table.addColumn(column);
			if (pkNames != null && Arrays.binarySearch(pkNames, column.getName()) >= 0) {
				column.setDatabasePK(true);
			}
		}
		return new IDataServer.InsertResult(table, new Object[0]);
	}

	private IDataSet performSelect(ISQLSelect sqlSelect, boolean pkSelectSignature, int startRow, int rowsToRetrieve) {
		IDataSet answered = sqlSelect == null ? null : queryAnswer.apply(sqlSelect);
		if (answered != null) {
			return answered;
		}
		IDataSet set = dataSets.get(sqlSelect.getTable().getDataSource());
		// the performQuery overload with a type is the pk select
		if (pkSelectSignature && sqlSelect instanceof QuerySelect select && select.getColumns().size() == 1) {
			int lastRow = Math.min(set.getRowCount(), startRow + rowsToRetrieve);
			BufferedDataSet pks = BufferedDataSetInternal.createBufferedDataSet(null, null,
					new SafeArrayList<Object[]>(0), lastRow < set.getRowCount());
			for (int i = startRow; i < lastRow; i++) {
				pks.addRow(new Object[] { set.getRow(i)[0] });
			}
			return pks;
		}
		return set;
	}

	/**
	 * the related foundset queries: the rows of the related dataset whose foreign
	 * key columns match the condition
	 */
	private IDataSet[] performRelatedQueries(QueryData[] queries) {
		if (queries.length == 0) {
			return null;
		}
		IDataSet set = dataSets.get(queries[0].getSqlSelect().getTable().getDataSource());
		if (set == null) {
			return null;
		}
		List<String> columnNames = Arrays.asList(set.getColumnNames());
		IDataSet[] result = new IDataSet[queries.length];
		for (int i = 0; i < queries.length; i++) {
			result[i] = new BufferedDataSet();
			List<ISQLCondition> conditions = ((QuerySelect) queries[i].getSqlSelect()).getWhere().getAllConditions();
			SetCondition condition = (SetCondition) conditions.get(0);
			Object[][] values = (Object[][]) ((Placeholder) condition.getValues()).getValue();
			for (int row = 0; row < set.getRowCount(); row++) {
				boolean matches = true;
				for (int key = 0; matches && key < condition.getKeys().length; key++) {
					int columnIndex = columnNames.indexOf(condition.getKeys()[key].getColumnName());
					matches = set.getRow(row)[columnIndex].equals(values[key][0]);
				}
				if (matches) {
					result[i].addRow(set.getRow(row).clone());
				}
			}
		}
		return result;
	}
}
