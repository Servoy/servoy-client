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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;

import com.servoy.base.query.IQueryConstants;
import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IFormManagerInternal;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Field;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.GraphicalComponent;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IScriptProvider;
import com.servoy.j2db.persistence.Media;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.ScriptVariable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.TabPanel;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.scripting.GlobalScope;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.ScopesScope;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * More of the solution model ({@link JSSolutionModel}): any object of the
 * solution found by its uuid as the solution model object of its kind, the
 * media by name, cloning and reverting a form, new global variables and methods
 * that also reach their scope, and the border strings of the old border types.
 */
@SuppressWarnings({ "nls", "deprecation" })
class JSSolutionModelLookupTest {
	private Context cx;
	private Solution solution;
	private FlattenedSolution flattened;
	private IApplication application;
	private IExecutingEnviroment engine;
	private JSSolutionModel solutionModel;
	private Form form;
	private final List<String> addedForms = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemRepository.newSolution("crm");
		flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(400, 300));
		// a proxy: Mockito cannot mock this interface, it extends JDK interfaces
		IFormManagerInternal formManager = (IFormManagerInternal) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { IFormManagerInternal.class }, (proxy, method, args) -> {
					if ("addForm".equals(method.getName()))
						addedForms.add(((Form) args[0]).getName());
					if (method.getReturnType() == List.class)
						return List.of();
					return method.getReturnType() == boolean.class ? Boolean.TRUE : null;
				});
		application = mock(IApplication.class);
		engine = mock(IExecutingEnviroment.class);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		when(application.getFormManager()).thenReturn(formManager);
		when(application.getScriptEngine()).thenReturn(engine);
		when(application.getSettings()).thenReturn(new java.util.Properties());
		solutionModel = new JSSolutionModel(application);
		when(engine.getSolutionModifier()).thenReturn(solutionModel);
	}

	@AfterEach
	void tearDown() {
		Context.exit();
	}

	@Test
	void solutionObjectsAreFoundByUuid() throws Exception {
		ValueList valueList = solution.createNewValueList(DummyValidator.INSTANCE, "colors");
		Media media = solution.createNewMedia(DummyValidator.INSTANCE, "logo.png");
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "db:/crm/orders",
				"db:/crm/lines", IQueryConstants.INNER_JOIN);
		ScriptVariable variable = solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "counter",
				IColumnTypes.INTEGER);
		ScriptMethod method = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", "doIt");

		assertEquals("colors",
				assertInstanceOf(JSValueList.class, solutionModel.getObjectByUUID(valueList.getUUID())).getName());
		assertEquals("orders",
				assertInstanceOf(JSForm.class, solutionModel.getObjectByUUID(form.getUUID().toString())).getName());
		assertEquals("logo.png",
				assertInstanceOf(JSMedia.class, solutionModel.getObjectByUUID(media.getUUID())).getName());
		assertEquals("orders_to_lines",
				assertInstanceOf(JSRelation.class, solutionModel.getObjectByUUID(relation.getUUID())).getName());
		assertEquals("counter",
				assertInstanceOf(JSVariable.class, solutionModel.getObjectByUUID(variable.getUUID())).getName());
		assertEquals("doIt",
				assertInstanceOf(JSMethod.class, solutionModel.getObjectByUUID(method.getUUID())).getName());
		assertNull(solutionModel.getObjectByUUID(com.servoy.j2db.util.UUID.randomUUID()));
		assertNull(solutionModel.getObjectByUUID(null));
	}

	@Test
	void formElementsAreFoundByUuidWithTheirForm() throws Exception {
		Part body = form.createNewPart(Part.BODY, 300);
		Field field = form.createNewField(new java.awt.Point(0, 0));
		field.setName("name");
		GraphicalComponent label = form.createNewGraphicalComponent(new java.awt.Point(0, 30));
		label.setName("title");
		GraphicalComponent button = form.createNewGraphicalComponent(new java.awt.Point(0, 60));
		button.setName("save");
		button.setOnActionMethodID(com.servoy.j2db.util.UUID.randomUUID().toString());
		button.setShowClick(true);
		TabPanel tabs = form.createNewTabPanel("tabs");

		JSPart part = assertInstanceOf(JSPart.class, solutionModel.getObjectByUUID(body.getUUID()));
		assertEquals(300, part.getHeight());
		assertEquals("name", assertInstanceOf(JSField.class, solutionModel.getObjectByUUID(field.getUUID())).getName());
		assertEquals("title",
				assertInstanceOf(JSLabel.class, solutionModel.getObjectByUUID(label.getUUID())).getName());
		assertEquals("save",
				assertInstanceOf(JSButton.class, solutionModel.getObjectByUUID(button.getUUID())).getName());
		assertEquals("tabs",
				assertInstanceOf(JSTabPanel.class, solutionModel.getObjectByUUID(tabs.getUUID())).getName());
	}

	@Test
	void mediaIsFoundByName() throws Exception {
		solution.createNewMedia(DummyValidator.INSTANCE, "logo.png");
		assertEquals("logo.png", solutionModel.getMedia("logo.png").getName());
		assertNull(solutionModel.getMedia("missing.png"));
	}

	@Test
	void aClonedFormIsANewFormInTheSolution() {
		JSForm clone = solutionModel.cloneForm("orders_copy", solutionModel.getForm("orders"));
		assertEquals("orders_copy", clone.getName());
		assertNotSame(form, clone.getSupportChild());
		assertEquals(List.of("orders_copy"), addedForms);
		assertSame(clone.getSupportChild(), flattened.getForm("orders_copy"));
	}

	@Test
	void aChangedFormIsRevertedToTheOriginal() {
		JSForm orders = solutionModel.getForm("orders");
		orders.setTitleText("changed");
		assertEquals("changed", flattened.getForm("orders").getTitleText());
		JSForm reverted = solutionModel.revertForm("orders");
		assertNull(reverted.getTitleText(), "the original form again");
		assertNull(flattened.getForm("orders").getTitleText());
		assertNull(solutionModel.revertForm("unchanged"), "no copy, nothing to revert");
	}

	@Test
	void newGlobalsAreAddedToTheirScope() throws Exception {
		when(engine.compileFunction(org.mockito.ArgumentMatchers.any(IScriptProvider.class),
				org.mockito.ArgumentMatchers.any(Scriptable.class))).thenReturn(mock(Function.class));
		ScopesScope scopes = new ScopesScope(cx.initStandardObjects(), engine, application);
		when(engine.getScopesScope()).thenReturn(scopes);

		JSVariable variable = solutionModel.newGlobalVariable("util", "counter", IColumnTypes.INTEGER);
		assertEquals("counter", variable.getName());
		assertEquals("counter", solutionModel.getGlobalVariable("util", "counter").getName());
		GlobalScope util = scopes.getGlobalScope("util");
		assertTrue(util.has("counter", util));

		JSMethod method = solutionModel.newGlobalMethod(null, "function hello() { return 1; }");
		assertEquals("hello", method.getName());
		assertEquals("hello", solutionModel.getGlobalMethod("globals", "hello").getName());
		assertTrue(scopes.getGlobalScope("globals").has("hello", scopes.getGlobalScope("globals")));
	}

	@Test
	void theOldBorderTypesGiveTheirBorderString() {
		assertEquals("EtchedBorder,1,#ff0000,#00ff00", solutionModel.createEtchedBorder(1, "#ff0000", "#00ff00"));
		assertTrue(solutionModel.createEtchedBorder(0, null, null).startsWith("EtchedBorder,0"),
				solutionModel.createEtchedBorder(0, null, null));
		assertEquals("BevelBorder,0,#111111,#222222,#333333,#444444",
				solutionModel.createBevelBorder(0, "#111111", "#222222", "#333333", "#444444"));
		assertTrue(solutionModel.createBevelBorder(1, null, null, null, null).startsWith("BevelBorder,1"));
		// the font is name,style,size[,family]: the name is the installed font's (ArialMT on macOS), the family
		// is only added when it differs from the name (Linux build machines have no Arial, the family is then Dialog)
		String titled = solutionModel.createTitledBorder("Title", "Arial,0,12", "#ff0000", 2, 3);
		assertTrue(titled.matches("TitledBorder,Title,2,3,Arial[A-Za-z]*,0,12(,[^,]+)?,#ff0000"), titled);
		assertTrue(
				solutionModel.createSpecialMatteBorder(1, 2, 3, 4, "#000000", "#111111", "#222222", "#333333", 5, null)
						.startsWith("SpecialMatteBorder,1.0,2.0,3.0,4.0,#000000,"),
				solutionModel.createSpecialMatteBorder(1, 2, 3, 4, "#000000", "#111111", "#222222", "#333333", 5,
						null));
		assertTrue(solutionModel
				.createRoundedBorder(1, 2, 3, 4, "#000000", "#111111", "#222222", "#333333",
						new float[] { 1, 2, 3, 4, 5, 6, 7, 8 }, new String[] { "solid", "dotted", "solid", "solid" })
				.startsWith("RoundedBorder,"));
	}
}
