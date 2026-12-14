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

import static com.servoy.base.query.IQueryConstants.LEFT_OUTER_JOIN;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.json.JSONObject;
import org.json.JSONWriter;
import org.junit.jupiter.api.Test;
import org.sablo.InMemPackageReader;
import org.sablo.websocket.utils.JSONUtils.EmbeddableJSONWriter;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.IFoundSetInternal;
import com.servoy.j2db.dataprocessing.IRecordInternal;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.server.ngclient.property.AbstractSolutionTest;
import com.servoy.j2db.server.ngclient.property.types.FoundsetReferencePropertyTypeOld;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Behaviour tests of the deprecated "$foundsetManager" server service of {@link NGFoundSetManager} on a test client with
 * in-memory data: the client refers to a foundset by the hash of the old foundsetref property type.
 */
@SuppressWarnings({ "nls", "deprecation" })
class NGFoundSetManagerTest extends AbstractSolutionTest
{
	@Override
	protected InMemPackageReader getTestComponents() throws IOException
	{
		return null;
	}

	@Override
	protected void fillTestSolution() throws ServoyException
	{
	}

	@Override
	protected void setupData() throws ServoyException
	{
		BufferedDataSet ds = new BufferedDataSet(new String[] { "orderid", "customer" }, new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		ds.addRow(new Object[] { Integer.valueOf(1), "Alice" });
		ds.addRow(new Object[] { Integer.valueOf(2), "Bob" });
		client.getFoundSetManager().insertToDataSource("orders", ds, null, new WrappedObjectReference<String[]>(new String[] { "orderid" }), true, false);

		// the foreign key is the second column, as the fake related query of TestNGClient assumes
		ds = new BufferedDataSet(new String[] { "lineid", "orderid" }, new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER });
		ds.addRow(new Object[] { Integer.valueOf(11), Integer.valueOf(1) });
		ds.addRow(new Object[] { Integer.valueOf(12), Integer.valueOf(1) });
		ds.addRow(new Object[] { Integer.valueOf(21), Integer.valueOf(2) });
		client.getFoundSetManager().insertToDataSource("relatedTableLines", ds, null, new WrappedObjectReference<String[]>(new String[] { "lineid" }), true,
			false);

		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<String, IServer>();
		serverProxies.put("_sv_inmem", DUMMY_ISERVER);
		solution.setServerProxies(serverProxies);

		// NOTE: the fake perform query of the test data server (TestNGClient) only answers related queries on mem:relatedTable* and expects the foreign column as the second column of the datasource
		Relation relation = solution.createNewRelation(validator, "orders_to_lines", "mem:orders", "mem:relatedTableLines", LEFT_OUTER_JOIN);
		Column primaryColumn = ((Table)client.getFoundSetManager().getTable(relation.getPrimaryDataSource())).getColumn("orderid");
		Column foreignColumn = ((Table)client.getFoundSetManager().getTable(relation.getForeignDataSource())).getColumn("orderid");
		relation.createNewRelationItem(client.getFoundSetManager(), primaryColumn, IBaseSQLCondition.EQUALS_OPERATOR, foreignColumn);
	}

	private NGFoundSetManager manager()
	{
		return (NGFoundSetManager)client.getFoundSetManager();
	}

	private IFoundSetInternal orders() throws ServoyException
	{
		IFoundSetInternal foundset = client.getFoundSetManager().getSharedFoundSet("mem:orders");
		foundset.loadAllRecords();
		return foundset;
	}

	private static String hashOf(IFoundSetInternal foundset)
	{
		StringWriter sw = new StringWriter();
		FoundsetReferencePropertyTypeOld.INSTANCE.toJSON(new JSONWriter(sw), null, foundset, null, null);
		return new JSONObject(sw.toString()).getString("foundsethash");
	}

	@SuppressWarnings("unchecked")
	private List<Map<String, Object>> clientFoundsets()
	{
		return (List<Map<String, Object>>)client.getWebsocketSession().getClientService("foundset_manager").getProperty("foundsets");
	}

	@Test
	void updateFoundSetRowSetsTheValueOfTheRecord() throws Exception
	{
		IFoundSetInternal orders = orders();
		String rowid = orders.getRecord(1).getPKHashKey();

		Object result = manager().executeMethod("updateFoundSetRow",
			new JSONObject().put("foundsethash", hashOf(orders)).put("rowid", rowid).put("dataproviderid", "customer").put("value", "Carol"));

		assertAll(
			() -> assertEquals(Boolean.TRUE, result),
			() -> assertEquals("Carol", orders.getRecord(1).getValue("customer")));
	}

