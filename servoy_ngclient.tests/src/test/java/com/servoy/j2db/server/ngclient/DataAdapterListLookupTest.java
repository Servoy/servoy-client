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

package com.servoy.j2db.server.ngclient;

import static com.servoy.base.query.IQueryConstants.LEFT_OUTER_JOIN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.awt.Dimension;
import java.awt.Point;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.sablo.InMemPackageReader;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.base.solutionmodel.IBaseSMPart;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.IFoundSetInternal;
import com.servoy.j2db.dataprocessing.IRecordInternal;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.ColumnInfo;
import com.servoy.j2db.persistence.Field;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.ScriptVariable;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.server.ngclient.property.AbstractSolutionTest;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * SVY-21905: a change of a global/scope variable that is used in the relation of a column lookup must not re-run that lookup
 * (and so must not overwrite the stored column value of the selected record). A change of a record column used in the lookup relation
 * must still re-run the lookup.
 */
@SuppressWarnings("nls")
class DataAdapterListLookupTest extends AbstractSolutionTest
{
	private static final String ORDERS_DS = "mem:lookupOrders";
	// the fake performQuery of TestNGClient only answers related queries for datasources that start with "mem:relatedTable"
	private static final String CUSTOMERS_DS = "mem:relatedTableCustomers";

	@Override
	protected InMemPackageReader getTestComponents() throws IOException
	{
		HashMap<String, String> components = new HashMap<>();
		components.put("tabpanel.spec", readResource("DataAdapterListTest-tabpanel.spec"));
		return new InMemPackageReader(readResource("DataAdapterListTest.manifest"), components);
	}

