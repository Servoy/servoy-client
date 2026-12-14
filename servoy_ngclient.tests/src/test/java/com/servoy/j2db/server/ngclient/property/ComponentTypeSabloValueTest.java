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

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONStringer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.sablo.IChangeListener;
import org.sablo.InMemPackageReader;
import org.sablo.specification.PropertyDescription;
import org.sablo.specification.WebObjectApiFunctionDefinition;
import org.sablo.util.ValueReference;
import org.sablo.websocket.utils.JSONUtils.FullValueToJSONConverter;

import com.servoy.base.solutionmodel.IBaseSMPart;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.IFoundSetInternal;
import com.servoy.j2db.dataprocessing.RowManager;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.WebComponent;
import com.servoy.j2db.server.ngclient.FormElementContext;
import com.servoy.j2db.server.ngclient.IWebFormController;
import com.servoy.j2db.server.ngclient.ServoyDataConverterContext;
import com.servoy.j2db.server.ngclient.WebFormComponent;
import com.servoy.j2db.server.ngclient.component.RuntimeWebComponent;
import com.servoy.j2db.server.ngclient.property.types.PropertyPath;
import com.servoy.j2db.server.ngclient.utils.NGUtils;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Tests for {@link ComponentTypeSabloValue} and {@link ComponentPropertyType}: a parent component ("comp-holder") that has a
 * foundset linked child component property and a plain (not foundset linked) child component property, both servoydefault-textfield.
 */
@SuppressWarnings("nls")
class ComponentTypeSabloValueTest extends AbstractSolutionTest
{
	private static final String MANIFEST = "Manifest-Version: 1.0\n\nName: compholder.spec\nWeb-Component: True\n";
	private static final String SPEC = "{\"name\":\"comp-holder\",\"definition\":\"compholder.js\",\"libraries\":[],\"model\":{" +
		"\"myfoundset\":{\"type\":\"foundset\",\"pushToServer\":\"allow\",\"initialPreferredViewPortSize\":15}," +
		"\"linkedChild\":{\"type\":\"component\",\"forFoundset\":\"myfoundset\",\"pushToServer\":\"allow\"}," +
		"\"plainChild\":{\"type\":\"component\",\"pushToServer\":\"allow\"}," +
		"\"editable\":{\"type\":\"protected\",\"blockingOn\":false,\"default\":true}}}";

	private IWebFormController form;
	private WebFormComponent holder;
	private ComponentTypeSabloValue linked;
	private ComponentTypeSabloValue plain;

	@Override
	protected InMemPackageReader getTestComponents()
	{
		HashMap<String, String> components = new HashMap<>();
		components.put("compholder.spec", SPEC);
		return new InMemPackageReader(MANIFEST, components);
	}

	@Override
	protected void fillTestSolution() throws ServoyException
	{
		// a dummy first form so that the solution does not show our test form too soon
		Form dummy = solution.createNewForm(validator, null, "dummyForm", null, false, new Dimension(600, 400));
		dummy.setNavigatorID(Form.NAVIGATOR_NONE);
		solution.setFirstFormID(dummy.getUUID().toString());

		Form main = solution.createNewForm(validator, null, "main", "mem:test", false, new Dimension(600, 400));
		main.setNavigatorID(Form.NAVIGATOR_NONE);
		main.createNewPart(IBaseSMPart.BODY, 400);
		main.createNewScriptVariable(validator, "formVar", IColumnTypes.TEXT).setDefaultValue("'fv'");
		WebComponent holderPersist = main.createNewWebComponent("holder", "comp-holder");
		holderPersist.setProperty("myfoundset", new JSONObject().put("foundsetSelector", "").put("dataproviders", new JSONObject()));
		holderPersist.setProperty("linkedChild", new JSONObject().put("typeName", "servoydefault-textfield").put("definition",
			new JSONObject().put("name", "tf").put("dataProviderID", "test1").put("toolTipText", "tip")));
		holderPersist.setProperty("plainChild", new JSONObject().put("typeName", "servoydefault-textfield").put("definition",
			new JSONObject().put("name", "ptf").put("dataProviderID", "formVar")));

		// a form with a component property whose design value misses the mandatory "typeName"
		Form broken = solution.createNewForm(validator, null, "broken", "mem:test", false, new Dimension(600, 400));
		broken.setNavigatorID(Form.NAVIGATOR_NONE);
		WebComponent brokenHolder = broken.createNewWebComponent("holder2", "comp-holder");
		brokenHolder.setProperty("plainChild", new JSONObject().put("definition", new JSONObject().put("name", "x")));
	}

