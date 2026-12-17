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

import static com.servoy.base.query.IQueryConstants.INNER_JOIN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.persistence.constants.IValueListConstants;
import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The value lists {@link ValueListFactory} makes for a value list persist on in
 * memory datasources: a {@link DBValueList} with the values of a table, its
 * display and real values, the empty value, sorting and the query it would use,
 * and a {@link RelatedValueList} with the values related to a record.
 */
@SuppressWarnings("nls")
class DBAndRelatedValueListTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet countries = new BufferedDataSet(new String[] { "pk", "name", "code" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.TEXT });
		countries.addRow(new Object[] { Integer.valueOf(1), "Netherlands", "NL" });
		countries.addRow(new Object[] { Integer.valueOf(2), "Belgium", "BE" });
		countries.addRow(new Object[] { Integer.valueOf(3), "France", "FR" });
		fsm.insertToDataSource("countries", countries, null,
				new WrappedObjectReference<String[]>(new String[] { "pk" }), true, false);
		BufferedDataSet cities = new BufferedDataSet(new String[] { "citypk", "countrypk", "city" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.TEXT });
		cities.addRow(new Object[] { Integer.valueOf(10), Integer.valueOf(1), "Amsterdam" });
		cities.addRow(new Object[] { Integer.valueOf(11), Integer.valueOf(1), "Utrecht" });
		cities.addRow(new Object[] { Integer.valueOf(12), Integer.valueOf(2), "Brussels" });
		fsm.insertToDataSource("cities", cities, null, new WrappedObjectReference<String[]>(new String[] { "citypk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private ValueList tableValueList(String name, int show, int ret) throws Exception {
		ValueList valueList = solution.createNewValueList(DummyValidator.INSTANCE, name);
		valueList.setValueListType(IValueListConstants.DATABASE_VALUES);
		valueList.setDataSource("mem:countries");
		valueList.setDataProviderID1("name");
		valueList.setDataProviderID2("code");
		valueList.setDataProviderID3("pk");
		valueList.setShowDataProviders(show);
		valueList.setReturnDataProviders(ret);
		valueList.setAddEmptyValue(IValueListConstants.EMPTY_VALUE_NEVER);
		return valueList;
	}

	private static List<Object> displayValues(CustomValueList list) {
		List<Object> values = new ArrayList<>();
		for (int i = 0; i < list.getSize(); i++) {
			values.add(String.valueOf(list.getElementAt(i)));
		}
		return values;
	}

	@Test
	void aTableValueListHasADisplayAndARealValuePerRow() throws Exception {
		DBValueList list = assertInstanceOf(DBValueList.class, ValueListFactory.createRealValueList(
				fsm.getApplication(), tableValueList("countries", 1, 4), IColumnTypes.INTEGER, null));
		assertEquals(3, list.getSize());
		assertTrue(list.hasRealValues(), "shows the name, returns the pk");
		int index = list.realValueIndexOf(Integer.valueOf(2));
		assertEquals("Belgium", list.getElementAt(index));
		assertEquals(Integer.valueOf(2), list.getRealElementAt(index));
		assertEquals(-1, list.realValueIndexOf(Integer.valueOf(99)));
		assertSame(fsm.getTable("mem:countries"), list.getTable());
		assertEquals("countries", list.getName());
	}

	@Test
	void showingTwoColumnsConcatenatesThemWithTheSeparator() throws Exception {
		ValueList valueList = tableValueList("country_codes", 3, 4);
		valueList.setSeparator(" / ");
		DBValueList list = (DBValueList) ValueListFactory.createRealValueList(fsm.getApplication(), valueList,
				IColumnTypes.INTEGER, null);
		assertTrue(displayValues(list).contains("Netherlands / NL"), String.valueOf(displayValues(list)));
		assertTrue(DBValueList.willConcat(3));
		assertFalse(DBValueList.willConcat(4));
	}

	@Test
	void anEmptyValueIsAddedFirstWhenAsked() throws Exception {
		ValueList valueList = tableValueList("with_empty", 1, 4);
		valueList.setAddEmptyValue(IValueListConstants.EMPTY_VALUE_ALWAYS);
		DBValueList list = (DBValueList) ValueListFactory.createRealValueList(fsm.getApplication(), valueList,
				IColumnTypes.INTEGER, null);
		assertEquals(4, list.getSize());
		assertEquals("", list.getElementAt(0));
		assertNull(list.getRealElementAt(0));
		assertTrue(list.getAllowEmptySelection());
	}

	@Test
	void aValueListThatShowsWhatItReturnsHasNoSeparateRealValues() throws Exception {
		DBValueList list = (DBValueList) ValueListFactory.createRealValueList(fsm.getApplication(),
				tableValueList("names", 1, 1), IColumnTypes.TEXT, null);
		assertFalse(list.hasRealValues(), "shows and returns the name");
		assertEquals(List.of("Netherlands", "Belgium", "France"), displayValues(list));
		assertEquals("France", list.getRealElementAt(2));
	}

	@Test
	void theValueListQuerySelectsTheShownAndReturnedColumnsAndSortsOnTheShownOne() throws Exception {
		ValueList valueList = tableValueList("query", 1, 4);
		QuerySelect query = DBValueList.createValuelistQuery(fsm.getApplication(), valueList,
				fsm.getTable("mem:countries"));
		assertEquals(2, query.getColumns().size());
		assertEquals("name", query.getColumns().get(0).getColumn().getName());
		assertEquals("pk", query.getColumns().get(1).getColumn().getName());
		assertEquals(1, query.getSorts().size(), "sorted on the shown column");
		assertNull(DBValueList.createValuelistQuery(fsm.getApplication(), valueList, null));

		valueList.setSortOptions("code desc");
		QuerySelect sortedOnOther = DBValueList.createValuelistQuery(fsm.getApplication(), valueList,
				fsm.getTable("mem:countries"));
		assertEquals(1, sortedOnOther.getSorts().size(), "only the configured sort");
		assertEquals("code",
				((com.servoy.j2db.query.QuerySort) sortedOnOther.getSorts().get(0)).getColumn().getColumn().getName());
		assertFalse(((com.servoy.j2db.query.QuerySort) sortedOnOther.getSorts().get(0)).isAscending());
		assertFalse(sortedOnOther.isDistinct(), "the sort column is not selected");
	}

	@Test
	void aChangeInTheTableRefillsTheList() throws Exception {
		DBValueList list = (DBValueList) ValueListFactory.createRealValueList(fsm.getApplication(),
				tableValueList("refill", 1, 4), IColumnTypes.INTEGER, null);
		assertEquals(3, list.getSize());
		list.tableChange(null);
		assertEquals(3, list.getSize(), "filled again");
	}

	@Test
	void aRelatedValueListHasTheValuesRelatedToTheRecord() throws Exception {
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, "country_to_cities", "mem:countries",
				"mem:cities", INNER_JOIN);
		relation.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:countries")).getColumn("pk"),
				IBaseSQLCondition.EQUALS_OPERATOR, ((Table) fsm.getTable("mem:cities")).getColumn("countrypk"));
		ValueList valueList = solution.createNewValueList(DummyValidator.INSTANCE, "cities");
		valueList.setValueListType(IValueListConstants.DATABASE_VALUES);
		valueList.setRelationName("country_to_cities");
		valueList.setDataProviderID1("city");
		valueList.setDataProviderID2("citypk");
		valueList.setShowDataProviders(1);
		valueList.setReturnDataProviders(2);
		valueList.setAddEmptyValue(IValueListConstants.EMPTY_VALUE_NEVER);

		RelatedValueList list = assertInstanceOf(RelatedValueList.class,
				ValueListFactory.createRealValueList(fsm.getApplication(), valueList, IColumnTypes.INTEGER, null));
		assertEquals("country_to_cities", list.getRelationName());

		FoundSet countries = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:countries"));
		countries.loadAllRecords();
		list.fill(countries.getRecord(0));
		assertEquals(List.of("Amsterdam", "Utrecht"), displayValues(list));
		assertEquals(Integer.valueOf(11), list.getRealElementAt(list.indexOf("Utrecht")));

		list.fill(countries.getRecord(2));
		assertEquals(0, list.getSize(), "France has no cities");
		list.deregister();
	}

	@Test
	void aTwoLevelRelatedValueListIsFilledWithOneQuery() throws Exception {
		BufferedDataSet orders = new BufferedDataSet(new String[] { "orderpk", "countrypk" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER });
		orders.addRow(new Object[] { Integer.valueOf(100), Integer.valueOf(1) });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "orderpk" }),
				true, false);
		Relation toCountry = solution.createNewRelation(DummyValidator.INSTANCE, "order_to_country", "mem:orders",
				"mem:countries", INNER_JOIN);
		toCountry.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:orders")).getColumn("countrypk"),
				IBaseSQLCondition.EQUALS_OPERATOR, ((Table) fsm.getTable("mem:countries")).getColumn("pk"));
		Relation toCities = solution.createNewRelation(DummyValidator.INSTANCE, "country_to_cities", "mem:countries",
				"mem:cities", INNER_JOIN);
		toCities.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:countries")).getColumn("pk"),
				IBaseSQLCondition.EQUALS_OPERATOR, ((Table) fsm.getTable("mem:cities")).getColumn("countrypk"));
		ValueList valueList = solution.createNewValueList(DummyValidator.INSTANCE, "order_cities");
		valueList.setValueListType(IValueListConstants.DATABASE_VALUES);
		valueList.setRelationName("order_to_country.country_to_cities");
		valueList.setDataProviderID1("city");
		valueList.setDataProviderID2("citypk");
		valueList.setShowDataProviders(1);
		valueList.setReturnDataProviders(2);
		valueList.setAddEmptyValue(IValueListConstants.EMPTY_VALUE_ALWAYS);

		List<com.servoy.j2db.query.QuerySelect> queries = new ArrayList<>();
		fixture.answerQueryWith(select -> {
			if (select instanceof com.servoy.j2db.query.QuerySelect querySelect && querySelect.getJoins() != null
					&& querySelect.getColumns() != null && querySelect.getColumns().size() == 2) {
				queries.add(querySelect);
				BufferedDataSet result = new BufferedDataSet(new String[] { "city", "citypk" },
						new int[] { IColumnTypes.TEXT, IColumnTypes.INTEGER });
				result.addRow(new Object[] { "Amsterdam", Integer.valueOf(10) });
				result.addRow(new Object[] { "Utrecht", Integer.valueOf(11) });
				return result;
			}
			return null;
		});

		RelatedValueList list = assertInstanceOf(RelatedValueList.class,
				ValueListFactory.createRealValueList(fsm.getApplication(), valueList, IColumnTypes.INTEGER, null));
		FoundSet orderSet = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:orders"));
		orderSet.loadAllRecords();
		list.fill(orderSet.getRecord(0));

		assertEquals(1, queries.size(), "one query with a join over both relations");
		assertEquals("mem:cities", ((com.servoy.j2db.query.ISQLTableJoin) queries.get(0).getJoins().get(0))
				.getForeignTable().getDataSource());
		assertEquals(List.of("", "Amsterdam", "Utrecht"), displayValues(list), "with the empty value first");
		assertEquals(Integer.valueOf(11), list.getRealElementAt(2));
		assertNull(list.getRealElementAt(0));

		List<String> depended = new ArrayList<>();
		for (com.servoy.j2db.persistence.IDataProvider dp : list.getDependedDataProviders()) {
			depended.add(dp.getDataProviderID());
		}
		assertEquals(List.of("countrypk", "pk"), depended, "the primary columns of both relations");

		list.fill(null);
		assertEquals(0, list.getSize(), "no record: no values");
		list.deregister();
	}
}
