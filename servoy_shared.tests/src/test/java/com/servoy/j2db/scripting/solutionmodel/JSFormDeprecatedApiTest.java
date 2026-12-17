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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Function;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IFormManagerInternal;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * The deprecated parts of a solution model form ({@link JSForm}) that old
 * scripts still use: the event handlers set with a function, the height of the
 * body, the subsummary parts and removing a part by type and height, and also a
 * data source that is no uri, the named foundset of a relation object and the
 * equality of two forms.
 */
@SuppressWarnings({ "nls", "deprecation" })
class JSFormDeprecatedApiTest {
	private Solution solution;
	private FlattenedSolution flattened;
	private IApplication application;
	private JSForm jsForm;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		solution.createNewForm(DummyValidator.INSTANCE, null, "orders", "db:/crm/orders", false,
				new Dimension(400, 300));
		// a proxy: Mockito cannot mock this interface, it extends JDK interfaces
		IFormManagerInternal formManager = (IFormManagerInternal) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { IFormManagerInternal.class }, (proxy, method, args) -> {
					if (method.getReturnType() == List.class)
						return List.of();
					return method.getReturnType() == boolean.class ? Boolean.TRUE : null;
				});
		application = mock(IApplication.class);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		when(application.getFormManager()).thenReturn(formManager);
		jsForm = new JSForm(application, flattened.getForm("orders"), false);
	}

	private Form form() {
		return jsForm.getSupportChild();
	}

	private static Function function(String scope, String name) {
		Function function = mock(Function.class);
		when(function.get("_scopename_", function)).thenReturn(scope);
		when(function.get("_methodname_", function)).thenReturn(name);
		return function;
	}

	@Test
	void everyEventHandlerIsSetWithAFunction() throws Exception {
		ScriptMethod method = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", "handle");
		String id = method.getUUID().toString();
		Function function = function("globals", "handle");
		jsForm.js_setOnDeleteAllRecordsCmdMethod(function);
		assertEquals(id, form().getOnDeleteAllRecordsCmdMethodID(), "OnDeleteAllRecordsCmd");
		jsForm.js_setOnDeleteRecordCmdMethod(function);
		assertEquals(id, form().getOnDeleteRecordCmdMethodID(), "OnDeleteRecordCmd");
		jsForm.js_setOnDuplicateRecordCmdMethod(function);
		assertEquals(id, form().getOnDuplicateRecordCmdMethodID(), "OnDuplicateRecordCmd");
		jsForm.js_setOnFindCmdMethod(function);
		assertEquals(id, form().getOnFindCmdMethodID(), "OnFindCmd");
		jsForm.js_setOnHideMethod(function);
		assertEquals(id, form().getOnHideMethodID(), "OnHide");
		jsForm.js_setOnInvertRecordsCmdMethod(function);
		assertEquals(id, form().getOnInvertRecordsCmdMethodID(), "OnInvertRecordsCmd");
		jsForm.js_setOnLoadMethod(function);
		assertEquals(id, form().getOnLoadMethodID(), "OnLoad");
		jsForm.js_setOnNewRecordCmdMethod(function);
		assertEquals(id, form().getOnNewRecordCmdMethodID(), "OnNewRecordCmd");
		jsForm.js_setOnNextRecordCmdMethod(function);
		assertEquals(id, form().getOnNextRecordCmdMethodID(), "OnNextRecordCmd");
		jsForm.js_setOnOmitRecordCmdMethod(function);
		assertEquals(id, form().getOnOmitRecordCmdMethodID(), "OnOmitRecordCmd");
		jsForm.js_setOnPreviousRecordCmdMethod(function);
		assertEquals(id, form().getOnPreviousRecordCmdMethodID(), "OnPreviousRecordCmd");
		jsForm.js_setOnPrintPreviewCmdMethod(function);
		assertEquals(id, form().getOnPrintPreviewCmdMethodID(), "OnPrintPreviewCmd");
		jsForm.js_setOnRecordEditStartMethod(function);
		assertEquals(id, form().getOnRecordEditStartMethodID(), "OnRecordEditStart");
		jsForm.js_setOnRecordEditStopMethod(function);
		assertEquals(id, form().getOnRecordEditStopMethodID(), "OnRecordEditStop");
		jsForm.js_setOnRecordSelectionMethod(function);
		assertEquals(id, form().getOnRecordSelectionMethodID(), "OnRecordSelection");
		jsForm.js_setOnSearchCmdMethod(function);
		assertEquals(id, form().getOnSearchCmdMethodID(), "OnSearchCmd");
		jsForm.js_setOnShowAllRecordsCmdMethod(function);
		assertEquals(id, form().getOnShowAllRecordsCmdMethodID(), "OnShowAllRecordsCmd");
		jsForm.js_setOnShowMethod(function);
		assertEquals(id, form().getOnShowMethodID(), "OnShow");
		jsForm.js_setOnShowOmittedRecordsCmdMethod(function);
		assertEquals(id, form().getOnShowOmittedRecordsCmdMethodID(), "OnShowOmittedRecordsCmd");
		jsForm.js_setOnSortCmdMethod(function);
		assertEquals(id, form().getOnSortCmdMethodID(), "OnSortCmd");
		jsForm.js_setOnUnLoadMethod(function);
		assertEquals(id, form().getOnUnLoadMethodID(), "OnUnLoad");
	}

	@Test
	void anUnknownFunctionClearsTheHandlerAndOtherValuesAreIgnored() throws Exception {
		ScriptMethod method = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", "handle");
		jsForm.js_setOnShowMethod(function("globals", "handle"));
		assertEquals(method.getUUID().toString(), form().getOnShowMethodID());
		jsForm.js_setOnShowMethod(Integer.valueOf(3));
		assertEquals(method.getUUID().toString(), form().getOnShowMethodID(), "not a function: nothing changes");
		jsForm.js_setOnShowMethod(function("globals", "missing"));
		assertNull(form().getOnShowMethodID());
		jsForm.js_setOnLoadMethod(function("globals", "missing"));
		assertNull(form().getOnLoadMethodID());
	}

	@Test
	void theHeightIsTheOneOfTheBody() throws Exception {
		assertEquals(-1, jsForm.js_getHeight(), "no body yet");
		jsForm.js_setHeight(100);
		assertEquals(-1, jsForm.js_getHeight(), "without a body nothing is set");
		jsForm.newPart(Part.BODY, 250);
		assertEquals(250, jsForm.js_getHeight());
		jsForm.js_setHeight(300);
		assertEquals(300, jsForm.js_getHeight());
	}

	@Test
	void subsummaryPartsAreListedAndRemovedByHeight() throws Exception {
		jsForm.newLeadingSubSummaryPart(100);
		jsForm.newLeadingSubSummaryPart(160);
		jsForm.newTrailingSubSummaryPart(200);
		assertEquals(2, jsForm.getLeadingSubSummaryParts().length);
		assertEquals(1, jsForm.getTrailingSubSummaryParts().length);
		assertFalse(jsForm.removePart(Part.LEADING_SUBSUMMARY, 999));
		assertTrue(jsForm.removePart(Part.LEADING_SUBSUMMARY, 160));
		assertEquals(1, jsForm.getLeadingSubSummaryParts().length);
		assertEquals(100, jsForm.getLeadingSubSummaryParts()[0].getHeight());
		assertTrue(jsForm.removePart(Part.TRAILING_SUBSUMMARY));
		assertEquals(0, jsForm.getTrailingSubSummaryParts().length);
		assertFalse(jsForm.removePart(Part.FOOTER));
	}

	@Test
	void aDataSourceThatIsNoUriIsRefused() {
		RuntimeException e = assertThrows(RuntimeException.class, () -> jsForm.setDataSource("db:/crm/or ders"));
		assertTrue(e.getMessage().startsWith("Invalid dataSource URI: 'db:/crm/or ders'"), e.getMessage());
		assertEquals("db:/crm/orders", jsForm.getDataSource());
		jsForm.setDataSource("db:/crm/customers");
		assertEquals("db:/crm/customers", form().getDataSource());
		jsForm.setDataSource(null);
		assertNull(form().getDataSource());
	}

	@Test
	void noRelationObjectClearsTheNamedFoundSet() {
		jsForm.setNamedFoundSet(Form.NAMED_FOUNDSET_EMPTY);
		jsForm.setNamedFoundSet((Object) null);
		assertNull(form().getNamedFoundSet());
	}

	@Test
	void formsAreEqualByTheUuidOfTheirForm() throws Exception {
		JSForm same = new JSForm(application, flattened.getForm("orders"), false);
		assertEquals(jsForm, same);
		assertEquals(jsForm, jsForm);
		Form other = solution.createNewForm(DummyValidator.INSTANCE, null, "customers", null, false,
				new Dimension(10, 10));
		assertNotEquals(jsForm, new JSForm(application, other, false));
		assertNotEquals(jsForm, null);
		assertNotEquals(jsForm, "orders");
		assertTrue(jsForm.toString().startsWith("JSForm[name:orders"), jsForm.toString());
	}
}