	@Override
	protected void setupData() throws ServoyException
	{
		BufferedDataSet ds = new BufferedDataSet(new String[] { "pk", "test1", "test2" },
			new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.TEXT });
		for (int i = 1; i <= 5; i++)
		{
			ds.addRow(new Object[] { Integer.valueOf(i), "a" + i, "b" + i });
		}
		client.getFoundSetManager().insertToDataSource("test", ds, null, new WrappedObjectReference<>(new String[] { "pk" }), true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", DUMMY_ISERVER);
		solution.setServerProxies(serverProxies);
	}

	@BeforeEach
	void showForm()
	{
		form = (IWebFormController)client.getFormManager().showFormInCurrentContainer("main");
		holder = form.getFormUI().getWebComponent("holder");
		linked = (ComponentTypeSabloValue)holder.getRawPropertyValue("linkedChild");
		plain = (ComponentTypeSabloValue)holder.getRawPropertyValue("plainChild");
	}

	private static JSONObject initial(ComponentTypeSabloValue value)
	{
		JSONStringer w = new JSONStringer();
		value.initialToJSON(w, ComponentPropertyType.INSTANCE);
		return new JSONObject(w.toString());
	}

	private static JSONObject changes(ComponentTypeSabloValue value)
	{
		JSONStringer w = new JSONStringer();
		value.changesToJSON(w, ComponentPropertyType.INSTANCE);
		return new JSONObject(w.toString());
	}

	private static JSONObject full(ComponentTypeSabloValue value)
	{
		JSONStringer w = new JSONStringer();
		value.fullToJSON(w, ComponentPropertyType.INSTANCE);
		return new JSONObject(w.toString());
	}

	private void browserUpdate(ComponentTypeSabloValue value, JSONObject update)
	{
		value.browserUpdatesReceived(new JSONArray().put(update));
	}

	@Nested
	class ChildCreation
	{
		@Test
		void bothChildComponentsAreCreatedWithTheirDesignNames()
		{
			assertAll(
				() -> assertEquals("tf", linked.getChildComponent().getName()),
				() -> assertEquals("ptf", plain.getChildComponent().getName()),
				() -> assertEquals("tf", linked.getName()),
				() -> assertTrue(linked.toString().contains("tf"), linked.toString()));
		}

		@Test
		void linkedChildDataproviderIsRegisteredOnTheFoundsetForSorting()
		{
			FoundsetTypeSabloValue fs = (FoundsetTypeSabloValue)holder.getRawPropertyValue("myfoundset");
			assertEquals("test1", fs.recordDataLinkedPropertyIDToColumnDP.get("tf"));
		}

		@Test
		void parentEditableIsPropagatedToTheChildren()
		{
			holder.setProperty("editable", Boolean.FALSE);

			assertEquals(Boolean.FALSE, linked.getChildComponent().getProperty("editable"));
		}

		@Test
		void componentPropertyWithoutTypeNameIsSkippedAndTheFormStillLoads()
		{
			IWebFormController brokenForm = (IWebFormController)client.getFormManager().leaseFormPanel("broken");

			assertNotNull(brokenForm, "a component property with an invalid design value must not prevent the form from loading");
			assertNull(brokenForm.getFormUI().getWebComponent("holder2").getRawPropertyValue("plainChild"));
		}
	}

