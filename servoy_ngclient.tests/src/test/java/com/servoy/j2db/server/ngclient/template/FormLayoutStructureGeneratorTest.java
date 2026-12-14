package com.servoy.j2db.server.ngclient.template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sablo.specification.PropertyDescription;
import org.sablo.specification.WebLayoutSpecification;
import org.sablo.specification.property.types.StyleClassPropertyType;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.persistence.AbstractContainer;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IValidateName;
import com.servoy.j2db.persistence.LayoutContainer;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.server.ngclient.IFormElementCache;
import com.servoy.j2db.server.ngclient.property.TestRepository;
import com.servoy.j2db.util.UUID;

@SuppressWarnings("nls")
class FormLayoutStructureGeneratorTest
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

	private static String render(Consumer<PrintWriter> r)
	{
		StringWriter out = new StringWriter();
		PrintWriter w = new PrintWriter(out);
		r.accept(w);
		w.flush();
		return out.toString();
	}

	private LayoutContainer newContainer(AbstractContainer parent) throws Exception
	{
		return parent.createNewLayoutContainer();
	}

	private String renderContainer(LayoutContainer container, Form form, FormLayoutStructureGenerator.DesignProperties design)
	{
		return render(w -> FormLayoutStructureGenerator.generateLayoutContainer(container, form, mock(FlattenedSolution.class), w, design,
			mock(IFormElementCache.class), null));
	}

	@Test
	void containerWithoutSpecIsRenderedAsPlainTagWithDefaultClass() throws Exception
	{
		Form form = newForm();
		LayoutContainer container = newContainer(form);
		container.setTagType("section");
		String html = renderContainer(container, form, null);
		assertTrue(html.startsWith("<section"), html);
		assertTrue(html.contains(" svy-autosave "), html);
		assertTrue(html.contains("class=\"svy-layoutcontainer\""), html);
		assertTrue(html.endsWith("></section>"), html);
		assertFalse(html.contains("svy-id"), "no design attributes outside design mode: " + html);
	}

	@Test
	void containerNameIdAndAttributesAreWrittenEscaped() throws Exception
	{
		Form form = newForm();
		LayoutContainer container = newContainer(form);
		container.setTagType("div");
		container.setName("myName");
		container.setElementId("myId");
		container.putAttribute("class", "col-md-6");
		container.putAttribute("data-x", "a\"b");
		String html = renderContainer(container, form, null);
		assertTrue(html.contains(" svy-name='myName' "), html);
		assertTrue(html.contains(" id='myId' "), html);
		assertTrue(html.contains("class=\"col-md-6 svy-layoutcontainer\""), html);
		assertTrue(html.contains("data-x=\"a\\\"b\""), html);
	}

	@Test
	void designModeAddsDesignAttributesAndTitle() throws Exception
	{
		Form form = newForm();
		LayoutContainer container = newContainer(form);
		container.setTagType("div");
		container.setCssClasses("col-md-6");
		String html = renderContainer(container, form, new FormLayoutStructureGenerator.DesignProperties());
		assertTrue(html.contains(" svy-id='"), html);
		assertTrue(html.contains(" svy-location='"), html);
		assertTrue(html.contains("ng-class='{\"highlight_element\":design_highlight==\"highlight_element\"}'"), html);
		assertTrue(html.contains(" svy-title='md-6'"), html);
	}

	@Test
	void nestedContainersAreRenderedInsideParent() throws Exception
	{
		Form form = newForm();
		LayoutContainer outer = newContainer(form);
		outer.setTagType("div");
		LayoutContainer inner = newContainer(outer);
		inner.setTagType("span");
		String html = renderContainer(outer, form, null);
		int innerStart = html.indexOf("<span");
		assertTrue(innerStart > html.indexOf("<div"), html);
		assertTrue(html.endsWith("</span></div>"), html);
	}

	@Test
	void isEvenLayoutContainerAlternatesWithNestingDepth() throws Exception
	{
		Form form = newForm();
		LayoutContainer level0 = newContainer(form);
		LayoutContainer level1 = newContainer(level0);
		LayoutContainer level2 = newContainer(level1);
		assertTrue(FormLayoutStructureGenerator.isEvenLayoutContainer(level0));
		assertFalse(FormLayoutStructureGenerator.isEvenLayoutContainer(level1));
		assertTrue(FormLayoutStructureGenerator.isEvenLayoutContainer(level2));
	}

	@Test
	void titleDefaultsToTagTypeAndStripsColPrefix() throws Exception
	{
		LayoutContainer container = newContainer(newForm());
		container.setTagType("section");
		assertEquals("section", FormLayoutStructureGenerator.getLayouContainerTitle(container));
		container.setCssClasses("col-md-6");
		assertEquals("md-6", FormLayoutStructureGenerator.getLayouContainerTitle(container));
	}

	@Test
	void longTitleIsShortenedOnWordBoundaryOnceTwentyCharsReached() throws Exception
	{
		LayoutContainer container = newContainer(newForm());
		container.setCssClasses("alpha-long-class-name beta gamma");
		assertEquals("alpha-long-class-name beta", FormLayoutStructureGenerator.getLayouContainerTitle(container));
	}

	@Test
	void longTitleWithSingleWordIsKept() throws Exception
	{
		LayoutContainer container = newContainer(newForm());
		container.setCssClasses("averyveryveryverylongclassname");
		assertEquals("averyveryveryverylongclassname", FormLayoutStructureGenerator.getLayouContainerTitle(container));
	}

	@Test
	void styleClassValuesNullClassesGiveEmptyList()
	{
		assertTrue(FormLayoutStructureGenerator.getStyleClassValues(mock(WebLayoutSpecification.class), null).isEmpty());
	}

	@Test
	void styleClassValuesKeepOnlyClassesKnownBySpec()
	{
		WebLayoutSpecification spec = mock(WebLayoutSpecification.class);
		PropertyDescription pd = mock(PropertyDescription.class);
		when(pd.hasDefault()).thenReturn(true);
		when(pd.getDefaultValue()).thenReturn("def");
		when(pd.getValues()).thenReturn(List.<Object> of("known", "col-"));
		when(spec.getConfig()).thenReturn("{\"class\":\"cfg\"}");
		when(spec.getProperties(StyleClassPropertyType.INSTANCE)).thenReturn(List.of(pd));
		assertEquals(List.of("def", "known", "cfg", "col-6"), FormLayoutStructureGenerator.getStyleClassValues(spec, "def known cfg col-6 solution"));
	}

	@Test
	void solutionSpecificClassesAreTheOnesNotInSpec() throws Exception
	{
		WebLayoutSpecification spec = mock(WebLayoutSpecification.class);
		PropertyDescription pd = mock(PropertyDescription.class);
		when(pd.getValues()).thenReturn(List.<Object> of("known"));
		when(spec.getProperties(StyleClassPropertyType.INSTANCE)).thenReturn(List.of(pd));
		LayoutContainer container = newContainer(newForm());
		container.setCssClasses("known mine other");
		assertEquals("mine other", FormLayoutStructureGenerator.getSolutionSpecificClasses(spec, container));
		assertEquals("", FormLayoutStructureGenerator.getSolutionSpecificClasses(spec, newContainer(container)), "no css classes set");
	}

	@Test
	void generateLayoutWritesFormStartContainerAndEndTag() throws Exception
	{
		Form form = newForm();
		LayoutContainer container = newContainer(form);
		container.setTagType("section");
		String html = render(w -> FormLayoutStructureGenerator.generateLayout(form, "myForm", mock(FlattenedSolution.class), w, null, null));
		assertTrue(html.startsWith("<svy-formload formname=\"myForm\"><div ng-controller=\"myForm\" "), html);
		assertTrue(html.contains("<section"), html);
		assertTrue(html.endsWith("</section></div></svy-formload>"), html);
	}

	@Test
	void hasSameDesignClassAsParentIsFalseWithoutLayoutParent() throws Exception
	{
		LayoutContainer container = newContainer(newForm());
		assertFalse(FormLayoutStructureGenerator.hasSameDesignClassAsParent(container, mock(WebLayoutSpecification.class)));
	}
}
