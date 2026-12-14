package com.servoy.j2db.server.ngclient;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import java.awt.Dimension;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;

import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mozilla.javascript.Function;
import org.sablo.IllegalChangeFromClientException;
import org.sablo.eventthread.IEventDispatcher;
import org.sablo.specification.PropertyDescription;
import org.sablo.specification.WebObjectApiFunctionDefinition;
import org.sablo.specification.WebObjectSpecification;
import org.sablo.websocket.IClientService;

import com.servoy.base.query.IQueryConstants;
import com.servoy.j2db.EncryptionHandler;
import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IDebugClient;
import com.servoy.j2db.dataprocessing.FoundSetEvent;
import com.servoy.j2db.dataprocessing.IFoundSetEventListener;
import com.servoy.j2db.dataprocessing.IFoundSetInternal;
import com.servoy.j2db.dataprocessing.IModificationListener;
import com.servoy.j2db.dataprocessing.IModificationSubject;
import com.servoy.j2db.dataprocessing.IRecordInternal;
import com.servoy.j2db.dataprocessing.ISwingFoundSet;
import com.servoy.j2db.dataprocessing.ModificationEvent;
import com.servoy.j2db.persistence.AggregateVariable;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.ColumnWrapper;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.IValidateName;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.query.QueryAggregate;
import com.servoy.j2db.scripting.FormScope;
import com.servoy.j2db.scripting.GlobalScope;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.ScopesScope;
import com.servoy.j2db.server.ngclient.property.DataproviderConfig;
import com.servoy.j2db.server.ngclient.property.IDataLinkedPropertyValue;
import com.servoy.j2db.server.ngclient.property.IFindModeAwarePropertyValue;
import com.servoy.j2db.server.ngclient.property.TestRepository;
import com.servoy.j2db.server.ngclient.property.types.DataproviderTypeSabloValue;
import com.servoy.j2db.server.ngclient.property.types.IDataLinkedType.TargetDataLinks;
import com.servoy.j2db.util.Pair;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.UUID;
import com.servoy.j2db.util.model.AlwaysRowSelectedSelectionModel;

/**
 * Unit tests for {@link DataAdapterList} with a mocked {@link IWebFormController}: pushing values from the client, start edit,
 * data linked properties, relation listeners, inline scripts and the tag resolver.
 */
@SuppressWarnings("nls")
class DataAdapterListUnitTest
{
	private static final String PROP = "dataProviderID";
	private static final String ON_DATA_CHANGE = "onDataChangeMethodID";
	private static final String ON_DATA_CHANGE_CALLBACK = "onDataChangeCallback";

	private IWebFormController formController;
	private INGApplication application;
	private FlattenedSolution flattenedSolution;
	private IExecutingEnviroment scriptEngine;
	private ScopesScope scopesScope;
	private GlobalScope globalScope;
	private IModificationSubject globalModificationSubject;
	private IModificationSubject formModificationSubject;
	private FormScope formScope;
	private IWebFormUI formUI;
	private INGClientWebsocketSession wsSession;
	private IEventDispatcher eventDispatcher;
	private IClientService loadingIndicator;
	private INGFormManager formManager;
	private Table table;

	private IRecordInternal record;
	private IFoundSetInternal foundset;

	private DataAdapterList dal;

	@BeforeEach
	void setUp() throws Exception
	{
		IValidateName validator = (name, skip, ctx, sqlRelated) -> {
		};
		table = new Table("mem", "myTable", true, ITable.TABLE, null, null);
		table.createNewColumn(validator, "name", ColumnType.getInstance(IColumnTypes.TEXT, 50, 0));

		formController = mock(IWebFormController.class);
		application = mock(INGApplication.class);
		flattenedSolution = mock(FlattenedSolution.class);
		scriptEngine = mock(IExecutingEnviroment.class);
		scopesScope = mock(ScopesScope.class);
		globalScope = mock(GlobalScope.class);
		globalModificationSubject = mock(IModificationSubject.class);
		formModificationSubject = mock(IModificationSubject.class);
		formScope = mock(FormScope.class);
		formUI = mock(IWebFormUI.class);
		wsSession = mock(INGClientWebsocketSession.class);
		eventDispatcher = mock(IEventDispatcher.class);
		loadingIndicator = mock(IClientService.class);
		formManager = mock(INGFormManager.class);

		when(formController.getApplication()).thenReturn(application);
		when(formController.getName()).thenReturn("myForm");
		when(formController.getTable()).thenReturn(table);
		when(formController.getFormScope()).thenReturn(formScope);
		when(formController.getFormUI()).thenReturn(formUI);
		when(formController.isDestroyed()).thenReturn(Boolean.FALSE);

		when(application.getFlattenedSolution()).thenReturn(flattenedSolution);
		when(application.getScriptEngine()).thenReturn(scriptEngine);
		when(application.getWebsocketSession()).thenReturn(wsSession);
		when(application.getFormManager()).thenReturn(formManager);
		when(application.getRuntimeProperties()).thenReturn(new HashMap<>());
		when(scriptEngine.getScopesScope()).thenReturn(scopesScope);
		when(scopesScope.getGlobalScope("globals")).thenReturn(globalScope);
		when(scopesScope.getModificationSubject()).thenReturn(globalModificationSubject);
		when(formScope.getFormController()).thenReturn(formController);
		when(formScope.getModificationSubject()).thenReturn(formModificationSubject);
		when(formScope.getScopeName()).thenReturn("myForm");
		when(wsSession.getEventDispatcher(false)).thenReturn(eventDispatcher);
		when(eventDispatcher.isEventDispatchThread()).thenReturn(Boolean.TRUE);
		when(wsSession.getClientService(anyString())).thenReturn(loadingIndicator);

		foundset = mock(IFoundSetInternal.class);
		record = mock(IRecordInternal.class);
		when(record.getParentFoundSet()).thenReturn(foundset);
		when(record.getDataSource()).thenReturn("mem:myTable");
		when(record.startEditing()).thenReturn(Boolean.TRUE);
		when(foundset.getTable()).thenReturn(table);
		when(foundset.getColumnIndex("name")).thenReturn(Integer.valueOf(0));
		when(foundset.getColumnIndex("myVar")).thenReturn(Integer.valueOf(-1));

		dal = new DataAdapterList(formController);
	}

	private static DataproviderTypeSabloValue dpValue(String dataProviderID, Object value)
	{
		DataproviderTypeSabloValue v = mock(DataproviderTypeSabloValue.class);
		when(v.getDataProviderID()).thenReturn(dataProviderID);
		when(v.getValue()).thenReturn(value);
		return v;
	}

	private static WebFormComponent component(Object propertyValue, DataproviderConfig config)
	{
		WebFormComponent wc = mock(WebFormComponent.class);
		FormElement fe = mock(FormElement.class);
		WebObjectSpecification spec = mock(WebObjectSpecification.class);
		PropertyDescription pd = mock(PropertyDescription.class);
		when(wc.getFormElement()).thenReturn(fe);
		when(fe.getWebComponentSpec()).thenReturn(spec);
		when(spec.getProperty(PROP)).thenReturn(pd);
		when(pd.getConfig()).thenReturn(config);
		when(wc.getProperty(PROP)).thenReturn(propertyValue);
		return wc;
	}

	private static DataproviderConfig config(String onDataChange, String callback)
	{
		return new DataproviderConfig(onDataChange, callback, false, null, false, false, null);
	}

