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

package com.servoy.j2db.scripting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.ContextFactory;
import org.mozilla.javascript.NativeJavaMethod;
import org.mozilla.javascript.ScriptableObject;

/**
 * How {@link InstanceJavaMembers} turns the methods of a java class into script members (getters and setters become
 * properties, the js_ prefix and the annotations decide what is a method, a field or hidden), checked on
 * {@link BeanTestObject}.
 * <p>
 * The method and field names are written as text on purpose: the naming rules (get/set/is, js_, jsFunction_) are the
 * behaviour under test, not a way to reach a member.
 * </p>
 *
 * @author jcomp
 */
public class ServoyJavaMembersTest
{
	private ScriptableObject scope;

	@BeforeEach
	protected void setUp() throws Exception
	{
		Context cx = ContextFactory.getGlobal().enterContext();
		scope = cx.initStandardObjects();
	}

	@AfterEach
	protected void tearDown()
	{
		// leave the context entered in setUp, so the next tests of this thread run without one
		Context.exit();
	}

	@Test
	public void testGetStringFunction()
	{
		InstanceJavaMembers members = new InstanceJavaMembers(scope, BeanTestObject.class);

		NativeJavaMethod method = members.getMethod("getString", false);

		assertNull(method);

		assertFalse(members.getGettersAndSettersToHide().contains("getString"));

		method = members.getMethod("js_getJSString", false);

		assertFalse(members.getGettersAndSettersToHide().contains("js_getJSString"));

		assertNull(method);

		method = members.getMethod("getJSString", false);

		assertFalse(members.getGettersAndSettersToHide().contains("getJSString"));

		assertNotNull(method);

		method = members.getMethod("getJSStringAnnotation", false);

		assertFalse(members.getGettersAndSettersToHide().contains("getJSStringAnnotation"));

		assertNotNull(method);


	}

	@Test
	public void testReadonlyProperty()
	{
		InstanceJavaMembers members = new InstanceJavaMembers(scope, BeanTestObject.class);

		NativeJavaMethod method = members.getMethod("getReadonlyProperty", false);

		// a readonly property is avaliable as a method, but also as a field, so that it can be used without brackets in the script
		assertNotNull(method);

		// but it should be hidden:
		assertTrue(members.getGettersAndSettersToHide().contains("getReadonlyProperty"));

		Object field = members.getField("readonlyProperty", false);

		assertNotNull(field);
	}

	@Test
	public void testPropertyAsFunction()
	{
		InstanceJavaMembers members = new InstanceJavaMembers(scope, BeanTestObject.class);

		NativeJavaMethod method = members.getMethod("getMyPropertyAsFunction", false);

		assertNotNull(method);

		method = members.getMethod("jsFunction_getMyPropertyAsFunction", false);

		assertNull(method);


		method = members.getMethod("setMyPropertyAsFunction", false);

		assertNotNull(method);

		method = members.getMethod("jsFunction_setMyPropertyAsFunction", false);

		assertNull(method);


		method = members.getMethod("getMyPropertyAsAnnotatedFunction", false);

		assertNotNull(method);

		method = members.getMethod("setMyPropertyAsAnnotatedFunction", false);

		assertNotNull(method);

		Object field = members.getField("myPropertyAsFunction", false);

		assertNull(field);

		field = members.getField("myPropertyAsAnnotatedFunction", false);

		assertNull(field);
	}

	@Test
	public void testPropertyAsField()
	{
		InstanceJavaMembers members = new InstanceJavaMembers(scope, BeanTestObject.class);

		NativeJavaMethod method = members.getMethod("getMyProperty", false);

		assertNotNull(method);

		assertTrue(members.getGettersAndSettersToHide().contains("getMyProperty"));

		method = members.getMethod("js_getMyProperty", false);

		assertNull(method);

		method = members.getMethod("setMyProperty", false);

		assertNotNull(method);

		assertTrue(members.getGettersAndSettersToHide().contains("setMyProperty"));

		method = members.getMethod("js_setMyProperty", false);

		assertNull(method);

		Object field = members.getField("myProperty", false);

		assertNotNull(field);

		method = members.getMethod("getMyPropertyAnnotated", false);

		assertNotNull(method);

		assertTrue(members.getGettersAndSettersToHide().contains("getMyPropertyAnnotated"));

		method = members.getMethod("setMyPropertyAnnotated", false);

		assertNotNull(method);

		assertTrue(members.getGettersAndSettersToHide().contains("setMyPropertyAnnotated"));

		field = members.getField("myPropertyAnnotated", false);

		assertNotNull(field);
	}

