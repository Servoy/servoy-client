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

package com.servoy.j2db.server.ngclient.property;

import static com.servoy.base.query.IQueryConstants.LEFT_OUTER_JOIN;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.concurrent.ConcurrentHashMap;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONStringer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.NativeObject;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.Wrapper;
import org.sablo.IllegalChangeFromClientException;
import org.sablo.InMemPackageReader;
import org.sablo.specification.PropertyDescription;
import org.sablo.specification.WebObjectSpecification.PushToServerEnum;
import org.sablo.specification.property.BrowserConverterContext;
import org.sablo.specification.property.types.EnabledPropertyType;
import org.sablo.util.ValueReference;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.base.solutionmodel.IBaseSMPart;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.IFoundSetInternal;
import com.servoy.j2db.dataprocessing.RowManager;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.persistence.WebComponent;
import com.servoy.j2db.server.ngclient.FormElementContext;
import com.servoy.j2db.server.ngclient.IWebFormController;
import com.servoy.j2db.server.ngclient.WebFormComponent;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.ServoyJSONObject;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Tests for the browser update handling and the scripting (Rhino) side of {@link FoundsetTypeSabloValue} / {@link FoundsetPropertyType}.
 * Uses the same components as {@link FoundsetTest}.
 */
@SuppressWarnings("nls")
class FoundsetTypeSabloValueTest extends AbstractSolutionTest
{
	private IWebFormController form;
	private WebFormComponent bean;
	private FoundsetTypeSabloValue value;
	private PropertyDescription pd;

	@Override
	protected InMemPackageReader getTestComponents() throws IOException
	{
		HashMap<String, String> components = new HashMap<>();
		components.put("mycomponent.spec", read("FoundSetTest-mycomponent.spec"));
		components.put("mydynamiccomponent.spec", read("FoundSetTest-mydynamiccomponent.spec"));
		components.put("mypagingcomponent.spec", read("FoundSetTest-pagingcomponent.spec"));
		return new InMemPackageReader(read("FoundSetTest.manifest"), components);
	}

	private String read(String name) throws IOException
	{
		try (InputStream is = getClass().getResourceAsStream(name))
		{
			return new String(is.readAllBytes());
		}
	}

	@Override
	protected void fillTestSolution() throws ServoyException
	{
		Form dummy = solution.createNewForm(validator, null, "dummyForm", null, false, new Dimension(600, 400));
		dummy.setNavigatorID(Form.NAVIGATOR_NONE);
		solution.setFirstFormID(dummy.getUUID().toString());

		Form f = solution.createNewForm(validator, null, "test", "mem:test", false, new Dimension(600, 400));
		f.setNavigatorID(Form.NAVIGATOR_NONE);
		f.createNewPart(IBaseSMPart.BODY, 5);
		WebComponent component = f.createNewWebComponent("mycustombean", "my-component");
		component.setProperty("myfoundsetWithAllow",
			new ServoyJSONObject("{foundsetSelector:'',dataproviders:{firstname:'test1',lastname:'test2'}}", false));
		component.setProperty("myfoundset", new ServoyJSONObject("{foundsetSelector:'',dataproviders:{firstname:'test1',lastname:'test2'}}", false));

		WebComponent related = f.createNewWebComponent("mydynamiccustombean", "my-dynamiccomponent");
		related.setProperty("myfoundset",
			new ServoyJSONObject("{foundsetSelector:'test_to_relatedtest', dataproviders:{dp1:'relatedtest1',dp2:'relatedtest2'}}", false));
	}

	@Override
	protected void setupData() throws ServoyException
	{
		BufferedDataSet ds = new BufferedDataSet(new String[] { "pk", "test1", "test2" },
			new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.TEXT });
		for (int i = 1; i <= 18; i++)
		{
			ds.addRow(new Object[] { Integer.valueOf(i), "value" + i, "other" + (19 - i) });
		}
		client.getFoundSetManager().insertToDataSource("test", ds, null, new WrappedObjectReference<>(new String[] { "pk" }), true, false);

