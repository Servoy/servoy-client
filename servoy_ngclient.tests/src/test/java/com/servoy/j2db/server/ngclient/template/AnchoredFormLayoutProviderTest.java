package com.servoy.j2db.server.ngclient.template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.awt.Dimension;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.servoy.j2db.ISupportNavigator;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IValidateName;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.server.ngclient.property.TestRepository;
import com.servoy.j2db.util.UUID;

@SuppressWarnings("nls")
class AnchoredFormLayoutProviderTest
{
	private Solution solution;
	private final IValidateName validator = (name, skip, ctx, sqlRelated) -> {
	};

	@BeforeEach
	void createSolution() throws Exception
	{
		TestRepository tr = new TestRepository()
		{
		};
		solution = (Solution)tr.createRootObject(tr.createRootObjectMetaData(UUID.randomUUID(), "TestSolution", IRepository.SOLUTIONS, 1, 1));
		solution.setChangeHandler(new ChangeHandler(tr));
	}

	private Form newForm() throws Exception
	{
		return solution.createNewForm(validator, null, "myForm", "mem:myTable", false, new Dimension(600, 400));
	}

	@Test
	void formLayoutCoversWholeParentAndAddsNavigatorWidthToMinWidth() throws Exception
	{
		Form form = newForm();
		form.setNavigatorID(Form.NAVIGATOR_DEFAULT);
		AnchoredFormLayoutProvider provider = new AnchoredFormLayoutProvider(null, solution, form, "inst");
		TextualStyle style = new TextualStyle();
		provider.fillFormLayoutCSS(style);
		assertEquals((600 + ISupportNavigator.DEFAULT_NAVIGATOR_WIDTH) + "px", style.getProperty("min-width"));
		assertEquals("400px", style.getProperty("min-height"));
		assertEquals("absolute", style.getProperty("position"));
		assertEquals("0px", style.getProperty("top"));
		assertEquals("0px", style.getProperty("left"));
		assertEquals("0px", style.getProperty("right"));
		assertEquals("0px", style.getProperty("bottom"));
	}

	@Test
	void formLayoutWithoutDefaultNavigatorKeepsFormWidth() throws Exception
	{
		Form form = newForm();
		form.setNavigatorID(Form.NAVIGATOR_NONE);
		AnchoredFormLayoutProvider provider = new AnchoredFormLayoutProvider(null, solution, form, "inst");
		TextualStyle style = new TextualStyle();
		provider.fillFormLayoutCSS(style);
		assertEquals("600px", style.getProperty("min-width"));
	}

	@Test
	void headerPartIsPlacedAtTopWithHeightAndNavigatorOffset() throws Exception
	{
		Form form = newForm();
		form.setNavigatorID(Form.NAVIGATOR_DEFAULT);
		Part header = form.createNewPart(Part.HEADER, 50);
		form.createNewPart(Part.BODY, 400);
		AnchoredFormLayoutProvider provider = new AnchoredFormLayoutProvider(null, solution, form, "inst");
		TextualStyle style = new TextualStyle();
		provider.fillPartLayoutCSS(style, header, 0, 0);
		assertEquals(ISupportNavigator.DEFAULT_NAVIGATOR_WIDTH + "px", style.getProperty("left"));
		assertEquals("0px", style.getProperty("right"));
		assertEquals("0px", style.getProperty("top"));
		assertEquals("50px", style.getProperty("height"));
		assertNull(style.getProperty("bottom"));
	}

	@Test
	void bodyPartHasTopAndBottomAndNoHeight() throws Exception
	{
		Form form = newForm();
		form.setNavigatorID(Form.NAVIGATOR_NONE);
		form.createNewPart(Part.HEADER, 50);
		Part body = form.createNewPart(Part.BODY, 400);
		AnchoredFormLayoutProvider provider = new AnchoredFormLayoutProvider(null, solution, form, "inst");
		TextualStyle style = new TextualStyle();
		provider.fillPartLayoutCSS(style, body, 0, 0);
		assertEquals("50px", style.getProperty("top"));
		assertEquals("0px", style.getProperty("bottom"), "form height 400 - body end 400");
		assertEquals("0px", style.getProperty("left"));
		assertNull(style.getProperty("height"));
	}

	@Test
	void spaceUsedOnlyInPrintShiftsTopAndBottom() throws Exception
	{
		Form form = newForm();
		Part body = form.createNewPart(Part.BODY, 300);
		AnchoredFormLayoutProvider provider = new AnchoredFormLayoutProvider(null, solution, form, "inst");
		TextualStyle style = new TextualStyle();
		provider.fillPartLayoutCSS(style, body, 10, 20);
		assertEquals("-10px", style.getProperty("top"), "start 0 minus 10");
		assertEquals((form.getSize().height - body.getHeight() - 20) + "px", style.getProperty("bottom"));
	}

	@Test
	void navigatorIsPlacedLeftWithFixedWidth() throws Exception
	{
		AnchoredFormLayoutProvider provider = new AnchoredFormLayoutProvider(null, solution, newForm(), "inst");
		TextualStyle style = new TextualStyle();
		provider.fillNavigatorLayoutCSS(style);
		assertEquals("0px", style.getProperty("left"));
		assertNull(style.getProperty("right"));
		assertEquals(ISupportNavigator.DEFAULT_NAVIGATOR_WIDTH + "px", style.getProperty("width"));
		assertEquals("0px", style.getProperty("top"));
		assertEquals("0px", style.getProperty("bottom"));
	}

	@ParameterizedTest
	@CsvSource({ "0,false,false,0px,", "0,true,false,0px,", "150,false,false,150px,", "150,true,false,0px,150px" })
	void layoutForFormPositionsNextToCustomNavigator(int navWidth, boolean isNavigator, boolean inTabPanel, String left, String width) throws Exception
	{
		AnchoredFormLayoutProvider provider = new AnchoredFormLayoutProvider(null, solution, newForm(), "inst");
		TextualStyle style = provider.getLayoutForForm(navWidth, isNavigator, inTabPanel);
		assertEquals("absolute", style.getProperty("position"));
		assertEquals(left, style.getProperty("left"));
		assertEquals("0px", style.getProperty("top"));
		assertEquals("0px", style.getProperty("bottom"));
		if (width == null || width.isEmpty())
		{
			assertEquals("0px", style.getProperty("right"));
			assertNull(style.getProperty("width"));
		}
		else
		{
			assertEquals(width, style.getProperty("width"));
			assertNull(style.getProperty("right"));
		}
	}
}
