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

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.Point;
import java.io.IOException;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.sablo.InMemPackageReader;

import com.servoy.base.solutionmodel.IBaseSMPart;
import com.servoy.j2db.persistence.Field;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.GraphicalComponent;
import com.servoy.j2db.persistence.ISupportScrollbars;
import com.servoy.j2db.persistence.LayoutContainer;
import com.servoy.j2db.persistence.TabPanel;
import com.servoy.j2db.server.ngclient.property.AbstractSolutionTest;
import com.servoy.j2db.util.ServoyException;

/**
 * Behaviour tests of {@link AngularFormGenerator#generateJS()} (and through it {@link ChildrenJSONGenerator}) on a real
 * test solution with the servoydefault components: the json structure the angular client renders a form from.
 */
@SuppressWarnings("nls")
class AngularFormGeneratorGenerateJSTest extends AbstractSolutionTest
{
	@Override
	protected InMemPackageReader getTestComponents() throws IOException
	{
		return null;
	}

	@Override
	protected void fillTestSolution() throws ServoyException
	{
		Form absolute = solution.createNewForm(validator, null, "absoluteForm", null, false, new Dimension(640, 480));
		absolute.setNavigatorID(Form.NAVIGATOR_NONE);
		absolute.createNewPart(IBaseSMPart.HEADER, 40);
		absolute.createNewPart(IBaseSMPart.BODY, 440);
		absolute.createNewPart(IBaseSMPart.FOOTER, 480);
		absolute.setFormCss(".mylabel { color: red; }");
		Field field = absolute.createNewField(new Point(10, 60));
		field.setName("bodyField");
		field.setDisplayType(Field.TEXT_FIELD);
		field.setSize(new Dimension(120, 20));
		GraphicalComponent label = absolute.createNewGraphicalComponent(new Point(10, 5));
		label.setName("headerLabel");
		label.setText("Header");
		label.setSize(new Dimension(80, 20));
		TabPanel tabPanel = absolute.createNewTabPanel("tabs");
		tabPanel.setLocation(new Point(10, 100));
		tabPanel.setSize(new Dimension(200, 200));
		tabPanel.setTabOrientation(TabPanel.ACCORDION_PANEL);

		Form responsive = solution.createNewForm(validator, null, "responsiveForm", null, false, new Dimension(640, 480));
		responsive.setNavigatorID(Form.NAVIGATOR_NONE);
		responsive.setResponsiveLayout(true);
		responsive.setScrollbars(ISupportScrollbars.HORIZONTAL_SCROLLBAR_NEVER | ISupportScrollbars.VERTICAL_SCROLLBAR_ALWAYS);
		LayoutContainer container = responsive.createNewLayoutContainer();
		container.setName("row");
		container.setTagType("section");
		container.setCssClasses("row  my-row");
		container.setLocation(new Point(1, 1));
		Field responsiveField = container.createNewField(new Point(1, 1));
		responsiveField.setName("responsiveField");
		responsiveField.setDisplayType(Field.TEXT_FIELD);
	}

	@Override
	protected void setupData() throws ServoyException
	{
	}

	private JSONObject generate(String formName) throws IOException
	{
		Form form = client.getFlattenedSolution().getForm(formName);
		String js = new AngularFormGenerator(client, client.getFlattenedSolution().getFlattenedForm(form), formName, false).generateJS();
		return new JSONObject(js).getJSONObject(formName);
	}

	private static JSONObject findByName(JSONArray children, String name)
	{
		for (int i = 0; i < children.length(); i++)
		{
			JSONObject child = children.getJSONObject(i);
			if (name.equals(child.optString("name"))) return child;
		}
		return null;
	}

	@Test
	void absoluteFormWritesItsSizeCssAndOnePerPart() throws IOException
	{
		JSONObject json = generate("absoluteForm");

		JSONArray children = json.getJSONArray("children");
		JSONObject header = findByName(children, "header");
		JSONObject body = findByName(children, "body");
		JSONObject footer = findByName(children, "footer");
		assertAll(
			() -> assertFalse(json.getBoolean("responsive")),
			() -> assertEquals(640, json.getJSONObject("size").getInt("width")),
			() -> assertEquals(480, json.getJSONObject("size").getInt("height")),
			() -> assertTrue(json.getJSONObject("formCss").getString("absoluteForm").contains(".mylabel[svy-absoluteForm]"),
				json.getJSONObject("formCss").toString()),
			() -> assertEquals("", children.getJSONObject(0).getString("name"), "the first child is the form model"),
			() -> assertNotNull(header),
			() -> assertNotNull(body),
			() -> assertNotNull(footer));

		assertAll(
			() -> assertTrue(header.getBoolean("part")),
			() -> assertEquals("svy-header", header.getJSONArray("classes").getString(0)),
			() -> assertEquals("0px", header.getJSONObject("layout").getString("top")),
			() -> assertEquals("40px", header.getJSONObject("layout").getString("height")),
			() -> assertEquals("hidden", header.getJSONObject("layout").getString("overflow")),
			() -> assertEquals("40px", body.getJSONObject("layout").getString("top")),
			() -> assertTrue(body.getJSONObject("layout").has("overflow-x")),
			() -> assertFalse(body.getJSONObject("layout").has("height")),
			// a part below the body is anchored to the bottom of the form, with its own height (480 - 440)
			() -> assertEquals("0px", footer.getJSONObject("layout").getString("bottom")),
			() -> assertEquals("40px", footer.getJSONObject("layout").getString("height")),
			() -> assertFalse(footer.getJSONObject("layout").has("top")));
	}

