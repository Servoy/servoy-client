package com.servoy.j2db.server.ngclient.property.types;

import static org.mockito.AdditionalAnswers.answer;
import static org.mockito.AdditionalAnswers.answerVoid;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TimeZone;

import org.mockito.stubbing.Answer1;
import org.mockito.stubbing.Answer2;
import org.mockito.stubbing.VoidAnswer1;
import org.mozilla.javascript.Function;
import org.sablo.IChangeListener;
import org.sablo.specification.PropertyDescription;
import org.sablo.specification.PropertyDescriptionBuilder;
import org.sablo.specification.property.IPropertyType;

import com.servoy.base.persistence.constants.IValueListConstants;
import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.FormAndTableDataProviderLookup;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.IConverterManager;
import com.servoy.j2db.dataprocessing.IDataSet;
import com.servoy.j2db.dataprocessing.IFoundSetInternal;
import com.servoy.j2db.dataprocessing.IFoundSetManagerInternal;
import com.servoy.j2db.dataprocessing.IRecordInternal;
import com.servoy.j2db.dataprocessing.IUIConverter;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumn;
import com.servoy.j2db.persistence.IPersist;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.IValidateName;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.scripting.FormScope;
import com.servoy.j2db.scripting.GlobalScope;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.ScopesScope;
import com.servoy.j2db.server.ngclient.FormElement;
import com.servoy.j2db.server.ngclient.IDataAdapterList;
import com.servoy.j2db.server.ngclient.INGApplication;
import com.servoy.j2db.server.ngclient.IServoyDataConverterContext;
import com.servoy.j2db.server.ngclient.IWebFormController;
import com.servoy.j2db.server.ngclient.WebFormComponent;
import com.servoy.j2db.server.ngclient.WebFormUI;
import com.servoy.j2db.server.ngclient.property.DataproviderConfig;
import com.servoy.j2db.server.ngclient.property.TestRepository;
import com.servoy.j2db.server.ngclient.property.ValueListConfig;
import com.servoy.j2db.util.UUID;

/**
 * Shared setup (no tests) for the unit tests of the valuelist, format and dataprovider sablo values of this package.
 * <p>
 * Real persists (solution, form, valuelists, relations, script methods) and a real {@link Table} with columns, so that the static
 * helpers of servoy_shared these values call ({@code ComponentFormat}, {@code ComponentFactory.getRealValueList},
 * {@code FormAndTableDataProviderLookup}, {@code NGUtils}) run on real input. The runtime around them is mocked: the application, the
 * flattened solution (answering from the real persists), the foundset manager, the script engine, the form controller and scope, the
 * data adapter list, the record and the web component, which acts as the web object context of the values (its properties come from
 * {@link #setComponentProperty(String, Object)} and {@link #addComponentPropertyDescription(PropertyDescription)}).
 */
@SuppressWarnings("nls")
class PropertyTypesTestFixture
{
	static final String SERVER = "srv";
	static final String TABLE = "orders";
	static final String DATASOURCE = "db:/srv/orders";
	static final String GLOBALS = "globals";
	static final IValidateName VALIDATOR = (name, skip, ctx, sqlRelated) -> {
	};

	final Solution solution;
	final Form form;
	final Table table;
	final Column nameColumn;
	final Column amountColumn;
	final Column countColumn;
	final Column createdColumn;
	/** a second table, its 'amount' column is an INTEGER (in the form's table it is a NUMBER) */
	final Table otherTable;
	private final Map<String, ITable> tables = new HashMap<>();

	final Map<Object, Object> runtimeProperties = new HashMap<>();
	final Properties settings = new Properties();
	final INGApplication application = mock(INGApplication.class);
	final FlattenedSolution flattenedSolution = mock(FlattenedSolution.class);
	// a FoundSetManager (not just the interface): ComponentFormat casts to it to reach the UI converters
	final FoundSetManager foundSetManager = mock(FoundSetManager.class);
	@SuppressWarnings("unchecked")
	final IConverterManager<IUIConverter> uiConverterManager = mock(IConverterManager.class);
	final IExecutingEnviroment scriptEngine = mock(IExecutingEnviroment.class);
	final ScopesScope scopesScope = mock(ScopesScope.class);
	final GlobalScope globalScope = mock(GlobalScope.class);