	@Test
	void updateOfAnUnknownRowDoesNothing() throws Exception
	{
		IFoundSetInternal orders = orders();

		assertNull(manager().executeMethod("updateFoundSetRow",
			new JSONObject().put("foundsethash", hashOf(orders)).put("rowid", "nope").put("dataproviderid", "customer").put("value", "Carol")));
		assertEquals("Alice", orders.getRecord(0).getValue("customer"));
	}

	@Test
	void relatedFoundSetHashRefersToTheRelatedFoundset() throws Exception
	{
		IFoundSetInternal orders = orders();
		String rowid = orders.getRecord(0).getPKHashKey();

		Object result = manager().executeMethod("getRelatedFoundSetHash",
			new JSONObject().put("foundsethash", hashOf(orders)).put("rowid", rowid).put("relation", "orders_to_lines"));

		EmbeddableJSONWriter writer = assertInstanceOf(EmbeddableJSONWriter.class, result);
		JSONObject json = new JSONObject(writer.toJSONString());
		IFoundSetInternal related = FoundsetReferencePropertyTypeOld.INSTANCE.fromJSON(json, null, null, null, null);
		assertAll(
			() -> assertEquals("mem:relatedTableLines", json.getString("foundsetdatasource")),
			() -> assertSame(orders.getRecord(0).getRelatedFoundSet("orders_to_lines"), related),
			() -> assertEquals(2, related.getSize()));
	}

	@Test
	void relatedFoundSetHashOfAnUnknownRowIsNull() throws Exception
	{
		assertNull(manager().executeMethod("getRelatedFoundSetHash",
			new JSONObject().put("foundsethash", hashOf(orders())).put("rowid", "nope").put("relation", "orders_to_lines")));
	}

	@Test
	void getFoundSetAddsTheFoundsetOnceToTheClientService() throws Exception
	{
		IFoundSetInternal orders = orders();
		String hash = hashOf(orders);
		JSONObject args = new JSONObject().put("foundsethash", hash).put("dataproviders", new JSONObject().put("customer", "customer"))
			.put("childrelation", "orders_to_lines");

		manager().executeMethod("getFoundSet", args);
		manager().executeMethod("getFoundSet", new JSONObject(args.toString()));

		List<Map<String, Object>> foundsets = clientFoundsets();
		assertNotNull(foundsets);
		IRecordInternal alice = "Alice".equals(orders.getRecord(0).getValue("customer")) ? orders.getRecord(0) : orders.getRecord(1);
		Map<String, Object> info = foundsets.get(0);
		JSONObject childRelationInfo = (JSONObject)info.get("childrelationinfo");
		assertAll(
			() -> assertEquals(1, foundsets.size(), "the same foundset with the same dataproviders is added once"),
			() -> assertEquals(hash, info.get("foundsethash")),
			() -> assertEquals(List.of("customer"), info.get("dataproviders")),
			() -> assertEquals("orders_to_lines", childRelationInfo.getString("name")),
			() -> assertEquals(2, childRelationInfo.getInt(alice.getPKHashKey()), "Alice has two lines"));
	}

	@Test
	void foundsetsCanBeRemovedFromTheCache() throws Exception
	{
		IFoundSetInternal orders = orders();
		String hash = hashOf(orders);
		manager().executeMethod("getFoundSet", new JSONObject().put("foundsethash", hash).put("dataproviders", new JSONObject().put("customer", "")));
		assertEquals(1, clientFoundsets().size());

		manager().executeMethod("removeFoundSetFromCache", new JSONObject().put("foundsethash", hash));
		assertEquals(0, clientFoundsets().size());

		manager().executeMethod("getFoundSet", new JSONObject().put("foundsethash", hash).put("dataproviders", new JSONObject().put("customer", "")));
		manager().executeMethod("removeFoundSetsFromCache", new JSONObject());
		assertEquals(0, clientFoundsets().size());
	}

	@Test
	void unknownMethodReturnsNull() throws Exception
	{
		assertNull(manager().executeMethod("noSuchMethod", new JSONObject()));
	}
}