	@Nested
	class ToJSON
	{
		@Test
		void fullValueOfFoundsetLinkedChildSendsRecordBasedPropertyOnlyThroughTheViewport()
		{
			JSONObject json = full(linked);

			JSONArray viewport = json.getJSONArray(ComponentPropertyType.MODEL_VIEWPORT_KEY);
			assertAll(
				() -> assertEquals("myfoundset", json.getString(FoundsetLinkedPropertyType.FOR_FOUNDSET_PROPERTY_NAME)),
				() -> assertEquals("servoydefault-textfield", json.getString("componentDirectiveName")),
				() -> assertEquals("tf", json.getString("name")),
				() -> assertEquals("tip", json.getJSONObject("model").getString("toolTipText")),
				() -> assertFalse(json.getJSONObject("model").has("dataProviderID"), "record based property must not be in the shared model"),
				() -> assertEquals(new JSONArray().put("dataProviderID").toString(),
					json.getJSONObject(ComponentPropertyType.FOUNDSET_CONFIG_PROPERTY_NAME).getJSONArray(ComponentPropertyType.RECORD_BASED_PROPERTIES)
						.toString()),
				() -> assertEquals(5, viewport.length()),
				() -> assertEquals("a1", viewport.getJSONObject(0).getString("dataProviderID")),
				() -> assertEquals("a5", viewport.getJSONObject(4).getString("dataProviderID")));
		}

		@Test
		void fullValueOfPlainChildSendsTheDataproviderValueInTheModel()
		{
			JSONObject json = full(plain);

			assertAll(
				() -> assertEquals("fv", json.getJSONObject("model").getString("dataProviderID")),
				() -> assertFalse(json.has(FoundsetLinkedPropertyType.FOR_FOUNDSET_PROPERTY_NAME)),
				() -> assertFalse(json.has(ComponentPropertyType.MODEL_VIEWPORT_KEY)),
				() -> assertFalse(json.has(ComponentPropertyType.FOUNDSET_CONFIG_PROPERTY_NAME)));
		}

		@Test
		void initialValueOfFoundsetLinkedChildContainsRuntimeModelAndViewport()
		{
			JSONObject updates = initial(linked).getJSONObject(ComponentPropertyType.PROPERTY_UPDATES_KEY);

			assertAll(
				() -> assertFalse(updates.getJSONObject(ComponentPropertyType.MODEL_KEY).has("dataProviderID")),
				() -> assertEquals(5, updates.getJSONArray(ComponentPropertyType.MODEL_VIEWPORT_KEY).length()),
				() -> assertEquals("a2", updates.getJSONArray(ComponentPropertyType.MODEL_VIEWPORT_KEY).getJSONObject(1).getString("dataProviderID")));
		}

		@Test
		void initialValueOfPlainChildContainsTheDataproviderValueAndNoViewport()
		{
			JSONObject updates = initial(plain).getJSONObject(ComponentPropertyType.PROPERTY_UPDATES_KEY);

			assertEquals("fv", updates.getJSONObject(ComponentPropertyType.MODEL_KEY).getString("dataProviderID"));
			assertFalse(updates.has(ComponentPropertyType.MODEL_VIEWPORT_KEY));
		}

		@Test
		void changesWithoutAnyChangeSendNoOp()
		{
			initial(linked);

			JSONObject json = changes(linked);

			assertTrue(json.getBoolean(ComponentTypeSabloValue.NO_OP));
			assertFalse(json.has(ComponentPropertyType.PROPERTY_UPDATES_KEY));
		}

		@Test
		void recordChangeIsSentAsGranularViewportUpdate() throws Exception
		{
			initial(linked);

			form.getFormModel().getRecord(1).startEditing();
			form.getFormModel().getRecord(1).setValue("test1", "zz");
			JSONObject json = changes(linked);

			JSONArray vpChanges = json.getJSONObject(ComponentPropertyType.PROPERTY_UPDATES_KEY).getJSONArray(ComponentPropertyType.MODEL_VIEWPORT_CHANGES_KEY);
			assertAll(
				() -> assertEquals(1, vpChanges.length()),
				() -> assertEquals(1, vpChanges.getJSONObject(0).getInt("startIndex")),
				() -> assertEquals(1, vpChanges.getJSONObject(0).getInt("endIndex")),
				() -> assertEquals("zz", vpChanges.getJSONObject(0).getJSONArray("rows").getJSONObject(0).getString("dataProviderID")));
		}