	@Test
	public void testJustGetter()
	{
		InstanceJavaMembers members = new InstanceJavaMembers(scope, BeanTestObject.class);

		NativeJavaMethod method = members.getMethod("getJustGetter", false);

		assertNotNull(method);

		method = members.getMethod("js_getJustGetter", false);

		assertNull(method);

		assertFalse(members.getGettersAndSettersToHide().contains("getJustGetter"));

		method = members.getMethod("setJustGetter", false);

		assertNull(method);

		method = members.getMethod("js_setJustGetter", false);

		assertNull(method);


		Object field = members.getField("justGetter", false);

		assertNull(field);

		method = members.getMethod("getJustGetterAnnotated", false);

		assertNotNull(method);

		assertFalse(members.getGettersAndSettersToHide().contains("getJustGetterAnnotated"));

		method = members.getMethod("setJustGetterAnnotated", false);

		assertNull(method);

		field = members.getField("justGetterAnnotated", false);

		assertNull(field);
	}

	@Test
	public void testJustSetter()
	{
		InstanceJavaMembers members = new InstanceJavaMembers(scope, BeanTestObject.class);

		NativeJavaMethod method = members.getMethod("setJustSetter", false);

		assertNotNull(method);

		assertFalse(members.getGettersAndSettersToHide().contains("setJustSetter"));

		method = members.getMethod("getJustSetter", false);

		assertNull(method);

		Object field = members.getField("justSetter", false);

		assertNull(field);

		method = members.getMethod("setJustSetterAnnotated", false);

		assertNotNull(method);

		assertFalse(members.getGettersAndSettersToHide().contains("setJustSetterAnnotated"));

		method = members.getMethod("getJustSetterAnnotated", false);

		assertNull(method);

		field = members.getField("justSetterAnnotated", false);

		assertNull(field);
	}

	@Test
	public void testBooleanProperties()
	{
		InstanceJavaMembers members = new InstanceJavaMembers(scope, BeanTestObject.class);

		NativeJavaMethod method = members.getMethod("isMyBooleanProperty", false);

		assertNotNull(method);

		assertTrue(members.getGettersAndSettersToHide().contains("isMyBooleanProperty"));

		Object field = members.getField("myBooleanProperty", false);

		assertNotNull(field);

		method = members.getMethod("js_isMyBooleanProperty2", false);

		assertNull(method);

		assertFalse(members.getGettersAndSettersToHide().contains("js_isMyBooleanProperty2"));

		method = members.getMethod("isMyBooleanProperty2", false);

		assertNotNull(method);

		assertTrue(members.getGettersAndSettersToHide().contains("isMyBooleanProperty2"));

		field = members.getField("myBooleanProperty2", false);

		assertNotNull(field);

	}

	@Test
	public void testOverloadedMethods()
	{
		InstanceJavaMembers members = new InstanceJavaMembers(scope, BeanTestObject.class);

		NativeJavaMethod method = members.getMethod("overloadedMethod", false);

		assertNotNull(method);

		assertEquals(2, method.getMethods().length);

		method = members.getMethod("js_overloadedMethod", false);

		assertNull(method);

	}

	@Test
	public void testJsPrefixWithReadonlyPropertyAnnotation()
	{
		InstanceJavaMembers members = new InstanceJavaMembers(scope, BeanTestObject.class);

		Object field = members.getField("case", false);
		assertNotNull(field, "query.case should be visible as a read-only property");

		NativeJavaMethod method = members.getMethod("js_case", false);
		assertNotNull(method, "js_case should still be callable as a method");

		assertTrue(members.getGettersAndSettersToHide().contains("js_case"),
			"js_case should be in the hide list");

		assertFalse(members.getGettersAndSettersToHide().contains("case"),
			"'case' property itself should NOT be in the hide list");
	}

}
