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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.Point;
import java.io.IOException;
import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;
import org.sablo.InMemPackageReader;

import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.TabPanel;
import com.servoy.j2db.scripting.FormScope;
import com.servoy.j2db.server.ngclient.IWebFormController;
import com.servoy.j2db.server.ngclient.WebFormComponent;
import com.servoy.j2db.server.ngclient.property.AbstractSolutionTest;
import com.servoy.j2db.ui.runtime.IRuntimeComponent;
import com.servoy.j2db.util.ServoyException;

/**
 * Tests {@link RuntimeWebGroup} through the elements scope of a shown form, the way scripting reaches it.
 * Tab panels are used as group members because their spec declares the legacy location and size properties
 * that the group bounds are computed from.
 */
@SuppressWarnings("nls")
class RuntimeWebGroupTest extends AbstractSolutionTest
{
	private static final String FORM_NAME = "groupForm";

	private IWebFormController controller;

	@Override
	protected InMemPackageReader getTestComponents() throws IOException
	{
		return null;
	}

	@Override
	protected void fillTestSolution() throws ServoyException
	{
		Form form = solution.createNewForm(validator, null, FORM_NAME, null, false, new Dimension(600, 400));
		form.setNavigatorID(Form.NAVIGATOR_NONE);
		form.createNewPart(Part.BODY, 400);

		TabPanel tp1 = form.createNewTabPanel("tp1");
		tp1.setLocation(new Point(10, 20));
		tp1.setSize(new Dimension(100, 30));
		tp1.setGroupID("grp");

		TabPanel tp2 = form.createNewTabPanel("tp2");
		tp2.setLocation(new Point(50, 60));
		tp2.setSize(new Dimension(150, 40));
		tp2.setGroupID("grp");
	}

	@Override
	protected void setupData() throws ServoyException
	{
	}

	private Object eval(String script)
	{
		if (controller == null) controller = (IWebFormController)client.getFormManager().showFormInCurrentContainer(FORM_NAME);
		FormScope formScope = controller.getFormScope();
		Context cx = Context.enter();
		try
		{
			return cx.evaluateString(formScope, script, "RuntimeWebGroupTest", 1, null);
		}
		finally
		{
			Context.exit();
		}
	}

	private int evalInt(String script)
	{
		return ((Number)eval(script)).intValue();
	}

	private RuntimeWebGroup group()
	{
		return (RuntimeWebGroup)eval("elements.grp");
	}

	private WebFormComponent component(String name)
	{
		return controller.getFormUI().getWebComponent(name);
	}

	@Test
	@DisplayName("the group holds both grouped components and reports the union of their bounds")
	void boundsAreTheUnionOfTheComponents()
	{
		RuntimeWebGroup group = group();
		assertAll(
			() -> assertEquals(2, group.getComponentCount()),
			() -> assertEquals("RuntimeGroup", group.getClassName()),
			() -> assertEquals(10, evalInt("elements.grp.locationx")),
			() -> assertEquals(20, evalInt("elements.grp.locationy")),
			() -> assertEquals(190, evalInt("elements.grp.width")),
			() -> assertEquals(80, evalInt("elements.grp.height")),
			() -> assertEquals(190, evalInt("elements.grp.getWidth()")),
			() -> assertEquals(80, evalInt("elements.grp.getHeight()")),
			() -> assertEquals(10, evalInt("elements.grp.getLocationX()")),
			() -> assertEquals(20, evalInt("elements.grp.getLocationY()")));
	}

	@Test
	@DisplayName("getAbsoluteFormLocationY is the smallest absolute y of the components")
	void absoluteFormLocationYIsTheMinimum()
	{
		assertEquals(20, evalInt("elements.grp.getAbsoluteFormLocationY()"));
	}

	@Test
	@DisplayName("name, element type and form name come from the group and its first component")
	void nameTypeAndFormName()
	{
		assertAll(
			() -> assertEquals("grp", eval("elements.grp.getName()")),
			() -> assertEquals(IRuntimeComponent.GROUP, eval("elements.grp.getElementType()")),
			() -> assertEquals(FORM_NAME, eval("elements.grp.getFormName()")));
	}

	@Test
	@DisplayName("setLocation moves every component by the same delta")
	void setLocationMovesAllComponents()
	{
		eval("elements.grp.setLocation(110, 120)");

		assertAll(
			() -> assertEquals(new Point(110, 120), component("tp1").getProperty("location")),
			() -> assertEquals(new Point(150, 160), component("tp2").getProperty("location")),
			() -> assertEquals(110, evalInt("elements.grp.locationx")),
			() -> assertEquals(120, evalInt("elements.grp.locationy")));
	}