		@Test
		void nonRecordPropertyChangeOfChildIsSentInTheModel()
		{
			initial(linked);

			linked.getChildComponent().setProperty("transparent", Boolean.TRUE);
			JSONObject json = changes(linked);

			JSONObject model = json.getJSONObject(ComponentPropertyType.PROPERTY_UPDATES_KEY).getJSONObject(ComponentPropertyType.MODEL_KEY);
			assertTrue(model.getBoolean("transparent"));
			assertFalse(model.has("dataProviderID"));
		}

		@Test
		void typeWritesNothingForANullValue()
		{
			PropertyDescription pd = holder.getSpecification().getProperty("linkedChild");
			JSONStringer w = new JSONStringer();
			w.object();
			ComponentPropertyType.INSTANCE.toJSON(w, "a", null, pd, null);
			ComponentPropertyType.INSTANCE.changesToJSON(w, "b", null, pd, null);
			ComponentPropertyType.INSTANCE.initialToJSON(w, "c", null, pd, null);
			w.endObject();

			assertEquals("{}", w.toString());
		}

		@Test
		void typeDelegatesToTheSabloValueUnderTheGivenKey()
		{
			PropertyDescription pd = holder.getSpecification().getProperty("plainChild");
			JSONStringer w = new JSONStringer();
			w.object();
			ComponentPropertyType.INSTANCE.toJSON(w, "full", plain, pd, null);
			ComponentPropertyType.INSTANCE.changesToJSON(w, "changes", plain, pd, null);
			ComponentPropertyType.INSTANCE.initialToJSON(w, "initial", plain, pd, null);
			w.endObject();

			JSONObject json = new JSONObject(w.toString());
			assertEquals("ptf", json.getJSONObject("full").getString("name"));
			assertTrue(json.getJSONObject("changes").getBoolean(ComponentTypeSabloValue.NO_OP));
			assertTrue(json.getJSONObject("initial").has(ComponentPropertyType.PROPERTY_UPDATES_KEY));
		}
	}

	@Nested
	class TemplateJSON
	{
		private PropertyDescription linkedPd()
		{
			return holder.getSpecification().getProperty("linkedChild");
		}

		private JSONObject template(ComponentTypeFormElementValue value)
		{
			JSONStringer w = new JSONStringer();
			w.object();
			ComponentPropertyType.INSTANCE.toTemplateJSONValue(w, "x", value, linkedPd(),
				new FormElementContext(holder.getFormElement(), new ServoyDataConverterContext(form), null));
			w.endObject();
			return new JSONObject(w.toString());
		}

		@Test
		void templateOfFoundsetLinkedChildHasAnEmptyViewportAndTheRecordBasedProperties()
		{
			JSONObject json = template((ComponentTypeFormElementValue)holder.getFormElement().getPropertyValue("linkedChild")).getJSONObject("x");

			assertAll(
				() -> assertEquals("tf", json.getString("name")),
				() -> assertEquals("tip", json.getJSONObject("model").getString("toolTipText")),
				() -> assertEquals(0, json.getJSONArray(ComponentPropertyType.MODEL_VIEWPORT_KEY).length()),
				() -> assertEquals("dataProviderID",
					json.getJSONObject(ComponentPropertyType.FOUNDSET_CONFIG_PROPERTY_NAME).getJSONArray(ComponentPropertyType.RECORD_BASED_PROPERTIES)
						.getString(0)));
		}

		@Test
		void templateOfNullValueWritesNothing()
		{
			assertEquals(0, template(null).length());
		}

