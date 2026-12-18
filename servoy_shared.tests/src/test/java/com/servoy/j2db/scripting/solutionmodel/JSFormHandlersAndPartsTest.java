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

package com.servoy.j2db.scripting.solutionmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.IFormManagerInternal;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.PersistEncapsulation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.ScriptEngine;
import com.servoy.j2db.solutionmodel.ISMDefaults;

/**
 * The event handlers, parts and form properties of a form in the solution model
 * ({@link JSForm}): every handler keeps a form or a global method, a command
 * handler without a method gives the default command, a part that the super
 * form already has is refused, and the named foundset, the super form and the
 * other form properties are kept.
 */
@SuppressWarnings("nls")
class JSFormHandlersAndPartsTest {
	private record Handler(String name, boolean command, Function<JSForm, Object> getter,
			BiConsumer<JSForm, JSMethod> setter) {
	}

	private static Handler handler(String name, boolean command, Function<JSForm, Object> getter,
			BiConsumer<JSForm, JSMethod> setter) {
		return new Handler(name, command, getter, setter);
	}

	private static final List<Handler> HANDLERS = List.of(
			handler("OnDeleteAllRecordsCmd", true, f -> f.getOnDeleteAllRecordsCmd(),
					(f, m) -> f.setOnDeleteAllRecordsCmd(m)),
			handler("OnDeleteRecordCmd", true, f -> f.getOnDeleteRecordCmd(), (f, m) -> f.setOnDeleteRecordCmd(m)),
			handler("OnDrag", false, f -> f.getOnDrag(), (f, m) -> f.setOnDrag(m)),
			handler("OnDragEnd", false, f -> f.getOnDragEnd(), (f, m) -> f.setOnDragEnd(m)),
			handler("OnDragOver", false, f -> f.getOnDragOver(), (f, m) -> f.setOnDragOver(m)),
			handler("OnDrop", false, f -> f.getOnDrop(), (f, m) -> f.setOnDrop(m)),
			handler("OnElementFocusGained", false, f -> f.getOnElementFocusGained(),
					(f, m) -> f.setOnElementFocusGained(m)),
			handler("OnElementFocusLost", false, f -> f.getOnElementFocusLost(), (f, m) -> f.setOnElementFocusLost(m)),
			handler("OnDuplicateRecordCmd", true, f -> f.getOnDuplicateRecordCmd(),
					(f, m) -> f.setOnDuplicateRecordCmd(m)),
			handler("OnFindCmd", true, f -> f.getOnFindCmd(), (f, m) -> f.setOnFindCmd(m)),
			handler("OnHide", false, f -> f.getOnHide(), (f, m) -> f.setOnHide(m)),
			handler("OnBeforeHide", false, f -> f.getOnBeforeHide(), (f, m) -> f.setOnBeforeHide(m)),
			handler("OnInvertRecordsCmd", true, f -> f.getOnInvertRecordsCmd(), (f, m) -> f.setOnInvertRecordsCmd(m)),
			handler("OnLoad", false, f -> f.getOnLoad(), (f, m) -> f.setOnLoad(m)),
			handler("OnNewRecordCmd", true, f -> f.getOnNewRecordCmd(), (f, m) -> f.setOnNewRecordCmd(m)),
			handler("OnNextRecordCmd", true, f -> f.getOnNextRecordCmd(), (f, m) -> f.setOnNextRecordCmd(m)),
			handler("OnOmitRecordCmd", true, f -> f.getOnOmitRecordCmd(), (f, m) -> f.setOnOmitRecordCmd(m)),
			handler("OnPreviousRecordCmd", true, f -> f.getOnPreviousRecordCmd(),
					(f, m) -> f.setOnPreviousRecordCmd(m)),
			handler("OnPrintPreviewCmd", true, f -> f.getOnPrintPreviewCmd(), (f, m) -> f.setOnPrintPreviewCmd(m)),
			handler("OnRecordEditStart", false, f -> f.getOnRecordEditStart(), (f, m) -> f.setOnRecordEditStart(m)),
			handler("OnRecordEditStop", false, f -> f.getOnRecordEditStop(), (f, m) -> f.setOnRecordEditStop(m)),
			handler("OnRecordSelection", false, f -> f.getOnRecordSelection(), (f, m) -> f.setOnRecordSelection(m)),
			handler("OnSearchCmd", true, f -> f.getOnSearchCmd(), (f, m) -> f.setOnSearchCmd(m)),
			handler("OnShowAllRecordsCmd", true, f -> f.getOnShowAllRecordsCmd(),
					(f, m) -> f.setOnShowAllRecordsCmd(m)),
			handler("OnShow", false, f -> f.getOnShow(), (f, m) -> f.setOnShow(m)),
			handler("OnShowOmittedRecordsCmd", true, f -> f.getOnShowOmittedRecordsCmd(),
					(f, m) -> f.setOnShowOmittedRecordsCmd(m)),
			handler("OnSortCmd", true, f -> f.getOnSortCmd(), (f, m) -> f.setOnSortCmd(m)),
			handler("OnUnLoad", false, f -> f.getOnUnLoad(), (f, m) -> f.setOnUnLoad(m)),
			handler("OnResize", false, f -> f.getOnResize(), (f, m) -> f.setOnResize(m)),
			handler("OnRender", false, f -> f.getOnRender(), (f, m) -> f.setOnRender(m)), handler("OnElementDataChange",
					false, f -> f.getOnElementDataChange(), (f, m) -> f.setOnElementDataChange(m)));

