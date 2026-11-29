/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2015 Servoy BV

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

package com.servoy.j2db.util;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * @author emera
 */
public class TestServoyJSONObjectSerialization
{
	@Test
	public void testSerialization() throws Exception
	{
		ServoyJSONObject obj = new ServoyJSONObject();
		obj.put("key1", "value1");

		ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream("test_json"));
		out.writeObject(obj);
		out.close();

		ObjectInputStream in = new ObjectInputStream(new FileInputStream("test_json"));
		ServoyJSONObject obj2 = (ServoyJSONObject)in.readObject();
		in.close();

		assertTrue(obj2.has("key1"));
		assertEquals(obj2.getString("key1"), "value1");
	}

	@Test
	public void testNullSerialization() throws Exception
	{
		ServoyJSONObject obj = new ServoyJSONObject();
		obj.put("key1", JSONObject.NULL);

		ServoyJSONArray arr = new ServoyJSONArray();
		arr.put("first");
		arr.put(JSONObject.NULL);

		obj.put("array", arr);

		ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream("test_json"));
		out.writeObject(obj);
		out.close();

		ObjectInputStream in = new ObjectInputStream(new FileInputStream("test_json"));
		ServoyJSONObject obj2 = (ServoyJSONObject)in.readObject();
		in.close();

		assertTrue(obj2.has("key1"));
		assertTrue(obj2.isNull("key1"));

		JSONArray jsonArray = obj2.getJSONArray("array");

		assertFalse(jsonArray.isNull(0));
		assertTrue(jsonArray.isNull(1));

	}

	@Test
	public void testArraysSerialization() throws Exception
	{
		ServoyJSONArray arr = new ServoyJSONArray();
		arr.put("first");
		arr.put("second");
		ServoyJSONObject objInArray = new ServoyJSONObject();
		objInArray.put("mykey", "object in array");
		ServoyJSONArray a = new ServoyJSONArray();
		a.put(1);
		a.put(2);
		objInArray.put("array2", a);
		arr.put(objInArray);

		ServoyJSONObject obj = new ServoyJSONObject();
		obj.put("json", arr);

		ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream("test_json"));
		out.writeObject(obj);
		out.close();

		ObjectInputStream in = new ObjectInputStream(new FileInputStream("test_json"));
		ServoyJSONObject obj2 = (ServoyJSONObject)in.readObject();
		in.close();

		assertTrue(obj2.get("json") instanceof ServoyJSONArray);
		JSONArray arr2 = obj2.getJSONArray("json");
		assertEquals(arr2.getString(0), "first");

		JSONObject objInArray2 = arr2.getJSONObject(2);
		assertTrue(objInArray2 instanceof ServoyJSONObject);
		assertEquals(objInArray2.getString("mykey"), "object in array");

		JSONArray a2 = objInArray2.getJSONArray("array2");
		assertEquals(a2.length(), 2);
		assertEquals(a2.getInt(1), 2);
	}
}
