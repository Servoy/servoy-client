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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.persistence.constants.IValueListConstants;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * A {@link DBValueList} of one column on a table with more rows than a pk
 * chunk: the values are read with one distinct query instead of through the
 * records, with the empty value first when asked.
 */
@SuppressWarnings("nls")
class DBValueListLargeTableTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;
	private final List<QuerySelect> queries = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		Properties settings = new Properties();
		settings.setProperty("servoy.foundset.config.pkChunkSize", "2");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects(), settings);
		fsm = fixture.getFoundSetManager();
		BufferedDataSet countries = new BufferedDataSet(new String[] { "pk", "continent" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		for (int pk = 1; pk <= 5; pk++) {
			countries.addRow(new Object[] { Integer.valueOf(pk), pk <= 3 ? "Europe" : "Asia" });
		}
		fsm.insertToDataSource("countries", countries, null,
				new WrappedObjectReference<String[]>(new String[] { "pk" }), true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		// the distinct value query answers each continent once
		fixture.answerQueryWith(select -> {
			if (select instanceof QuerySelect querySelect && querySelect.isDistinct()
					&& querySelect.getColumns() != null && querySelect.getColumns().size() == 1
					&& "continent".equals(querySelect.getColumns().get(0).getColumnName())) {
				queries.add(querySelect);
				BufferedDataSet result = new BufferedDataSet(new String[] { "continent" },
						new int[] { IColumnTypes.TEXT });
				result.addRow(new Object[] { "Asia" });
				result.addRow(new Object[] { "Europe" });
				return result;
			}
			return null;
		});
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private DBValueList continents(int addEmpty) throws Exception {
		ValueList valueList = solution.createNewValueList(DummyValidator.INSTANCE, "continents");
		valueList.setValueListType(IValueListConstants.DATABASE_VALUES);
		valueList.setDataSource("mem:countries");
		valueList.setDataProviderID1("continent");
		valueList.setShowDataProviders(1);
		valueList.setReturnDataProviders(1);
		valueList.setAddEmptyValue(addEmpty);
		return assertInstanceOf(DBValueList.class,
				ValueListFactory.createRealValueList(fsm.getApplication(), valueList, IColumnTypes.TEXT, null));
	}

	private static List<Object> values(DBValueList list) {
		List<Object> values = new ArrayList<>();
		for (int i = 0; i < list.getSize(); i++) {
			values.add(list.getElementAt(i));
		}
		return values;
	}

	@Test
	void theValuesComeFromOneDistinctQuery() throws Exception {
		DBValueList list = continents(IValueListConstants.EMPTY_VALUE_NEVER);
		assertEquals(List.of("Asia", "Europe"), values(list), "each value once, not one per record");
		assertEquals(1, queries.size());
		assertEquals("Europe", list.getRealElementAt(1));
	}

	@Test
	void theEmptyValueComesFirst() throws Exception {
		DBValueList list = continents(IValueListConstants.EMPTY_VALUE_ALWAYS);
		assertEquals(List.of("", "Asia", "Europe"), values(list));
		assertTrue(list.getAllowEmptySelection());
	}
}
