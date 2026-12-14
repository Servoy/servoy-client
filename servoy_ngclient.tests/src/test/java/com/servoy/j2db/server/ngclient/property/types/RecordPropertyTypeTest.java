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

package com.servoy.j2db.server.ngclient.property.types;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.StringWriter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.json.JSONObject;
import org.json.JSONWriter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sablo.specification.PropertyDescription;
import org.sablo.specification.PropertyDescriptionBuilder;
import org.sablo.specification.WebObjectSpecification;
import org.sablo.specification.property.IBrowserConverterContext;

import com.servoy.j2db.dataprocessing.IFoundSetInternal;
import com.servoy.j2db.dataprocessing.IFoundSetManagerInternal;
import com.servoy.j2db.dataprocessing.IRecordInternal;
import com.servoy.j2db.server.ngclient.INGApplication;
import com.servoy.j2db.server.ngclient.IServoyDataConverterContext;
import com.servoy.j2db.server.ngclient.WebFormComponent;
import com.servoy.j2db.server.ngclient.property.FoundsetPropertyType;
import com.servoy.j2db.server.ngclient.property.FoundsetTypeSabloValue;

/**
 * Tests of {@link RecordPropertyType}: a record goes to the client as hash + foundset id + row id, and comes back through either of them.
 * The web component, application and foundsets are mocks; the per client reference map is the application's runtime properties map.
 */
@SuppressWarnings("nls")
class RecordPropertyTypeTest
{
	private static final RecordPropertyType TYPE = RecordPropertyType.INSTANCE;
	private final PropertyDescription pd = new PropertyDescriptionBuilder().withName("record").withType(TYPE).build();

	private WebFormComponent component;
	private WebObjectSpecification spec;
	private IFoundSetManagerInternal foundSetManager;
	private IBrowserConverterContext context;
	private IFoundSetInternal foundset;
	private IRecordInternal record;

	@BeforeEach
	void setUp()
	{
		INGApplication application = mock(INGApplication.class);
		Map<Object, Object> runtimeProperties = new HashMap<>();
		when(application.getRuntimeProperties()).thenReturn(runtimeProperties);
		foundSetManager = mock(IFoundSetManagerInternal.class);
		when(application.getFoundSetManager()).thenReturn(foundSetManager);
		IServoyDataConverterContext dataConverterContext = mock(IServoyDataConverterContext.class);
		when(dataConverterContext.getApplication()).thenReturn(application);
		component = mock(WebFormComponent.class);
		when(component.getDataConverterContext()).thenReturn(dataConverterContext);
		spec = mock(WebObjectSpecification.class);
		when(spec.getProperties(FoundsetPropertyType.INSTANCE)).thenReturn(List.of());
		when(component.getSpecification()).thenReturn(spec);
		// a real web object is its own underlying web object; the converter context now hands out IWebObjectContext
		when(component.getUnderlyingWebObject()).thenReturn(component);
		context = mock(IBrowserConverterContext.class);
		when(context.getWebObject()).thenReturn(component);

		foundset = mock(IFoundSetInternal.class);
		when(foundset.getID()).thenReturn(7);
		record = mock(IRecordInternal.class);
		when(record.getParentFoundSet()).thenReturn(foundset);
		when(record.getPKHashKey()).thenReturn("pk1");
	}

	private JSONObject toJSON(IRecordInternal value)
	{
		StringWriter sw = new StringWriter();
		JSONWriter writer = new JSONWriter(sw);
		writer.object();
		TYPE.toJSON(writer, "r", value, pd, context);
		writer.endObject();
		return new JSONObject(sw.toString());
	}

	@Test
	void recordIsWrittenWithHashFoundsetAndRowIdAndReadBackByHash()
	{
		JSONObject json = toJSON(record).getJSONObject("r");

		assertAll(
			() -> assertEquals(7, json.getInt(FoundsetTypeSabloValue.FOUNDSET_ID)),
			() -> assertEquals("pk1", json.getString(FoundsetTypeSabloValue.ROW_ID_COL_KEY)),
			() -> assertSame(record, TYPE.fromJSON(new JSONObject().put("recordhash", json.getString("recordhash")), null, pd, context, null)),
			() -> assertEquals(json.getString("recordhash"), toJSON(record).getJSONObject("r").getString("recordhash"), "same record, same hash"));
	}

