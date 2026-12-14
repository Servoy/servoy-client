package com.servoy.j2db.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.dataprocessing.IDataServer;
import com.servoy.j2db.dataprocessing.IDataSet;
import com.servoy.j2db.dataprocessing.ISQLStatement;
import com.servoy.j2db.dataprocessing.QueryData;
import com.servoy.j2db.persistence.QuerySet;
import com.servoy.j2db.persistence.QueryString;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.query.ISQLSelect;
import com.servoy.j2db.query.ISQLUpdate;
import com.servoy.j2db.query.QuerySelect;

class ProfileDataServerTest
{
	private IDataServer delegate;
	private ProfileDataServer server;
	private final List<DataCallProfileData> recorded = new ArrayList<>();

	@BeforeEach
	void setUp()
	{
		delegate = mock(IDataServer.class);
		server = new ProfileDataServer(delegate);
		server.addDataCallListener(recorded::add);
	}

	private QuerySet querySet(String sql)
	{
		QuerySet set = new QuerySet();
		set.setSelect(new QueryString(sql, new Object[][] { { 1, "a" } }, false));
		return set;
	}

	@Test
	void sqlStringQueryIsDelegatedAndRecorded() throws Exception
	{
		IDataSet result = mock(IDataSet.class);
		when(delegate.performQuery("c", "srv", "drv", "tid", "select 1", new Object[] { 5 }, 0, 10)).thenReturn(result);

		assertEquals(result, server.performQuery("c", "srv", "drv", "tid", "select 1", new Object[] { 5 }, 0, 10));

		assertEquals(1, recorded.size());
		DataCallProfileData data = recorded.get(0);
		assertEquals("Query", data.getName());
		assertEquals("srv", data.getDatasource());
		assertEquals("select 1", data.getQuery());
		assertEquals("tid", data.getTransactionId());
		assertEquals("[5]", data.getArgumentString());
	}

	@Test
	void typedQueryNameContainsTypeString() throws Exception
	{
		server.performQuery("c", "srv", "drv", "tid", "select 1", new Object[] { 5, 6 }, 0, 10, IDataServer.RAW_QUERY);
		assertEquals("Query[Raw SQL]", recorded.get(0).getName());
		assertEquals("[5,6]", recorded.get(0).getArgumentString());
	}

	@Test
	void updateIdleTimestampQueryIsRecorded() throws Exception
	{
		server.performQuery("c", "srv", "drv", "tid", "select 2", null, 0, 10, true);
		assertEquals("select 2", recorded.get(0).getQuery());
		assertNull(recorded.get(0).getArgumentString());
	}

	@Test
	void selectQueryUsesGeneratedSql() throws Exception
	{
		ISQLSelect select = mock(ISQLSelect.class);
		when(delegate.getSQLQuerySet(eq("srv"), eq(select), any(), anyInt(), anyInt(), anyBoolean(), anyBoolean())).thenReturn(querySet("generated"));

		server.performQuery("c", "srv", "tid", select, null, null, false, 0, 10);
		server.performQuery("c", "srv", "tid", select, null, null, false, 0, 10, IDataServer.CUSTOM_QUERY);
		server.performQuery("c", "srv", "tid", select, null, null, false, 0, 10, true);

		assertEquals(3, recorded.size());
		assertEquals("generated", recorded.get(0).getQuery());
		assertEquals("Query", recorded.get(0).getName());
		assertEquals("Query[Custom]", recorded.get(1).getName());
		assertEquals("Query", recorded.get(2).getName());
		assertEquals("[1,a]", recorded.get(0).getArgumentString());
	}

	@Test
	void customQueriesAreRecorded() throws Exception
	{
		ISQLSelect select = mock(ISQLSelect.class);
		when(delegate.getSQLQuerySet(eq("srv"), eq(select), any(), anyInt(), anyInt(), anyBoolean(), anyBoolean())).thenReturn(querySet("custom"));

		server.performCustomQuery("c", "srv", "drv", "tid", select, null, 0, 10);
		server.performCustomQuery("c", "srv", "drv", "tid", select, null, 0, 10, 30);
		server.loadCustomQuery("c", "srv", "drv", "tid", select, null, 0, 10, null);

		assertEquals(3, recorded.size());
		recorded.forEach(d -> assertEquals("custom", d.getQuery()));
	}

	@Test
	void combinedQueryIsRecordedPerQuery() throws Exception
	{
		ISQLSelect select = mock(ISQLSelect.class);
		when(delegate.getSQLQuerySet(eq("srv"), eq(select), any(), anyInt(), anyInt(), anyBoolean(), anyBoolean())).thenReturn(querySet("combined"));
		QueryData q1 = new QueryData(select, null, false, 0, 10, IDataServer.RAW_QUERY, null);
		QueryData q2 = new QueryData(select, null, false, 0, 10, IDataServer.CUSTOM_QUERY, null);

		server.performQuery("c", "srv", "tid", new QueryData[] { q1, q2 });

		assertEquals(2, recorded.size());
		assertEquals("Raw SQL Combined Query[0/2]", recorded.get(0).getName());
		assertEquals("Custom Combined Query[1/2]", recorded.get(1).getName());
	}