	@Nested
	@DisplayName("pushChanges")
	class PushChanges
	{
		@Test
		void valueIsWrittenToTheRecordColumn()
		{
			dal.setRecord(record, false);
			DataproviderTypeSabloValue value = dpValue("name", "newName");
			WebFormComponent wc = component(value, config(null, null));

			dal.pushChanges(wc, PROP, value, null);

			verify(record).setValue("name", "newName");
			verify(value).checkValueForChanges(record);
		}

		@Test
		void shortPushChangesReadsTheValueFromTheComponent()
		{
			dal.setRecord(record, false);
			DataproviderTypeSabloValue value = dpValue("name", "fromComponent");
			WebFormComponent wc = component(value, config(null, null));

			dal.pushChanges(wc, PROP);

			verify(record).setValue("name", "fromComponent");
		}

		@Test
		void valueIsWrittenToAFormVariable()
		{
			dal.setRecord(record, false);
			when(formScope.has(eq("myVar"), any())).thenReturn(Boolean.TRUE);
			DataproviderTypeSabloValue value = dpValue("myVar", "v1");

			dal.pushChanges(component(value, config(null, null)), PROP, value, null);

			verify(formScope).put("myVar", (Object)"v1");
			verify(record, never()).setValue(anyString(), any());
		}

		@Test
		void formVariableIsWrittenEvenWhenTheRecordCannotBeEdited()
		{
			dal.setRecord(record, false);
			when(record.startEditing()).thenReturn(Boolean.FALSE);
			when(formScope.has(eq("myVar"), any())).thenReturn(Boolean.TRUE);
			DataproviderTypeSabloValue value = dpValue("myVar", "v1");

			dal.pushChanges(component(value, config(null, null)), PROP, value, null);

			verify(formScope).put("myVar", (Object)"v1");
		}

		@Test
		void recordColumnIsNotWrittenWhenTheRecordCannotBeEdited()
		{
			dal.setRecord(record, false);
			when(record.startEditing()).thenReturn(Boolean.FALSE);
			DataproviderTypeSabloValue value = dpValue("name", "newName");

			dal.pushChanges(component(value, config(ON_DATA_CHANGE, ON_DATA_CHANGE_CALLBACK)), PROP, value, null);

			verify(record, never()).setValue(anyString(), any());
		}

		@Test
		void valueIsWrittenToAGlobalWhenThereIsNoRecord()
		{
			DataproviderTypeSabloValue value = dpValue("scopes.globals.x", Integer.valueOf(5));

			dal.pushChanges(component(value, config(null, null)), PROP, value, null);

			verify(globalScope).put("x", (Object)Integer.valueOf(5));
		}

		@Test
		void globalIsWrittenThroughTheFoundsetWhenThereIsARecord()
		{
			dal.setRecord(record, false);
			DataproviderTypeSabloValue value = dpValue("scopes.globals.x", Integer.valueOf(5));

			dal.pushChanges(component(value, config(null, null)), PROP, value, null);

			verify(foundset).setDataProviderValue("scopes.globals.x", Integer.valueOf(5));
		}

		@Test
		void propertyNotBoundToADataproviderChangesNothing()
		{
			dal.setRecord(record, false);
			WebFormComponent wc = component("just a string", config(null, null));

			dal.pushChanges(wc, PROP, "just a string", null);

			verify(record, never()).setValue(anyString(), any());
			verify(record, never()).startEditing();
		}

		@Test
		void hashMapValueUpdatesTheRelatedDataprovidersToo()
		{
			dal.setRecord(record, false);
			HashMap<String, Object> map = new HashMap<>();
			map.put("", "image_data");
			map.put("_filename", "pic.jpg");
			map.put("_mimetype", "image/jpeg");
			DataproviderTypeSabloValue value = dpValue("name", map);

			dal.pushChanges(component(value, config(null, null)), PROP, value, null);

			verify(record).setValue("name", "image_data");
			verify(record).setValue("name_filename", "pic.jpg");
			verify(record).setValue("name_mimetype", "image/jpeg");
		}

		@Test
		void hashMapEntryThatFailsIsReportedAsInvalidInput()
		{
			dal.setRecord(record, false);
			when(record.setValue("name_filename", "pic.jpg")).thenThrow(new IllegalArgumentException("bad"));
			HashMap<String, Object> map = new HashMap<>();
			map.put("", "image_data");
			map.put("_filename", "pic.jpg");
			DataproviderTypeSabloValue value = dpValue("name", map);

			dal.pushChanges(component(value, config(null, null)), PROP, value, null);

			ArgumentCaptor<ServoyException> ex = ArgumentCaptor.forClass(ServoyException.class);
			verify(application).handleException(isNull(), ex.capture());
			assertEquals(ServoyException.INVALID_INPUT, ex.getValue().getErrorCode());
			verify(record).setValue("name", "image_data");
		}

		@Test
		void changedValueFiresOnDataChangeAndTheCallback() throws Exception
		{
			dal.setRecord(record, false);
			when(record.setValue("name", "newName")).thenReturn("oldName");
			when(foundset.getSelectedIndex()).thenReturn(Integer.valueOf(3));
			DataproviderTypeSabloValue value = dpValue("name", "newName");
			WebFormComponent wc = component(value, config(ON_DATA_CHANGE, ON_DATA_CHANGE_CALLBACK));
			when(wc.hasEvent(ON_DATA_CHANGE)).thenReturn(Boolean.TRUE);
			when(wc.isVisible()).thenReturn(Boolean.TRUE);

			dal.pushChanges(wc, PROP, value, null);

			ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
			verify(wc).executeEvent(eq(ON_DATA_CHANGE), args.capture());
			Object[] eventArgs = args.getValue();
			org.json.JSONObject event = (org.json.JSONObject)eventArgs[2];
			org.json.JSONObject data = event.getJSONObject("data");
			assertAll(
				() -> assertEquals("oldName", eventArgs[0]),
				() -> assertEquals("newName", eventArgs[1]),
				() -> assertEquals(ON_DATA_CHANGE, event.getString("eventName")),
				() -> assertEquals(3, event.getInt("selectedIndex")),
				() -> assertEquals("name", data.getString("dataprovider")),
				() -> assertEquals("mem:myTable", data.getString("scopeid")));
			verify(loadingIndicator).executeAsyncNowServiceCall("showLoading", null);
			verify(loadingIndicator).executeAsyncNowServiceCall("hideLoading", null);
			ArgumentCaptor<WebObjectApiFunctionDefinition> call = ArgumentCaptor.forClass(WebObjectApiFunctionDefinition.class);
			ArgumentCaptor<Object[]> callArgs = ArgumentCaptor.forClass(Object[].class);
			verify(wc).invokeApi(call.capture(), callArgs.capture());
			assertEquals(ON_DATA_CHANGE_CALLBACK, call.getValue().getName());
			assertNull(callArgs.getValue()[2], "no exception message when onDataChange succeeded");
		}

		@Test
		void onDataChangeExceptionIsPassedToTheCallbackAndTheLoadingIndicatorIsHidden() throws Exception
		{
			dal.setRecord(record, false);
			when(record.setValue("name", "newName")).thenReturn("oldName");
			DataproviderTypeSabloValue value = dpValue("name", "newName");
			WebFormComponent wc = component(value, config(ON_DATA_CHANGE, ON_DATA_CHANGE_CALLBACK));
			when(wc.hasEvent(ON_DATA_CHANGE)).thenReturn(Boolean.TRUE);
			when(wc.isVisible()).thenReturn(Boolean.TRUE);
			when(wc.executeEvent(eq(ON_DATA_CHANGE), any())).thenThrow(new RuntimeException("handler failed"));

			dal.pushChanges(wc, PROP, value, null);

			verify(loadingIndicator).executeAsyncNowServiceCall("hideLoading", null);
			ArgumentCaptor<Object[]> callArgs = ArgumentCaptor.forClass(Object[].class);
			verify(wc).invokeApi(any(WebObjectApiFunctionDefinition.class), callArgs.capture());
			assertEquals("handler failed", callArgs.getValue()[2]);
		}

