package com.servoy.j2db.util.serialize;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.jabsorb.serializer.UnmarshallException;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests that only allowed classes can be created from a javaClass hint.
 */
@SuppressWarnings("nls")
public class JSONClassAllowListTest
{
	/** A harmless bean that is not on the default allowlist. */
	public static class NotAllowedBean
	{
		static boolean created;
		private String name;

		public NotAllowedBean()
		{
			created = true;
		}

		public String getName()
		{
			return name;
		}

		public void setName(String name)
		{
			this.name = name;
		}
	}

	@BeforeEach
	public void setUp() throws Exception
	{
		System.clearProperty(JSONClassAllowList.ALLOWED_CLASSES_PROPERTY);
		NotAllowedBean.created = false;
	}

	@AfterEach
	public void tearDown() throws Exception
	{
		System.clearProperty(JSONClassAllowList.ALLOWED_CLASSES_PROPERTY);
	}

	private static String beanJson()
	{
		return "{\"javaClass\":\"" + NotAllowedBean.class.getName() + "\",\"name\":\"x\"}";
	}

	@Test
	public void testDefaultAllowedClasses()
	{
		assertTrue(JSONClassAllowList.isAllowed("java.util.Date"));
		assertTrue(JSONClassAllowList.isAllowed("java.util.ArrayList"));
		assertTrue(JSONClassAllowList.isAllowed("java.util.HashMap"));
		assertTrue(JSONClassAllowList.isAllowed("com.servoy.j2db.querybuilder.impl.QBSelect"));
		assertTrue(JSONClassAllowList.isAllowed("com.servoy.j2db.util.UUID"));
		assertTrue(JSONClassAllowList.isAllowed("com.servoy.j2db.dataprocessing.DataSetWithIndex"));
		assertTrue(JSONClassAllowList.isAllowed("com.servoy.j2db.dataprocessing.BufferedDataSet"));
		assertTrue(JSONClassAllowList.isAllowed("[B"));
		assertTrue(JSONClassAllowList.isAllowed("[Ljava.lang.Object;"));
		assertTrue(JSONClassAllowList.isAllowed("[[Ljava.util.Date;"));
	}

	@Test
	public void testNotAllowed()
	{
		assertFalse(JSONClassAllowList.isAllowed(null));
		assertFalse(JSONClassAllowList.isAllowed(NotAllowedBean.class.getName()));
		assertFalse(JSONClassAllowList.isAllowed("[L" + NotAllowedBean.class.getName() + ";"));
		assertFalse(JSONClassAllowList.isAllowed("[Lbroken"));
		assertFalse(JSONClassAllowList.isAllowed("["));
	}

	@Test
	public void testUnknownAndNotAllowedGiveSameMessage()
	{
		UnmarshallException e1 = assertThrows(UnmarshallException.class, () -> JSONClassAllowList.loadAllowedClass("does.not.Exist"));
		UnmarshallException e2 = assertThrows(UnmarshallException.class, () -> JSONClassAllowList.loadAllowedClass(NotAllowedBean.class.getName()));
		// same message for a class that does not exist and for a class that is not allowed, only the (sender supplied) name differs
		assertEquals("Class does.not.Exist specified in javaClass hint is not available", e1.getMessage());
		assertEquals("Class " + NotAllowedBean.class.getName() + " specified in javaClass hint is not available", e2.getMessage());
	}

	@Test
	public void testHintNotAllowedIsRejectedAndNotCreated() throws Exception
	{
		JSONSerializerWrapper wrapper = new JSONSerializerWrapper(false);
		assertThrows(UnmarshallException.class, () -> wrapper.fromJSON(beanJson()));
		assertFalse(NotAllowedBean.created);
	}

	@Test
	public void testNestedHintNotAllowedIsRejected() throws Exception
	{
		JSONSerializerWrapper wrapper = new JSONSerializerWrapper(false);
		assertThrows(UnmarshallException.class, () -> wrapper.fromJSON("{\"a\":" + beanJson() + "}"));
		assertThrows(UnmarshallException.class, () -> wrapper.fromJSON("[" + beanJson() + "]"));
		assertFalse(NotAllowedBean.created);
	}

	@Test
	public void testHintNotAllowedInJSONObjectEntryPoint() throws Exception
	{
		JSONSerializerWrapper wrapper = new JSONSerializerWrapper(false);
		JSONObject json = new JSONObject(beanJson());
		assertThrows(UnmarshallException.class, () -> wrapper.fromJSON(json));
		assertFalse(NotAllowedBean.created);
	}

	@Test
	public void testAllowedByProperty() throws Exception
	{
		System.setProperty(JSONClassAllowList.ALLOWED_CLASSES_PROPERTY, "some.other.Thing, " + NotAllowedBean.class.getName());
		JSONSerializerWrapper wrapper = new JSONSerializerWrapper(false);
		Object result = wrapper.fromJSON(beanJson());
		assertTrue(result instanceof NotAllowedBean);
		assertEquals("x", ((NotAllowedBean)result).getName());
	}

	@Test
	public void testAllowedByPackagePrefix() throws Exception
	{
		System.setProperty(JSONClassAllowList.ALLOWED_CLASSES_PROPERTY, "com.servoy.j2db.util.serialize.*");
		assertTrue(JSONClassAllowList.isAllowed(NotAllowedBean.class.getName()));
		assertFalse(JSONClassAllowList.isAllowed("com.servoy.j2db.util.Other"));
		System.clearProperty(JSONClassAllowList.ALLOWED_CLASSES_PROPERTY);
		assertFalse(JSONClassAllowList.isAllowed(NotAllowedBean.class.getName()));
	}

	@Test
	public void testKnownTypesRoundTrip() throws Exception
	{
		JSONConverter converter = new JSONConverter();
		java.util.Date date = new java.util.Date(123456789L);
		assertEquals(date, converter.convertFromJSON(converter.convertToJSON(date)));

		java.util.List<Object> list = new java.util.ArrayList<>();
		list.add("a");
		list.add(date);
		assertNotNull(converter.convertFromJSON(converter.convertToJSON(list)));

		java.util.Map<String, Object> map = new java.util.HashMap<>();
		map.put("k", "v");
		assertNotNull(converter.convertFromJSON(converter.convertToJSON(map)));

		// the types that the serialize plugin and the headless client pass around
		com.servoy.j2db.util.UUID uuid = com.servoy.j2db.util.UUID.randomUUID();
		assertEquals(uuid, converter.convertFromJSON(converter.convertToJSON(uuid)));

		com.servoy.j2db.dataprocessing.BufferedDataSet bds = new com.servoy.j2db.dataprocessing.BufferedDataSet();
		bds.addRow(new Object[] { "a", Integer.valueOf(1), date });
		Object dsBack = converter.convertFromJSON(converter.convertToJSON(new com.servoy.j2db.dataprocessing.JSDataSet(bds)));
		assertNotNull(dsBack);
		assertNotNull(converter.convertFromJSON(converter.convertToJSON(bds)));

		Object[] array = new Object[] { "bytes", new byte[] { 1, 2, 3 }, date };
		Object[] arrayBack = (Object[])converter.convertFromJSON(converter.convertToJSON(array));
		assertEquals(3, arrayBack.length);
		assertTrue(arrayBack[1] instanceof byte[]);
		assertEquals(date, arrayBack[2]);
	}
}