	@Test
	void componentsAreWrittenInThePartTheyAreLocatedIn() throws IOException
	{
		JSONArray children = generate("absoluteForm").getJSONArray("children");

		JSONArray headerChildren = findByName(children, "header").getJSONArray("children");
		JSONArray bodyChildren = findByName(children, "body").getJSONArray("children");

		JSONObject label = findByName(headerChildren, "headerLabel");
		JSONObject field = findByName(bodyChildren, "bodyField");
		JSONObject tabs = findByName(bodyChildren, "tabs");
		assertAll(
			() -> assertNotNull(label, headerChildren.toString()),
			() -> assertNotNull(field, bodyChildren.toString()),
			() -> assertNotNull(tabs, bodyChildren.toString()),
			() -> assertFalse(findByName(bodyChildren, "headerLabel") != null, "a header element is not in the body"));

		assertAll(
			() -> assertEquals("servoydefault-textfield", field.getString("specName")),
			// position is relative to the form, the field has the default anchors (top/left)
			() -> assertEquals("60px", field.getJSONObject("position").getString("top")),
			() -> assertEquals("10px", field.getJSONObject("position").getString("left")),
			() -> assertEquals("120px", field.getJSONObject("position").getString("width")),
			() -> assertTrue(field.getJSONObject("model").has("servoyAttributes"), field.toString()),
			() -> assertTrue(field.getJSONObject("model").getJSONObject("servoyAttributes").has("svy-absoluteForm"),
				"a form with css marks its elements with the form name attribute"),
			() -> assertEquals("servoydefault-tabpanel", tabs.getString("specName")),
			() -> assertEquals("servoydefault-accordion", tabs.getString("elType")));
	}

	@Test
	void responsiveFormWritesLayoutContainersWithTheirChildren() throws IOException
	{
		JSONObject json = generate("responsiveForm");

		JSONArray children = json.getJSONArray("children");
		String styleclass = children.getJSONObject(0).getJSONObject("model").optString("styleClass");
		JSONObject row = null;
		for (int i = 0; i < children.length(); i++)
		{
			if (children.getJSONObject(i).optBoolean("layout")) row = children.getJSONObject(i);
		}
		JSONObject container = row;
		assertAll(
			() -> assertTrue(json.getBoolean("responsive")),
			() -> assertTrue(styleclass.contains("svy-overflowx-hidden"), styleclass),
			() -> assertTrue(styleclass.contains("svy-overflowy-scroll"), styleclass),
			() -> assertNotNull(container, children.toString()));

		JSONArray classes = container.getJSONArray("styleclass");
		assertAll(
			() -> assertFalse(container.getBoolean("cssPositionContainer")),
			() -> assertEquals("svyResponsivesection", container.getString("tagname")),
			() -> assertEquals(2, classes.length(), "empty class names are skipped: " + classes),
			() -> assertEquals("row", classes.getString(0)),
			() -> assertEquals("my-row", classes.getString(1)),
			() -> assertEquals("responsiveForm.row", container.getJSONObject("attributes").getString("name")),
			() -> assertNotNull(findByName(container.getJSONArray("children"), "responsiveField"), container.toString()));
	}

	@Test
	void designerGenerationMarksElementsAndContainersWithTheirDesignIds() throws IOException
	{
		Form form = client.getFlattenedSolution().getForm("responsiveForm");
		String js = new AngularFormGenerator(client.getFlattenedSolution(), client.getFlattenedSolution().getFlattenedForm(form), "responsiveForm", true, null)
			.generateJS();
		JSONArray children = new JSONObject(js).getJSONObject("responsiveForm").getJSONArray("children");

		JSONObject container = null;
		for (int i = 0; i < children.length(); i++)
		{
			if (children.getJSONObject(i).optBoolean("layout")) container = children.getJSONObject(i);
		}
		JSONObject attributes = container.getJSONObject("attributes");
		JSONObject field = container.getJSONArray("children").getJSONObject(0);
		JSONObject fieldAttributes = field.getJSONObject("model").getJSONObject("servoyAttributes");
		assertAll(
			() -> assertTrue(attributes.has("svy-id"), attributes.toString()),
			() -> assertEquals("row", attributes.getString("svy-name")),
			() -> assertTrue(attributes.has("svy-title"), attributes.toString()),
			() -> assertEquals("responsiveField", fieldAttributes.getString("svy-name")),
			() -> assertTrue(fieldAttributes.has("svy-id"), fieldAttributes.toString()),
			() -> assertTrue(field.getJSONObject("model").getBoolean("svyVisible")),
			// in the designer the element name is its design id, not the runtime name
			() -> assertEquals(fieldAttributes.getString("svy-id"), field.getString("name")));
	}

	@Test
	void sampleDataGenerationNeedsTheFormTemplateMode()
	{
		Form form = client.getFlattenedSolution().getForm("absoluteForm");
		JSONObject json = new JSONObject(
			assertDoesNotThrow(() -> new AngularFormGenerator(client.getFlattenedSolution(), form, "absoluteForm", false, true, true, null)
				.generateJS())).getJSONObject("absoluteForm");

		assertNotNull(findByName(findByName(json.getJSONArray("children"), "body").getJSONArray("children"), "bodyField"));
	}
}