		@Test
		void apiCallTypesFromDesignAreWrittenForCallOnAllRecords()
		{
			JSONArray callTypes = new JSONArray()
				.put(new JSONObject().put(ComponentPropertyType.CALL_ON_KEY, ComponentPropertyType.CALL_ON_ALL_RECORDS)
					.put(ComponentPropertyType.FUNCTION_NAME_KEY, "requestFocus"))
				.put(new JSONObject().put(ComponentPropertyType.CALL_ON_KEY, ComponentPropertyType.CALL_ON_SELECTED_RECORD)
					.put(ComponentPropertyType.FUNCTION_NAME_KEY, "getValue"));
			ComponentTypeFormElementValue value = ComponentPropertyType.INSTANCE.getFormElementValue(callTypes, linkedPd(), new PropertyPath(),
				linked.getChildComponent().getFormElement(), client.getFlattenedSolution());

			JSONArray written = template(value).getJSONObject("x").getJSONObject(ComponentPropertyType.FOUNDSET_CONFIG_PROPERTY_NAME)
				.getJSONArray(ComponentPropertyType.API_CALL_TYPES_KEY);

			assertEquals(1, written.length());
			assertEquals(ComponentPropertyType.CALL_ON_ALL_RECORDS, written.getJSONObject(0).getInt("requestFocus"));
		}

		@Test
		void apiCallTypesOfTheSpecAreOnlyThoseMarkedCallOnAllRecords()
		{
			WebObjectApiFunctionDefinition onAll = mock(WebObjectApiFunctionDefinition.class);
			when(onAll.getCustomConfigOptions()).thenReturn(new JSONObject().put(ComponentPropertyType.CALL_ON_KEY, ComponentPropertyType.CALL_ON_ALL_RECORDS));
			WebObjectApiFunctionDefinition onSelected = mock(WebObjectApiFunctionDefinition.class);
			when(onSelected.getCustomConfigOptions()).thenReturn(new JSONObject());
			WebObjectApiFunctionDefinition noConfig = mock(WebObjectApiFunctionDefinition.class);
			Map<String, WebObjectApiFunctionDefinition> apis = new LinkedHashMap<>();
			apis.put("all", onAll);
			apis.put("selected", onSelected);
			apis.put("none", noConfig);

			assertEquals(List.of("all"), ComponentPropertyType.INSTANCE.findCallTypesInApiSpecDefinition(apis));
			assertNull(ComponentPropertyType.INSTANCE.findCallTypesInApiSpecDefinition(Map.of("selected", onSelected)));
			assertNull(ComponentPropertyType.INSTANCE.findCallTypesInApiSpecDefinition(null));
		}
	}

	@Nested
	class BrowserUpdates
	{
		private String rowId(int pk)
		{
			return RowManager.createPKHashKey(new Object[] { Integer.valueOf(pk) });
		}

		@Test
		void svyApplyOfRecordBasedPropertyIsPushedToThatRecord()
		{
			browserUpdate(linked, new JSONObject().put("svyApply", new JSONObject().put(FoundsetTypeSabloValue.ROW_ID_COL_KEY, rowId(3))
				.put(ComponentPropertyType.PROPERTY_NAME_KEY, "dataProviderID").put(ComponentPropertyType.VALUE_KEY, "new")));

			assertEquals("new", form.getFormModel().getRecord(2).getValue("test1"));
			assertEquals("a1", form.getFormModel().getRecord(0).getValue("test1"));
		}

		@Test
		void svyApplyOfPlainChildIsPushedToTheFormVariable()
		{
			browserUpdate(plain, new JSONObject().put("svyApply",
				new JSONObject().put(ComponentPropertyType.PROPERTY_NAME_KEY, "dataProviderID").put(ComponentPropertyType.VALUE_KEY, "changed")));

			assertEquals("changed", form.getFormScope().get("formVar"));
		}

		@Test
		void handlerExecWithRowIdSelectsThatRecord()
		{
			browserUpdate(linked, new JSONObject().put("handlerExec", new JSONObject().put("eventType", "onActionMethodID")
				.put("args", new JSONArray()).put("rowId", rowId(4))));

			assertEquals(3, form.getFormModel().getSelectedIndex());
		}