	final IWebFormController formController = mock(IWebFormController.class);
	final FormScope formScope = mock(FormScope.class);
	final IDataAdapterList dataAdapterList = mock(IDataAdapterList.class);
	final IServoyDataConverterContext dataConverterContext = mock(IServoyDataConverterContext.class);
	final WebFormComponent component = mock(WebFormComponent.class);
	final FormElement formElement = mock(FormElement.class);
	final WebFormUI formUI = mock(WebFormUI.class);
	final IRecordInternal record = mock(IRecordInternal.class);
	final IFoundSetInternal foundSet = mock(IFoundSetInternal.class);

	final Map<String, Object> recordValues = new HashMap<>();
	final Map<String, Object> componentProperties = new HashMap<>();
	final Map<String, PropertyDescription> componentPropertyDescriptions = new LinkedHashMap<>();
	private final Map<String, ValueList> valueLists = new HashMap<>();
	private final Map<String, Relation> relations = new HashMap<>();
	private final Map<String, ScriptMethod> scriptMethods = new HashMap<>();

	PropertyTypesTestFixture() throws Exception
	{
		Types.getTypesInstance().registerTypes();

		TestRepository tr = new TestRepository()
		{
		};
		solution = (Solution)tr.createRootObject(tr.createRootObjectMetaData(UUID.randomUUID(), "TestSolution", IRepository.SOLUTIONS, 1, 1));
		solution.setChangeHandler(new ChangeHandler(tr));
		form = solution.createNewForm(VALIDATOR, null, "myForm", DATASOURCE, false, new Dimension(600, 400));

		table = new Table(SERVER, TABLE, true, ITable.TABLE, null, null);
		nameColumn = table.createNewColumn(VALIDATOR, "name", ColumnType.getInstance(java.sql.Types.VARCHAR, 50, 0));
		amountColumn = table.createNewColumn(VALIDATOR, "amount", ColumnType.getInstance(java.sql.Types.NUMERIC, 10, 2));
		countColumn = table.createNewColumn(VALIDATOR, "count", ColumnType.getInstance(java.sql.Types.INTEGER, 0, 0));
		createdColumn = table.createNewColumn(VALIDATOR, "created", ColumnType.getInstance(java.sql.Types.TIMESTAMP, 0, 0));
		otherTable = new Table(SERVER, "other", true, ITable.TABLE, null, null);
		otherTable.createNewColumn(VALIDATOR, "amount", ColumnType.getInstance(java.sql.Types.INTEGER, 0, 0));
		tables.put(table.getDataSource(), table);
		tables.put(otherTable.getDataSource(), otherTable);

		mockApplication();
		mockFlattenedSolution();
		mockFormAndComponent();
	}

	private void mockApplication() throws Exception
	{
		when(application.getFlattenedSolution()).thenReturn(flattenedSolution);
		when(application.getFoundSetManager()).thenReturn(foundSetManager);
		when(application.getRuntimeProperties()).thenReturn(runtimeProperties);
		when(application.getSettings()).thenReturn(settings);
		when(application.getLocale()).thenReturn(Locale.ENGLISH);
		when(application.getTimeZone()).thenReturn(TimeZone.getDefault());
		when(application.getI18NMessageIfPrefixed(anyString())).thenAnswer(returnsFirstArg());
		when(application.getScriptEngine()).thenReturn(scriptEngine);
		doAnswer(answerVoid((VoidAnswer1<Runnable>)Runnable::run)).when(application).invokeAndWait(any());

		when(foundSetManager.getConvertedTypeForColumn(any(), anyBoolean()))
			.thenAnswer(answer((Answer2<Integer, IColumn, Boolean>)(column, mapToDefault) -> Integer.valueOf(column.getDataProviderType())));

		when(foundSetManager.getUIConverterManager()).thenReturn(uiConverterManager);
		when(foundSetManager.getTable(anyString())).thenAnswer(answer((Answer1<ITable, String>)tables::get));

		when(scriptEngine.getScopesScope()).thenReturn(scopesScope);
		when(scopesScope.getGlobalScope(GLOBALS)).thenReturn(globalScope);
	}

