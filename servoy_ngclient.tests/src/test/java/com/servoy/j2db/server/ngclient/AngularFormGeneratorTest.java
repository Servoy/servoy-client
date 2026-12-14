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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.awt.Point;
import java.io.StringWriter;

import org.json.JSONObject;
import org.json.JSONWriter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.servoy.base.persistence.constants.IContentSpecConstantsBase;
import com.servoy.j2db.persistence.CSSPosition;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.Field;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IAnchorConstants;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IValidateName;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.server.ngclient.property.TestRepository;
import com.servoy.j2db.util.UUID;

/**
 * Behaviour tests for the position writers and the constructor guard of {@link AngularFormGenerator}; the full form
 * generation is tested in {@link AngularFormGeneratorGenerateJSTest}.
 */
@SuppressWarnings("nls")
class AngularFormGeneratorTest
{
	private Form form;

	@BeforeEach
	void setUp() throws Exception
	{
		TestRepository tr = new TestRepository()
		{
		};
		Solution solution = (Solution)tr.createRootObject(tr.createRootObjectMetaData(UUID.randomUUID(), "TestSolution", IRepository.SOLUTIONS, 1, 1));
		solution.setChangeHandler(new ChangeHandler(tr));
		IValidateName validator = (name, skip, ctx, sqlRelated) -> {
		};
		form = solution.createNewForm(validator, null, "myForm", "mem:myTable", false, new Dimension(600, 400));
	}

	private static JSONObject write(java.util.function.Consumer<JSONWriter> body)
	{
		StringWriter sw = new StringWriter();
		JSONWriter writer = new JSONWriter(sw);
		writer.object();
		body.accept(writer);
		writer.endObject();
		return new JSONObject(sw.toString());
	}

	private Field newField(int x, int y, int width, int height) throws Exception
	{
		Field field = form.createNewField(new Point(x, y));
		field.setSize(new Dimension(width, height));
		return field;
	}

	@Test
	void sampleDataWithoutFormTemplateIsRejected()
	{
		assertThrows(IllegalArgumentException.class, () -> new AngularFormGenerator(null, form, "myForm", false, false, true, null));
	}

	@Nested
	class WritePosition
	{
		@Test
		void defaultAnchorsWriteTopLeftAndFixedSize() throws Exception
		{
			form.createNewPart(Part.BODY, 400);
			Field field = newField(10, 100, 100, 20);

			JSONObject position = write(w -> AngularFormGenerator.writePosition(w, field, form, null, false)).getJSONObject("position");

			assertAll(
				() -> assertEquals("100px", position.getString("top")),
				() -> assertEquals("10px", position.getString("left")),
				() -> assertEquals("20px", position.getString("height")),
				() -> assertEquals("100px", position.getString("width")),
				() -> assertEquals(4, position.length(), position.toString()));
		}

		@Test
		void allAnchorsStretchWithinThePartAtRuntime() throws Exception
		{
			form.createNewPart(Part.HEADER, 50);
			form.createNewPart(Part.BODY, 400);
			Field field = newField(10, 100, 100, 20);
			field.setAnchors(IAnchorConstants.NORTH | IAnchorConstants.SOUTH | IAnchorConstants.EAST | IAnchorConstants.WEST);

			JSONObject position = write(w -> AngularFormGenerator.writePosition(w, field, form, null, false)).getJSONObject("position");

			assertAll(
				() -> assertEquals("100px", position.getString("top")),
				// body part is 350 high (50..400): 350 - 100 - 20
				() -> assertEquals("230px", position.getString("bottom")),
				() -> assertEquals("10px", position.getString("left")),
				() -> assertEquals("490px", position.getString("right")),
				() -> assertEquals("20px", position.getString("min-height")),
				() -> assertEquals("100px", position.getString("min-width")),
				() -> assertFalse(position.has("height")),
				() -> assertFalse(position.has("width")));
		}

		@Test
		void designerUsesTheFormHeightForTheBottom() throws Exception
		{
			form.createNewPart(Part.HEADER, 50);
			form.createNewPart(Part.BODY, 400);
			Field field = newField(10, 100, 100, 20);
			field.setAnchors(IAnchorConstants.SOUTH | IAnchorConstants.EAST);

			JSONObject position = write(w -> AngularFormGenerator.writePosition(w, field, form, null, true)).getJSONObject("position");

			assertAll(
				() -> assertEquals("280px", position.getString("bottom")),
				() -> assertEquals("490px", position.getString("right")),
				() -> assertEquals("20px", position.getString("height")),
				() -> assertEquals("100px", position.getString("width")),
				() -> assertFalse(position.has("top")),
				() -> assertFalse(position.has("left")));
		}

