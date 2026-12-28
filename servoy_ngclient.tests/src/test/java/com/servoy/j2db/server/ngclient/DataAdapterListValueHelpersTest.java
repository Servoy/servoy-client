package com.servoy.j2db.server.ngclient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IFormController;
import com.servoy.j2db.dataprocessing.IFoundSetInternal;
import com.servoy.j2db.dataprocessing.IRecordInternal;
import com.servoy.j2db.persistence.AggregateVariable;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.ColumnWrapper;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IDataProvider;
import com.servoy.j2db.persistence.IDataProviderLookup;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.ISupportScriptProviders;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.IValidateName;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.persistence.ScriptVariable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.query.QueryAggregate;
import com.servoy.j2db.scripting.FormScope;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.ScopesScope;
import com.servoy.j2db.scripting.SolutionScope;
import com.servoy.j2db.server.ngclient.property.TestRepository;
import com.servoy.j2db.util.UUID;

/**
 * The static helpers of {@link DataAdapterList} that read and write the value of a dataprovider of a form (a global variable, a form
 * variable or a column of the record) and that tell whether a dataprovider is a count, sum or average aggregate.
 * <p>
 * The scopes are real (a solution in memory with a form variable and a global variable); the application, the record and the foundset are
 * Mockito mocks stubbed per method.
 */
@SuppressWarnings("nls")
class DataAdapterListValueHelpersTest
{
	private static final IValidateName NO_VALIDATION = (name, skip, ctx, sqlRelated) -> {
	};

	private Context cx;
	private Solution solution;
	private Table table;
	private FormScope formScope;
	private ScopesScope scopesScope;

	/** what the record answers per dataprovider */
	private final Map<String, Object> recordValues = new HashMap<>();
	/** the setValue calls on the record: "dataprovider=value" */
	private final List<String> recordWrites = new ArrayList<>();
	/** the setDataProviderValue calls on the foundset: "dataprovider=value" */
	private final List<String> foundsetWrites = new ArrayList<>();
	private IRecordInternal record;

	@BeforeEach
	void setUp() throws Exception
	{
		cx = Context.enter();
		TestRepository tr = new TestRepository()
		{
		};
		solution = (Solution)tr.createRootObject(tr.createRootObjectMetaData(UUID.randomUUID(), "TestSolution", IRepository.SOLUTIONS, 1, 1));
		solution.setChangeHandler(new ChangeHandler(tr));
		ScriptVariable counter = solution.createNewScriptVariable(NO_VALIDATION, "globals", "counter", IColumnTypes.INTEGER);
		counter.setDefaultValue("5");
		Form form = solution.createNewForm(NO_VALIDATION, null, "orders", null, false, new Dimension(400, 300));
		form.createNewScriptVariable(NO_VALIDATION, "myVar", IColumnTypes.TEXT).setDefaultValue("'fromForm'");
		table = new Table("mem", "myTable", true, ITable.TABLE, null, null);
		table.createNewColumn(NO_VALIDATION, "name", ColumnType.getInstance(IColumnTypes.TEXT, 50, 0));

		FlattenedSolution flattened = new FlattenedSolution()
		{
			{
				setSolutionAndModules("TestSolution", new Solution[] { solution });
			}
		};
		Scriptable topLevel = cx.initStandardObjects();
		SolutionScope solutionScope = new SolutionScope(topLevel);
		IApplication application = mock(IApplication.class);
		IExecutingEnviroment engine = mock(IExecutingEnviroment.class);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		when(application.getScriptEngine()).thenReturn(engine);
		when(engine.getSolutionScope()).thenReturn(solutionScope);
		// the scopes scope needs the engine and the application, so it is created after both and the engine reads it when it is asked
		scopesScope = new ScopesScope(topLevel, engine, application);
		when(engine.getScopesScope()).thenAnswer(invocation -> scopesScope);
		IFormController controller = mock(IFormController.class);
		when(controller.getApplication()).thenReturn(application);
		when(controller.getName()).thenReturn("orders");
		when(controller.getForm()).thenReturn(form);
		formScope = new FormScope(controller, new ISupportScriptProviders[] { form });
		formScope.createVars();

		IFoundSetInternal foundset = mock(IFoundSetInternal.class);
		when(foundset.setDataProviderValue(anyString(), any())).thenAnswer(invocation -> {
			foundsetWrites.add(invocation.getArgument(0) + "=" + invocation.getArgument(1));
			return "previous";
		});
		record = mock(IRecordInternal.class);
		when(record.getParentFoundSet()).thenReturn(foundset);
		when(record.getValue(anyString())).thenAnswer(invocation -> recordValues.get(invocation.<String> getArgument(0)));
		when(record.setValue(anyString(), any())).thenAnswer(invocation -> {
			recordWrites.add(invocation.getArgument(0) + "=" + invocation.getArgument(1));
			return recordValues.put(invocation.getArgument(0), invocation.getArgument(1));
		});
	}

	@AfterEach
	void tearDown()
	{
		Context.exit();
	}

	@Test
	void withoutADataproviderOrAFormScopeThereIsNoValue()
	{
		assertNull(DataAdapterList.getValueObject(record, formScope, null));
		assertNull(DataAdapterList.getValueObject(record, null, "name"));
		assertNull(DataAdapterList.setValueObject(record, formScope, null, "x"));
		assertTrue(recordWrites.isEmpty());
	}

	@Test
	void aGlobalVariableIsReadFromItsScope()
	{
		recordValues.put("counter", "the record must not be asked");
		assertEquals(5, ((Number)DataAdapterList.getValueObject(record, formScope, "scopes.globals.counter")).intValue());
		assertEquals(5, ((Number)DataAdapterList.getValueObject(null, formScope, "globals.counter")).intValue(), "no record is needed");
	}

