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

package com.servoy.j2db.server.ngclient.component;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.json.JSONException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.sablo.InMemPackageReader;

import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.server.ngclient.IWebFormController;
import com.servoy.j2db.server.ngclient.property.AbstractSolutionTest;
import com.servoy.j2db.util.ServoyException;

/**
 * Tests {@link RhinoMapOrArrayWrapper} through the custom object and array properties of a component, as scripting
 * reaches them. Uses the test component spec of the property package (RuntimeWebComponentTest-mycomponent.spec).
 */
@SuppressWarnings("nls")
class RhinoMapOrArrayWrapperTest extends AbstractSolutionTest
{
	private static final String RESOURCES = "/com/servoy/j2db/server/ngclient/property/";

	private IWebFormController controller;

	private static String read(String name) throws IOException
	{
		try (InputStream is = RhinoMapOrArrayWrapperTest.class.getResourceAsStream(RESOURCES + name))
		{
			return new String(is.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	@Override
	protected InMemPackageReader getTestComponents() throws IOException
	{
		Map<String, String> components = new HashMap<>();
		components.put("mycomponent.spec", read("RuntimeWebComponentTest-mycomponent.spec"));
		return new InMemPackageReader(read("RuntimeWebComponentTest.manifest"), components);
	}

	@Override
	protected void fillTestSolution() throws ServoyException
	{
		try
		{
			Form form = solution.createNewForm(validator, null, "wrapperForm", null, false, new Dimension(600, 400));
			form.createNewWebComponent("comp", "my-component");
			form.setNavigatorID(Form.NAVIGATOR_NONE);
		}
		catch (JSONException e)
		{
			throw new ServoyException();
		}
	}

	@Override
	protected void setupData() throws ServoyException
	{
	}

	private Object eval(String script)
	{
		if (controller == null) controller = (IWebFormController)client.getFormManager().showFormInCurrentContainer("wrapperForm");
		Context cx = Context.enter();
		try
		{
			return cx.evaluateString(controller.getFormScope(), script, "RhinoMapOrArrayWrapperTest", 1, null);
		}
		finally
		{
			Context.exit();
		}
	}

	@Test
	@DisplayName("a custom object exposes its spec keys and forwards other keys to its prototype")
	void customObject()
	{
		eval("elements.comp.atype = { name: 'n1', text: 't1' }");
		RhinoMapOrArrayWrapper wrapper = assertInstanceOf(RhinoMapOrArrayWrapper.class, eval("elements.comp.atype"));

		eval("elements.comp.atype.notInSpec = 'extra'");

		assertAll(
			() -> assertEquals("Object", wrapper.getClassName()),
			() -> assertEquals("n1", eval("elements.comp.atype.name")),
			() -> assertEquals("t1", eval("elements.comp.atype.text")),
			() -> assertEquals("extra", eval("elements.comp.atype.notInSpec")),
			() -> assertFalse(((Map< ? , ? >)wrapper.getWrappedValue()).containsKey("notInSpec"), "a non spec key must not go into the value"),
			() -> assertEquals(Boolean.TRUE, eval("'name' in elements.comp.atype")),
			() -> assertEquals(Boolean.FALSE, eval("'form' in elements.comp.atype")),
			() -> assertTrue(String.valueOf(eval("Object.keys(elements.comp.atype).join(',')")).contains("name")),
			() -> assertTrue(wrapper.toString().startsWith("RhinoMapOrArrayWrapper: ")));
	}

	@Test
	@DisplayName("a key of a custom object is changed and deleted")
	void customObjectChangeAndDelete()
	{
		eval("elements.comp.atype = { name: 'n1', text: 't1' }");

		eval("elements.comp.atype.name = 'n2'");
		Object changed = eval("elements.comp.atype.name");
		eval("delete elements.comp.atype.text");
		Map< ? , ? > afterDelete = (Map< ? , ? >)((RhinoMapOrArrayWrapper)eval("elements.comp.atype")).getWrappedValue();
		eval("elements.comp.atype.extra = 1; delete elements.comp.atype.extra");

		assertAll(
			() -> assertEquals("n2", changed),
			() -> assertFalse(afterDelete.containsKey("text"), "the deleted key must be removed from the value: " + afterDelete),
			() -> assertEquals(Boolean.TRUE, eval("elements.comp.atype.extra === undefined")));
	}

	@Test
	@DisplayName("an array of custom objects supports index access, length and JSON")
	void customArray()
	{
		eval("elements.comp.types = [ { name: 'a' }, { name: 'b' } ]");
		RhinoMapOrArrayWrapper wrapper = assertInstanceOf(RhinoMapOrArrayWrapper.class, eval("elements.comp.types"));

		assertAll(
			() -> assertEquals("Array", wrapper.getClassName()),
			() -> assertEquals(2, ((Number)eval("elements.comp.types.length")).intValue()),
			() -> assertEquals("b", eval("elements.comp.types[1].name")),
			() -> assertEquals(Boolean.TRUE, eval("elements.comp.types[5] === undefined")),
			() -> assertEquals("0,1", eval("Object.keys(elements.comp.types).join(',')")),
			() -> assertEquals("[{\"name\":\"a\"},{\"name\":\"b\"}]", eval("JSON.stringify(elements.comp.types)")));
	}

	@Test
	@DisplayName("an array grows on a put after its end, shrinks with length and deletes by setting null")
	void arrayPutLengthDelete()
	{
		eval("elements.comp.stringArray = ['x', 'y', 'z']");

		eval("elements.comp.stringArray[4] = 'last'");
		List< ? > grown = List.copyOf(((List< ? >)((RhinoMapOrArrayWrapper)eval("elements.comp.stringArray")).getWrappedValue()).stream()
			.map(String::valueOf).toList());
		eval("delete elements.comp.stringArray[0]");
		Object afterDelete = ((List< ? >)((RhinoMapOrArrayWrapper)eval("elements.comp.stringArray")).getWrappedValue()).get(0);
		eval("elements.comp.stringArray.length = 2");
		int shrunk = ((Number)eval("elements.comp.stringArray.length")).intValue();
		eval("elements.comp.stringArray.length = 0");

		assertAll(
			() -> assertEquals(List.of("x", "y", "z", "null", "last"), grown),
			() -> assertEquals(null, afterDelete),
			() -> assertEquals(2, shrunk),
			() -> assertEquals(0, ((Number)eval("elements.comp.stringArray.length")).intValue()));
	}

	@Test
	@DisplayName("the default value of a wrapper is the text of the wrapped value")
	void defaultValue()
	{
		RhinoMapOrArrayWrapper wrapper = (RhinoMapOrArrayWrapper)eval("elements.comp.stringArray");
		assertEquals(wrapper.getWrappedValue().toString(), wrapper.getDefaultValue(String.class));
	}
}