		@Test
		void runtimeLocationAndSizeOfTheComponentWin() throws Exception
		{
			form.createNewPart(Part.BODY, 400);
			Field field = newField(10, 100, 100, 20);
			WebFormComponent webComponent = mock(WebFormComponent.class);
			when(webComponent.getProperty(IContentSpecConstantsBase.PROPERTY_LOCATION)).thenReturn(new Point(1, 2));
			when(webComponent.getProperty(IContentSpecConstantsBase.PROPERTY_SIZE)).thenReturn(new Dimension(3, 4));

			JSONObject position = write(w -> AngularFormGenerator.writePosition(w, field, form, webComponent, false)).getJSONObject("position");

			assertAll(
				() -> assertEquals("2px", position.getString("top")),
				() -> assertEquals("1px", position.getString("left")),
				() -> assertEquals("4px", position.getString("height")),
				() -> assertEquals("3px", position.getString("width")));
		}

		@Test
		void nothingIsWrittenForCssPositionedComponents() throws Exception
		{
			form.createNewPart(Part.BODY, 400);
			Field field = newField(10, 100, 100, 20);
			field.setCssPosition(new CSSPosition("1", "-1", "-1", "1", "10", "10"));

			assertEquals(0, write(w -> AngularFormGenerator.writePosition(w, field, form, null, false)).length());
		}

		@Test
		void nothingIsWrittenInResponsiveForms() throws Exception
		{
			Field field = newField(10, 100, 100, 20);
			form.setResponsiveLayout(true);

			assertEquals(0, write(w -> AngularFormGenerator.writePosition(w, field, form, null, false)).length());
		}
	}

	@Nested
	class WriteCSSPosition
	{
		@Test
		void designerWritesTheValuesAsCss() throws Exception
		{
			Field field = newField(0, 0, 10, 10);
			CSSPosition position = new CSSPosition("10", "20", "-1", "30", "100", "50");

			JSONObject json = write(w -> AngularFormGenerator.writeCSSPosition(w, field, form, true, position)).getJSONObject("position");

			assertAll(
				() -> assertEquals("10px", json.getString("top")),
				() -> assertEquals("20px", json.getString("right")),
				() -> assertEquals("30px", json.getString("left")),
				// left and right are both set, so the width is only a minimum
				() -> assertEquals("100px", json.getString("min-width")),
				() -> assertEquals("50px", json.getString("height")),
				() -> assertFalse(json.has("bottom")),
				() -> assertFalse(json.has("width")));
		}

		@Test
		void topAndBottomAreMadeRelativeToTheirPartAtRuntime() throws Exception
		{
			form.setUseCssPosition(Boolean.TRUE);
			form.createNewPart(Part.HEADER, 50);
			form.createNewPart(Part.BODY, 300);
			form.createNewPart(Part.FOOTER, 400);
			Field field = newField(0, 0, 10, 10);
			CSSPosition position = new CSSPosition("100", "-1", "30", "0", "10", "20");
			// the part is looked up with the location the component has by its own css position
			field.setCssPosition(position);

			JSONObject json = write(w -> AngularFormGenerator.writeCSSPosition(w, field, form, false, position)).getJSONObject("position");

			assertAll(
				// body starts at 50
				() -> assertEquals("50px", json.getString("top")),
				// the footer takes 100 of the form height below the body
				() -> assertEquals("-70px", json.getString("bottom")),
				() -> assertEquals("20px", json.getString("min-height")),
				() -> assertEquals("10px", json.getString("width")));
		}

		@Test
		void nonPixelTopBecomesACalcExpression() throws Exception
		{
			form.setUseCssPosition(Boolean.TRUE);
			form.createNewPart(Part.HEADER, 50);
			form.createNewPart(Part.BODY, 400);
			Field field = newField(0, 0, 10, 10);
			CSSPosition position = new CSSPosition("20%", "-1", "-1", "0", "10", "20");
			field.setCssPosition(position);

			JSONObject json = write(w -> AngularFormGenerator.writeCSSPosition(w, field, form, false, position)).getJSONObject("position");

			assertEquals("calc(20% - 50px)", json.getString("top"));
		}
	}
}
