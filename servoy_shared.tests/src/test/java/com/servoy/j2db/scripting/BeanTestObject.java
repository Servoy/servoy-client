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

import org.mozilla.javascript.annotations.JSFunction;
import org.mozilla.javascript.annotations.JSGetter;
import org.mozilla.javascript.annotations.JSSetter;

import com.servoy.j2db.scripting.annotations.JSReadonlyProperty;

/**
 * @author jcompagner
 *
 */
public class BeanTestObject
{
	// should not be seen.
	public String getString()
	{
		return "test";
	}

	// should be seen as getJSString function
	public String js_getJSString()
	{
		return "test";
	}

	// should be seen as getJSStringAnnotation function
	@JSFunction
	public String getJSStringAnnotation()
	{
		return "test";
	}


	@JSReadonlyProperty
	public String getReadonlyProperty()
	{
		return "test";
	}

	public String jsFunction_getMyPropertyAsFunction()
	{
		return "test";
	}

	public void jsFunction_setMyPropertyAsFunction(String value)
	{
	}

	@JSFunction
	public String getMyPropertyAsAnnotatedFunction()
	{
		return "test";
	}

	@JSFunction
	public void setMyPropertyAsAnnotatedFunction(String value)
	{
	}


	public String js_getMyProperty()
	{
		return "test";
	}

	public void js_setMyProperty(String value)
	{
	}

	@JSGetter
	public String getMyPropertyAnnotated()
	{
		return "test";
	}

	@JSSetter
	public void setMyPropertyAnnotated(String value)
	{
	}

	public String js_getJustGetter()
	{
		return "test";
	}

	@JSGetter
	public String getJustGetterAnnotated()
	{
		return "test";
	}


	public void js_setJustSetter(String value)
	{
	}

	@JSSetter
	public void setJustSetterAnnotated(String value)
	{
	}

	@JSGetter
	public boolean isMyBooleanProperty()
	{
		return true;
	}

	@JSSetter
	public void js_setMyBooleanProperty(boolean value)
	{
	}

	public boolean js_isMyBooleanProperty2()
	{
		return true;
	}

	public void js_setMyBooleanProperty2(boolean value)
	{
	}


	public String js_overloadedMethod(String str)
	{
		return str;
	}

	public Number js_overloadedMethod(Number number)
	{
		return number;
	}

	@JSReadonlyProperty(property = "case")
	public String js_case()
	{
		return "caseValue";
	}

}