		BufferedDataSet relatedDS = new BufferedDataSet(new String[] { "relatedtestpk", "testpk", "relatedtest1", "relatedtest2" },
			new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.TEXT });
		relatedDS.addRow(new Object[] { Integer.valueOf(1), Integer.valueOf(1), "r11", "r12" });
		relatedDS.addRow(new Object[] { Integer.valueOf(2), Integer.valueOf(1), "r21", "r22" });
		relatedDS.addRow(new Object[] { Integer.valueOf(3), Integer.valueOf(2), "r31", "r32" });
		client.getFoundSetManager().insertToDataSource("relatedtest", relatedDS, null, new WrappedObjectReference<>(new String[] { "relatedtestpk" }),
			true, false);

		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", DUMMY_ISERVER);
		solution.setServerProxies(serverProxies);

		Relation relation = solution.createNewRelation(validator, "test_to_relatedtest", "mem:test", "mem:relatedtest", LEFT_OUTER_JOIN);
		Column primaryColumn = ((Table)client.getFoundSetManager().getTable(relation.getPrimaryDataSource())).getColumn("pk");
		Column foreignColumn = ((Table)client.getFoundSetManager().getTable(relation.getForeignDataSource())).getColumn("testpk");
		relation.createNewRelationItem(client.getFoundSetManager(), primaryColumn, IBaseSQLCondition.EQUALS_OPERATOR, foreignColumn);
	}

	@BeforeEach
	void showForm()
	{
		form = (IWebFormController)client.getFormManager().showFormInCurrentContainer("test");
		bean = form.getFormUI().getWebComponent("mycustombean");
		value = (FoundsetTypeSabloValue)bean.getRawPropertyValue("myfoundsetWithAllow");
		pd = bean.getSpecification().getProperty("myfoundsetWithAllow");
	}

	private BrowserConverterContext allow()
	{
		return new BrowserConverterContext(bean, PushToServerEnum.allow);
	}

	private void update(JSONObject... updates)
	{
		update(PushToServerEnum.allow, updates);
	}

	private void update(PushToServerEnum pushToServer, JSONObject... updates)
	{
		JSONArray arr = new JSONArray();
		for (JSONObject u : updates)
			arr.put(u);
		value.browserUpdatesReceived(arr, pd, new BrowserConverterContext(bean, pushToServer));
	}

	private JSONObject changes()
	{
		JSONStringer w = new JSONStringer();
		value.changesToJSON(w, allow());
		return new JSONObject(w.toString());
	}

	private JSONObject full()
	{
		JSONStringer w = new JSONStringer();
		value.toJSON(w, allow());
		return new JSONObject(w.toString());
	}

	private static JSONArray handledRequest(JSONObject changes)
	{
		return changes.getJSONArray(FoundsetTypeSabloValue.HANDLED_CLIENT_REQUESTS);
	}

	@Nested
	class BrowserUpdates
	{
		@BeforeEach
		void sendInitialValue()
		{
			full();
		}

		@Test
		void noChangesSendsNoOp()
		{
			assertTrue(changes().getBoolean(FoundsetTypeSabloValue.NO_OP));
		}

		@Test
		void sortRequestSortsTheFoundsetByTheMappedColumns()
		{
			update(new JSONObject().put("sort", new JSONArray().put(new JSONObject().put("name", "lastname").put("direction", "asc"))
				.put(new JSONObject().put("name", "unknownColumn").put("direction", "desc"))).put(FoundsetTypeSabloValue.ID_KEY, 11));

			assertEquals("test2 asc", value.getFoundset().getSort().replace(",", "").trim());
			JSONObject changes = changes();
			assertEquals("lastname asc", changes.getString(FoundsetTypeSabloValue.UPDATE_PREFIX + FoundsetTypeSabloValue.SORT));
			assertEquals(11, handledRequest(changes).getJSONObject(0).getInt(FoundsetTypeSabloValue.ID_KEY));
			assertTrue(handledRequest(changes).getJSONObject(0).getBoolean(FoundsetTypeSabloValue.VALUE_KEY));
		}

		@Test
		void newClientSelectionChangesTheSelection()
		{
			update(new JSONObject().put("newClientSelection", new JSONArray().put(3)));

			assertEquals(3, value.getFoundset().getSelectedIndex());
		}

		@Test
		void newClientSelectionOfSeveralRowsSendsTheResultingSelectionBack()
		{
			update(new JSONObject().put("newClientSelection", new JSONArray().put(1).put(2)));

			JSONObject changes = changes();
			assertArrayEquals(value.getFoundset().getSelectedIndexes(),
				toIntArray(changes.getJSONArray(FoundsetTypeSabloValue.UPDATE_PREFIX + FoundsetTypeSabloValue.SELECTED_ROW_INDEXES)));
		}

		@Test
		void newClientSelectionRequestIsResolvedPositivelyWhenTheSelectionChanged()
		{
			update(new JSONObject().put("newClientSelectionRequest", new JSONArray().put(4)).put(FoundsetTypeSabloValue.ID_KEY, 12));

			assertEquals(4, value.getFoundset().getSelectedIndex());
			JSONObject changes = changes();
			assertEquals(12, handledRequest(changes).getJSONObject(0).getInt(FoundsetTypeSabloValue.ID_KEY));
			assertTrue(handledRequest(changes).getJSONObject(0).getBoolean(FoundsetTypeSabloValue.VALUE_KEY));
			assertEquals(4, changes.getJSONArray(FoundsetTypeSabloValue.UPDATE_PREFIX + FoundsetTypeSabloValue.SELECTED_ROW_INDEXES).getInt(0));
		}

		@Test
		void newClientSelectionRequestForTheCurrentSelectionIsResolvedPositively()
		{
			update(new JSONObject().put("newClientSelectionRequest", new JSONArray().put(0)).put(FoundsetTypeSabloValue.ID_KEY, 13));

			assertTrue(handledRequest(changes()).getJSONObject(0).getBoolean(FoundsetTypeSabloValue.VALUE_KEY));
		}

		@Test
		void loadExtraAndLoadLessRecordsChangeTheViewportBounds()
		{
			int initialSize = value.getViewPort().getSize();

			update(new JSONObject().put("loadLessRecords", 5).put(FoundsetTypeSabloValue.ID_KEY, 15));
			assertEquals(initialSize - 5, value.getViewPort().getSize());

			update(new JSONObject().put("loadExtraRecords", 3).put(FoundsetTypeSabloValue.ID_KEY, 16));
			assertEquals(initialSize - 2, value.getViewPort().getSize());

			JSONArray handled = handledRequest(changes());
			assertEquals(2, handled.length());
		}

		@Test
		void preferredViewportSizeOptionsAreApplied()
		{
			update(
				new JSONObject().put(FoundsetTypeSabloValue.PREFERRED_VIEWPORT_SIZE, 4).put(FoundsetPropertyTypeConfig.SEND_SELECTION_VIEWPORT_INITIALLY, true)
					.put(FoundsetTypeSabloValue.INITIAL_SELECTION_VIEWPORT_CENTERED, false));

			assertEquals(4, value.getViewPort().preferredViewPortSize);
		}

		@Test
		void viewportDataChangeWithRequestIdIsResolved()
		{
			String rowId = RowManager.createPKHashKey(new Object[] { Integer.valueOf(2) });

			update(new JSONObject().put(ViewportDataChangeMonitor.VIEWPORT_CHANGED, new JSONObject().put(FoundsetTypeSabloValue.ROW_ID_COL_KEY, rowId)
				.put(FoundsetTypeSabloValue.DATAPROVIDER_KEY, "firstname").put(FoundsetTypeSabloValue.VALUE_KEY, "changed"))
				.put(FoundsetTypeSabloValue.ID_KEY, 17));

			assertEquals("changed", value.getFoundset().getRecord(1).getValue("test1"));
			assertTrue(handledRequest(changes()).getJSONObject(0).getBoolean(FoundsetTypeSabloValue.VALUE_KEY));
		}

		@Test
		void viewportDataChangeForAnUnknownRowFailsTheRequest()
		{
			String rowId = RowManager.createPKHashKey(new Object[] { Integer.valueOf(999) });

			update(new JSONObject().put(ViewportDataChangeMonitor.VIEWPORT_CHANGED, new JSONObject().put(FoundsetTypeSabloValue.ROW_ID_COL_KEY, rowId)
				.put(FoundsetTypeSabloValue.DATAPROVIDER_KEY, "firstname").put(FoundsetTypeSabloValue.VALUE_KEY, "changed"))
				.put(FoundsetTypeSabloValue.ID_KEY, 18));

			assertFalse(handledRequest(changes()).getJSONObject(0).getBoolean(FoundsetTypeSabloValue.VALUE_KEY));
		}

		@Test
		void viewportDataChangeWithoutPushToServerIsDeniedAndTheWholeViewportIsResent()
		{
			String rowId = RowManager.createPKHashKey(new Object[] { Integer.valueOf(2) });

			update(PushToServerEnum.reject, new JSONObject().put(ViewportDataChangeMonitor.VIEWPORT_CHANGED,
				new JSONObject().put(FoundsetTypeSabloValue.ROW_ID_COL_KEY, rowId).put(FoundsetTypeSabloValue.DATAPROVIDER_KEY, "firstname")
					.put(FoundsetTypeSabloValue.VALUE_KEY, "changed"))
				.put(FoundsetTypeSabloValue.ID_KEY, 19));

			assertEquals("value2", value.getFoundset().getRecord(1).getValue("test1"));
			JSONObject changes = changes();
			assertTrue(changes.has(FoundsetTypeSabloValue.UPDATE_PREFIX + FoundsetTypeSabloValue.VIEW_PORT));
			assertTrue(changes.getJSONObject(FoundsetTypeSabloValue.UPDATE_PREFIX + FoundsetTypeSabloValue.VIEW_PORT).has(FoundsetTypeSabloValue.ROWS));
			assertFalse(handledRequest(changes).getJSONObject(0).getBoolean(FoundsetTypeSabloValue.VALUE_KEY));
		}

		@Test
		void typeFromJSONForwardsToThePreviousValue()
		{
			JSONArray arr = new JSONArray().put(new JSONObject().put("newClientSelection", new JSONArray().put(5)));

			assertSame(value, FoundsetPropertyType.INSTANCE.fromJSON(arr, value, pd, allow(), new ValueReference<>(Boolean.FALSE)));
			assertEquals(5, value.getFoundset().getSelectedIndex());
			assertNull(FoundsetPropertyType.INSTANCE.fromJSON(arr, null, pd, allow(), new ValueReference<>(Boolean.FALSE)));
		}

		@Test
		void editingRowCanBeSelectedByPkHash()
		{
			assertTrue(value.setEditingRowByPkHash(RowManager.createPKHashKey(new Object[] { Integer.valueOf(6) })));
			assertEquals(5, value.getFoundset().getSelectedIndex());
			assertFalse(value.setEditingRowByPkHash(RowManager.createPKHashKey(new Object[] { Integer.valueOf(600) })));
		}
	}

	private static int[] toIntArray(JSONArray arr)
	{
		int[] result = new int[arr.length()];
		for (int i = 0; i < result.length; i++)
			result[i] = arr.getInt(i);
		return result;
	}

	@Nested
	class AllowPush
	{
		@Test
		void byDefaultOnlyThePreferredViewportSizeMayBePushedWhenBlocked()
		{
			IllegalChangeFromClientException e = new IllegalChangeFromClientException("visible", "test", "mycustombean", "myfoundsetWithAllow", false);

			assertTrue(FoundsetPropertyType.INSTANCE.allowPush(new JSONArray().put(new JSONObject().put(FoundsetTypeSabloValue.PREFERRED_VIEWPORT_SIZE, 5)),
				value, e));
			assertFalse(FoundsetPropertyType.INSTANCE.allowPush(new JSONArray().put(new JSONObject().put("newClientSelection", new JSONArray().put(1))),
				value, e));
			assertFalse(FoundsetPropertyType.INSTANCE.allowPush("not an array", value, e));
			assertFalse(FoundsetPropertyType.INSTANCE.allowPush(new JSONArray(), null, e));
		}

		@Test
		void blockedByEnabledWithoutAllowAccessFallsBackToTheDefault()
		{
			IllegalChangeFromClientException e = new IllegalChangeFromClientException(EnabledPropertyType.TYPE_NAME, "test", "mycustombean",
				"myfoundsetWithAllow", false);

			assertFalse(FoundsetPropertyType.INSTANCE.allowPush(new JSONArray().put(new JSONObject().put("loadExtraRecords", 1)), value, e));
		}
	}

	@Nested
	class Rhino
	{
		private Scriptable wrapper(FoundsetTypeSabloValue v)
		{
			return (Scriptable)FoundsetPropertyType.INSTANCE.toRhinoValue(v, pd, bean, null);
		}

		@Test
		void wrapperExposesFoundsetDataprovidersAndRelationName()
		{
			Scriptable w = wrapper(value);

			Object fs = w.get("foundset", w);
			assertSame(value.getFoundset(), fs instanceof Wrapper ? ((Wrapper)fs).unwrap() : fs);
			Scriptable dps = (Scriptable)w.get("dataproviders", w);
			assertEquals("test1", dps.get("firstname", dps));
			assertEquals(2, dps.getIds().length);
			assertEquals("", w.get("relationname", w));
			assertSame(Scriptable.NOT_FOUND, w.get("other", w));
			assertEquals(3, w.getIds().length);
		}

		@Test
		void settingADataproviderResendsTheViewport()
		{
			full();
			Scriptable dps = (Scriptable)wrapper(value).get("dataproviders", null);

			dps.put("firstname", dps, "test2");

			assertEquals("test2", value.getDataproviders().get("firstname"));
			assertTrue(changes().has(FoundsetTypeSabloValue.UPDATE_PREFIX + FoundsetTypeSabloValue.VIEW_PORT));
		}

		@Test
		void settingAllDataprovidersReplacesThem()
		{
			NativeObject dps = new NativeObject();
			dps.put("only", dps, "test2");

			Scriptable w = wrapper(value);
			w.put("dataproviders", w, dps);

			assertEquals(1, value.getDataproviders().size());
			assertEquals("test2", value.getDataproviders().get("only"));
		}

		@Test
		void foundsetOfAPropertyPinnedToTheFormFoundsetCanNotBeReplaced() throws ServoyException
		{
			IFoundSetInternal before = value.getFoundset();
			IFoundSetInternal other = (IFoundSetInternal)client.getFoundSetManager().getNewFoundSet("mem:test");
			Scriptable w = wrapper(value);

			w.put("foundset", w, other);

			assertSame(before, value.getFoundset());
		}

		@Test
		void foundsetOfAPropertySetFromScriptingCanBeReplaced() throws ServoyException
		{
			FoundsetTypeSabloValue fromScripting = FoundsetPropertyType.INSTANCE.toSabloComponentValue(value.getFoundset(), null, pd, bean);
			IFoundSetInternal other = (IFoundSetInternal)client.getFoundSetManager().getNewFoundSet("mem:test");
			Scriptable w = wrapper(fromScripting);

			w.put("foundset", w, other);

			assertSame(other, fromScripting.getFoundset());
		}

		@Test
		void settingAFoundsetOfAnotherDatasourceOrAnotherValueIsRefused() throws ServoyException
		{
			IFoundSetInternal before = value.getFoundset();
			IFoundSetInternal related = (IFoundSetInternal)client.getFoundSetManager().getNewFoundSet("mem:relatedtest");
			FoundsetTypeSabloValue relatedValue = (FoundsetTypeSabloValue)form.getFormUI().getWebComponent("mydynamiccustombean")
				.getRawPropertyValue("myfoundset");
			Scriptable relatedWrapper = (Scriptable)FoundsetPropertyType.INSTANCE.toRhinoValue(relatedValue, pd, bean, null);

			Scriptable w = wrapper(value);
			w.put("foundset", w, "not a foundset");
			relatedWrapper.put("foundset", relatedWrapper, value.getFoundset());

			assertSame(before, value.getFoundset());
			assertEquals("test_to_relatedtest", relatedWrapper.get("relationname", relatedWrapper));
			assertFalse(relatedValue.getFoundset() == value.getFoundset());
			assertNotNull(related);
		}

		@Test
		void settingTheRelationNameSwitchesToThatFoundset()
		{
			Scriptable w = wrapper(value);
			w.put("relationname", w, "test_to_relatedtest");

			assertEquals("test_to_relatedtest", value.getFoundsetSelector());
			assertNull(value.getFoundset(), "a related foundset needs a record first");

			value.dataProviderOrRecordChanged(form.getFormModel().getRecord(0), null, false, false, false);
			assertEquals("mem:relatedtest", value.getFoundset().getDataSource());
			assertEquals(2, value.getFoundset().getSize());
		}

		@Test
		void rhinoValueOfNullIsNotFound()
		{
			assertSame(Scriptable.NOT_FOUND, FoundsetPropertyType.INSTANCE.toRhinoValue(null, pd, bean, null));
			assertFalse(FoundsetPropertyType.INSTANCE.isValueAvailableInRhino(null, pd, bean));
			assertTrue(FoundsetPropertyType.INSTANCE.isValueAvailableInRhino(value, pd, bean));
		}

		@Test
		void wrapperConvertsBackToTheSameSabloValue()
		{
			assertSame(value, FoundsetPropertyType.INSTANCE.toSabloComponentValue(wrapper(value), null, pd, bean));
		}

		@Test
		void foundsetFromRhinoCreatesAValueWithoutSelector()
		{
			FoundsetTypeSabloValue newValue = FoundsetPropertyType.INSTANCE.toSabloComponentValue(value.getFoundset(), null, pd, bean);

			assertSame(value.getFoundset(), newValue.getFoundset());
			assertNull(newValue.getFoundsetSelector());
			assertTrue(newValue.getDataproviders().isEmpty());
			assertSame(newValue, FoundsetPropertyType.INSTANCE.toSabloComponentValue(value.getFoundset(), newValue, pd, bean),
				"the same foundset keeps the previous value");
		}

		@Test
		void objectFromRhinoWithOptionsCreatesAConfiguredValue()
		{
			NativeObject dps = new NativeObject();
			dps.put("a", dps, "test1");
			NativeObject obj = new NativeObject();
			obj.put("foundset", obj, value.getFoundset());
			obj.put(FoundsetPropertyTypeConfig.DATAPROVIDERS, obj, dps);
			obj.put(FoundsetPropertyTypeConfig.SEND_DEFAULT_FORMATS, obj, Boolean.TRUE);
			obj.put(FoundsetPropertyTypeConfig.INITIAL_PREFERRED_VIEWPORT_SIZE, obj, Integer.valueOf(3));
			obj.put(FoundsetPropertyTypeConfig.SEND_SELECTION_VIEWPORT_INITIALLY, obj, Boolean.TRUE);
			obj.put(FoundsetPropertyTypeConfig.CENTER_INITIAL_VIEWPORT_ON_SELECTED, obj, Boolean.FALSE);

			FoundsetTypeSabloValue newValue = FoundsetPropertyType.INSTANCE.toSabloComponentValue(obj, null, pd, bean);

			assertAll(
				() -> assertSame(value.getFoundset(), newValue.getFoundset()),
				() -> assertEquals("test1", newValue.getDataproviders().get("a")),
				() -> assertTrue(newValue.specConfig.sendDefaultFormats),
				() -> assertEquals(3, newValue.specConfig.initialPreferredViewPortSize),
				() -> assertTrue(newValue.specConfig.sendSelectionViewportInitially),
				() -> assertFalse(newValue.specConfig.centerInitialViewportOnSelected));
		}

		@Test
		void invalidRhinoValuesAreRefused()
		{
			assertThrows(RuntimeException.class, () -> FoundsetPropertyType.INSTANCE.toSabloComponentValue("abc", null, pd, bean));
			assertNull(FoundsetPropertyType.INSTANCE.toSabloComponentValue(null, null, pd, bean));
			assertThrows(RuntimeException.class, () -> FoundsetPropertyType.INSTANCE.toSabloComponentValue(new NativeObject(), null, pd, bean),
				"an object without a foundset is refused");
		}
	}

	@Nested
	class TypeContract
	{
		@Test
		void templateValueIsAnEmptyFoundset()
		{
			JSONStringer w = new JSONStringer();
			w.object();
			FoundsetPropertyType.INSTANCE.toTemplateJSONValue(w, "fs", new JSONObject(), pd, new FormElementContext(bean.getFormElement()));
			FoundsetPropertyType.INSTANCE.toTemplateJSONValue(w, "none", null, pd, null);
			w.endObject();

			JSONObject json = new JSONObject(w.toString());
			JSONObject fs = json.getJSONObject("fs");
			assertAll(
				() -> assertFalse(json.has("none")),
				() -> assertEquals(0, fs.getInt(FoundsetTypeSabloValue.SERVER_SIZE)),
				() -> assertEquals(0, fs.getJSONArray(FoundsetTypeSabloValue.SELECTED_ROW_INDEXES).length()),
				() -> assertFalse(fs.getBoolean(FoundsetTypeSabloValue.HAS_MORE_ROWS)),
				() -> assertEquals(0, fs.getJSONObject(FoundsetTypeSabloValue.VIEW_PORT).getJSONArray(FoundsetTypeSabloValue.ROWS).length()));
		}

		@Test
		void typeWritesNothingForNullAndDelegatesOtherwise()
		{
			JSONStringer w = new JSONStringer();
			w.object();
			FoundsetPropertyType.INSTANCE.toJSON(w, "a", null, pd, allow());
			FoundsetPropertyType.INSTANCE.changesToJSON(w, "b", null, pd, allow());
			FoundsetPropertyType.INSTANCE.toJSON(w, "full", value, pd, allow());
			FoundsetPropertyType.INSTANCE.changesToJSON(w, "changes", value, pd, allow());
			w.endObject();

			JSONObject json = new JSONObject(w.toString());
			assertFalse(json.has("a"));
			assertFalse(json.has("b"));
			assertEquals(18, json.getJSONObject("full").getInt(FoundsetTypeSabloValue.SERVER_SIZE));
			assertTrue(json.getJSONObject("changes").getBoolean(FoundsetTypeSabloValue.NO_OP));
		}

		@Test
		void tableIsFoundForEachKindOfFoundsetSelector()
		{
			Form f = solution.getForm("test");

			assertEquals("mem:test", FoundsetTypeSabloValue.getTableBasedOfFoundsetPropertyFromFoundsetIdentifier("", client, f).getDataSource());
			assertEquals("mem:relatedtest",
				FoundsetTypeSabloValue.getTableBasedOfFoundsetPropertyFromFoundsetIdentifier("test_to_relatedtest", client, f).getDataSource());
			assertNull(FoundsetTypeSabloValue.getTableBasedOfFoundsetPropertyFromFoundsetIdentifier("no_such_relation", client, f));
		}

		@Test
		void defaultValueIsOnlyCreatedForAJSONObjectDefault()
		{
			assertNull(FoundsetPropertyType.INSTANCE.toSabloComponentDefaultValue(pd, bean.getFormElement(), bean, null));
			assertNull(FoundsetPropertyType.INSTANCE.toSabloComponentValue((JSONObject)null, pd, bean.getFormElement(), bean, null));
		}

		@Test
		void dataAdapterListFollowsTheSelectedRecord()
		{
			FoundsetDataAdapterList dal = value.getDataAdapterList();
			value.getFoundset().setSelectedIndex(2);

			value.setDataAdapterListToSelectedRecord();

			assertSame(value.getFoundset().getRecord(2), dal.getRecord());
			assertTrue(value.toString().contains("mem:test"));
			assertTrue(value.toString().contains("myfoundsetWithAllow"));
		}
	}
}