	@Test
	void anUnknownGlobalScopeGivesNoValue()
	{
		assertEquals(Scriptable.NOT_FOUND, DataAdapterList.getValueObject(record, formScope, "scopes.other.counter"),
			"the scope is created empty and does not know the variable");
	}

	@Test
	void aColumnIsReadFromTheRecord()
	{
		recordValues.put("name", "Ikea");
		assertEquals("Ikea", DataAdapterList.getValueObject(record, formScope, "name"));
	}

	@Test
	void aFormVariableIsTheFallbackWhenTheRecordHasNoValue()
	{
		assertEquals("fromForm", DataAdapterList.getValueObject(record, formScope, "myVar"), "the record has no value: null");
		recordValues.put("myVar", Scriptable.NOT_FOUND);
		assertEquals("fromForm", DataAdapterList.getValueObject(record, formScope, "myVar"), "the record does not know it");
		assertEquals("fromForm", DataAdapterList.getValueObject(null, formScope, "myVar"), "no record");
		assertNull(DataAdapterList.getValueObject(record, formScope, "unknown"), "neither the record nor the form knows it");
	}

	@Test
	void theRecordValueWinsOverTheFormVariable()
	{
		recordValues.put("myVar", "fromRecord");
		assertEquals("fromRecord", DataAdapterList.getValueObject(record, formScope, "myVar"));
	}

	@Test
	void aGlobalWithoutARecordIsSetInItsScope()
	{
		Object previous = DataAdapterList.setValueObject(null, formScope, "scopes.globals.counter", Integer.valueOf(7));
		assertEquals(5, ((Number)previous).intValue(), "the previous value");
		assertEquals(7, ((Number)scopesScope.getGlobalScope("globals").get("counter")).intValue());
		assertTrue(foundsetWrites.isEmpty());
	}

	@Test
	void aGlobalWithARecordIsSetThroughTheFoundSetSoItFires()
	{
		assertEquals("previous", DataAdapterList.setValueObject(record, formScope, "scopes.globals.counter", Integer.valueOf(7)));
		assertEquals(List.of("scopes.globals.counter=7"), foundsetWrites);
		assertEquals(5, ((Number)scopesScope.getGlobalScope("globals").get("counter")).intValue(), "the scope itself is not written");
	}

	@Test
	void aFormVariableIsSetInTheFormScopeAndNotOnTheRecord()
	{
		assertEquals("fromForm", DataAdapterList.setValueObject(record, formScope, "myVar", "changed"), "the previous value");
		assertEquals("changed", formScope.get("myVar"));
		assertTrue(recordWrites.isEmpty());
	}

	@Test
	void aColumnIsSetOnTheRecord()
	{
		recordValues.put("name", "Ikea");
		assertEquals("Ikea", DataAdapterList.setValueObject(record, formScope, "name", "Ikea BV"));
		assertEquals(List.of("name=Ikea BV"), recordWrites);
	}

	@Test
	void nothingIsSetWhenThereIsNoRecordAndNoFormVariable()
	{
		assertNull(DataAdapterList.setValueObject(null, formScope, "name", "x"));
		assertTrue(recordWrites.isEmpty());
	}

	private static IDataProviderLookup lookup(Map<String, IDataProvider> dataProviders)
	{
		return new IDataProviderLookup()
		{
			@Override
			public IDataProvider getDataProvider(String id) throws RepositoryException
			{
				if ("broken".equals(id)) throw new RepositoryException("lookup failed");
				return dataProviders.get(id);
			}

			@Override
			public ITable getTable() throws RepositoryException
			{
				return null;
			}
		};
	}

	@ParameterizedTest
	@ValueSource(ints = { QueryAggregate.COUNT, QueryAggregate.SUM, QueryAggregate.AVG })
	void aCountSumOrAverageAggregateIsRecognised(int aggregateType) throws Exception
	{
		AggregateVariable aggregate = solution.createNewAggregateVariable(NO_VALIDATION, table, "agg", aggregateType, "name");
		assertTrue(DataAdapterList.isCountOrAvgOrSumAggregateDataProvider("agg", lookup(Map.of("agg", aggregate))));
	}

	@Test
	void otherAggregatesColumnsAndUnknownNamesAreNotRecognised() throws Exception
	{
		AggregateVariable max = solution.createNewAggregateVariable(NO_VALIDATION, table, "max", QueryAggregate.MAX, "name");
		IDataProviderLookup lookup = lookup(Map.of("max", max, "name", table.getColumn("name")));
		assertFalse(DataAdapterList.isCountOrAvgOrSumAggregateDataProvider("max", lookup), "a max is not a count, sum or average");
		assertFalse(DataAdapterList.isCountOrAvgOrSumAggregateDataProvider("name", lookup), "a column");
		assertFalse(DataAdapterList.isCountOrAvgOrSumAggregateDataProvider("unknown", lookup), "not found");
	}

	@Test
	void aRelatedAggregateIsFoundThroughItsColumnWrapper() throws Exception
	{
		AggregateVariable count = solution.createNewAggregateVariable(NO_VALIDATION, table, "agg", QueryAggregate.COUNT, "name");
		assertTrue(DataAdapterList.isCountOrAvgOrSumAggregateDataProvider("a_to_b.agg", lookup(Map.of("a_to_b.agg", new ColumnWrapper(count)))));
	}

	@Test
	void withoutALookupOrWithAFailingOneNothingIsAnAggregate()
	{
		assertFalse(DataAdapterList.isCountOrAvgOrSumAggregateDataProvider("agg", null));
		assertFalse(DataAdapterList.isCountOrAvgOrSumAggregateDataProvider("broken", lookup(Map.of())));
	}
}