		@Test
		void unchangedValueDoesNotFireOnDataChange() throws Exception
		{
			dal.setRecord(record, false);
			when(record.setValue("name", "same")).thenReturn("same");
			DataproviderTypeSabloValue value = dpValue("name", "same");
			WebFormComponent wc = component(value, config(ON_DATA_CHANGE, ON_DATA_CHANGE_CALLBACK));
			when(wc.hasEvent(ON_DATA_CHANGE)).thenReturn(Boolean.TRUE);
			when(wc.isVisible()).thenReturn(Boolean.TRUE);

			dal.pushChanges(wc, PROP, value, null);

			verify(wc, never()).executeEvent(anyString(), any());
			verify(wc, never()).invokeApi(any(WebObjectApiFunctionDefinition.class), any());
		}

		@Test
		void componentWithoutTheEventDoesNotFireOnDataChange() throws Exception
		{
			dal.setRecord(record, false);
			when(record.setValue("name", "newName")).thenReturn("oldName");
			DataproviderTypeSabloValue value = dpValue("name", "newName");
			WebFormComponent wc = component(value, config(ON_DATA_CHANGE, ON_DATA_CHANGE_CALLBACK));

			dal.pushChanges(wc, PROP, value, null);

			verify(wc, never()).executeEvent(anyString(), any());
		}

		@Test
		void setValueFailureMarksTheComponentInvalidAndCallsTheCallbackWithTheError() throws Exception
		{
			dal.setRecord(record, false);
			when(record.setValue("name", "bad")).thenThrow(new IllegalArgumentException("not a valid value"));
			DataproviderTypeSabloValue value = dpValue("name", "bad");
			WebFormComponent wc = component(value, config(ON_DATA_CHANGE, ON_DATA_CHANGE_CALLBACK));
			when(wc.hasEvent(ON_DATA_CHANGE)).thenReturn(Boolean.TRUE);
			when(wc.isVisible()).thenReturn(Boolean.TRUE);

			dal.pushChanges(wc, PROP, value, null);

			verify(wc).setInvalidState(true);
			verify(wc, never()).executeEvent(anyString(), any());
			ArgumentCaptor<ServoyException> ex = ArgumentCaptor.forClass(ServoyException.class);
			verify(application).handleException(isNull(), ex.capture());
			assertEquals(ServoyException.INVALID_INPUT, ex.getValue().getErrorCode());
			ArgumentCaptor<Object[]> callArgs = ArgumentCaptor.forClass(Object[].class);
			verify(wc).invokeApi(any(WebObjectApiFunctionDefinition.class), callArgs.capture());
			assertAll(
				() -> assertEquals("not a valid value", callArgs.getValue()[1]),
				() -> assertEquals("not a valid value", callArgs.getValue()[2]));
		}

		@Test
		void validValueAfterAnInvalidStateClearsItAndCallsTheCallback()
		{
			dal.setRecord(record, false);
			when(record.setValue("name", "same")).thenReturn("same");
			DataproviderTypeSabloValue value = dpValue("name", "same");
			WebFormComponent wc = component(value, config(ON_DATA_CHANGE, ON_DATA_CHANGE_CALLBACK));
			when(wc.isInvalidState()).thenReturn(Boolean.TRUE);
			when(wc.isVisible()).thenReturn(Boolean.TRUE);

			dal.pushChanges(wc, PROP, value, null);

			verify(wc).setInvalidState(false);
			ArgumentCaptor<Object[]> callArgs = ArgumentCaptor.forClass(Object[].class);
			verify(wc).invokeApi(any(WebObjectApiFunctionDefinition.class), callArgs.capture());
			assertNull(callArgs.getValue()[2]);
		}

		@Test
		void invisibleComponentDoesNotGetTheCallback() throws Exception
		{
			dal.setRecord(record, false);
			when(record.setValue("name", "newName")).thenReturn("oldName");
			DataproviderTypeSabloValue value = dpValue("name", "newName");
			WebFormComponent wc = component(value, config(ON_DATA_CHANGE, ON_DATA_CHANGE_CALLBACK));
			when(wc.hasEvent(ON_DATA_CHANGE)).thenReturn(Boolean.TRUE);

			dal.pushChanges(wc, PROP, value, null);

			verify(wc).executeEvent(eq(ON_DATA_CHANGE), any());
			verify(wc, never()).invokeApi(any(WebObjectApiFunctionDefinition.class), any());
		}

		@Test
		void blockedChangeFromClientIsRethrownWithAWarningToLog()
		{
			dal.setRecord(record, false);
			DataproviderTypeSabloValue value = dpValue("name", "newName");
			WebFormComponent wc = component(value, config(null, null));
			IllegalChangeFromClientException blocked = new IllegalChangeFromClientException(null, "form hidden", "comp", PROP, false);
			doThrow(blocked).when(wc).checkThatPropertyAllowsUpdateFromClient(PROP);

			IllegalChangeFromClientException thrown = assertThrows(IllegalChangeFromClientException.class,
				() -> dal.pushChanges(wc, PROP, value, null));

			assertTrue(thrown.shouldPrintWarningToLog());
			verify(record, never()).setValue(anyString(), any());
		}
	}

	@Nested
	@DisplayName("startEdit")
	class StartEdit
	{
		@Test
		void recordDataproviderStartsEditingTheRecord()
		{
			dal.setRecord(record, false);
			when(foundset.getRecordIndex(record)).thenReturn(Integer.valueOf(2));
			when(foundset.getSelectedIndexes()).thenReturn(new int[] { 2 });

			dal.startEdit(component(dpValue("name", null), config(null, null)), PROP, null);

			verify(record).startEditing();
			verify(foundset, never()).setSelectedIndex(anyInt());
		}

		@Test
		void recordThatIsNotSelectedIsSelectedFirst()
		{
			dal.setRecord(record, false);
			when(foundset.getRecordIndex(record)).thenReturn(Integer.valueOf(2));
			when(foundset.getSelectedIndexes()).thenReturn(new int[] { 0 });

			dal.startEdit(component(dpValue("name", null), config(null, null)), PROP, null);

			verify(foundset).setSelectedIndex(2);
			verify(record).startEditing();
		}

		@Test
		void globalDataproviderDoesNotStartEditingTheRecord()
		{
			dal.setRecord(record, false);

			dal.startEdit(component(dpValue("scopes.globals.x", null), config(null, null)), PROP, null);

			verify(record, never()).startEditing();
		}

		@Test
		void noRecordDoesNothing()
		{
			WebFormComponent wc = component(dpValue("name", null), config(null, null));

			assertDoesNotThrow(() -> dal.startEdit(wc, PROP, null));
			verify(record, never()).startEditing();
		}

		@Test
		void propertyThatIsNotBoundToADataproviderDoesNothing()
		{
			dal.setRecord(record, false);

			dal.startEdit(component("text", config(null, null)), PROP, null);

			verify(record, never()).startEditing();
		}

