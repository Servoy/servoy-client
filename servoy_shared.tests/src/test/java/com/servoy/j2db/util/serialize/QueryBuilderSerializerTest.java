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

package com.servoy.j2db.util.serialize;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ConcurrentHashMap;

import org.jabsorb.serializer.UnmarshallException;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.querybuilder.impl.QBSelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * A query builder query to and from json ({@link QueryBuilderSerializer},
 * through {@link JSONSerializerWrapper}): the query is written as xml with its
 * datasource and alias, and read back as the same query when a database manager
 * gives the query factory; without one, or for a class that is not a query, it
 * is refused.
 */
@SuppressWarnings("nls")
class QueryBuilderSerializerTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet items = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		items.addRow(new Object[] { Integer.valueOf(1), "bolt" });
		fsm.insertToDataSource("items", items, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private QBSelect query() throws Exception {
		QBSelect query = (QBSelect) fsm.getQueryFactory().createSelect("mem:items", "i");
		query.result().add("name");
		query.where().add(query.getColumn("pk").gt(Integer.valueOf(0)));
		return query;
	}

	@Test
	void aQueryIsWrittenAsXmlWithItsDatasourceAndAlias() throws Exception {
		JSONObject json = (JSONObject) new JSONSerializerWrapper(false).toJSON(query());
		assertEquals(QBSelect.class.getName(), json.getString("javaClass"));
		assertEquals("mem:items", json.getString("datasource"));
		assertEquals("i", json.getString("alias"));
		assertTrue(json.getString("query").startsWith("<QuerySelect"), json.getString("query"));
	}

	@Test
	void aQueryIsReadBackAsTheSameQuery() throws Exception {
		QBSelect original = query();
		JSONSerializerWrapper wrapper = new JSONSerializerWrapper(false);
		String json = wrapper.toJSON(original).toString();
		QBSelect read = assertInstanceOf(QBSelect.class, wrapper.fromJSON(fsm, json));
		assertNotSame(original, read);
		assertEquals("mem:items", read.getDataSource());
		assertEquals("i", read.getTableAlias());
		QuerySelect originalQuery = original.getQuery(false);
		QuerySelect readQuery = read.getQuery(false);
		assertEquals(originalQuery.getColumns().size(), readQuery.getColumns().size());
		assertEquals(originalQuery.getWhere().toString(), readQuery.getWhere().toString(), "the same condition");
	}

	@Test
	void withoutADatabaseManagerAQueryCannotBeRead() throws Exception {
		JSONSerializerWrapper wrapper = new JSONSerializerWrapper(false);
		String json = wrapper.toJSON(query()).toString();
		assertThrows(UnmarshallException.class, () -> wrapper.fromJSON(json));
	}

	@Test
	void aJsonWithoutTheQueryIsRefused() throws Exception {
		JSONSerializerWrapper wrapper = new JSONSerializerWrapper(false);
		JSONObject json = new JSONObject();
		json.put("javaClass", QBSelect.class.getName());
		json.put("datasource", "mem:items");
		UnmarshallException refused = assertThrows(UnmarshallException.class, () -> wrapper.fromJSON(fsm, json));
		assertEquals("Could not get the query in QueryBuilderSerializer", refused.getMessage());
	}
}
