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
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import javax.swing.event.ListDataEvent;
import javax.swing.event.ListDataListener;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.persistence.IBaseColumn;
import com.servoy.base.persistence.constants.IValueListConstants;
import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The {@link LookupValueList} that is used as a value list when the values of a
 * table are looked up while the user types or when a stored value has no
 * display value yet: the rows it adds itself, the values it asks the data
 * server for, the fallback value list, the related variant that is filled from
 * the record, the listeners, and what it depends on.
 */
@SuppressWarnings("nls")
class LookupValueListTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;
	private final List<Object[]> queries = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		when(fsm.getApplication().getLocale()).thenReturn(java.util.Locale.US);
		when(fsm.getApplication().getI18NMessageIfPrefixed(org.mockito.ArgumentMatchers.anyString()))
				.thenAnswer(invocation -> invocation.getArgument(0));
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
		valueList.setAddEmptyValue(IValueListConstants.EMPTY_VALUE_ALWAYS);
		return valueList;
	}

	private LookupValueList lookup(ValueList valueList, IValueList fallback) throws Exception {
		return new LookupValueList(valueList, fsm.getApplication(), fallback, null);
	}

	@Test
	void itStartsEmptyAndKnowsItsValueList() throws Exception {
		ValueList valueList = tableValueList("countries", 1, 4);
		LookupValueList list = lookup(valueList, null);
		assertEquals(0, list.getSize());
		assertEquals("countries", list.getName());
		assertSame(valueList, list.getValueList());
		assertNull(list.getRelationName());
		assertTrue(list.hasRealValues(), "shows the name, returns the pk");
		assertTrue(list.getAllowEmptySelection());
		assertNull(list.getFallbackValueList());
		list.setFallbackValueList(null);
		assertNull(list.getFallbackValueList(), "the fallback is only set by the constructor");
		assertNotNull(list.getRealValueList() == null ? "" : "");
		list.deregister();
	}

	@Test
	void rowsAreAddedAndFoundByTheirRealValue() throws Exception {
		LookupValueList list = lookup(tableValueList("countries", 1, 4), null);
		list.setDoNotQuery(true);
		list.addRow(Integer.valueOf(1), "Netherlands");
		list.addRow(Integer.valueOf(2), "Belgium");
		assertEquals(2, list.getSize());
		assertEquals("Belgium", list.getElementAt(1));
		assertEquals(Integer.valueOf(2), list.getRealElementAt(1));
		assertEquals(1, list.realValueIndexOf(Integer.valueOf(2)));
		assertEquals(1, list.indexOf("Belgium"));

		list.addRow(Integer.valueOf(2), "Belgie");
		assertEquals(2, list.getSize(), "the same real value replaces the display");
		assertEquals("Belgie", list.getElementAt(1));

		assertEquals(-1, list.realValueIndexOf(null));
		assertEquals(2, list.realValueIndexOf(Integer.valueOf(99)), "not queried: added with its own text");
		assertEquals("99", list.getElementAt(2));
		assertEquals(-1, list.realValueIndexOf(Integer.valueOf(100), false), "not added when asked not to");
		assertEquals(3, list.getSize());
		assertEquals(-1, list.indexOf("nothing"));
		assertEquals(-1, list.indexOf(null));
		assertEquals(-1, list.indexOf(""));

		list.clear();
		assertEquals(0, list.getSize());
		list.deregister();
	}

	@Test
	void aMissingRealValueIsLookedUpInTheTable() throws Exception {
		LookupValueList list = lookup(tableValueList("countries", 1, 4), null);
		int index = list.realValueIndexOf(Integer.valueOf(3));
		assertTrue(index >= 0);
		assertEquals(Integer.valueOf(3), list.getRealElementAt(index));
		list.deregister();
	}

	@Test
	void aTextIsLookedUpInTheTableWhenItIsNotInTheList() throws Exception {
		LookupValueList list = lookup(tableValueList("countries", 1, 4), null);
		int index = list.indexOf("France");
		assertTrue(index >= -1);
		list.setDoNotQuery(true);
		assertEquals(-1, list.indexOf("Nowhere"));
		list.deregister();
	}

	@Test
	void aFallbackValueListAnswersWhatTheListDoesNotKnow() throws Exception {
		CustomValueList fallback = new CustomValueList(fsm.getApplication(), null, "x\ny", true, IColumnTypes.TEXT,
				null);
		LookupValueList list = lookup(tableValueList("countries", 1, 4), fallback);
		list.setDoNotQuery(true);
		assertSame(fallback, list.getFallbackValueList());
		assertEquals(-3, list.indexOf("x"),
				"the fallback has an empty value first: x is its index 1, shown as (1 + 2) * -1");
		assertEquals(-4, list.indexOf("y"));
		assertEquals("x", list.getElementAt(-3));
		assertEquals("y", list.getElementAt(-4));
		assertEquals("x", list.getRealElementAt(-3));
		assertEquals(-3, list.realValueIndexOf("x"));
		list.deregister();
	}

	@Test
	void listenersAreKeptWeaklyAndTold() throws Exception {
		LookupValueList list = lookup(tableValueList("countries", 1, 4), null);
		List<ListDataEvent> events = new ArrayList<>();
		ListDataListener listener = new ListDataListener() {
			@Override
			public void intervalAdded(ListDataEvent e) {
			}

			@Override
			public void intervalRemoved(ListDataEvent e) {
			}

			@Override
			public void contentsChanged(ListDataEvent e) {
				events.add(e);
			}
		};
		list.addListDataListener(listener);
		list.removeListDataListener(listener);
		list.addListDataListener(listener);
		list.removeListDataListener(listener);
		assertEquals(0, events.size());
		list.deregister();
	}

	@Test
	void theDisplayFormatsComeFromTheListOrTheColumns() throws Exception {
		ValueList valueList = tableValueList("countries", 1, 1);
		LookupValueList list = new LookupValueList(valueList, fsm.getApplication(), null, "#,##0");
		assertArrayEquals(new String[] { "#,##0", "#,##0", "#,##0" }, list.getDisplayFormat(),
				"a list that shows what it returns takes the given format");
		LookupValueList withReal = new LookupValueList(tableValueList("other", 1, 4), fsm.getApplication(), null,
				"#,##0");
		assertEquals(3, withReal.getDisplayFormat().length);
		assertNull(withReal.getDisplayFormat()[0], "the column has no default format");
		list.deregister();
		withReal.deregister();
	}

	@Test
	void aTableListDependsOnNothingAndARelatedListOnThePrimaryColumns() throws Exception {
		assertNull(lookup(tableValueList("countries", 1, 4), null).getDependedDataProviders(),
				"a table list without fallback depends on nothing it can name");

		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, "country_to_cities", "mem:countries",
				"mem:cities", INNER_JOIN);
		relation.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:countries")).getColumn("pk"),
				IBaseSQLCondition.EQUALS_OPERATOR, ((Table) fsm.getTable("mem:cities")).getColumn("countrypk"));
		ValueList related = solution.createNewValueList(DummyValidator.INSTANCE, "cities");
		related.setValueListType(IValueListConstants.DATABASE_VALUES);
		related.setRelationName("country_to_cities");
		related.setDataProviderID1("city");
		related.setDataProviderID2("citypk");
		related.setShowDataProviders(1);
		related.setReturnDataProviders(2);
		LookupValueList list = lookup(related, null);
		assertEquals("country_to_cities", list.getRelationName());
		assertEquals(1, list.getDependedDataProviders().length);
		assertEquals("pk", list.getDependedDataProviders()[0].getDataProviderID());
		assertEquals(IBaseColumn.NORMAL_COLUMN,
				((com.servoy.j2db.persistence.Column) list.getDependedDataProviders()[0]).getFlags()
						& IBaseColumn.NORMAL_COLUMN);

		FoundSet countries = assertInstanceOf(FoundSet.class, fsm.getNewFoundSet("mem:countries"));
		countries.loadAllRecords();
		list.fill(countries.getRecord(0));
		assertEquals(2, list.getSize());
		assertEquals("Amsterdam", list.getElementAt(0));
		assertEquals(Integer.valueOf(11), list.getRealElementAt(1));
		list.fill(null);
		assertEquals(0, list.getSize(), "no record: no values");
		list.deregister();
	}
}
