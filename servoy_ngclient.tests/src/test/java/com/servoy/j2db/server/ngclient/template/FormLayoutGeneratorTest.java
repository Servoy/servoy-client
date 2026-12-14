package com.servoy.j2db.server.ngclient.template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.base.persistence.constants.IFormConstants;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IValidateName;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.server.ngclient.FormElement;
import com.servoy.j2db.server.ngclient.property.TestRepository;
import com.servoy.j2db.util.UUID;

@SuppressWarnings("nls")
class FormLayoutGeneratorTest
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

	private static FormElement element(String name, String tag)
	{
		FormElement fe = mock(FormElement.class);
		when(fe.getName()).thenReturn(name);
		when(fe.getTagname()).thenReturn(tag);
		return fe;
	}

	@Test
	void startTagForRuntimeAbsoluteForm() throws Exception
	{
		Form form = newForm();
		form.setStyleClass("myclass");
		String html = render(w -> FormLayoutGenerator.generateFormStartTag(w, form, "my<Form", false, false, null));
		assertTrue(html.startsWith("<svy-formload formname=\"my&lt;Form\"><div ng-controller=\"my&lt;Form\" "), html);
		assertTrue(html.contains("svy-formstyle=\"formStyle\" "), html);
		assertTrue(html.contains("svy-layout-update svy-form-class-update svy-autosave "), html);
		assertTrue(html.contains(" svy-scrollbars='formProperties.scrollbars'"), html);
		assertTrue(html.contains(" class=\"svy-form myclass\">"), html);
	}

	@Test
	void startTagForResponsiveFormHasNoFormStyleAndRespClass() throws Exception
	{
		Form form = newForm();
		form.setResponsiveLayout(true);
		String html = render(w -> FormLayoutGenerator.generateFormStartTag(w, form, "myForm", false, false, null));
		assertFalse(html.contains("svy-formstyle"), html);
		assertTrue(html.contains("svy-form svy-respform"), html);
	}

	@Test
	void startTagInDesignModeHasDesignControllerAndNoFormLoad() throws Exception
	{
		Form form = newForm();
		String html = render(w -> FormLayoutGenerator.generateFormStartTag(w, form, "myForm", false, true, null));
		assertTrue(html.startsWith("<div ng-controller='DesignFormController' id='svyDesignForm' "), html);
		assertFalse(html.contains("svy-formload"), html);
	}

	@Test
	void startTagInDesignModeOfResponsiveFormGrowsWithContent() throws Exception
	{
		Form form = newForm();
		form.setResponsiveLayout(true);
		String html = render(w -> FormLayoutGenerator.generateFormStartTag(w, form, "myForm", false, true, null));
		assertTrue(html.contains(" style=\"min-height:100%\""), html);
	}

	@Test
	void tableViewFormHasNoScrollbarsAttributeAtRuntime() throws Exception
	{
		Form form = newForm();
		form.setView(IFormConstants.VIEW_TYPE_TABLE);
		String html = render(w -> FormLayoutGenerator.generateFormStartTag(w, form, "myForm", false, false, null));
		assertFalse(html.contains("svy-scrollbars"), html);
		String design = render(w -> FormLayoutGenerator.generateFormStartTag(w, form, "myForm", false, true, null));
		assertTrue(design.contains("svy-scrollbars"), design);
	}

	@Test
	void endTagClosesDivAndFormLoadOnlyAtRuntime()
	{
		assertEquals("</div></svy-formload>", render(w -> FormLayoutGenerator.generateFormEndTag(w, false)));
		assertEquals("</div>", render(w -> FormLayoutGenerator.generateFormEndTag(w, true)));
		assertEquals("</div>", render(FormLayoutGenerator::generateEndDiv));
	}

	@Test
	void runtimeFormElementUsesNameBasedBindings() throws Exception
	{
		Form form = newForm();
		FormElement fe = element("btn", "servoydefault-button");
		String html = render(w -> FormLayoutGenerator.generateFormElement(w, fe, form, null));
		assertEquals("<servoydefault-button name='btn' svy-model='model.btn' svy-api='api.btn' svy-handlers='handlers.btn' " +
			"svy-servoyApi='handlers.btn.svy_servoyApi'></servoydefault-button>", html);
	}

	@Test
	void runtimeWrapperUsesLayoutByName() throws Exception
	{
		Form form = newForm();
		FormElement fe = element("btn", "servoydefault-button");
		String html = render(w -> FormLayoutGenerator.generateFormElementWrapper(w, fe, form, false));
		assertEquals("<div ng-style=\"layout.btn\" class=\"svy-wrapper\" >", html);
	}
}