	private void mockFlattenedSolution() throws Exception
	{
		when(flattenedSolution.getValueList(anyString())).thenAnswer(answer((Answer1<ValueList, String>)valueLists::get));
		when(flattenedSolution.getTable(anyString())).thenAnswer(answer((Answer1<ITable, String>)tables::get));
		when(flattenedSolution.getDataProviderForTable(any(), anyString()))
			.thenAnswer(answer((Answer2<Object, ITable, String>)(t, id) -> t == null ? null : t.getColumn(id)));
		when(flattenedSolution.getDataproviderLookup(any(), any())).thenAnswer(answer(
			(Answer2<Object, IFoundSetManagerInternal, IPersist>)(fsm, persist) -> new FormAndTableDataProviderLookup(flattenedSolution, form, table)));
		when(flattenedSolution.getRelation(anyString())).thenAnswer(answer((Answer1<Relation, String>)relations::get));
		when(flattenedSolution.getRelationSequence(anyString())).thenAnswer(answer((Answer1<Relation[], String>)name -> {
			Relation relation = relations.get(name);
			return relation != null ? new Relation[] { relation } : null;
		}));
		when(flattenedSolution.getScriptMethod(anyString())).thenAnswer(answer((Answer1<ScriptMethod, String>)scriptMethods::get));
	}

	private void mockFormAndComponent()
	{
		when(formController.getForm()).thenReturn(form);
		when(formController.getTable()).thenReturn(table);
		when(formController.getFormScope()).thenReturn(formScope);
		when(formController.getApplication()).thenReturn(application);
		when(formScope.getFormController()).thenReturn(formController);

		when(dataAdapterList.getApplication()).thenReturn(application);
		when(dataAdapterList.getForm()).thenReturn(formController);
		when(dataAdapterList.getRecord()).thenReturn(record);

		when(dataConverterContext.getApplication()).thenReturn(application);
		when(dataConverterContext.getForm()).thenReturn(formController);
		when(dataConverterContext.getSolution()).thenReturn(flattenedSolution);

		when(formElement.getFlattendSolution()).thenReturn(flattenedSolution);
		when(formElement.getRawName()).thenReturn("field1");
		when(formUI.getController()).thenReturn(formController);

		when(component.getUnderlyingWebObject()).thenReturn(component);
		when(component.getParentContext()).thenReturn(component);
		when(component.getDataAdapterList()).thenReturn(dataAdapterList);
		when(component.getDataConverterContext()).thenReturn(dataConverterContext);
		when(component.getFormElement()).thenReturn(formElement);
		when(component.findParent(WebFormUI.class)).thenReturn(formUI);
		when(component.getParent()).thenReturn(formUI);
		when(component.getProperty(anyString())).thenAnswer(answer((Answer1<Object, String>)componentProperties::get));
		when(component.getPropertyDescription(anyString())).thenAnswer(answer((Answer1<PropertyDescription, String>)componentPropertyDescriptions::get));
		when(component.getProperties(any())).thenAnswer(answer((Answer1<Collection<PropertyDescription>, IPropertyType< ? >>)type -> {
			List<PropertyDescription> result = new ArrayList<>();
			for (PropertyDescription pd : componentPropertyDescriptions.values())
			{
				if (pd.getType() == type) result.add(pd);
			}
			return result;
		}));

		when(record.getParentFoundSet()).thenReturn(foundSet);
		when(record.getValue(anyString())).thenAnswer(answer((Answer1<Object, String>)recordValues::get));
		when(foundSet.getTable()).thenReturn(table);
	}