	@Test
	void nullIsWrittenAsNullAndNotInTheTemplate()
	{
		StringWriter sw = new StringWriter();
		JSONWriter writer = new JSONWriter(sw);
		writer.object();
		TYPE.toTemplateJSONValue(writer, "t", null, pd, null);
		writer.endObject();

		assertAll(
			() -> assertTrue(toJSON(null).isNull("r")),
			() -> assertEquals("{}", sw.toString()));
	}

	@Test
	void recordIsFoundThroughItsFoundsetAndRowId()
	{
		when(foundSetManager.findFoundset(7)).thenReturn(foundset);
		when(foundset.getRecordIndex("pk1", 0)).thenReturn(3);
		when(foundset.getRecord(3)).thenReturn(record);

		JSONObject json = new JSONObject().put(FoundsetTypeSabloValue.ROW_ID_COL_KEY, "pk1").put(FoundsetTypeSabloValue.FOUNDSET_ID, 7);

		assertSame(record, TYPE.fromJSON(json, null, pd, context, null));
	}

	@Test
	void recordIsFoundInAFoundsetPropertyOfTheComponent()
	{
		PropertyDescription foundsetPd = new PropertyDescriptionBuilder().withName("myFoundset").withType(FoundsetPropertyType.INSTANCE).build();
		when(spec.getProperties(FoundsetPropertyType.INSTANCE)).thenReturn(List.of(foundsetPd));
		FoundsetTypeSabloValue foundsetValue = mock(FoundsetTypeSabloValue.class);
		when(foundsetValue.getFoundset()).thenReturn(foundset);
		when(component.getProperty("myFoundset")).thenReturn(foundsetValue);
		when(foundset.getRecordIndex("pk1", 0)).thenReturn(0);
		when(foundset.getRecord(0)).thenReturn(record);

		JSONObject json = new JSONObject().put(FoundsetTypeSabloValue.ROW_ID_COL_KEY, "pk1").put(FoundsetTypeSabloValue.FOUNDSET_ID, -1);

		assertSame(record, TYPE.fromJSON(json, null, pd, context, null));
	}

	@Test
	void unknownRowFallsBackToTheRecordHash()
	{
		String hash = toJSON(record).getJSONObject("r").getString("recordhash");
		when(foundSetManager.findFoundset(7)).thenReturn(foundset);
		when(foundset.getRecordIndex("other", 0)).thenReturn(-1);

		JSONObject json = new JSONObject().put(FoundsetTypeSabloValue.ROW_ID_COL_KEY, "other").put(FoundsetTypeSabloValue.FOUNDSET_ID, 7)
			.put("recordhash", hash);

		assertSame(record, TYPE.fromJSON(json, null, pd, context, null));
	}

	@Test
	void recordInstanceIsKeptAndOtherValuesGiveNull()
	{
		assertAll(
			() -> assertSame(record, TYPE.fromJSON(record, null, pd, context, null)),
			() -> assertNull(TYPE.fromJSON("text", null, pd, context, null)),
			() -> assertNull(TYPE.fromJSON(new JSONObject().put("recordhash", "unknown"), null, pd, context, null)));
	}

	@Test
	void clientSideTypeIsRecord()
	{
		StringWriter sw = new StringWriter();
		JSONWriter writer = new JSONWriter(sw);
		writer.object();
		assertTrue(TYPE.writeClientSideTypeName(writer, "type", pd));
		writer.endObject();

		assertAll(
			() -> assertEquals("{\"type\":\"record\"}", sw.toString()),
			() -> assertEquals(IRecordInternal.class, TYPE.getTypeClass()),
			() -> assertEquals("record", TYPE.getName()));
	}
}
