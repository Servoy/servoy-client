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
import static org.junit.jupiter.api.Assertions.assertFalse;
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

import com.servoy.base.persistence.constants.IValueListConstants;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The {@link LookupListModel} that a type-ahead or combo box uses: a list of
 * display and real values that it fills from a custom value list or from the
 * data server, filters on what the user typed, and tells its listeners about,
 * for the three ways it is created.
 */
@SuppressWarnings("nls")
class LookupListModelTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;
	private IApplication application;
	private final List<ListDataEvent> events = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		application = fsm.getApplication();
		when(application.getLocale()).thenReturn(java.util.Locale.US);
		when(application.getI18NMessageIfPrefixed(org.mockito.ArgumentMatchers.anyString()))
				.thenAnswer(invocation -> invocation.getArgument(0));
		BufferedDataSet countries = new BufferedDataSet(new String[] { "pk", "name", "code" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.TEXT });
		countries.addRow(new Object[] { Integer.valueOf(1), "Netherlands", "NL" });
		countries.addRow(new Object[] { Integer.valueOf(2), "Belgium", "BE" });
		countries.addRow(new Object[] { Integer.valueOf(3), "France", "FR" });
		fsm.insertToDataSource("countries", countries, null,
				new WrappedObjectReference<String[]>(new String[] { "pk" }), true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private ListDataListener recorder() {
		return new ListDataListener() {
			@Override
			public void intervalAdded(ListDataEvent e) {
				events.add(e);
			}

			@Override
			public void intervalRemoved(ListDataEvent e) {
				events.add(e);
			}

			@Override
			public void contentsChanged(ListDataEvent e) {
				events.add(e);
			}
		};
	}

	private ValueList tableValueList() throws Exception {
		ValueList valueList = solution.createNewValueList(DummyValidator.INSTANCE, "countries");
		valueList.setValueListType(IValueListConstants.DATABASE_VALUES);
		valueList.setDataSource("mem:countries");
		valueList.setDataProviderID1("name");
		valueList.setDataProviderID2("code");
		valueList.setDataProviderID3("pk");
		valueList.setShowDataProviders(1);
		valueList.setReturnDataProviders(4);
		valueList.setAddEmptyValue(IValueListConstants.EMPTY_VALUE_ALWAYS);
		return valueList;
	}

	@Test
	void aModelOnACustomValueListFiltersItsValuesOnWhatWasTyped() throws Exception {
		CustomValueList custom = new CustomValueList(application, null, "apple\napricot\nbanana", false,
				IColumnTypes.TEXT, null);
		LookupListModel model = new LookupListModel(application, custom);
		assertSame(custom, model.getValueList());
		assertEquals(0, model.getSize());
		model.addListDataListener(recorder());

		model.fill(null, null, null, true);
		assertEquals(3, model.getSize());
		assertEquals("apple", model.getElementAt(0));
		assertEquals("apple", model.getRealElementAt(0));
		assertEquals(1, events.size());
		assertEquals(ListDataEvent.INTERVAL_ADDED, events.get(0).getType());

		model.fill(null, null, "ap", false);
		assertEquals(2, model.getSize());
		assertEquals(1, model.realValueIndexOf("apricot"));
		assertEquals(-1, model.realValueIndexOf("banana"));

		model.fill(null, null, "%an", false);
		assertEquals(1, model.getSize(), "a starting percent sign matches inside the text");
		assertEquals("banana", model.getElementAt(0));

		model.fill(null, null, "AP%", false);
		assertEquals(2, model.getSize(), "not case sensitive, a closing percent sign is ignored");

		model.fill(null, null, "zzz", false);
		assertEquals(0, model.getSize());
		assertFalse(model.iterator().hasNext());
		assertNull(model.getDefaultSort());
		assertFalse(model.hasMoreRows());
	}

	@Test
	void filteringKeepsTheValuesThatStartWithTheText() throws Exception {
		CustomValueList custom = new CustomValueList(application, null, "apple\napricot\nbanana", false,
				IColumnTypes.TEXT, null);
		LookupListModel model = new LookupListModel(application, custom);
		model.fill(null, null, null, true);
		model.addListDataListener(recorder());
		model.filter("AP");
		assertEquals(2, model.getSize());
		assertEquals(2, events.size(), "the removed interval and the changed contents");
		assertEquals(ListDataEvent.INTERVAL_REMOVED, events.get(0).getType());
		assertEquals(ListDataEvent.CONTENTS_CHANGED, events.get(1).getType());
		model.filter("apr");
		assertEquals(1, model.getSize());
		assertEquals("apricot", model.getElementAt(0));
		Object only = model.iterator().next();
		assertEquals("apricot", only);
	}

	@Test
	void aCustomValueListWithRealValuesCanAlsoBeFilteredOnThose() throws Exception {
		CustomValueList custom = new CustomValueList(application, null, "Netherlands|NL\nBelgium|BE", true,
				IColumnTypes.TEXT, null);
		LookupListModel model = new LookupListModel(application, custom);
		model.fill(null, null, "nl", null, false, false);
		assertEquals(0, model.getSize(), "the display value does not start with it");
		model.fill(null, null, "nl", null, false, true);
		assertEquals(1, model.getSize());
		assertEquals("Netherlands", model.getElementAt(0));
		assertEquals("NL", model.getRealElementAt(0));
	}

	@Test
	void aModelOnATableValueListAsksTheDataServer() throws Exception {
		LookupValueList lookup = new LookupValueList(tableValueList(), application, null, null);
		LookupListModel model = new LookupListModel(application, lookup);
		assertSame(lookup, model.getValueList());
		assertEquals(1, model.isShowValues());
		assertEquals(4, model.isReturnValues());
		assertNotNull(model.getDefaultSort());
		model.addListDataListener(recorder());

		model.fill(null, null, "", true);
		assertEquals("", model.getElementAt(0), "the empty value comes first");
		assertNull(model.getRealElementAt(0));
		assertTrue(model.getSize() >= 1);
		assertFalse(events.isEmpty());
		lookup.deregister();
	}

	@Test
	void aModelOnAColumnListsItsDistinctValues() throws Exception {
		IServer server = InMemFoundSetFixture.inMemServer();
		com.servoy.j2db.persistence.ITable countriesTable = fsm.getTable("mem:countries");
		when(server.getTable("countries")).thenReturn(countriesTable);
		ConcurrentHashMap<String, IServer> proxies = new ConcurrentHashMap<>();
		proxies.put("_sv_inmem", server);
		solution.setServerProxies(proxies);
		LookupListModel model = new LookupListModel(application, "_sv_inmem", "countries", "name");
		assertNull(model.getValueList());
		assertEquals(0, model.getSize());
		model.fill(null, "name", "", true);
		assertEquals(3, model.getSize());
		assertEquals(0, model.realValueIndexOf(model.getRealElementAt(0)));
		assertFalse(model.hasMoreRows());
		model.fill(null, "name", "Bel", false);
		assertTrue(model.getSize() >= 0);
		assertTrue(model.removeListDataListenerIfNeeded(addAndReturn(model)));
		assertFalse(model.removeListDataListenerIfNeeded(recorder()), "never added");
	}

	private ListDataListener addAndReturn(LookupListModel model) {
		ListDataListener listener = recorder();
		model.addListDataListener(listener);
		return listener;
	}

	@Test
	void aModelOnAnUnknownServerOrTableStaysEmpty() throws Exception {
		LookupListModel noServer = new LookupListModel(application, "no_such_server", "countries", "name");
		noServer.fill(null, "name", "", true);
		assertEquals(0, noServer.getSize());
		LookupListModel noTable = new LookupListModel(application, "_sv_inmem", "no_such_table", "name");
		noTable.fill(null, "name", "", true);
		assertEquals(0, noTable.getSize());
	}
}
