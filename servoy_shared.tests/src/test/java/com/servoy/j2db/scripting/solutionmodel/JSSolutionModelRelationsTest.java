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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.base.query.IQueryConstants;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IFormManagerInternal;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.scripting.ScriptEngine;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * Relations, forms and objects made with the solution model
 * ({@link JSSolutionModel}) on in-memory tables: a relation needs existing data
 * sources and a known join type, relations are listed per data source or all, a
 * form is made from a super form, a component is cloned and an object is found
 * back by its uuid.
 */
@SuppressWarnings("nls")
class JSSolutionModelRelationsTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private JSSolutionModel solutionModel;
	private final List<String> addedForms = new java.util.ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		FoundSetManager fsm = fixture.getFoundSetManager();
		BufferedDataSet orders = new BufferedDataSet(new String[] { "pk", "name" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		fsm.insertToDataSource("orders", orders, null, new WrappedObjectReference<String[]>(new String[] { "pk" }),
				true, false);
		BufferedDataSet lines = new BufferedDataSet(new String[] { "linepk", "orderpk" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER });
		fsm.insertToDataSource("lines", lines, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }),
				true, false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "mem:orders",
				"mem:lines", IQueryConstants.INNER_JOIN);
		relation.createNewRelationItem(fsm, ((Table) fsm.getTable("mem:orders")).getColumn("pk"),
				IBaseSQLCondition.EQUALS_OPERATOR, ((Table) fsm.getTable("mem:lines")).getColumn("orderpk"));
		Form base = solution.createNewForm(DummyValidator.INSTANCE, null, "base", "mem:orders", false,
				new Dimension(400, 300));
		base.createNewPart(Part.BODY, 300);
		Form logical = solution.createNewForm(DummyValidator.INSTANCE, null, "logical", null, false,
				new Dimension(400, 300));
		logical.setShowInMenu(true);

		ScriptEngine engine = fixture.useRealScriptEngine();
		IApplication application = (IApplication) fsm.getApplication();
		IFormManagerInternal formManager = (IFormManagerInternal) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { IFormManagerInternal.class }, (proxy, method, args) -> {
					if ("addForm".equals(method.getName()))
						addedForms.add(((Form) args[0]).getName());
					if (method.getReturnType() == List.class)
						return List.of();
					return method.getReturnType() == boolean.class ? Boolean.TRUE : null;
				});
		when(application.getFormManager()).thenReturn(formManager);
		when(application.getApplicationType()).thenReturn(Integer.valueOf(IApplication.HEADLESS_CLIENT));
		solutionModel = engine.getSolutionModifier();
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	@Test
	void aRelationNeedsExistingDataSourcesAndAKnownJoinType() {
		JSRelation relation = solutionModel.newRelation("lines_to_orders", "mem:lines", "mem:orders",
				IQueryConstants.LEFT_OUTER_JOIN);
		assertEquals("lines_to_orders", relation.getName());
		assertEquals("mem:lines", relation.getPrimaryDataSource());
		assertEquals("mem:orders", relation.getForeignDataSource());
		assertEquals(IQueryConstants.LEFT_OUTER_JOIN, relation.getJoinType());
		assertEquals("lines_to_orders", solutionModel.getRelation("lines_to_orders").getName());

		assertNull(solutionModel.newRelation(null, "mem:lines", "mem:orders", IQueryConstants.INNER_JOIN));
		assertNull(solutionModel.newRelation("x", null, "mem:orders", IQueryConstants.INNER_JOIN));
		assertThrows(IllegalArgumentException.class,
				() -> solutionModel.newRelation("x", "mem:lines", "mem:orders", 99));
		RuntimeException e = assertThrows(RuntimeException.class,
				() -> solutionModel.newRelation("x", "mem:missing", "mem:orders", IQueryConstants.INNER_JOIN));
		assertTrue(e.getMessage().contains("primaryDataSource 'mem:missing' doesn't exist"), e.getMessage());
		e = assertThrows(RuntimeException.class,
				() -> solutionModel.newRelation("x", "mem:lines", "mem:missing", IQueryConstants.INNER_JOIN));
		assertTrue(e.getMessage().contains("foreignDataSource 'mem:missing' doesn't exist"), e.getMessage());
	}

	@Test
	void relationsAreListedAllOrGlobal() {
		solutionModel.newRelation("lines_to_orders", "mem:lines", "mem:orders", IQueryConstants.INNER_JOIN);
		List<String> all = Arrays.stream(solutionModel.getAllRelations()).map(JSRelation::getName).toList();
		assertTrue(all.containsAll(List.of("orders_to_lines", "lines_to_orders")), all.toString());
		assertEquals(0, solutionModel.getRelations((String) null).length, "no global relations");
		assertEquals(0, solutionModel.getRelations("mem:orders").length,
				"a mem data source is not a db server and table: the global ones");
	}

	@Test
	void aRelationIsRemovedUnlessItIsInUse() {
		solutionModel.newRelation("lines_to_orders", "mem:lines", "mem:orders", IQueryConstants.INNER_JOIN);
		assertTrue(solutionModel.removeRelation("lines_to_orders"));
		assertNull(solutionModel.getRelation("lines_to_orders"));
		assertFalse(solutionModel.removeRelation("lines_to_orders"));
	}

	@Test
	void aFormIsMadeFromASuperForm() {
		JSForm logical = solutionModel.getForm("logical");
		JSForm child = solutionModel.newForm("child", logical);
		assertEquals("logical", child.getExtendsForm().getName());
		assertTrue(child.getShowInMenu(), "the show in menu of the super form");
		assertNull(child.getDataSource());
		assertTrue(addedForms.contains("child"));

		JSForm responsiveChild = solutionModel.newForm("responsiveChild", logical, true);
		assertTrue(responsiveChild.isResponsiveLayout());
		IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
				() -> solutionModel.newForm("bad", solutionModel.getForm("base"), true));
		assertTrue(e.getMessage().contains("is not a logical form"), e.getMessage());
		assertThrows(IllegalArgumentException.class, () -> solutionModel.newForm("bad", (JSForm) null));
	}

	@Test
	void aComponentIsClonedOnItsOwnOrAnotherForm() {
		JSForm base = solutionModel.getForm("base");
		JSField field = base.newField("name", JSField.TEXT_FIELD, 10, 10, 100, 20);
		field.setName("nameField");
		JSComponent<?> copy = solutionModel.cloneComponent("nameCopy", field);
		assertEquals("nameCopy", copy.getName());
		assertEquals(10, copy.getX());
		assertEquals("name", ((JSField) copy).getDataProviderID());
		JSForm other = solutionModel.newForm("other", "mem:orders", null, false, 400, 300);
		JSComponent<?> moved = solutionModel.cloneComponent("nameElsewhere", field, other);
		assertEquals("nameElsewhere", moved.getName());
		assertEquals("nameElsewhere", other.getField("nameElsewhere").getName());
		assertThrows(RuntimeException.class, () -> solutionModel.cloneComponent("x", null));
	}

	@Test
	void anObjectIsFoundBackByItsUuid() {
		JSForm base = solutionModel.getForm("base");
		JSField field = base.newField("name", JSField.TEXT_FIELD, 10, 10, 100, 20);
		JSButton button = base.newButton("ok", 10, 40, 50, 20, (Object) null);
		JSLabel label = base.newLabel("hello", 10, 70, 50, 20);
		JSMethod method = base.newMethod("function act() {}");
		JSVariable variable = base.newVariable("counter", IColumnTypes.INTEGER);
		JSValueList valueList = solutionModel.newValueList("colors", JSValueList.CUSTOM_VALUES);
		JSMedia media = solutionModel.newMedia("logo.txt", "hello");
		JSRelation relation = solutionModel.getRelation("orders_to_lines");

		assertEquals("base", assertInstanceOf(JSForm.class, solutionModel.getObjectByUUID(base.getUUID())).getName());
		assertEquals("name",
				assertInstanceOf(JSField.class, solutionModel.getObjectByUUID(field.getUUID())).getDataProviderID());
		assertEquals("ok", assertInstanceOf(JSButton.class, solutionModel.getObjectByUUID(button.getUUID())).getText());
		assertEquals("hello",
				assertInstanceOf(JSLabel.class, solutionModel.getObjectByUUID(label.getUUID())).getText());
		assertEquals("act",
				assertInstanceOf(JSMethod.class, solutionModel.getObjectByUUID(method.getUUID())).getName());
		assertEquals("counter",
				assertInstanceOf(JSVariable.class, solutionModel.getObjectByUUID(variable.getUUID())).getName());
		assertEquals("colors",
				assertInstanceOf(JSValueList.class, solutionModel.getObjectByUUID(valueList.getUUID())).getName());
		assertEquals("logo.txt",
				assertInstanceOf(JSMedia.class, solutionModel.getObjectByUUID(media.getUUID())).getName());
		assertEquals("orders_to_lines",
				assertInstanceOf(JSRelation.class, solutionModel.getObjectByUUID(relation.getUUID())).getName());
		assertEquals(Part.BODY,
				assertInstanceOf(JSPart.class, solutionModel.getObjectByUUID(base.getBodyPart().getUUID()))
						.getPartType());
		assertNull(solutionModel.getObjectByUUID(null));
		assertNull(solutionModel.getObjectByUUID(com.servoy.j2db.util.UUID.randomUUID().toString()));
	}

	@Test
	void aDataSourceNodeNeedsAnExistingTable() {
		assertEquals("mem:orders", solutionModel.getDataSourceNode("mem:orders").getDataSource());
		RuntimeException e = assertThrows(RuntimeException.class, () -> solutionModel.getDataSourceNode("mem:missing"));
		assertTrue(e.getMessage().contains("No table found for datasource: mem:missing"), e.getMessage());
	}

	@Test
	void aGlobalVariableAndMethodGoInTheirScope() {
		JSVariable variable = solutionModel.newGlobalVariable("myscope", "total", IColumnTypes.NUMBER);
		assertEquals("myscope", variable.getScopeName());
		assertEquals("total", solutionModel.getGlobalVariable("myscope", "total").getName());
		JSVariable inGlobals = solutionModel.newGlobalVariable(null, "plain", IColumnTypes.TEXT);
		assertEquals("globals", inGlobals.getScopeName());
		JSMethod method = solutionModel.newGlobalMethod(null, "function hello() { return 1; }");
		assertEquals("globals", method.getScopeName());
		assertEquals("hello", solutionModel.getGlobalMethod("globals", "hello").getName());
		assertEquals(1, solutionModel.getGlobalVariables("myscope").length);
		assertEquals("total", solutionModel.getGlobalVariables("myscope")[0].getName());
	}
}