	private String readResource(String name) throws IOException
	{
		try (InputStream is = getClass().getResourceAsStream(name))
		{
			return new String(is.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	@Override
	protected void fillTestSolution() throws ServoyException
	{
		Form ordersForm = solution.createNewForm(validator, null, "ordersForm", ORDERS_DS, false, new Dimension(600, 400));
		ordersForm.setNavigatorID(Form.NAVIGATOR_NONE);
		ordersForm.createNewPart(IBaseSMPart.BODY, 5);

		Field field = ordersForm.createNewField(new Point(5, 5));
		field.setDisplayType(Field.TEXT_FIELD);
		field.setName("shipcityField");
		field.setDataProviderID("shipcity");

		field = ordersForm.createNewField(new Point(5, 40));
		field.setDisplayType(Field.TEXT_FIELD);
		field.setName("custcityField");
		field.setDataProviderID("custcity");

		// like the "Lookup variable" combobox of the reported sample: the form shows the global, so the DAL listens to global changes
		field = ordersForm.createNewField(new Point(5, 75));
		field.setDisplayType(Field.TEXT_FIELD);
		field.setName("lookupCountryField");
		field.setDataProviderID("scopes.sc1.lookupCountry");
	}

	@Override
	protected void setupData() throws ServoyException
	{
		BufferedDataSet ds = new BufferedDataSet(new String[] { "orderid", "custid", "shipcity", "custcity" },
			new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT, IColumnTypes.TEXT, IColumnTypes.TEXT });
		ds.addRow(new Object[] { Integer.valueOf(1), "c1", "OrigCity", "Brussels" });
		ds.addRow(new Object[] { Integer.valueOf(2), "c2", "OtherCity", "Amsterdam" });
		client.getFoundSetManager().insertToDataSource("lookupOrders", ds, null, new WrappedObjectReference<String[]>(new String[] { "orderid" }), true,
			false);

		ds = new BufferedDataSet(new String[] { "custid", "country", "city" },
			new int[] { IColumnTypes.TEXT, IColumnTypes.TEXT, IColumnTypes.TEXT });
		ds.addRow(new Object[] { "c1", "BE", "Brussels" });
		ds.addRow(new Object[] { "c2", "NL", "Amsterdam" });
		client.getFoundSetManager().insertToDataSource("relatedTableCustomers", ds, null, new WrappedObjectReference<String[]>(new String[] { "custid" }),
			true, false);

		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<String, IServer>();
		serverProxies.put("_sv_inmem", DUMMY_ISERVER);
		solution.setServerProxies(serverProxies);

		// global relation, like customers$country of the reported sample: scopes.sc1.lookupCountry = customers.country
		ScriptVariable lookupCountry = solution.createNewScriptVariable(validator, "sc1", "lookupCountry", IColumnTypes.TEXT);
		lookupCountry.setDefaultValue("\"BE\"");
		Relation relation = solution.createNewRelation(validator, "customers_by_global", null, CUSTOMERS_DS, LEFT_OUTER_JOIN);
		Column foreignColumn = ((Table)client.getFoundSetManager().getTable(CUSTOMERS_DS)).getColumn("country");
		relation.createNewRelationItem(client.getFoundSetManager(), lookupCountry, IBaseSQLCondition.EQUALS_OPERATOR, foreignColumn);

		// column relation: orders.custid = customers.custid
		relation = solution.createNewRelation(validator, "customers_by_custid", ORDERS_DS, CUSTOMERS_DS, LEFT_OUTER_JOIN);
		Column primaryColumn = ((Table)client.getFoundSetManager().getTable(ORDERS_DS)).getColumn("custid");
		foreignColumn = ((Table)client.getFoundSetManager().getTable(CUSTOMERS_DS)).getColumn("custid");
		relation.createNewRelationItem(client.getFoundSetManager(), primaryColumn, IBaseSQLCondition.EQUALS_OPERATOR, foreignColumn);

		// the lookups (column info auto-enter), read by the DataAdapterList constructor of the orders form
		Table ordersTable = (Table)client.getFoundSetManager().getTable(ORDERS_DS);
		ordersTable.getColumn("shipcity").setColumnInfo(createLookupColumnInfo("customers_by_global.city"));
		ordersTable.getColumn("custcity").setColumnInfo(createLookupColumnInfo("customers_by_custid.city"));

		IFoundSetInternal foundset = client.getFoundSetManager().getSharedFoundSet(ORDERS_DS);
		foundset.loadAllRecords();
		foundset.setSelectedIndex(0);
	}

	private static ColumnInfo createLookupColumnInfo(String lookup)
	{
		ColumnInfo ci = new ColumnInfo(false);
		ci.setAutoEnterType(ColumnInfo.LOOKUP_VALUE_AUTO_ENTER);
		ci.setLookupValue(lookup);
		return ci;
	}

	private IRecordInternal showOrdersFormAndGetSelectedRecord()
	{
		IWebFormController ordersForm = (IWebFormController)client.getFormManager().showFormInCurrentContainer("ordersForm");
		assertNotNull(ordersForm);
		IRecordInternal record = ordersForm.getFormModel().getRecord(0);
		assertNotNull(record);
		assertEquals("OrigCity", record.getValue("shipcity"), "precondition: stored shipcity");
		return record;
	}

	@Test
	@DisplayName("changing the global used in the lookup relation does not overwrite the lookup column of the selected record")
	void globalVariableChangeDoesNotRerunLookup()
	{
		IRecordInternal record = showOrdersFormAndGetSelectedRecord();

		client.getScriptEngine().getScopesScope().getGlobalScope("sc1").put("lookupCountry", "NL");

		assertEquals("OrigCity", record.getValue("shipcity"), "a global variable change must not re-run the lookup on an existing record");
		assertFalse(record.isEditing(), "a global variable change must not put the selected record in edit mode");
	}

	@Test
	@DisplayName("changing a record column used in the lookup relation still re-runs the lookup")
	void recordColumnChangeStillRerunsLookup()
	{
		IRecordInternal record = showOrdersFormAndGetSelectedRecord();
		assertEquals("Brussels", record.getValue("custcity"), "precondition: stored custcity");

		record.startEditing();
		record.setValue("custid", "c2");

		assertEquals("Amsterdam", record.getValue("custcity"), "a change of the relation's record column must re-run the lookup");
		assertEquals("OrigCity", record.getValue("shipcity"), "a lookup over a global relation must not be re-run by an unrelated column change");
	}
}
