package com.servoy.j2db.server.ngclient.template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.servoy.j2db.IForm;
import com.servoy.j2db.ISupportNavigator;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.ISupportScrollbars;
import com.servoy.j2db.persistence.IValidateName;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.server.ngclient.property.TestRepository;
import com.servoy.j2db.util.UUID;

@SuppressWarnings("nls")
class AbstractFormLayoutProviderTest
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

	@ParameterizedTest
	@CsvSource({ "0,auto", "" + ISupportScrollbars.HORIZONTAL_SCROLLBAR_NEVER + ",hidden", "" + ISupportScrollbars.HORIZONTAL_SCROLLBAR_ALWAYS + ",scroll" })
	void horizontalScrolling(int flags, String expected)
	{
		assertEquals(expected, AbstractFormLayoutProvider.getCSSScrolling(flags, true));
	}

	@ParameterizedTest
	@CsvSource({ "0,auto", "" + ISupportScrollbars.VERTICAL_SCROLLBAR_NEVER + ",hidden", "" + ISupportScrollbars.VERTICAL_SCROLLBAR_ALWAYS + ",scroll" })
	void verticalScrolling(int flags, String expected)
	{
		assertEquals(expected, AbstractFormLayoutProvider.getCSSScrolling(flags, false));
	}

	@Test
	void headersNeededByDefaultButNotWithHeaderPart() throws Exception
	{
		Form form = newForm();
		assertTrue(new AnchoredFormLayoutProvider(null, solution, form, "inst").needsHeaders());
		form.createNewPart(Part.HEADER, 50);
		assertFalse(new AnchoredFormLayoutProvider(null, solution, form, "inst").needsHeaders());
	}

	@Test
	void listViewNeedsNoHeadersAndKeepsViewType() throws Exception
	{
		Form form = newForm();
		form.setView(IForm.LIST_VIEW);
		AnchoredFormLayoutProvider provider = new AnchoredFormLayoutProvider(null, solution, form, "inst");
		assertFalse(provider.needsHeaders());
		assertEquals(IForm.LIST_VIEW, provider.getViewType());
		assertEquals("inst", provider.getFormInstanceName());
	}

	@Test
	void defaultNavigatorShiftOnlyInRecordViewWithDefaultNavigator() throws Exception
	{
		Form form = newForm();
		form.setView(IForm.RECORD_VIEW);
		form.setNavigatorID(Form.NAVIGATOR_DEFAULT);
		assertEquals(ISupportNavigator.DEFAULT_NAVIGATOR_WIDTH, new AnchoredFormLayoutProvider(null, solution, form, "inst").defaultNavigatorShift);
		form.setNavigatorID(Form.NAVIGATOR_NONE);
		assertEquals(0, new AnchoredFormLayoutProvider(null, solution, form, "inst").defaultNavigatorShift);
		form.setNavigatorID(Form.NAVIGATOR_DEFAULT);
		form.setView(IForm.LIST_VIEW);
		assertEquals(0, new AnchoredFormLayoutProvider(null, solution, form, "inst").defaultNavigatorShift);
	}

	@Test
	void renderCloseFormClosesAllOpenTags() throws Exception
	{
		StringBuffer html = new StringBuffer();
		new AnchoredFormLayoutProvider(null, solution, newForm(), "inst").renderCloseFormHTML(html);
		assertEquals("</div>\n</servoy:panel>\n</form>\n</body>\n</html>\n", html.toString());
	}

	@Test
	void renderCloseTableViewClosesDiv() throws Exception
	{
		StringBuffer html = new StringBuffer();
		new AnchoredFormLayoutProvider(null, solution, newForm(), "inst").renderCloseTableViewHTML(html);
		assertEquals("</div>\n", html.toString());
	}

	@Test
	void renderOpenAndCloseBodyPartWrapsViewAndAddsStyle() throws Exception
	{
		Form form = newForm();
		form.setNavigatorID(Form.NAVIGATOR_NONE);
		Part body = form.createNewPart(Part.BODY, 400);
		AnchoredFormLayoutProvider provider = new AnchoredFormLayoutProvider(null, solution, form, "inst");
		StringBuffer html = new StringBuffer();
		TextualCSS css = new TextualCSS();
		provider.renderOpenPartHTML(html, css, body);
		String open = html.toString();
		assertTrue(open.startsWith("<div servoy:id='View'>\n<div servoy:id='"), open);
		assertTrue(open.endsWith("' class='formpart '>\n"), open);
		assertFalse(open.contains("default_navigator"), open);
		assertEquals(1, css.size());
		TextualStyle partStyle = css.values().iterator().next();
		assertEquals("auto", partStyle.getProperty("overflow-x"));
		assertEquals("auto", partStyle.getProperty("overflow-y"));
		assertEquals("absolute", partStyle.getProperty("position"));

		StringBuffer close = new StringBuffer();
		provider.renderClosePartHTML(close, body);
		assertEquals("</div>\n</div>\n", close.toString());
	}

	@Test
	void renderOpenBodyPartWithDefaultNavigatorAddsNavigatorDiv() throws Exception
	{
		Form form = newForm();
		form.setNavigatorID(Form.NAVIGATOR_DEFAULT);
		Part body = form.createNewPart(Part.BODY, 400);
		AnchoredFormLayoutProvider provider = new AnchoredFormLayoutProvider(null, solution, form, "inst");
		StringBuffer html = new StringBuffer();
		provider.renderOpenPartHTML(html, new TextualCSS(), body);
		String open = html.toString();
		assertTrue(open.contains("<div servoy:id='default_navigator' style='"), open);
		assertTrue(open.contains("width: " + ISupportNavigator.DEFAULT_NAVIGATOR_WIDTH + "px;"), open);
	}

	@Test
	void headerPartGetsHiddenOverflowAndNoViewWrapper() throws Exception
	{
		Form form = newForm();
		Part header = form.createNewPart(Part.HEADER, 50);
		Part body = form.createNewPart(Part.BODY, 400);
		assertNotNull(body);
		AnchoredFormLayoutProvider provider = new AnchoredFormLayoutProvider(null, solution, form, "inst");
		StringBuffer html = new StringBuffer();
		TextualCSS css = new TextualCSS();
		provider.renderOpenPartHTML(html, css, header);
		assertFalse(html.toString().contains("servoy:id='View'"), html.toString());
		assertEquals("hidden", css.values().iterator().next().getProperty("overflow"));
		StringBuffer close = new StringBuffer();
		provider.renderClosePartHTML(close, header);
		assertEquals("</div>\n", close.toString());
	}

	@Test
	void setDefaultNavigatorShiftIsUsedForFormLayout() throws Exception
	{
		AnchoredFormLayoutProvider provider = new AnchoredFormLayoutProvider(null, solution, newForm(), "inst");
		provider.setDefaultNavigatorShift(25);
		TextualStyle style = new TextualStyle();
		provider.fillFormLayoutCSS(style);
		assertEquals("625px", style.getProperty("min-width"));
	}
}