	@Test
	@DisplayName("setSize scales the size and the relative location of every component")
	void setSizeScalesAllComponents()
	{
		// bounds are (10,20) 190x80; doubling them doubles the sizes and the offsets to the top-left corner
		eval("elements.grp.setSize(380, 160)");

		assertAll(
			() -> assertEquals(new Point(10, 20), component("tp1").getProperty("location")),
			() -> assertEquals(new Dimension(200, 60), component("tp1").getProperty("size")),
			() -> assertEquals(new Point(90, 100), component("tp2").getProperty("location")),
			() -> assertEquals(new Dimension(300, 80), component("tp2").getProperty("size")),
			() -> assertEquals(380, evalInt("elements.grp.width")),
			() -> assertEquals(160, evalInt("elements.grp.height")));
	}

	@Test
	@DisplayName("visible is true when any component is visible and is set on all components")
	void visibleIsAggregatedAndPropagated()
	{
		assertEquals(Boolean.TRUE, eval("elements.grp.visible"));

		eval("elements.grp.visible = false");

		assertAll(
			() -> assertEquals(Boolean.FALSE, eval("elements.grp.visible")),
			() -> assertEquals(Boolean.FALSE, eval("elements.tp1.visible")),
			() -> assertEquals(Boolean.FALSE, eval("elements.tp2.visible")));
	}

	@Test
	@DisplayName("enabled is set on all components")
	void enabledIsPropagated()
	{
		eval("elements.grp.enabled = false");

		assertAll(
			() -> assertEquals(Boolean.FALSE, eval("elements.grp.enabled")),
			() -> assertEquals(Boolean.FALSE, eval("elements.tp1.enabled")),
			() -> assertEquals(Boolean.FALSE, eval("elements.tp2.enabled")));
	}

	@Test
	@DisplayName("a color property is null when no component has one and is set on all components")
	void bgcolorIsPropagated()
	{
		assertNull(eval("elements.grp.bgcolor"));

		eval("elements.grp.bgcolor = '#00ff00'");

		assertAll(
			() -> assertEquals("#00ff00", eval("elements.grp.bgcolor")),
			() -> assertEquals("#00ff00", eval("elements.tp1.bgcolor")),
			() -> assertEquals("#00ff00", eval("elements.tp2.bgcolor")));
	}

	@Test
	@DisplayName("readOnly is true when no component reports itself as editable")
	void readOnlyWithoutReadonlyPropertyIsTrue()
	{
		// tab panels have no readOnly property, so no component makes the group editable
		assertEquals(Boolean.TRUE, eval("elements.grp.readOnly"));
	}

	@Test
	@DisplayName("putClientProperty is forwarded to every component and getClientProperty reads it back")
	void clientPropertyIsForwarded()
	{
		eval("elements.grp.putClientProperty('myKey', 'myValue')");

		assertAll(
			() -> assertEquals("myValue", eval("elements.grp.getClientProperty('myKey')")),
			() -> assertEquals("myValue", eval("elements.tp2.getClientProperty('myKey')")));
	}

	@Test
	@DisplayName("getDesignTimeProperty returns null when no component has the property")
	void designTimePropertyMissing()
	{
		assertNull(eval("elements.grp.getDesignTimeProperty('nothing')"));
	}

	@Test
	@DisplayName("unknown names are not found and the known names are listed as ids")
	void unknownNamesAndIds()
	{
		RuntimeWebGroup group = group();
		assertAll(
			() -> assertEquals(Scriptable.NOT_FOUND, group.get("unknownProperty", group)),
			() -> assertFalse(group.has("unknownProperty", group)),
			() -> assertTrue(group.has("bgcolor", group)),
			() -> assertTrue(group.has("setSize", group)),
			() -> assertTrue(Arrays.asList(group.getIds()).contains("getAbsoluteFormLocationY")),
			() -> assertNull(group.get(0, group)),
			() -> assertFalse(group.has(0, group)),
			() -> assertInstanceOf(Function.class, group.get("getWidth", group)));
	}

	@Test
	@DisplayName("put of an unknown property changes nothing")
	void putUnknownPropertyIsIgnored()
	{
		eval("elements.grp.unknownProperty = 'x'");
		assertEquals(Scriptable.NOT_FOUND, group().get("unknownProperty", group()));
	}

	@Test
	@DisplayName("removing a component shrinks the group and its bounds; an empty group has no bounds")
	void removeComponent()
	{
		RuntimeWebGroup group = group();
		WebFormComponent tp1 = component("tp1");
		WebFormComponent tp2 = component("tp2");

		group.remove(tp1);
		assertAll(
			() -> assertEquals(1, group.getComponentCount()),
			() -> assertEquals(50, ((Number)group.get("locationx", group)).intValue()),
			() -> assertEquals(150, ((Number)group.get("width", group)).intValue()));

		group.remove(tp2);
		assertAll(
			() -> assertEquals(0, group.getComponentCount()),
			() -> assertEquals(0, ((Number)group.get("width", group)).intValue()),
			() -> assertEquals(Boolean.FALSE, group.get("visible", group)),
			() -> assertNull(group.get("toolTipText", group)));
	}
}
