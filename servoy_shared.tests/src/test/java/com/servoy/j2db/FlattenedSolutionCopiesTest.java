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

package com.servoy.j2db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.ISolutionSecurityManager.SecurityAccessInfo;
import com.servoy.j2db.ISolutionSecurityManager.TableAndFormSecurityAccessInfo;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Field;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IPersist;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.TableNode;
import com.servoy.j2db.scripting.info.EventType;
import com.servoy.j2db.testutils.InMemRepository;
import com.servoy.j2db.util.PersistIdentifier;

/**
 * The solution model copies of a flattened solution
 * ({@link FlattenedSolution}): a changed persist is updated in the copy, a new
 * child of a form gets into the copy of its form, a cloned form gets the
 * security of the original and new references between its elements, live forms
 * are registered per instance, foundset methods of a copy replace those of the
 * solution, and the event types of the solution and its modules are found.
 */
@SuppressWarnings("nls")
class FlattenedSolutionCopiesTest {
	private Solution main;
	private Solution module;
	private FlattenedSolution flattened;
	private Form orders;

	@BeforeEach
	void setUp() throws Exception {
		main = InMemRepository.newSolution("crm");
		module = InMemRepository.newSolution("common");
		main.setModulesNames("common");
		orders = main.createNewForm(DummyValidator.INSTANCE, null, "orders", "mem:orders", false,
				new Dimension(300, 200));
		orders.createNewPart(Part.BODY, 200);
		Field name = orders.createNewField(new java.awt.Point(10, 10));
		name.setName("name");
		name.setDataProviderID("name");
		flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { main, module });
			}
		};
	}

	@Test
	void aChangedPersistIsUpdatedInTheSolutionCopy() throws Exception {
		Form ordersCopy = flattened.createPersistCopy(orders);
		assertTrue(flattened.hasCopy(orders));
		Solution solutionCopy = flattened.getSolutionCopy(false);
		assertSame(solutionCopy, ordersCopy.getParent());

		Field original = (Field) orders.getAllObjectsAsList().stream().filter(Field.class::isInstance).findFirst()
				.get();
		original.setDataProviderID("changed");
		flattened.updatePersistInSolutionCopy(original);
		Field inCopy = (Field) ordersCopy.getChild(original.getUUID());
		assertEquals("changed", inCopy.getDataProviderID(), "the copy gets the properties of the changed persist");

		Field added = orders.createNewField(new java.awt.Point(10, 40));
		added.setName("added");
		flattened.updatePersistInSolutionCopy(added);
		assertNotNull(ordersCopy.getChild(added.getUUID()), "a new child of the form gets into the copy of the form");

		Form unrelated = main.createNewForm(DummyValidator.INSTANCE, null, "unrelated", null, false,
				new Dimension(1, 1));
		flattened.updatePersistInSolutionCopy(unrelated);
		assertNull(solutionCopy.getChild(unrelated.getUUID()), "a form without copy stays out of the copy");
	}

	@Test
	void withoutSolutionCopyNothingIsUpdated() {
		Field field = (Field) orders.getAllObjectsAsList().stream().filter(Field.class::isInstance).findFirst().get();
		flattened.updatePersistInSolutionCopy(field);
		assertNull(flattened.getSolutionCopy(false));
	}

	@Test
	void aClonedFormGetsTheSecurityOfTheOriginalAndNewElementReferences() throws Exception {
		Field field = (Field) orders.getAllObjectsAsList().stream().filter(Field.class::isInstance).findFirst().get();
		ScriptMethod onShow = orders.createNewScriptMethod(DummyValidator.INSTANCE, "onShow");
		onShow.setDeclaration("function onShow() {}");
		orders.setOnShowMethodID(onShow.getUUID().toString());
		orders.setInitialSort(field.getUUID().toString());
		String formId = PersistIdentifier.fromPersist(orders).toJSONString();
		String fieldId = PersistIdentifier.fromPersist(field).toJSONString();
		Map<String, Integer> explicit = new HashMap<>();
		explicit.put(formId, Integer.valueOf(IRepository.VIEWABLE));
		explicit.put(fieldId, Integer.valueOf(IRepository.ACCESSIBLE));
		flattened.addSecurityAccess(
				new TableAndFormSecurityAccessInfo(new SecurityAccessInfo(new HashMap<>(), new HashSet<>()),
						new SecurityAccessInfo(explicit, new HashSet<>(Set.of(fieldId)))));

		Form clone = flattened.clonePersist(orders, "ordersCopy", flattened.getSolutionCopy());
		assertEquals("ordersCopy", clone.getName());
		assertNotSame(orders.getUUID(), clone.getUUID());
		assertEquals(IRepository.VIEWABLE, flattened.getFormSecurityAccess(clone, 0),
				"the clone has the security of the original form");
		Field clonedField = (Field) clone.getAllObjectsAsList().stream().filter(Field.class::isInstance).findFirst()
				.get();
		assertNotSame(field.getUUID(), clonedField.getUUID());
		assertEquals(IRepository.ACCESSIBLE, flattened.getFormSecurityAccess(clonedField, 0));
		ScriptMethod clonedMethod = clone.getScriptMethod("onShow");
		assertEquals(clonedMethod.getUUID().toString(), clone.getOnShowMethodID(),
				"the event handler points to the method of the clone");

		RuntimeException e = assertThrows(RuntimeException.class,
				() -> flattened.clonePersist(orders, "ordersCopy", flattened.getSolutionCopy()));
		assertTrue(e.getMessage().contains("invalid for the clone of orders"), e.getMessage());
	}

	@Test
	void liveFormsAreRegisteredPerInstance() throws Exception {
		flattened.registerLiveForm(orders, "orders");
		flattened.registerLiveForm(orders, "orders2");
		flattened.deregisterLiveForm(orders, "orders");
		flattened.deregisterLiveForm(orders, "orders2");
		Form sub = main.createNewForm(DummyValidator.INSTANCE, null, "sub", null, false, new Dimension(10, 10));
		sub.setExtendsID(orders.getUUID().toString());
		sub.setExtendsForm(orders);
		Form flatSub = flattened.getFlattenedForm(sub);
		flattened.registerLiveForm(flatSub, "sub");
		assertSame(flatSub, flattened.getFlattenedForm(sub), "cached while it is live");
		flattened.deregisterLiveForm(flatSub, "sub2");
		assertNotSame(flatSub, flattened.getFlattenedForm(sub), "deregistering a live form flushes its flattened form");
	}

	@Test
	void theFoundsetMethodsOfACopyReplaceThoseOfTheSolution() throws Exception {
		TableNode node = main.getOrCreateTableNode("mem:orders");
		ScriptMethod original = node.createNewFoundsetMethod(DummyValidator.INSTANCE, "total", null);
		original.setDeclaration("function total() { return 1; }");
		node.createNewFoundsetMethod(DummyValidator.INSTANCE, "count", null)
				.setDeclaration("function count() { return 2; }");
		List<String> names = new ArrayList<>();
		flattened.getFoundsetMethods("mem:orders", true).forEachRemaining(m -> names.add(m.getName()));
		assertEquals(List.of("count", "total"), names);
		assertFalse(flattened.getFoundsetMethods((String) null, false).hasNext());

		TableNode copyNode = flattened.getSolutionCopy().getOrCreateTableNode("mem:orders");
		ScriptMethod copy = copyNode.createNewFoundsetMethod(DummyValidator.INSTANCE, "total", null);
		copy.setDeclaration("function total() { return 3; }");
		flattened.flush(copy);
		List<ScriptMethod> methods = new ArrayList<>();
		flattened.getFoundsetMethods("mem:orders", false).forEachRemaining(methods::add);
		assertEquals(2, methods.size(), "the copy replaces the method with the same name");
		assertTrue(methods.contains(copy));
		assertFalse(methods.contains(original));
	}

	@Test
	void theEventTypesOfTheSolutionAndItsModulesAreFound() throws Exception {
		main.setEventTypes(new JSONObject("{ orderSaved: { description: 'an order is saved' } }"));
		module.setEventTypes(new JSONObject("{ customerChanged: { description: 'a customer changed' } }"));
		FlattenedSolution withEvents = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { main, module });
			}
		};
		EventType saved = withEvents.getEventType("orderSaved");
		assertEquals("orderSaved", saved.getName());
		assertEquals("an order is saved", saved.getDescription());
		assertEquals("customerChanged", withEvents.getEventType("customerChanged").getName());
		List<String> names = new ArrayList<>();
		withEvents.getEventTypes().forEach(type -> names.add(type.getName()));
		assertTrue(names.containsAll(List.of("orderSaved", "customerChanged")), names.toString());
	}

	@Test
	void aRemovedPersistIsLeftOutOfAllObjects() throws Exception {
		Field field = (Field) orders.getAllObjectsAsList().stream().filter(Field.class::isInstance).findFirst().get();
		List<IPersist> before = flattened.getAllObjectsAsList();
		assertTrue(before.contains(orders));
		flattened.addToRemovedPersists(orders);
		flattened.flush(orders);
		assertFalse(flattened.getAllObjectsAsList().contains(orders));
		assertNotNull(field);
	}

	@Test
	void theTableNodesOfADataSourceAreThoseOfTheSolutionAndItsModules() throws Exception {
		main.getOrCreateTableNode("mem:orders");
		module.getOrCreateTableNode("mem:orders");
		List<TableNode> nodes = new ArrayList<>();
		flattened.getTableNodes("mem:orders").forEachRemaining(nodes::add);
		assertEquals(2, nodes.size());
		assertFalse(flattened.getTableNodes("mem:other").hasNext());
	}
}
