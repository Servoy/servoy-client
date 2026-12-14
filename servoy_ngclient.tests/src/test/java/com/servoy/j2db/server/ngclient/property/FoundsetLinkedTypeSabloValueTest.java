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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONStringer;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.sablo.InMemPackageReader;
import org.sablo.specification.PropertyDescription;
import org.sablo.specification.WebObjectSpecification.PushToServerEnum;
import org.sablo.specification.property.BrowserConverterContext;
import org.sablo.util.ValueReference;

import com.servoy.base.solutionmodel.IBaseSMPart;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.RowManager;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.WebComponent;
import com.servoy.j2db.server.ngclient.FormElementContext;
import com.servoy.j2db.server.ngclient.IWebFormController;
import com.servoy.j2db.server.ngclient.WebFormComponent;
import com.servoy.j2db.server.ngclient.property.types.DataproviderTypeSabloValue;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.ServoyJSONObject;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Tests for {@link FoundsetLinkedTypeSabloValue} / {@link FoundsetLinkedPropertyType} with a dataprovider wrapped type: a record dependent
 * (column) value and a not record dependent (form variable) value; both linked to the same foundset property.
 */
@SuppressWarnings("nls")
class FoundsetLinkedTypeSabloValueTest extends AbstractSolutionTest
{
	@Override
	protected InMemPackageReader getTestComponents() throws IOException
	{
		HashMap<String, String> components = new HashMap<>();
		components.put("mycomponent.spec", read("FoundSetTest-mycomponent.spec"));
		return new InMemPackageReader(read("PropertyTests.manifest"), components);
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

		Form form = solution.createNewForm(validator, null, "test", "mem:test", false, new Dimension(600, 400));
		form.setNavigatorID(Form.NAVIGATOR_NONE);
		form.createNewPart(IBaseSMPart.BODY, 5);
		form.createNewScriptVariable(validator, "formVar", IColumnTypes.TEXT).setDefaultValue("'fv'");
		WebComponent bean = form.createNewWebComponent("mycustombean", "my-component");
		bean.setProperty("myfoundsetWithAllow", new ServoyJSONObject("{foundsetSelector:'',dataproviders:{firstname:'test1',lastname:'test2'}}", false));
		bean.setProperty("datalinkedDPAllow", "test1");
		bean.setProperty("datalinkedDPReject", "formVar");
	}

	@Override
	protected void setupData() throws ServoyException
	{
		BufferedDataSet ds = new BufferedDataSet(new String[] { "pk", "test1", "test2" },
			new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.TEXT });
		for (int i = 1; i <= 6; i++)
		{
			ds.addRow(new Object[] { Integer.valueOf(i), "a" + i, "b" + i });
		}
		client.getFoundSetManager().insertToDataSource("test", ds, null, new WrappedObjectReference<>(new String[] { "pk" }), true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", DUMMY_ISERVER);
		solution.setServerProxies(serverProxies);
	}

	private IWebFormController form()
	{
		return (IWebFormController)client.getFormManager().showFormInCurrentContainer("test");
	}

	private WebFormComponent bean(IWebFormController form)
	{
		return form.getFormUI().getWebComponent("mycustombean");
	}

	@SuppressWarnings("unchecked")
	private static FoundsetLinkedTypeSabloValue<Object, Object> value(WebFormComponent bean, String name)
	{
		return (FoundsetLinkedTypeSabloValue<Object, Object>)bean.getRawPropertyValue(name);
	}

	private static JSONObject toJSON(WebFormComponent bean, String name)
	{
		JSONStringer w = new JSONStringer();
		w.object();
		FoundsetLinkedPropertyType type = (FoundsetLinkedPropertyType)bean.getSpecification().getProperty(name).getType();
		type.toJSON(w, "v", value(bean, name), bean.getSpecification().getProperty(name), new BrowserConverterContext(bean, PushToServerEnum.allow));
		w.endObject();
		return new JSONObject(w.toString()).getJSONObject("v");
	}

