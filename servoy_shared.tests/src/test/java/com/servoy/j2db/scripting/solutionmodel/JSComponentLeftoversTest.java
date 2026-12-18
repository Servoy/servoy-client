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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.IFormManagerInternal;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.ScriptEngine;

/**
 * The leftovers of the solution model components ({@link JSGraphicalComponent},
 * {@link JSField}, {@link JSTabPanel}, {@link JSTab}, {@link JSPart},
 * {@link JSMedia}): the old setters that take a script function keep that
 * method or clear it, a field gets one title label, images and media are kept,
 * and the print properties of a part are kept.
 */
@SuppressWarnings("nls")
class JSComponentLeftoversTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private ScriptEngine engine;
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
		solution.createNewForm(DummyValidator.INSTANCE, null, "inner", null, false, new Dimension(200, 100))
				.createNewPart(Part.BODY, 100);
		engine = fixture.useRealScriptEngine();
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

	/**
	 * a global method made with the solution model, as the function of the globals
	 * scope
	 */
	private Function globalFunction(String name) {
		solutionModel.newGlobalMethod("globals", "function " + name + "(event) { return 1; }");
		Scriptable globals = engine.getScopesScope().getGlobalScope("globals");
		return (Function) globals.get(name, globals);
	}

	@Test
	void theOldFunctionSettersOfAButtonKeepTheMethodOrClearIt() {
		Function function = globalFunction("act");
		JSButton button = form.newButton("ok", 10, 10, 50, 20, (Object) null);
		button.js_setOnActionMethod(function);
		button.js_setOnDoubleClickMethod(function);
		button.js_setOnRightClickMethod(function);
		assertEquals("act", button.getOnAction().getName());
		assertEquals("act", button.getOnDoubleClick().getName());
		assertEquals("act", button.getOnRightClick().getName());
		button.setOnAction(null);
		assertNull(button.getOnAction());
	}

	@Test
	void theOldFunctionSettersOfAFieldAndATabPanelKeepTheMethod() {
		Function function = globalFunction("change");
		JSField field = form.newField("name", JSField.TEXT_FIELD, 10, 10, 100, 20);
		field.js_setOnActionMethod(function);
		field.js_setOnDataChangeMethod(function);
		field.js_setOnFocusGainedMethod(function);
		field.js_setOnFocusLostMethod(function);
		assertEquals("change", field.getOnAction().getName());
		assertEquals("change", field.getOnDataChange().getName());
		assertEquals("change", field.getOnFocusGained().getName());
		assertEquals("change", field.getOnFocusLost().getName());
		JSTabPanel tabs = form.newTabPanel("tabs", 10, 50, 200, 100);
		tabs.js_setOnTabChangeMethod(function);
		assertEquals("change", tabs.getOnChange().getName());
		tabs.setOnChange(null);
		assertNull(tabs.getOnChange());
	}

	@Test
	void aFieldGetsOneTitleLabel() {
		JSField field = form.newField("name", JSField.TEXT_FIELD, 10, 10, 100, 20);
		assertNull(field.getGroupID());
		JSTitle title = field.getTitle();
		String group = field.getGroupID();
		assertTrue(group != null && !group.isEmpty(), "the field is put in a group with its title");
		JSTitle again = field.getTitle();
		assertEquals(title.getBaseComponent(false).getUUID(), again.getBaseComponent(false).getUUID(),
				"the same title label");
		long titles = form.getLabels().length;
		assertEquals(1, titles);
		title.setText("Name");
		assertEquals("Name", field.getTitle().getText());
	}

	@Test
	void aLabelKeepsItsImagesAndAlignment() {
		JSMedia logo = solutionModel.newMedia("logo.png", new byte[] { (byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10 });
		JSLabel label = form.newLabel("hello", 10, 10, 50, 20);
		label.setImageMedia(logo);
		assertEquals("logo.png", label.getImageMedia().getName());
		label.setRolloverImageMedia(logo);
		assertEquals("logo.png", label.getRolloverImageMedia().getName());
		label.setImageMedia((JSMedia) null);
		assertNull(label.getImageMedia());
		label.setRolloverImageMedia(null);
		assertNull(label.getRolloverImageMedia());
		label.setHorizontalAlignment(4);
		assertEquals(4, label.getHorizontalAlignment());
		label.setMargin("1,2,3,4");
		assertEquals("1,2,3,4", label.getMargin());
		label.setToolTipText("tip");
		assertEquals("tip", label.getToolTipText());
		label.setText("changed");
		assertEquals("changed", label.getText());
	}

	@Test
	void aMediaKeepsItsBytesTextAndType() {
		JSMedia media = solutionModel.newMedia("notes.txt", "first");
		assertEquals("first", media.getAsString());
		media.setAsString("second");
		assertEquals("second", media.getAsString());
		assertArrayEquals("second".getBytes(StandardCharsets.UTF_8), media.getBytes());
		media.setBytes(new byte[] { (byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10 });
		assertEquals("image/png", media.getMimeType(), "the type is found from the bytes");
		media.setMimeType("application/x-test");
		assertEquals("application/x-test", media.getMimeType());
		media.setBytes(null);
		assertEquals("application/x-test", media.getMimeType(), "no bytes: the type stays");
		assertEquals(media, solutionModel.getMedia("notes.txt"));
		assertEquals(media.hashCode(), solutionModel.getMedia("notes.txt").hashCode());
		assertNotEquals(media, solutionModel.newMedia("other.txt", "x"));
		assertFalse(media.equals(null));
	}

	@Test
	void aTabKeepsItsLookAndForm() {
		JSTabPanel tabs = form.newTabPanel("tabs", 10, 50, 200, 100);
		JSTab tab = tabs.newTab("first", "First", solutionModel.getForm("inner"));
		assertEquals("inner", tab.getContainsForm().getName());
		tab.setName("renamed");
		assertEquals("renamed", tab.getName());
		tab.js_setBackground("#ff0000");
		assertEquals("#ff0000", tab.js_getBackground());
		tab.js_setWidth(30);
		tab.js_setHeight(20);
		assertEquals(30, tab.js_getWidth());
		assertEquals(20, tab.js_getHeight());
		JSMedia icon = solutionModel.newMedia("icon.png", new byte[] { (byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10 });
		tab.setImageMedia(icon);
		assertEquals("icon.png", tab.getImageMedia().getName());
		tab.setImageMedia(null);
		assertNull(tab.getImageMedia());
		tabs.js_setCloseOnTabs(true);
		assertTrue(tabs.js_getCloseOnTabs());
		tabs.js_setSelectedTabColor(java.awt.Color.GREEN);
		assertEquals(java.awt.Color.GREEN, tabs.js_getSelectedTabColor());
	}

	@Test
	void aPartKeepsItsPrintProperties() {
		JSPart body = form.getBodyPart();
		body.setAllowBreakAcrossPageBounds(true);
		body.setDiscardRemainderAfterBreak(true);
		body.setPageBreakBefore(true);
		body.setRestartPageNumber(true);
		body.setSinkWhenLast(true);
		body.setPageBreakAfterOccurrence(3);
		body.setGroupbyDataProviderIDs("a,b");
		body.setBackground("#123456");
		body.setStyleClass("main");
		assertTrue(body.getAllowBreakAcrossPageBounds());
		assertTrue(body.getDiscardRemainderAfterBreak());
		assertTrue(body.getPageBreakBefore());
		assertTrue(body.getRestartPageNumber());
		assertTrue(body.getSinkWhenLast());
		assertEquals(3, body.getPageBreakAfterOccurrence());
		assertEquals("a,b", body.getGroupbyDataProviderIDs());
		assertEquals("#123456", body.getBackground());
		assertEquals("main", body.getStyleClass());
		assertEquals(0, body.getPartYOffset(), "the first part starts at the top");
		JSPart footer = form.newFooterPart(350);
		assertEquals(300, footer.getPartYOffset(), "a part starts where the previous part ends");
		assertTrue(body.toString().contains("Body"), body.toString());
		assertEquals(Part.BODY, body.getPartType());
	}
}