	void setComponentProperty(String name, Object value)
	{
		componentProperties.put(name, value);
	}

	void addComponentPropertyDescription(PropertyDescription pd)
	{
		componentPropertyDescriptions.put(pd.getName(), pd);
	}

	ValueList addValueList(String name) throws Exception
	{
		ValueList vl = solution.createNewValueList(VALIDATOR, name);
		valueLists.put(name, vl);
		valueLists.put(vl.getUUID().toString(), vl);
		return vl;
	}

	ValueList customValueList(String name, String customValues) throws Exception
	{
		ValueList vl = addValueList(name);
		vl.setValueListType(IValueListConstants.CUSTOM_VALUES);
		vl.setCustomValues(customValues);
		vl.setAddEmptyValue(IValueListConstants.EMPTY_VALUE_NEVER);
		return vl;
	}

	ValueList tableValueList(String name, int showDataProviders, String dp1, String dp2) throws Exception
	{
		ValueList vl = addValueList(name);
		vl.setValueListType(IValueListConstants.DATABASE_VALUES);
		vl.setDataSource(DATASOURCE);
		vl.setDataProviderID1(dp1);
		vl.setDataProviderID2(dp2);
		vl.setShowDataProviders(showDataProviders);
		vl.setReturnDataProviders(showDataProviders);
		vl.setAddEmptyValue(IValueListConstants.EMPTY_VALUE_NEVER);
		return vl;
	}

	/**
	 * A valuelist of type global method; calling the method (through the mocked script engine) returns the given dataset.
	 */
	ValueList globalMethodValueList(String name, String methodName, IDataSet result) throws Exception
	{
		ScriptMethod method = solution.createNewGlobalScriptMethod(VALIDATOR, GLOBALS, methodName);
		scriptMethods.put(method.getUUID().toString(), method);
		Function function = mock(Function.class);
		when(globalScope.getFunctionByName(methodName)).thenReturn(function);
		when(scriptEngine.executeFunction(same(function), any(), any(), any(), anyBoolean(), anyBoolean())).thenReturn(result);

		ValueList vl = addValueList(name);
		vl.setValueListType(IValueListConstants.GLOBAL_METHOD_VALUES);
		vl.setCustomValues(method.getUUID().toString());
		vl.setAddEmptyValue(IValueListConstants.EMPTY_VALUE_NEVER);
		return vl;
	}

	Relation addRelation(String name, String foreignDataSource) throws Exception
	{
		Relation relation = solution.createNewRelation(VALIDATOR, name, DATASOURCE, foreignDataSource, 0);
		relations.put(name, relation);
		return relation;
	}

	static PropertyDescription valuelistPD(String name, ValueListConfig config)
	{
		return new PropertyDescriptionBuilder().withName(name).withType(ValueListPropertyType.INSTANCE).withConfig(config).build();
	}

	static ValueListConfig valuelistConfig(String forDataprovider, String configPropertyName)
	{
		return new ValueListConfig(forDataprovider, null, Integer.MAX_VALUE, true, false, configPropertyName, true);
	}

	static PropertyDescription dataproviderPD(String name, DataproviderConfig config)
	{
		return new PropertyDescriptionBuilder().withName(name).withType(DataproviderPropertyType.INSTANCE).withConfig(config).build();
	}

	static DataproviderConfig dataproviderConfig()
	{
		return new DataproviderConfig(null, null, false, null, false, false, null);
	}

	static PropertyDescription formatPD(String name, String... forProperties)
	{
		return new PropertyDescriptionBuilder().withName(name).withType(FormatPropertyType.INSTANCE).withConfig(forProperties).build();
	}

	/** A change listener that counts how often it is notified. */
	static class CountingChangeListener implements IChangeListener
	{
		int count;

		@Override
		public void valueChanged()
		{
			count++;
		}
	}
}