	private static JSONObject changes(WebFormComponent bean, String name)
	{
		JSONStringer w = new JSONStringer();
		w.object();
		FoundsetLinkedPropertyType type = (FoundsetLinkedPropertyType)bean.getSpecification().getProperty(name).getType();
		type.changesToJSON(w, "v", value(bean, name), bean.getSpecification().getProperty(name), new BrowserConverterContext(bean, PushToServerEnum.allow));
		w.endObject();
		JSONObject json = new JSONObject(w.toString());
		return json.optJSONObject("v");
	}

	private static void fromJSON(WebFormComponent bean, String name, Object json, PushToServerEnum pushToServer)
	{
		PropertyDescription pd = bean.getSpecification().getProperty(name);
		FoundsetLinkedPropertyType type = (FoundsetLinkedPropertyType)pd.getType();
		type.fromJSON(json, value(bean, name), pd, new BrowserConverterContext(bean, pushToServer), new ValueReference<>(Boolean.FALSE));
	}

	@Nested
	class RecordDependent
	{
		@Test
		void fullValueIsAViewportWithTheColumnValues()
		{
			WebFormComponent bean = bean(form());

			JSONObject json = toJSON(bean, "datalinkedDPAllow");

			JSONArray vp = json.getJSONArray(FoundsetLinkedPropertyType.VIEWPORT_VALUE);
			assertEquals("myfoundsetWithAllow", json.getString(FoundsetLinkedPropertyType.FOR_FOUNDSET_PROPERTY_NAME));
			assertEquals(6, vp.length());
			assertEquals("a1", vp.getString(0));
			assertEquals("a6", vp.getString(5));
		}

		@Test
		void recordChangeIsSentAsViewportUpdate() throws Exception
		{
			IWebFormController form = form();
			WebFormComponent bean = bean(form);
			toJSON(bean, "datalinkedDPAllow");

			form.getFormModel().getRecord(3).startEditing();
			form.getFormModel().getRecord(3).setValue("test1", "changed");
			JSONObject json = changes(bean, "datalinkedDPAllow");

			JSONArray updates = json.getJSONArray(FoundsetLinkedPropertyType.VIEWPORT_VALUE_UPDATE);
			assertEquals(1, updates.length());
			assertEquals(3, updates.getJSONObject(0).getInt("startIndex"));
			assertEquals("changed", updates.getJSONObject(0).getJSONArray("rows").getString(0));
		}

		@Test
		void noChangesWriteNothing()
		{
			WebFormComponent bean = bean(form());
			toJSON(bean, "datalinkedDPAllow");

			assertNull(changes(bean, "datalinkedDPAllow"));
		}

		@Test
		void viewportChangeFromClientOnlyChangesThePropertyNotTheRecord()
		{
			// the record itself is only changed by the svyPush that follows (see FoundsetLinkedTest)
			IWebFormController form = form();
			WebFormComponent bean = bean(form);
			toJSON(bean, "datalinkedDPAllow");
			String rowId = RowManager.createPKHashKey(new Object[] { Integer.valueOf(5) });

			fromJSON(bean, "datalinkedDPAllow", new JSONArray().put(new JSONObject().put(ViewportDataChangeMonitor.VIEWPORT_CHANGED,
				new JSONObject().put(FoundsetTypeSabloValue.ROW_ID_COL_KEY, rowId).put(FoundsetTypeSabloValue.VALUE_KEY, "fromClient"))),
				PushToServerEnum.allow);

			assertEquals("a5", form.getFormModel().getRecord(4).getValue("test1"));
			assertEquals("a1", ((DataproviderTypeSabloValue)value(bean, "datalinkedDPAllow").getWrappedValue()).getValue(),
				"after the update the property follows the selected record again");
		}