	@Test
	void locksAreRecordedWithTableName() throws Exception
	{
		Set<Object> keys = new HashSet<>();
		keys.add("k1");
		when(delegate.releaseLocks("c", "srv", "tbl", keys)).thenReturn(true);

		assertTrue(server.releaseLocks("c", "srv", "tbl", keys));
		server.acquireLocks("c", "srv", "tbl", keys, (QuerySelect)null, "tid", null, 5);

		assertEquals("Lock Released", recorded.get(0).getName());
		assertEquals("srv.tbl", recorded.get(0).getDatasource());
		assertEquals("Lock Aquired", recorded.get(1).getName());
		assertNull(recorded.get(1).getQuery());
		assertEquals("[k1]", recorded.get(1).getArgumentString());
	}

	@Test
	void sqlStatementsAreRecorded() throws Exception
	{
		server.createSQLStatement(1, "srv", "tbl", null, "tid", "update x", new Object[] { 1 });
		assertEquals("update x", recorded.get(0).getQuery());

		ISQLUpdate update = mock(ISQLUpdate.class);
		QuerySet set = new QuerySet();
		set.setUpdates(List.of(new QueryString("upd1", new Object[][] { { 9 } }, false), new QueryString("upd2", false)));
		when(delegate.getSQLQuerySet(eq("srv"), eq(update), any(), anyInt(), anyInt(), anyBoolean(), anyBoolean())).thenReturn(set);
		server.createSQLStatement(1, "srv", "tbl", null, "tid", update, null);
		assertEquals(3, recorded.size());
		assertEquals("Update", recorded.get(1).getName());
		assertEquals("upd2", recorded.get(2).getQuery());
	}

	@Test
	void performUpdatesRecordsEachUpdate() throws Exception
	{
		ISQLUpdate update = mock(ISQLUpdate.class);
		ISQLStatement statement = mock(ISQLStatement.class);
		when(statement.getServerName()).thenReturn("srv");
		when(statement.getTableName()).thenReturn("tbl");
		when(statement.getTransactionID()).thenReturn("tid");
		when(statement.getUpdate()).thenReturn(update);
		QuerySet set = new QuerySet();
		set.setUpdates(List.of(new QueryString("upd", false)));
		when(delegate.getSQLQuerySet(eq("srv"), eq(update), any(), anyInt(), anyInt(), anyBoolean(), anyBoolean())).thenReturn(set);
		Object[] result = { "ok" };
		when(delegate.performUpdates(eq("c"), any())).thenReturn(result);

		assertEquals(result, server.performUpdates("c", new ISQLStatement[] { statement }));

		assertEquals("srv.tbl", recorded.get(0).getDatasource());
		assertEquals("tid", recorded.get(0).getTransactionId());
	}

	@Test
	void transactionAndSequenceCallsAreRecorded() throws Exception
	{
		when(delegate.startTransaction("c", "srv")).thenReturn("t1");
		assertEquals("t1", server.startTransaction("c", "srv"));
		server.endTransactions("c", new String[] { "t1", "t2" }, true);
		server.getNextSequence("srv", "tbl", "col", null, null);
		server.dropTemporaryTable("c", "srv", "tmp");
		server.deleteFromDataSet("c", null, "srv", "tbl", "tid");
		server.insertDataSet("c", null, "db:/srv/tbl", "srv", "tbl", "tid", null, null, null);

		assertEquals("StartTransaction", recorded.get(0).getName());
		assertEquals("EndTransactions", recorded.get(1).getName());
		assertEquals("[t1, t2]", recorded.get(1).getTransactionId());
		assertEquals("GetSequence", recorded.get(2).getName());
		assertEquals("srv.tbl", recorded.get(2).getDatasource());
		assertEquals("DropTempTable", recorded.get(3).getName());
		assertEquals("DeleteFromDataset", recorded.get(4).getName());
		assertEquals("FillDataSource", recorded.get(5).getName());
	}

	@Test
	void callIsRecordedEvenWhenDelegateFails() throws Exception
	{
		when(delegate.startTransaction("c", "srv")).thenThrow(new RepositoryException("boom"));

		assertThrows(RepositoryException.class, () -> server.startTransaction("c", "srv"));
		assertEquals(1, recorded.size());
	}

	@Test
	void removedListenerIsNotInformedAndOnlyLastListenerReceives() throws Exception
	{
		List<DataCallProfileData> other = new ArrayList<>();
		IDataCallListener otherListener = other::add;
		server.addDataCallListener(otherListener);
		server.dropTemporaryTable("c", "srv", "t");
		assertEquals(0, recorded.size());
		assertEquals(1, other.size());

		server.removeDataCallListener(otherListener);
		server.dropTemporaryTable("c", "srv", "t");
		assertEquals(1, recorded.size());
		verify(delegate, org.mockito.Mockito.times(2)).dropTemporaryTable("c", "srv", "t");
	}

	@Test
	void noListenerMeansNoRecording() throws Exception
	{
		ProfileDataServer plain = new ProfileDataServer(delegate);
		plain.dropTemporaryTable("c", "srv", "t");
		assertEquals(0, recorded.size());
	}
}