		@Test
		void propertyThatMayNotBeChangedFromTheClientDoesNotStartEditing()
		{
			dal.setRecord(record, false);
			WebFormComponent wc = component(dpValue("name", null), config(null, null));
			doThrow(new IllegalChangeFromClientException(null, "read only", "comp", PROP, false)).when(wc).checkThatPropertyAllowsUpdateFromClient(PROP);

			dal.startEdit(wc, PROP, null);

			verify(record, never()).startEditing();
		}
	}

	@Nested
	@DisplayName("addDataLinkedProperty / removeDataLinkedProperty")
	class DataLinkedProperties
	{
		private IDataLinkedPropertyValue pv;

		@BeforeEach
		void createPropertyValue()
		{
			pv = mock(IDataLinkedPropertyValue.class);
		}

		@Test
		void linkedPropertyIsNotifiedWhenTheRecordIsSet()
		{
			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "name" }, true));

			dal.setRecord(record, true);

			verify(pv).dataProviderOrRecordChanged(record, null, false, false, true);
			verify(formUI).setChanging(true);
			verify(formUI).setChanging(false);
			verify(record).addModificationListener(dal);
			assertSame(record, dal.getRecord());
		}

		@Test
		void settingTheSameRecordAgainDoesNotNotify()
		{
			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "name" }, true));
			dal.setRecord(record, false);

			dal.setRecord(record, false);

			verify(pv, times(1)).dataProviderOrRecordChanged(any(), any(), anyBoolean(), anyBoolean(), anyBoolean());
		}

		@Test
		void replacingTheRecordRemovesTheListenersFromTheOldRecord()
		{
			dal.setRecord(record, false);
			IRecordInternal other = mock(IRecordInternal.class);
			when(other.getParentFoundSet()).thenReturn(foundset);

			dal.setRecord(other, false);

			verify(record).removeModificationListener(dal);
			verify(foundset).removeAggregateModificationListener(dal);
			verify(other).addModificationListener(dal);
		}

		@Test
		void linkedPropertyIsNotifiedOnAChangeOfItsDataprovider()
		{
			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "name" }, true));
			dal.setRecord(record, false);

			dal.valueChanged(new ModificationEvent("name", "x", record));

			verify(pv).dataProviderOrRecordChanged(record, "name", false, false, true);
		}

		@Test
		void linkedPropertyIsNotNotifiedOnAChangeOfAnotherDataprovider()
		{
			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "name" }, true));
			dal.setRecord(record, false);

			dal.valueChanged(new ModificationEvent("other", "x", record));

			verify(pv, never()).dataProviderOrRecordChanged(any(), eq("other"), anyBoolean(), anyBoolean(), anyBoolean());
		}

		@Test
		void propertyLinkedToAllIsNotifiedOnEveryChangeAndListensToTheScopes()
		{
			IDataLinkedPropertyValue named = mock(IDataLinkedPropertyValue.class);
			dal.addDataLinkedProperty(named, new TargetDataLinks(new String[] { "name" }, true));
			dal.addDataLinkedProperty(pv, TargetDataLinks.LINKED_TO_ALL);
			dal.setRecord(record, false);

			dal.valueChanged(new ModificationEvent("name", "x", record));
			dal.valueChanged(new ModificationEvent("other", "x", record));

			verify(named).dataProviderOrRecordChanged(record, "name", false, false, true);
			verify(pv).dataProviderOrRecordChanged(record, "name", false, false, true);
			verify(pv).dataProviderOrRecordChanged(record, "other", false, false, true);
			verify(formModificationSubject).addModificationListener(dal);
			verify(globalModificationSubject).addModificationListener(dal);
		}

		@Test
		void globalDataproviderRegistersOnlyAGlobalScopeListener()
		{
			when(globalScope.has(eq("x"), any())).thenReturn(Boolean.TRUE);

			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "scopes.globals.x" }, false));
			dal.valueChanged(new ModificationEvent("scopes.globals.x", "v", null));

			verify(globalModificationSubject).addModificationListener(dal);
			verify(formModificationSubject, never()).addModificationListener(any());
			verify(pv).dataProviderOrRecordChanged(null, "scopes.globals.x", false, true, true);
		}

		@Test
		void formVariableRegistersOnlyAFormScopeListener()
		{
			when(formScope.has(eq("myVar"), any())).thenReturn(Boolean.TRUE);

			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "myVar" }, false));
			dal.valueChanged(new ModificationEvent("myVar", "v", null));

			verify(formModificationSubject).addModificationListener(dal);
			verify(globalModificationSubject, never()).addModificationListener(any());
			verify(pv).dataProviderOrRecordChanged(null, "myVar", true, false, true);
		}

		@Test
		void notLinkedToDataIsIgnored()
		{
			dal.addDataLinkedProperty(pv, TargetDataLinks.NOT_LINKED_TO_DATA);
			dal.addDataLinkedProperty(pv, null);

			dal.setRecord(record, false);

			verify(pv, never()).dataProviderOrRecordChanged(any(), any(), anyBoolean(), anyBoolean(), anyBoolean());
		}

		@Test
		void registeringTheSamePropertyTwiceNotifiesItOnce()
		{
			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "name" }, true));
			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "name" }, true));
			dal.setRecord(record, false);

			dal.valueChanged(new ModificationEvent("name", "x", record));

			verify(pv, times(1)).dataProviderOrRecordChanged(record, "name", false, false, true);
		}

		@Test
		void removedPropertyIsNoLongerNotified()
		{
			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "name" }, true));
			dal.removeDataLinkedProperty(pv);

			dal.setRecord(record, false);
			dal.valueChanged(new ModificationEvent("name", "x", record));

			verify(pv, never()).dataProviderOrRecordChanged(any(), any(), anyBoolean(), anyBoolean(), anyBoolean());
		}

		@Test
		void propertyAddedToADestroyedDalIsIgnored()
		{
			dal.destroy();

			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "name" }, true));
			dal.valueChanged(new ModificationEvent("name", "x", null));

			verify(pv, never()).dataProviderOrRecordChanged(any(), any(), anyBoolean(), anyBoolean(), anyBoolean());
		}

		@Test
		void maxRecordIndexPropertyIsNotifiedWhenTheFoundsetContentsChange()
		{
			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "maxRecordIndex" }, true));
			dal.setRecord(record, false);
			ArgumentCaptor<IFoundSetEventListener> listener = ArgumentCaptor.forClass(IFoundSetEventListener.class);
			verify(foundset).addFoundSetEventListener(listener.capture());
			clearInvocations(pv);

			listener.getValue().foundSetChanged(new FoundSetEvent(foundset, FoundSetEvent.CONTENTS_CHANGED, FoundSetEvent.CHANGE_UPDATE));
			listener.getValue().foundSetChanged(new FoundSetEvent(foundset, FoundSetEvent.FOUNDSET_INVALIDATED, FoundSetEvent.CHANGE_UPDATE));

			verify(pv, times(1)).dataProviderOrRecordChanged(record, null, false, false, true);
		}

		@Test
		void lazyMaxRecordIndexListenerIsRemovedWithTheLastProperty()
		{
			IDataLinkedPropertyValue second = mock(IDataLinkedPropertyValue.class);
			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "lazyMaxRecordIndex" }, true));
			dal.addDataLinkedProperty(second, new TargetDataLinks(new String[] { "lazyMaxRecordIndex" }, true));
			dal.setRecord(record, false);
			ArgumentCaptor<IFoundSetEventListener> listener = ArgumentCaptor.forClass(IFoundSetEventListener.class);
			verify(foundset).addFoundSetEventListener(listener.capture());

			dal.removeDataLinkedProperty(pv);
			verify(foundset, never()).removeFoundSetEventListener(any());
			dal.removeDataLinkedProperty(second);

			verify(foundset).removeFoundSetEventListener(listener.getValue());
		}

		@Test
		void sameMaxRecordIndexPropertyRegisteredTwiceIsRemovedWithOneRemove()
		{
			// every registration now reaches the listener, so it must not keep the same property twice
			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "maxRecordIndex" }, true));
			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "maxRecordIndex" }, true));
			dal.setRecord(record, false);
			ArgumentCaptor<IFoundSetEventListener> listener = ArgumentCaptor.forClass(IFoundSetEventListener.class);
			verify(foundset).addFoundSetEventListener(listener.capture());

			dal.removeDataLinkedProperty(pv);

			verify(foundset).removeFoundSetEventListener(listener.getValue());
		}

		@Test
		void propertyOnMaxAndLazyMaxRecordIndexIsRemovedWithOneRemove()
		{
			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "maxRecordIndex", "lazyMaxRecordIndex" }, true));
			dal.setRecord(record, false);
			ArgumentCaptor<IFoundSetEventListener> listener = ArgumentCaptor.forClass(IFoundSetEventListener.class);
			verify(foundset).addFoundSetEventListener(listener.capture());

			dal.removeDataLinkedProperty(pv);

			verify(foundset).removeFoundSetEventListener(listener.getValue());
		}

		@Test
		void secondMaxRecordIndexPropertyIsStillNotifiedAfterTheFirstIsRemoved()
		{
			IDataLinkedPropertyValue second = mock(IDataLinkedPropertyValue.class);
			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "maxRecordIndex" }, true));
			dal.addDataLinkedProperty(second, new TargetDataLinks(new String[] { "maxRecordIndex" }, true));
			dal.setRecord(record, false);
			ArgumentCaptor<IFoundSetEventListener> listener = ArgumentCaptor.forClass(IFoundSetEventListener.class);
			verify(foundset).addFoundSetEventListener(listener.capture());
			dal.removeDataLinkedProperty(pv);
			clearInvocations(second);

			listener.getValue().foundSetChanged(new FoundSetEvent(foundset, FoundSetEvent.CONTENTS_CHANGED, FoundSetEvent.CHANGE_UPDATE));

			verify(second).dataProviderOrRecordChanged(record, null, false, false, true);
		}

		@Test
		void maxRecordIndexPropertyAddedAfterTheRecordListensToItsFoundset()
		{
			dal.setRecord(record, false);

			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "maxRecordIndex" }, true));

			ArgumentCaptor<IFoundSetEventListener> listener = ArgumentCaptor.forClass(IFoundSetEventListener.class);
			verify(foundset).addFoundSetEventListener(listener.capture());
			listener.getValue().foundSetChanged(new FoundSetEvent(foundset, FoundSetEvent.CONTENTS_CHANGED, FoundSetEvent.CHANGE_UPDATE));
			verify(pv).dataProviderOrRecordChanged(record, null, false, false, true);
		}

		@Test
		void maxRecordIndexListenerLeavesTheFoundsetWhenTheRecordIsCleared()
		{
			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "maxRecordIndex" }, true));
			dal.setRecord(record, false);
			ArgumentCaptor<IFoundSetEventListener> listener = ArgumentCaptor.forClass(IFoundSetEventListener.class);
			verify(foundset).addFoundSetEventListener(listener.capture());

			dal.setRecord(null, false);

			verify(foundset).removeFoundSetEventListener(listener.getValue());
		}

		@Test
		void exceptionWhileSettingTheRecordIsWrappedAndTheUIIsNoLongerChanging()
		{
			doThrow(new IllegalStateException("boom")).when(pv).dataProviderOrRecordChanged(any(), any(), anyBoolean(), anyBoolean(), anyBoolean());
			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "name" }, true));

			RuntimeException ex = assertThrows(RuntimeException.class, () -> dal.setRecord(record, false));

			assertInstanceOf(IllegalStateException.class, ex.getCause());
			verify(formUI).setChanging(false);
		}
	}

	@Nested
	@DisplayName("relation listeners")
	class RelationListeners
	{
		private IDataLinkedPropertyValue pv;
		private Relation relation;
		private IFoundSetInternal related;
		private AlwaysRowSelectedSelectionModel selectionModel;
		private IRecordInternal relatedRecord;

		@BeforeEach
		void createRelation() throws Exception
		{
			TestRepository tr = new TestRepository()
			{
			};
			Solution solution = (Solution)tr.createRootObject(tr.createRootObjectMetaData(UUID.randomUUID(), "TestSolution", IRepository.SOLUTIONS, 1, 1));
			solution.setChangeHandler(new ChangeHandler(tr));
			relation = solution.createNewRelation((name, skip, ctx, sqlRelated) -> {
			}, "a_to_b", "mem:myTable", "mem:other", IQueryConstants.LEFT_OUTER_JOIN);

			pv = mock(IDataLinkedPropertyValue.class);
			related = mock(IFoundSetInternal.class, withSettings().extraInterfaces(ISwingFoundSet.class));
			selectionModel = mock(AlwaysRowSelectedSelectionModel.class);
			relatedRecord = mock(IRecordInternal.class);
			when(((ISwingFoundSet)related).getSelectionModel()).thenReturn(selectionModel);
			when(related.getSelectedIndex()).thenReturn(Integer.valueOf(0));
			when(related.getRecord(0)).thenReturn(relatedRecord);
			when(record.getRelatedFoundSet("a_to_b")).thenReturn(related);

			dal.addDataLinkedProperty(pv, new TargetDataLinks(new String[] { "a_to_b.name" }, true, new Relation[] { relation }));
			dal.setRecord(record, false);
			clearInvocations(pv);
		}

		private IModificationListener relatedRecordListener()
		{
			ArgumentCaptor<IModificationListener> captor = ArgumentCaptor.forClass(IModificationListener.class);
			verify(relatedRecord, atLeastOnce()).addModificationListener(captor.capture());
			return captor.getValue();
		}

		@Test
		void listensToTheRelatedFoundsetAndItsSelectedRecord()
		{
			verify(selectionModel).addListSelectionListener(any());
			verify(related).addFoundSetEventListener(any());
			verify(relatedRecord).addModificationListener(any());
		}

		@Test
		void changeOfTheRelatedRecordNotifiesTheProperty()
		{
			relatedRecordListener().valueChanged(new ModificationEvent("name", "v", relatedRecord));

			verify(pv).dataProviderOrRecordChanged(record, null, false, false, true);
		}

		@Test
		void selectionChangeInTheRelatedFoundsetNotifiesThePropertyAndRecreatesTheListeners()
		{
			ArgumentCaptor<ListSelectionListener> captor = ArgumentCaptor.forClass(ListSelectionListener.class);
			verify(selectionModel).addListSelectionListener(captor.capture());

			captor.getValue().valueChanged(new ListSelectionEvent(selectionModel, 0, 0, false));

			verify(pv).dataProviderOrRecordChanged(record, null, false, false, true);
			verify(selectionModel).removeListSelectionListener(captor.getValue());
			verify(selectionModel, times(2)).addListSelectionListener(any());
		}

		@Test
		void foundsetChangeNotifiesOnlyWhenTheSelectedRecordChanged()
		{
			ArgumentCaptor<IFoundSetEventListener> captor = ArgumentCaptor.forClass(IFoundSetEventListener.class);
			verify(related).addFoundSetEventListener(captor.capture());
			IFoundSetEventListener listener = captor.getValue();

			listener.foundSetChanged(new FoundSetEvent(related, FoundSetEvent.CONTENTS_CHANGED, FoundSetEvent.CHANGE_UPDATE));
			verify(pv, never()).dataProviderOrRecordChanged(any(), any(), anyBoolean(), anyBoolean(), anyBoolean());

			when(related.getRecord(0)).thenReturn(mock(IRecordInternal.class));
			listener.foundSetChanged(new FoundSetEvent(related, FoundSetEvent.CONTENTS_CHANGED, FoundSetEvent.CHANGE_UPDATE));
			verify(pv).dataProviderOrRecordChanged(record, null, false, false, true);
		}

		@Test
		void removingThePropertyDisposesTheListeners()
		{
			IModificationListener listener = relatedRecordListener();

			dal.removeDataLinkedProperty(pv);

			verify(relatedRecord).removeModificationListener(listener);
			verify(related).removeFoundSetEventListener(any());
			verify(selectionModel).removeListSelectionListener(any());
		}

		@Test
		void destroyDisposesTheListeners()
		{
			IModificationListener listener = relatedRecordListener();

			dal.destroy();

			verify(relatedRecord).removeModificationListener(listener);
			verify(related).removeFoundSetEventListener(any());
		}

		@Test
		void eventOnADestroyedFormDestroysTheDalInsteadOfNotifying()
		{
			IModificationListener listener = relatedRecordListener();
			when(formController.isDestroyed()).thenReturn(Boolean.TRUE);

			listener.valueChanged(new ModificationEvent("name", "v", relatedRecord));

			verify(pv, never()).dataProviderOrRecordChanged(any(), any(), anyBoolean(), anyBoolean(), anyBoolean());
			verify(relatedRecord, atLeastOnce()).removeModificationListener(listener);
			verify(record).removeModificationListener(dal);
		}

		@Test
		void noRelatedFoundsetMeansNoListeners()
		{
			IRecordInternal other = mock(IRecordInternal.class);
			when(other.getParentFoundSet()).thenReturn(foundset);

			dal.setRecord(other, false);

			verify(related).removeFoundSetEventListener(any());
			verify(other).getRelatedFoundSet("a_to_b");
			verify(related, times(1)).addFoundSetEventListener(any());
		}
	}

	private static Solution newSolution() throws Exception
	{
		TestRepository tr = new TestRepository()
		{
		};
		Solution solution = (Solution)tr.createRootObject(tr.createRootObjectMetaData(UUID.randomUUID(), "TestSolution", IRepository.SOLUTIONS, 1, 1));
		solution.setChangeHandler(new ChangeHandler(tr));
		return solution;
	}

	private static final IValidateName NO_VALIDATION = (name, skip, ctx, sqlRelated) -> {
	};

	@Nested
	@DisplayName("executeInlineScript / generateArguments")
	class InlineScripts
	{
		private EncryptionHandler encryptionHandler;
		private Function function;

		@BeforeEach
		void setUpEncryption()
		{
			encryptionHandler = new EncryptionHandler();
			when(flattenedSolution.getEncryptionHandler()).thenReturn(encryptionHandler);
			function = mock(Function.class);
		}

		private String encrypt(String script) throws Exception
		{
			return encryptionHandler.encryptScript(script);
		}

		@Test
		void formMethodOfThisFormIsExecutedWithTheAppendedArguments() throws Exception
		{
			when(formScope.getFunctionByName("doIt")).thenReturn(function);
			when(scriptEngine.executeFunction(any(), any(), any(), any(), anyBoolean(), anyBoolean())).thenReturn("result");

			Object result = dal.executeInlineScript(encrypt("forms.myForm.doIt()"), null, new JSONArray("[1, \"a\", null]"));

			assertEquals("result", result);
			verify(scriptEngine).executeFunction(function, formScope, formScope, new Object[] { Integer.valueOf(1), "a", null }, false, false);
		}

		@Test
		void formMethodOfAnotherFormUsesThatFormsScope() throws Exception
		{
			IWebFormController other = mock(IWebFormController.class);
			FormScope otherScope = mock(FormScope.class);
			when(formManager.getForm("otherForm")).thenReturn(other);
			when(other.getFormScope()).thenReturn(otherScope);
			when(otherScope.getFunctionByName("doIt")).thenReturn(function);

			dal.executeInlineScript(encrypt("forms.otherForm.doIt()"), null, new JSONArray());

			verify(scriptEngine).executeFunction(function, otherScope, otherScope, new Object[0], false, false);
			verify(formScope, never()).getFunctionByName(anyString());
		}

		@Test
		void globalMethodIsExecutedInItsScope() throws Exception
		{
			ScriptMethod method = newSolution().createNewGlobalScriptMethod(NO_VALIDATION, "globals", "doIt");
			when(flattenedSolution.getScriptMethod("scopes.globals.doIt")).thenReturn(method);
			when(globalScope.getFunctionByName("doIt")).thenReturn(function);

			dal.executeInlineScript(encrypt("scopes.globals.doIt()"), null, new JSONArray("[true]"));

			verify(scriptEngine).executeFunction(function, globalScope, globalScope, new Object[] { Boolean.TRUE }, false, false);
		}

		@Test
		void exceptionOfTheMethodResultsInNull() throws Exception
		{
			when(formScope.getFunctionByName("doIt")).thenReturn(function);
			when(scriptEngine.executeFunction(any(), any(), any(), any(), anyBoolean(), anyBoolean())).thenThrow(new RuntimeException("fails"));

			assertNull(dal.executeInlineScript(encrypt("forms.myForm.doIt()"), null, new JSONArray()));
		}

		@Test
		void scriptWithoutAppendedArgumentsIsEvaluatedOnTheForm() throws Exception
		{
			when(formController.eval("doIt(1)")).thenReturn("evaluated");

			assertEquals("evaluated", dal.executeInlineScript(encrypt("doIt(1)"), new JSONObject(), null));
			verify(scriptEngine, never()).executeFunction(any(), any(), any(), any(), anyBoolean(), anyBoolean());
		}

		@Test
		void browserArgumentsAreFilledInBeforeTheEvaluation() throws Exception
		{
			dal.executeInlineScript(encrypt("doIt(browser:x, browser:y)"), new JSONObject("{\"x\": 5, \"y\": \"txt\"}"), null);

			verify(formController).eval("doIt(5, 'txt')");
		}

		@Test
		void scriptThatCannotBeDecryptedIsNotEvaluated()
		{
			assertNull(dal.executeInlineScript("not encrypted", new JSONObject(), null));
			verify(formController, never()).eval(any());
		}

		@Test
		void argumentWithATypeHintIsConvertedByThatType()
		{
			Object[] args = DataAdapterList.generateArguments(new JSONArray("[{\"svyType\": \"dimension\", \"width\": 3, \"height\": 4}]"),
				formController);

			assertEquals(new Dimension(3, 4), args[0]);
		}

		@Test
		void argumentsWithoutATypeHintArePassedAsTheyAre()
		{
			Object[] args = DataAdapterList.generateArguments(new JSONArray("[{\"a\": 1}, \"s\", null, 2.5]"), formController);

			assertAll(
				() -> assertEquals(4, args.length),
				() -> assertEquals(1, ((JSONObject)args[0]).getInt("a")),
				() -> assertEquals("s", args[1]),
				() -> assertNull(args[2], "JSON null becomes java null"),
				() -> assertEquals(Double.valueOf(2.5), args[3]));
		}
	}

	@Nested
	@DisplayName("tag resolver")
	class TagResolving
	{
		private Solution solution;

		@BeforeEach
		void setUpForm() throws Exception
		{
			solution = newSolution();
			Form form = solution.createNewForm(NO_VALIDATION, null, "myForm", "mem:myTable", false, new Dimension(600, 400));
			when(formController.getForm()).thenReturn(form);
			when(application.getSettings()).thenReturn(new Properties());
			when(application.getLocale()).thenReturn(Locale.US);
		}

		@Test
		void recordValueIsReturnedAsString()
		{
			dal.setRecord(record, false);
			when(record.getValue("name")).thenReturn("abc");

			assertEquals("abc", dal.getStringValue("name"));
		}

		@Test
		void numberIsFormattedWithTheDefaultNumberFormat()
		{
			dal.setRecord(record, false);
			when(record.getValue("name")).thenReturn(Integer.valueOf(12));

			assertEquals("12", dal.getStringValue("name"));
		}

		@Test
		void formVariableIsResolvedWhenThereIsNoRecordValue()
		{
			dal.setRecord(record, false);
			when(formScope.has(eq("myVar"), any())).thenReturn(Boolean.TRUE);
			when(formScope.get("myVar")).thenReturn("fromForm");

			assertEquals("fromForm", dal.getStringValue("myVar"));
		}

		@Test
		void globalIsResolvedThroughTheScopes()
		{
			when(globalScope.get("x")).thenReturn("fromGlobal");

			assertEquals("fromGlobal", dal.getStringValue("scopes.globals.x"));
		}

		@Test
		void unknownValueIsNull()
		{
			dal.setRecord(record, false);

			assertNull(dal.getStringValue("name"));
		}

		@ParameterizedTest
		@ValueSource(strings = { "maxRecordIndex", "selectedIndex", "a_to_b.selectedIndex", "a_to_b.maxRecordIndex" })
		void missingIndexValuesAreZero(String dataProviderID)
		{
			assertEquals("0", dal.getStringValue(dataProviderID));
		}

		@ParameterizedTest
		@ValueSource(ints = { QueryAggregate.COUNT, QueryAggregate.SUM, QueryAggregate.AVG })
		void missingCountSumOrAverageAggregateIsZero(int aggregateType) throws Exception
		{
			AggregateVariable aggregate = solution.createNewAggregateVariable(NO_VALIDATION, table, "agg", aggregateType, "name");
			when(flattenedSolution.getDataProviderForTable(any(), eq("agg"))).thenReturn(aggregate);
			dal.setRecord(record, false);

			assertEquals("0", dal.getStringValue("agg"));
		}

		@Test
		void missingMaxAggregateStaysNull() throws Exception
		{
			AggregateVariable aggregate = solution.createNewAggregateVariable(NO_VALIDATION, table, "agg", QueryAggregate.MAX, "name");
			when(flattenedSolution.getDataProviderForTable(any(), eq("agg"))).thenReturn(aggregate);
			dal.setRecord(record, false);

			assertNull(dal.getStringValue("agg"));
		}

		@Test
		void missingRelatedCountAggregateIsZero() throws Exception
		{
			// a related dataprovider (a_to_b.agg) is found as a global dataprovider wrapped in a ColumnWrapper
			AggregateVariable aggregate = solution.createNewAggregateVariable(NO_VALIDATION, table, "agg", QueryAggregate.COUNT, "name");
			when(flattenedSolution.getGlobalDataProvider("a_to_b.agg")).thenReturn(new ColumnWrapper(aggregate));
			dal.setRecord(record, false);

			assertEquals("0", dal.getStringValue("a_to_b.agg"));
		}

		@Test
		void failingDataproviderLookupLeavesTheValueNull() throws Exception
		{
			when(flattenedSolution.getGlobalDataProvider("broken")).thenThrow(new RepositoryException("lookup failed"));
			dal.setRecord(record, false);

			assertNull(dal.getStringValue("broken"));
		}

		@Test
		void existingValueIsNotReplacedByZero()
		{
			assertEquals("7", DataAdapterList.processValue("7", "maxRecordIndex", null));
		}

		@Test
		void missingValueWithoutALookupIsNotTreatedAsAnAggregate()
		{
			// processValue is public static; without a lookup it cannot know an aggregate, so the value stays null
			assertNull(DataAdapterList.processValue(null, "agg", null));
		}
	}

	@Nested
	@DisplayName("event thread check")
	class EventThreadCheck
	{
		private IRecordInternal relatedRecord;

		@BeforeEach
		void linkRelatedProperty() throws Exception
		{
			Relation relation = newSolution().createNewRelation(NO_VALIDATION, "a_to_b", "mem:myTable", "mem:other", IQueryConstants.LEFT_OUTER_JOIN);
			IFoundSetInternal related = mock(IFoundSetInternal.class);
			relatedRecord = mock(IRecordInternal.class);
			when(related.getRecord(anyInt())).thenReturn(relatedRecord);
			when(record.getRelatedFoundSet("a_to_b")).thenReturn(related);
			dal.addDataLinkedProperty(mock(IDataLinkedPropertyValue.class),
				new TargetDataLinks(new String[] { "a_to_b.name" }, true, new Relation[] { relation }));
			dal.setRecord(record, false);
		}

		@ParameterizedTest
		@ValueSource(strings = { "debugClient", "noSession", "noDispatcher", "otherThread" })
		void unexpectedThreadStateIsOnlyLoggedAndTheListenersAreStillRemoved(String situation)
		{
			switch (situation)
			{
				case "debugClient" -> {
					INGApplication debugApp = mock(INGApplication.class, withSettings().extraInterfaces(IDebugClient.class));
					when(debugApp.getScriptEngine()).thenReturn(scriptEngine);
					when(formController.getApplication()).thenReturn(debugApp);
				}
				case "noSession" -> when(application.getWebsocketSession()).thenReturn(null);
				case "noDispatcher" -> when(wsSession.getEventDispatcher(false)).thenReturn(null);
				default -> when(eventDispatcher.isEventDispatchThread()).thenReturn(Boolean.FALSE);
			}

			assertDoesNotThrow(() -> dal.destroy());

			verify(relatedRecord).removeModificationListener(any());
		}
	}

	@Nested
	@DisplayName("onDataChange event data")
	class DataproviderInfo
	{
		private org.json.JSONObject pushAndGetEventData(String dataProviderID) throws Exception
		{
			dal.setRecord(record, false);
			DataproviderTypeSabloValue value = dpValue(dataProviderID, "new");
			WebFormComponent wc = component(value, config(ON_DATA_CHANGE, null));
			when(wc.hasEvent(ON_DATA_CHANGE)).thenReturn(Boolean.TRUE);

			dal.pushChanges(wc, PROP, value, null);

			ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
			verify(wc).executeEvent(eq(ON_DATA_CHANGE), args.capture());
			return ((org.json.JSONObject)args.getValue()[2]).getJSONObject("data");
		}

		@Test
		void formVariableHasTheFormScope() throws Exception
		{
			when(formScope.has(eq("myVar"), any())).thenReturn(Boolean.TRUE);

			org.json.JSONObject data = pushAndGetEventData("myVar");

			assertAll(
				() -> assertEquals("myVar", data.getString("dataprovider")),
				() -> assertEquals("forms.myForm", data.getString("scopeid")),
				() -> assertSame(formScope, data.get("scope")));
		}

		@Test
		void globalHasItsScopeAndAScopesPrefixedName() throws Exception
		{
			org.json.JSONObject data = pushAndGetEventData("scopes.globals.x");

			assertAll(
				() -> assertEquals("scopes.x", data.getString("dataprovider")),
				() -> assertEquals("globals", data.getString("scopeid")),
				() -> assertSame(globalScope, data.get("scope")));
		}

		@Test
		void columnHasTheRecordAndItsDatasource() throws Exception
		{
			org.json.JSONObject data = pushAndGetEventData("name");

			assertAll(
				() -> assertEquals("name", data.getString("dataprovider")),
				() -> assertEquals("mem:myTable", data.getString("scopeid")),
				() -> assertSame(record, data.get("scope")));
		}
	}

	@Nested
	@DisplayName("visible child forms, find mode, destroy")
	class ChildFormsAndLifecycle
	{
		private IWebFormController child;
		private IWebFormUI childUI;
		private DataAdapterList childDal;

		@BeforeEach
		void createChild() throws Exception
		{
			child = mock(IWebFormController.class);
			childUI = mock(IWebFormUI.class);
			childDal = mock(DataAdapterList.class);
			when(child.getName()).thenReturn("child");
			when(child.getFormUI()).thenReturn(childUI);
			when(childUI.getDataAdapterList()).thenReturn(childDal);
			when(childDal.getParentRelatedForms()).thenReturn(new ArrayList<>());
			Form childForm = newSolution().createNewForm(NO_VALIDATION, null, "child", null, false, new Dimension(10, 10));
			when(child.getForm()).thenReturn(childForm);
			when(formUI.getComponents()).thenReturn(new ArrayList<>());
		}

		@Test
		void addedChildFormGetsThisFormAsParent()
		{
			dal.addVisibleChildForm(child, null, true);

			verify(child).setParentFormController(formController);
			assertTrue(dal.getRelatedForms().containsKey(child));
		}

		@Test
		void childFormAddedWithoutParentUpdateGetsThisFormAsParentRelatedForm()
		{
			dal.addVisibleChildForm(child, null, false);

			verify(childDal).addParentRelatedForm(formController);
			verify(child, never()).setParentFormController(any());
		}

		@Test
		void formIsNotAddedAsChildOfItself()
		{
			dal.addVisibleChildForm(formController, null, true);

			assertTrue(dal.getRelatedForms().isEmpty());
		}

		@Test
		void removedChildFormLosesItsParent()
		{
			IWebFormController otherParent = mock(IWebFormController.class);
			IWebFormUI otherParentUI = mock(IWebFormUI.class);
			IDataAdapterList otherParentDal = mock(IDataAdapterList.class);
			when(otherParent.getFormUI()).thenReturn(otherParentUI);
			when(otherParentUI.getDataAdapterList()).thenReturn(otherParentDal);
			when(childDal.getParentRelatedForms()).thenReturn(new ArrayList<>(List.of(otherParent)));
			dal.addVisibleChildForm(child, null, true);

			dal.removeVisibleChildForm(child, true);

			verify(child).setParentFormController(null);
			verify(otherParentDal).removeVisibleChildForm(child, false);
			assertFalse(dal.getRelatedForms().containsKey(child));
		}

		@Test
		void parentRelatedFormsAreKeptOnce()
		{
			dal.addParentRelatedForm(child);
			dal.addParentRelatedForm(child);

			assertEquals(List.of(child), dal.getParentRelatedForms());
			dal.removeParentRelatedForm(child);
			assertTrue(dal.getParentRelatedForms().isEmpty());
		}

		@Test
		void newVisibleFormIsShownAndLoadedWithTheRelatedFoundset()
		{
			IFoundSetInternal related = mock(IFoundSetInternal.class);
			when(record.getRelatedFoundSet(eq("a_to_b"), any())).thenReturn(related);
			when(formController.isFormVisible()).thenReturn(Boolean.TRUE);
			when(formManager.getForm("child")).thenReturn(child);
			dal.setRecord(record, false);

			dal.updateRelatedVisibleForms(new ArrayList<>(), List.of(new Pair<>("child", "a_to_b")));

			verify(child).setParentFormController(formController);
			verify(child).loadRecords(related);
			verify(childUI).setParentContainer(null);
			verify(child).notifyVisible(eq(true), any(), eq(true));
			assertEquals("a_to_b", dal.getRelatedForms().get(child));
		}

		@Test
		void formThatIsNoLongerVisibleIsHiddenAndRemoved()
		{
			when(formManager.getCachedFormController("child")).thenReturn(child);
			dal.addVisibleChildForm(child, null, true);

			dal.updateRelatedVisibleForms(new ArrayList<>(List.of(new Pair<>("child", null))), new ArrayList<>());

			verify(child).notifyVisible(eq(false), any(), eq(true));
			assertFalse(dal.getRelatedForms().containsKey(child));
		}

		@Test
		void notifyVisibleFalseHidesTheChildrenAndForgetsThem()
		{
			dal.addVisibleChildForm(child, null, true);
			List<Runnable> runnables = new ArrayList<>();

			dal.notifyVisible(false, runnables, new HashSet<>());

			verify(child).notifyVisible(false, runnables, false);
			assertTrue(dal.getRelatedForms().isEmpty());
		}

		@Test
		void notifyVisibleSkipsChildrenThatWereAlreadyNotified()
		{
			dal.addVisibleChildForm(child, null, true);

			dal.notifyVisible(true, new ArrayList<>(), new HashSet<>(Set.of(child)));

			verify(child, never()).notifyVisible(anyBoolean(), any(), anyBoolean());
			verify(childUI).setParentContainer(null);
			assertTrue(dal.getRelatedForms().containsKey(child));
		}

		@Test
		void stopUIEditingFailsWhenAChildFails()
		{
			dal.addVisibleChildForm(child, null, true);
			when(child.stopUIEditing(true)).thenReturn(Boolean.TRUE);
			assertTrue(dal.stopUIEditing(true));

			when(child.stopUIEditing(true)).thenReturn(Boolean.FALSE);

			assertFalse(dal.stopUIEditing(true));
		}

		@Test
		void findModeChangeIsPassedToTheFormAndTheFindModeAwareProperties()
		{
			IFindModeAwarePropertyValue aware = mock(IFindModeAwarePropertyValue.class);
			dal.addFindModeAwareProperty(aware);
			dal.addFindModeAwareProperty(aware);

			dal.setFindMode(true);
			dal.setFindMode(true);

			verify(formUI, times(1)).setProperty("findmode", Boolean.TRUE);
			verify(aware, times(1)).findModeChanged(true);

			dal.removeFindModeAwareProperty(aware);
			dal.setFindMode(false);
			verify(aware, never()).findModeChanged(false);
		}

		@Test
		void destroyRemovesAllListeners()
		{
			dal.addDataLinkedProperty(mock(IDataLinkedPropertyValue.class), TargetDataLinks.LINKED_TO_ALL);
			dal.setRecord(record, false);
			dal.addVisibleChildForm(child, null, true);

			dal.destroy();

			verify(record).removeModificationListener(dal);
			verify(formModificationSubject).removeModificationListener(dal);
			verify(globalModificationSubject).removeModificationListener(dal);
			assertNull(dal.getRecord());
			assertTrue(dal.getRelatedForms().isEmpty());
		}

		@Test
		void toStringNamesTheRecord()
		{
			dal.setRecord(record, false);

			assertTrue(dal.toString().startsWith("DAL[form:"));
			assertTrue(dal.toString().contains("record:" + record));
		}
	}
}