		@Test
		void handlerExecWithUnknownRowIdKeepsTheSelection()
		{
			browserUpdate(linked, new JSONObject().put("handlerExec", new JSONObject().put("eventType", "onActionMethodID")
				.put("args", new JSONArray()).put("rowId", rowId(99))));

			assertEquals(0, form.getFormModel().getSelectedIndex());
		}

		@Test
		void viewportChangeOfARecordOutsideTheFoundsetDoesNotChangeData()
		{
			browserUpdate(linked, new JSONObject().put(ViewportDataChangeMonitor.VIEWPORT_CHANGED, new JSONObject()
				.put(FoundsetTypeSabloValue.ROW_ID_COL_KEY, rowId(99)).put(FoundsetTypeSabloValue.DATAPROVIDER_KEY, "dataProviderID")
				.put(FoundsetTypeSabloValue.VALUE_KEY, "x")));

			for (int i = 0; i < 5; i++)
			{
				assertEquals("a" + (i + 1), form.getFormModel().getRecord(i).getValue("test1"));
			}
		}

		@Test
		void updatesAreIgnoredWhenThereIsNoChildComponent()
		{
			linked.detach();

			browserUpdate(linked, new JSONObject().put("svyApply", new JSONObject().put(FoundsetTypeSabloValue.ROW_ID_COL_KEY, rowId(3))
				.put(ComponentPropertyType.PROPERTY_NAME_KEY, "dataProviderID").put(ComponentPropertyType.VALUE_KEY, "new")));

			assertEquals("a3", form.getFormModel().getRecord(2).getValue("test1"));
		}

		@Test
		void fromJSONOfTheTypeForwardsToThePreviousValue()
		{
			PropertyDescription pd = holder.getSpecification().getProperty("plainChild");
			JSONArray update = new JSONArray().put(new JSONObject().put("svyApply",
				new JSONObject().put(ComponentPropertyType.PROPERTY_NAME_KEY, "dataProviderID").put(ComponentPropertyType.VALUE_KEY, "viaType")));

			assertEquals(plain, ComponentPropertyType.INSTANCE.fromJSON(update, plain, pd, null, new ValueReference<>(Boolean.FALSE)));
			assertEquals("viaType", form.getFormScope().get("formVar"));
			assertNull(ComponentPropertyType.INSTANCE.fromJSON(update, null, pd, null, new ValueReference<>(Boolean.FALSE)));
		}
	}

	@Nested
	class AttachDetach
	{
		@Test
		void detachDisposesTheChildAndAttachCreatesItAgain()
		{
			linked.detach();
			assertNull(linked.getChildComponent());
			assertTrue(linked.toString().contains("not yet attached"));

			IChangeListener monitor = mock(IChangeListener.class);
			linked.attachToBaseObject(monitor, holder);

			assertNotNull(linked.getChildComponent());
			assertEquals("tf", linked.getChildComponent().getName());
			verify(monitor, atLeastOnce()).valueChanged();
		}

		@Test
		void fullValueWithoutChildWritesTheTemplateValuesIncludingRecordBasedDataprovider()
		{
			// attached to a parent that has no foundset value (yet): the child component can't be created
			linked.detach();
			INGWebObjectContext noFoundsetContext = mock(INGWebObjectContext.class);
			when(noFoundsetContext.getUnderlyingWebObject()).thenReturn(holder);
			linked.attachToBaseObject(mock(IChangeListener.class), noFoundsetContext);
			assertNull(linked.getChildComponent());

			JSONObject json = full(linked);

			assertEquals("tf", json.getString("name"));
			assertEquals("test1", json.getJSONObject("model").getString("dataProviderID"));
			assertFalse(json.has(ComponentPropertyType.MODEL_VIEWPORT_KEY));
		}