	private Context cx;
	private InMemFoundSetFixture fixture;
	private JSSolutionModel solutionModel;
	private JSForm form;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		Form orders = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false,
				new Dimension(400, 300));
		orders.createNewPart(Part.BODY, 300);
		Form base = solution.createNewForm(DummyValidator.INSTANCE, null, "base", null, false, new Dimension(400, 300));
		base.createNewPart(Part.HEADER, 40);
		base.createNewPart(Part.BODY, 300);
		Form responsive = solution.createNewForm(DummyValidator.INSTANCE, null, "responsive", null, false,
				new Dimension(400, 300));
		responsive.setResponsiveLayout(true);
		ScriptEngine engine = fixture.useRealScriptEngine();
		IApplication application = (IApplication) fixture.getFoundSetManager().getApplication();
		IFormManagerInternal formManager = (IFormManagerInternal) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { IFormManagerInternal.class }, (proxy, method, args) -> {
					if (method.getReturnType() == List.class)
						return List.of();
					return method.getReturnType() == boolean.class ? Boolean.TRUE : null;
				});
		when(application.getFormManager()).thenReturn(formManager);
		when(application.getApplicationType()).thenReturn(Integer.valueOf(IApplication.HEADLESS_CLIENT));
		solutionModel = engine.getSolutionModifier();
		form = solutionModel.getForm("orders");
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private static String nameOf(Object method) {
		return method instanceof JSMethod ? ((JSMethod) method).getName() : String.valueOf(method);
	}

	@Test
	void everyHandlerKeepsAFormMethod() {
		JSMethod method = form.newMethod("function handle(event) {}");
		for (Handler h : HANDLERS) {
			h.setter().accept(form, method);
			assertEquals("handle", nameOf(h.getter().apply(form)), h.name());
		}
	}

	@Test
	void everyHandlerKeepsAGlobalMethod() {
		JSMethod global = solutionModel.newGlobalMethod("globals", "function onGlobal(event) {}");
		for (Handler h : HANDLERS) {
			h.setter().accept(form, global);
			JSMethod read = (JSMethod) h.getter().apply(form);
			assertEquals("onGlobal", read.getName(), h.name());
			assertEquals("globals", read.getScopeName(), h.name());
		}
	}

	@Test
	void aHandlerWithoutMethodIsEmptyOrTheDefaultCommand() {
		for (Handler h : HANDLERS) {
			Object value = h.getter().apply(form);
			if (h.command())
				assertSame(ISMDefaults.COMMAND_DEFAULT, value, h.name());
			else
				assertNull(value, h.name());
		}
		JSMethod method = form.newMethod("function handle(event) {}");
		form.setOnShow(method);
		form.setOnShow(null);
		assertNull(form.getOnShow(), "a reset handler is empty again");
	}

	@Test
	void aMethodOfAnotherFormIsRefused() {
		JSForm other = solutionModel.getForm("base");
		JSMethod foreign = other.newMethod("function foreign() {}");
		assertThrows(RuntimeException.class, () -> form.setOnShow(foreign));
	}

	@Test
	void partsAreCreatedChangedAndRemoved() {
		JSPart header = form.newHeaderPart(40);
		assertEquals(Part.HEADER, header.getPartType());
		assertSame(header.getPartType(), form.getHeaderPart().getPartType());
		assertEquals(60, form.newHeaderPart(60).getHeight(), "an existing part gets the new height");
		assertEquals(1, form.getParts().length - 1, "the body and one header");
		JSPart footer = form.newFooterPart(400);
		assertEquals(Part.FOOTER, footer.getPartType());
		form.newTitleHeaderPart(20);
		form.newTitleFooterPart(420);
		form.newLeadingGrandSummaryPart(100);
		form.newTrailingGrandSummaryPart(390);
		assertEquals(Part.TITLE_HEADER, form.getTitleHeaderPart().getPartType());
		assertEquals(Part.TITLE_FOOTER, form.getTitleFooterPart().getPartType());
		assertEquals(Part.LEADING_GRAND_SUMMARY, form.getLeadingGrandSummaryPart().getPartType());
		assertEquals(Part.TRAILING_GRAND_SUMMARY, form.getTrailingGrandSummaryPart().getPartType());
		assertEquals(Part.BODY, form.getBodyPart().getPartType());
		assertNull(form.getPart(Part.FOOTER, 1), "no footer with that height");
		assertTrue(form.removePart(Part.FOOTER, 400));
		assertFalse(form.removePart(Part.FOOTER, 400));
		assertTrue(form.removePart(Part.TITLE_HEADER));
		assertNull(form.getTitleHeaderPart());
	}

	@Test
	void aPartLowerThanThePreviousPartIsRefused() {
		RuntimeException e = assertThrows(RuntimeException.class, () -> form.newFooterPart(100));
		assertTrue(e.getMessage().contains("Illegal lowerbound"), e.getMessage());
	}

	@Test
	void aPartOfTheSuperFormIsInherited() {
		JSForm child = solutionModel.newForm("child", (String) null, null, false, 400, 300);
		child.setExtendsForm("base");
		assertEquals("base", child.getExtendsForm().getName());
		assertEquals(40, child.getHeaderPart().getHeight(), "the header of the super form");
		assertEquals(Part.HEADER, child.newHeaderPart(40).getPartType(), "the inherited header is given back");
		child.newFooterPart(500);
		assertEquals(Part.FOOTER, child.getFooterPart().getPartType());
		assertNull(solutionModel.getForm("base").getFooterPart(), "the super form gets no footer");
	}

	@Test
	void theSuperFormMustBeAFormOfTheSameLayout() {
		JSForm child = solutionModel.newForm("child", (String) null, null, false, 400, 300);
		child.setExtendsForm(solutionModel.getForm("base"));
		assertEquals("base", child.getExtendsForm().getName());
		child.setExtendsForm(null);
		assertNull(child.getExtendsForm());
		assertThrows(RuntimeException.class, () -> child.setExtendsForm("missing"));
		RuntimeException e = assertThrows(RuntimeException.class, () -> child.setExtendsForm("responsive"));
		assertTrue(e.getMessage().contains("absolute layout form"), e.getMessage());
		JSForm responsive = solutionModel.getForm("responsive");
		e = assertThrows(RuntimeException.class, () -> responsive.setExtendsForm("base"));
		assertTrue(e.getMessage().contains("responsive layout form"), e.getMessage());
	}

	@Test
	void theNamedFoundSetIsEmptySeparateOrNamed() {
		form.setNamedFoundSet(Form.NAMED_FOUNDSET_SEPARATE);
		assertEquals(Form.NAMED_FOUNDSET_SEPARATE, form.getNamedFoundSet());
		form.setNamedFoundSet(Form.NAMED_FOUNDSET_EMPTY);
		assertEquals(Form.NAMED_FOUNDSET_EMPTY, form.getNamedFoundSet());
		form.setNamedFoundSet("shared");
		assertEquals("shared", form.getNamedFoundSet(), "a separate foundset with a name");
		form.setNamedFoundSet(null);
		assertNull(form.getNamedFoundSet());
		assertThrows(RuntimeException.class, () -> form.setNamedFoundSet(Integer.valueOf(1)));
		form.js_setUseSeparateFoundSet(true);
		assertEquals(Form.NAMED_FOUNDSET_SEPARATE, form.getNamedFoundSet());
	}

	@Test
	void theFormPropertiesAreKept() {
		form.setBorderType("LineBorder,1,#000000");
		assertEquals("LineBorder,1,#000000", form.getBorderType());
		form.setServerName("crm");
		assertEquals("crm", form.getServerName());
		form.setTableName("orders");
		assertEquals("orders", form.getTableName());
		form.setEncapsulation(PersistEncapsulation.HIDE_DATAPROVIDERS);
		assertEquals(PersistEncapsulation.HIDE_DATAPROVIDERS, form.getEncapsulation());
		form.setNgReadOnlyMode(true);
		assertTrue(form.getNgReadOnlyMode());
		form.setUseCssPosition(true);
		assertTrue(form.getUseCssPosition());
		form.js_setRowBGColorCalculation("globals.rowColor");
		assertEquals("globals.rowColor", form.js_getRowBGColorCalculation());
	}

	@Test
	void beansAreNotMadeAndAnUnknownBeanIsNotFound() {
		assertNull(form.newBean("b", 10), "beans are only made in the mobile client");
		assertNull(form.getBean("b"));
		assertNull(form.getBean(null));
		assertFalse(form.removeBean("b"));
		assertFalse(form.removeBean(null));
	}

	@Test
	void twoObjectsOfTheSameFormAreEqual() {
		JSForm again = solutionModel.getForm("orders");
		assertEquals(form, again);
		assertEquals(form.hashCode(), again.hashCode());
		assertNotEquals(form, solutionModel.getForm("base"));
	}
}