		@Test
		void viewportChangeFromClientForAnUnknownRecordChangesNothing()
		{
			IWebFormController form = form();
			WebFormComponent bean = bean(form);
			toJSON(bean, "datalinkedDPAllow");
			String rowId = RowManager.createPKHashKey(new Object[] { Integer.valueOf(500) });

			fromJSON(bean, "datalinkedDPAllow", new JSONArray().put(new JSONObject().put(ViewportDataChangeMonitor.VIEWPORT_CHANGED,
				new JSONObject().put(FoundsetTypeSabloValue.ROW_ID_COL_KEY, rowId).put(FoundsetTypeSabloValue.VALUE_KEY, "fromClient"))),
				PushToServerEnum.allow);

			assertNull(changes(bean, "datalinkedDPAllow"));
		}

		@Test
		void singleValueChangeForARecordDependentPropertyIsIgnored()
		{
			IWebFormController form = form();
			WebFormComponent bean = bean(form);

			fromJSON(bean, "datalinkedDPAllow", new JSONArray().put(new JSONObject().put("propertyChange", "x")), PushToServerEnum.allow);

			assertEquals("a1", ((DataproviderTypeSabloValue)value(bean, "datalinkedDPAllow").getWrappedValue()).getValue());
		}

		@Test
		void rejectedUpdatesResendTheWholeViewport()
		{
			WebFormComponent bean = bean(form());
			toJSON(bean, "datalinkedDPAllow");

			fromJSON(bean, "datalinkedDPAllow", new JSONArray().put(new JSONObject().put(ViewportDataChangeMonitor.VIEWPORT_CHANGED,
				new JSONObject().put(FoundsetTypeSabloValue.ROW_ID_COL_KEY, "x").put(FoundsetTypeSabloValue.VALUE_KEY, "y"))), PushToServerEnum.reject);

			assertEquals(6, changes(bean, "datalinkedDPAllow").getJSONArray(FoundsetLinkedPropertyType.VIEWPORT_VALUE).length());
		}
	}

	@Nested
	class NotRecordDependent
	{
		@Test
		void fullValueIsASingleValue()
		{
			WebFormComponent bean = bean(form());

			JSONObject json = toJSON(bean, "datalinkedDPReject");

			assertEquals("fv", json.getString(FoundsetLinkedPropertyType.SINGLE_VALUE));
			assertFalse(json.has(FoundsetLinkedPropertyType.VIEWPORT_VALUE));
		}

		@Test
		void changeOfTheFormVariableIsSentAsSingleValueUpdate()
		{
			IWebFormController form = form();
			WebFormComponent bean = bean(form);
			toJSON(bean, "datalinkedDPReject");

			form.getFormScope().put("formVar", form.getFormScope(), "newValue");

			assertEquals("newValue", changes(bean, "datalinkedDPReject").getString(FoundsetLinkedPropertyType.SINGLE_VALUE_UPDATE));
		}

		@Test
		void viewportChangeForANotRecordDependentPropertyIsIgnored()
		{
			IWebFormController form = form();
			WebFormComponent bean = bean(form);

			fromJSON(bean, "datalinkedDPReject", new JSONArray().put(new JSONObject().put(ViewportDataChangeMonitor.VIEWPORT_CHANGED,
				new JSONObject().put(FoundsetTypeSabloValue.ROW_ID_COL_KEY, "x").put(FoundsetTypeSabloValue.VALUE_KEY, "y"))), PushToServerEnum.allow);

			assertEquals("fv", form.getFormScope().get("formVar"));
		}

		@Test
		void scriptingCanSetANewDataproviderValue()
		{
			IWebFormController form = form();
			WebFormComponent bean = bean(form);
			PropertyDescription pd = bean.getSpecification().getProperty("datalinkedDPReject");
			FoundsetLinkedPropertyType type = (FoundsetLinkedPropertyType)pd.getType();
			FoundsetLinkedTypeSabloValue<Object, Object> previous = value(bean, "datalinkedDPReject");

			assertSame(previous, type.toSabloComponentValue("fromScripting", previous, pd, bean));
			assertNull(type.toSabloComponentValue(null, previous, pd, bean));
			assertEquals("fromScripting", type.toRhinoValue(previous, pd, bean, null));
			assertTrue(type.isValueAvailableInRhino(previous, pd, bean));
		}
	}