		@Test
		void detachTwiceIsHarmless()
		{
			plain.detach();
			plain.detach();

			assertNull(plain.getChildComponent());
		}
	}

	@Nested
	class TypeContract
	{
		@Test
		void rhinoValueIsTheRuntimeComponentOfTheChild()
		{
			PropertyDescription pd = holder.getSpecification().getProperty("plainChild");

			assertAll(
				() -> assertTrue(ComponentPropertyType.INSTANCE.isValueAvailableInRhino(plain, pd, holder)),
				() -> assertFalse(ComponentPropertyType.INSTANCE.isValueAvailableInRhino(null, pd, holder)),
				() -> assertInstanceOf(RuntimeWebComponent.class, ComponentPropertyType.INSTANCE.toRhinoValue(plain, pd, holder, null)),
				() -> assertNull(ComponentPropertyType.INSTANCE.toRhinoValue(null, pd, holder, null)));
		}

		@Test
		void rhinoValueIsNotAvailableAfterDetach()
		{
			PropertyDescription pd = holder.getSpecification().getProperty("plainChild");
			plain.detach();

			assertFalse(ComponentPropertyType.INSTANCE.isValueAvailableInRhino(plain, pd, holder));
			assertNull(plain.getRuntimeComponent());
		}

		@Test
		void configIsOnlyCreatedForANonEmptyForFoundset()
		{
			assertNull(ComponentPropertyType.INSTANCE.parseConfig(null));
			assertNull(ComponentPropertyType.INSTANCE.parseConfig(new JSONObject()));
			assertNull(ComponentPropertyType.INSTANCE.parseConfig(new JSONObject().put("forFoundset", "")));
			assertEquals("fs", ((ComponentTypeConfig)ComponentPropertyType.INSTANCE.parseConfig(new JSONObject().put("forFoundset", "fs"))).forFoundset);
		}

		@Test
		void dependenciesAreTheLinkedFoundsetProperty()
		{
			assertEquals(List.of("myfoundset"), List.of(ComponentPropertyType.INSTANCE.getDependencies(holder.getSpecification().getProperty("linkedChild"))));
			assertNull(ComponentPropertyType.INSTANCE.getDependencies(holder.getSpecification().getProperty("plainChild")));
			assertEquals("myfoundset", ComponentPropertyType.INSTANCE.forFoundsetTypedPropertyName(holder.getSpecification().getProperty("linkedChild")));
			assertNull(ComponentPropertyType.INSTANCE.forFoundsetTypedPropertyName(holder.getSpecification().getProperty("plainChild")));
		}

		@Test
		void clientSideTypeNameIsComponent()
		{
			JSONStringer w = new JSONStringer();
			w.object();
			assertTrue(ComponentPropertyType.INSTANCE.writeClientSideTypeName(w, "t", null));
			w.endObject();

			assertEquals("{\"t\":\"component\"}", w.toString());
		}

		@Test
		void resetI18nKeepsTheValue()
		{
			assertEquals(plain, ComponentPropertyType.INSTANCE.resetI18nValue(plain, null, holder));
			assertNull(ComponentPropertyType.INSTANCE.resetI18nValue(null, null, holder));
			assertEquals(linked, ComponentPropertyType.INSTANCE.resetI18nValue(linked, null, holder));
			assertEquals("tip", full(linked).getJSONObject("model").getString("toolTipText"), "non i18n values stay as they are");
		}
	}

	@Test
	void foundsetOfTheFormIsUsedByTheLinkedChild()
	{
		IFoundSetInternal fs = ((FoundsetTypeSabloValue)holder.getRawPropertyValue("myfoundset")).getFoundset();
		assertEquals(form.getFormModel(), fs);
		JSONObject all = new JSONObject(NGUtils.formComponentPropertiesToString(form.getFormUI(), FullValueToJSONConverter.INSTANCE));
		assertEquals(5, all.getJSONObject("holder").getJSONObject("linkedChild").getJSONArray(ComponentPropertyType.MODEL_VIEWPORT_KEY).length());
	}
}