	@Nested
	class TypeContract
	{
		@Test
		void templateValueContainsTheForFoundsetName()
		{
			WebFormComponent bean = bean(form());
			PropertyDescription pd = bean.getSpecification().getProperty("datalinkedDPAllow");
			FoundsetLinkedPropertyType type = (FoundsetLinkedPropertyType)pd.getType();
			JSONStringer w = new JSONStringer();
			w.object();
			type.toTemplateJSONValue(w, "t", "test1", pd, new FormElementContext(bean.getFormElement()));
			type.toTemplateJSONValue(w, "none", null, pd, null);
			w.endObject();

			JSONObject json = new JSONObject(w.toString());
			assertEquals("myfoundsetWithAllow", json.getJSONObject("t").getString(FoundsetLinkedPropertyType.FOR_FOUNDSET_PROPERTY_NAME));
			assertFalse(json.getJSONObject("t").has(FoundsetLinkedPropertyType.SINGLE_VALUE), "a dataprovider has no template value");
			assertFalse(json.has("none"));
			assertTrue(type.valueInTemplate("test1", pd, null));
		}

		@Test
		void nullValuesAreWrittenAsNullOrNotAtAll()
		{
			WebFormComponent bean = bean(form());
			PropertyDescription pd = bean.getSpecification().getProperty("datalinkedDPAllow");
			FoundsetLinkedPropertyType type = (FoundsetLinkedPropertyType)pd.getType();
			JSONStringer w = new JSONStringer();
			w.object();
			type.toJSON(w, "full", null, pd, null);
			type.changesToJSON(w, "changes", null, pd, null);
			w.endObject();

			JSONObject json = new JSONObject(w.toString());
			assertTrue(json.isNull("full"));
			assertFalse(json.has("changes"));
			assertNull(type.toSabloComponentValue((Object)null, pd, bean.getFormElement(), bean, null));
		}

		@Test
		void dependenciesStartWithTheFoundsetProperty()
		{
			WebFormComponent bean = bean(form());
			PropertyDescription pd = bean.getSpecification().getProperty("datalinkedDPAllow");
			FoundsetLinkedPropertyType type = (FoundsetLinkedPropertyType)pd.getType();

			assertEquals("myfoundsetWithAllow", List.of(type.getDependencies(pd)).get(0));
			JSONStringer w = new JSONStringer();
			w.object();
			type.writeClientSideTypeName(w, "n", pd);
			w.endObject();
			assertEquals(FoundsetLinkedPropertyType.CONVERSION_NAME, new JSONObject(w.toString()).getString("n"));
		}

		@Test
		void wrappedDataLinkedValueIsTheDataproviderValue()
		{
			WebFormComponent bean = bean(form());
			PropertyDescription pd = bean.getSpecification().getProperty("datalinkedDPAllow");
			FoundsetLinkedPropertyType type = (FoundsetLinkedPropertyType)pd.getType();
			FoundsetLinkedTypeSabloValue<Object, Object> v = value(bean, "datalinkedDPAllow");

			assertSame(v.getWrappedValue(), type.getWrappedDataLinkedValue(v, pd).getLeft());
			assertNull(type.getWrappedDataLinkedValue(null, pd));
			assertSame(v.getWrappedValue(), FoundsetLinkedTypeSabloValue.unwrapIfNeeded(v));
			assertEquals("x", FoundsetLinkedTypeSabloValue.unwrapIfNeeded("x"));
			assertEquals("foundsetLinked(" + v.getWrappedValue() + ")", v.toString());
		}
	}
}
