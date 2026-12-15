/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2024 Servoy BV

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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.awt.Dimension;
import java.awt.Point;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.ISolutionSecurityManager.SecurityAccessInfo;
import com.servoy.j2db.ISolutionSecurityManager.TableAndFormSecurityAccessInfo;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.FlattenedForm;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.GraphicalComponent;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * A {@link FlattenedSolution} of a solution with a module: the solution names,
 * module lookups, form hierarchies and flattened forms (cached and flushed),
 * which forms can be instantiated, persist copies of the solution model
 * (create, revert, delete), live and changed (stale) forms, the form in design
 * and the combined table and form security.
 */
@SuppressWarnings("nls")
class FlattenedSolutionFormsAndSecurityTest {
	private Solution main;
	private Solution module;
	private FlattenedSolution flattened;
	private Form base;
	private Form child;

	@BeforeEach
	void setUp() throws Exception {
		main = InMemRepository.newSolution("crm");
		module = InMemRepository.newSolution("common");
		base = module.createNewForm(DummyValidator.INSTANCE, null, "base", null, false, new Dimension(300, 200));
		base.createNewPart(Part.BODY, 200);
		child = main.createNewForm(DummyValidator.INSTANCE, null, "child", null, false, new Dimension(300, 200));
		child.setExtendsID(base.getUUID().toString());
		child.setExtendsForm(base);
		main.setModulesNames("common"); // only modules named by the main solution are loaded
		flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { main, module });
			}
		};
	}

	private static TableAndFormSecurityAccessInfo security(Map<String, Integer> tables, Map<String, Integer> forms,
			Set<String> implicitForms) {
		return new TableAndFormSecurityAccessInfo(new SecurityAccessInfo(new HashMap<>(tables), new HashSet<>()),
				new SecurityAccessInfo(new HashMap<>(forms), new HashSet<>(implicitForms)));
	}

	@Test
	void theSolutionAndItsModulesAreFoundByName() {
		assertSame(main, flattened.getSolution());
		assertEquals("crm", flattened.getName());
		assertEquals(Set.of("crm", "common"), Set.of(flattened.getSolutionNames()));
		assertTrue(flattened.hasModule("common"));
		assertFalse(flattened.hasModule("other"));
		assertTrue(flattened.isMainSolutionLoaded());
		assertTrue(flattened.toString().startsWith("FlattenedSolution of solution: crm having modules: "),
				flattened.toString());
		assertEquals("FlattenedSolution of solution: <NONE>", new FlattenedSolution().toString());
	}

	@Test
	void theFormsOfTheModulesBelongToTheFlattenedSolution() {
		assertSame(base, flattened.getForm("base"));
		assertSame(child, flattened.getForm(child.getUUID().toString()));
		assertNull(flattened.getForm("missing"));
		assertEquals(List.of(child, base), flattened.getFormHierarchy(child));
		assertEquals(List.of(child), flattened.getDirectlyInheritingForms(base));
		assertTrue(flattened.getAllObjectsAsList().containsAll(List.of(child, base)));
	}

	@Test
	void aFormThatExtendsAnotherIsFlattenedAndCachedUntilFlushed() {
		assertSame(base, flattened.getFlattenedForm(base), "nothing to flatten");
		Form flattenedChild = flattened.getFlattenedForm(child);
		assertInstanceOf(FlattenedForm.class, flattenedChild);
		assertSame(flattenedChild, flattened.getFlattenedForm(child), "cached");
		assertSame(flattenedChild, flattened.getFlattenedForm(flattenedChild), "a flattened form gives itself");
		assertNotSame(flattenedChild, flattened.getFlattenedForm(child, false), "not using the cache");

		Form current = flattened.getFlattenedForm(child);
		flattened.flushFlattendFormCache(base, true);
		assertNotSame(current, flattened.getFlattenedForm(child), "flushed with the sub forms of the super form");
		current = flattened.getFlattenedForm(child);
		flattened.flushFlattenedFormCache();
		assertNotSame(current, flattened.getFlattenedForm(child));
		assertNull(flattened.getFlattenedForm(null));
	}

	@Test
	void aFormCanBeInstantiatedWhenItOrASuperFormHasParts() throws Exception {
		assertTrue(flattened.formCanBeInstantiated(base));
		assertTrue(flattened.formCanBeInstantiated(child), "the part of the super form");
		Form abstractForm = main.createNewForm(DummyValidator.INSTANCE, null, "abstract", null, false,
				new Dimension(300, 200));
		assertFalse(flattened.formCanBeInstantiated(abstractForm));
		abstractForm.createNewLayoutContainer();
		assertTrue(flattened.formCanBeInstantiated(abstractForm), "a responsive form");
		assertFalse(flattened.formCanBeInstantiated(null));
	}

	@Test
	void theSolutionModelWorksOnCopiesThatCanBeReverted() throws Exception {
		assertFalse(flattened.hasCopy(child));
		Form copy = flattened.createPersistCopy(child);
		assertNotSame(child, copy);
		assertTrue(flattened.hasCopy(child));
		assertSame(copy, flattened.createPersistCopy(child), "a second request gives the same copy");
		assertSame(copy, flattened.getForm("child"), "the copy replaces the original");
		assertSame(copy, flattened.createPersistCopy(copy), "asking with the copy itself gives the copy");

		copy.setTitleText("changed");
		Form reverted = flattened.revertForm("child");
		assertSame(child, reverted);
		assertFalse(flattened.hasCopy(child));
		assertNull(child.getTitleText(), "the original was never changed");

		Form reference = main.createNewForm(DummyValidator.INSTANCE, null, "reference", null, false,
				new Dimension(10, 10));
		reference.setFormComponent(Boolean.TRUE);
		assertThrows(RuntimeException.class, () -> flattened.createPersistCopy(reference),
				"a reference form cannot be changed");
	}

	@Test
	void aDeletedFormIsGoneUntilItIsReverted() {
		Form copy = flattened.createPersistCopy(child);
		flattened.deletePersistCopy(copy, false);
		assertNull(flattened.getForm("child"));
		assertSame(child, flattened.revertForm("child"), "reverting a deleted form brings back the original");
		assertSame(child, flattened.getForm("child"));
		assertNull(flattened.revertForm("missing"));
	}

	@Test
	void aClonedComponentGetsANewUuidAndName() throws Exception {
		GraphicalComponent title = child.createNewGraphicalComponent(new Point(0, 0));
		title.setName("title");
		GraphicalComponent clone = flattened.clonePersist(title, "subtitle", child);
		assertEquals("subtitle", clone.getName());
		assertFalse(clone.getUUID().equals(title.getUUID()));
		assertSame(child, clone.getParent());
		assertTrue(child.getAllObjectsAsList().contains(clone));
	}

	@Test
	void aFormChangedWhileItIsLiveIsReportedAsStale() {
		IServiceProvider provider = mock(IServiceProvider.class);
		flattened.registerLiveForm(child, "child");
		flattened.registerChangedForm(base);
		flattened.checkStateForms(provider);
		verify(provider, never()).reportError(anyString(), org.mockito.ArgumentMatchers.any());

		flattened.registerChangedForm(child);
		flattened.checkStateForms(provider);
		verify(provider).reportError(
				eq("Stale form(s) detected, form(s) were altered by the solution model without destroying them first"),
				contains("Form name:'child' with instances: [child]"));

		flattened.registerChangedForm(child);
		flattened.deregisterLiveForm(child, "child");
		flattened.checkStateForms(mock(IServiceProvider.class)); // the destroyed form is no longer stale
		IServiceProvider again = mock(IServiceProvider.class);
		flattened.checkStateForms(again);
		verify(again, never()).reportError(anyString(), org.mockito.ArgumentMatchers.any());
	}

	@Test
	void onlyOneFormCanBeInDesign() {
		assertFalse(flattened.isInDesign(null));
		flattened.setInDesign(child);
		assertTrue(flattened.isInDesign(child));
		assertTrue(flattened.isInDesign(null), "some form is in design");
		assertFalse(flattened.isInDesign(base));
		flattened.setInDesign(child);
		assertThrows(IllegalStateException.class, () -> flattened.setInDesign(base));
		flattened.registerLiveForm(child, "child");
		flattened.registerChangedForm(child);
		IServiceProvider provider = mock(IServiceProvider.class);
		flattened.checkStateForms(provider);
		verify(provider, never()).reportError(anyString(), org.mockito.ArgumentMatchers.any());
		flattened.setInDesign(null);
		assertFalse(flattened.isInDesign(null));
	}

	@Test
	void securityIsCombinedPerGroupAndOverriddenWhenAsked() {
		assertEquals(-1, flattened.getTableSecurityAccess("db:/crm/orders", IRepository.IMPLICIT_TABLE_ACCESS),
				"no security loaded");
		assertEquals(-1, flattened.getFormSecurityAccess(child, IRepository.IMPLICIT_FORM_ACCESS));

		String childId = com.servoy.j2db.util.PersistIdentifier.fromPersist(child).toJSONString();
		flattened.addSecurityAccess(security(Map.of("db:/crm/orders", Integer.valueOf(IRepository.READ)),
				Map.of(childId, Integer.valueOf(IRepository.VIEWABLE)), Set.of()));
		flattened.addSecurityAccess(
				security(Map.of("db:/crm/orders", Integer.valueOf(IRepository.INSERT)), Map.of(), Set.of()));
		assertEquals(IRepository.READ | IRepository.INSERT, flattened.getTableSecurityAccess("db:/crm/orders", 0),
				"groups are or-ed");
		assertEquals(7, flattened.getTableSecurityAccess("db:/crm/other", 7), "not configured: the implicit value");
		assertEquals(IRepository.VIEWABLE, flattened.getFormSecurityAccess(child, 0));

		flattened.overrideSecurityAccess(Map.of("db:/crm/orders", Integer.valueOf(IRepository.DELETE)), Map.of());
		assertEquals(IRepository.DELETE, flattened.getTableSecurityAccess("db:/crm/orders", 0),
				"an override replaces the value");

		flattened.clearSecurityAccess();
		assertEquals(-1, flattened.getTableSecurityAccess("db:/crm/orders", 0));
		flattened.addSecurityAccess(null);
		assertEquals(-1, flattened.getTableSecurityAccess("db:/crm/orders", 0));
	}

	@Test
	void anExplicitValueIsCombinedWithTheImplicitOneWhenAGroupDidNotConfigureIt() {
		String childId = com.servoy.j2db.util.PersistIdentifier.fromPersist(child).toJSONString();
		flattened.addSecurityAccess(
				security(Map.of(), Map.of(childId, Integer.valueOf(IRepository.VIEWABLE)), Set.of(childId)));
		assertEquals(IRepository.IMPLICIT_FORM_ACCESS,
				flattened.getFormSecurityAccess(child, IRepository.IMPLICIT_FORM_ACCESS),
				"another active group has default rights for it");
		assertEquals(IRepository.VIEWABLE, flattened.getFormSecurityAccess(child, 0),
				"no rights unless explicitly specified");
	}

	@Test
	void eventTypesAndScopeNamesAreEmptyWithoutDefinitions() {
		assertTrue(flattened.getEventTypes().isEmpty());
		assertNull(flattened.getEventType("orderSaved"));
		assertArrayEquals(new String[] { "globals" }, flattened.getScopeNames().toArray(new String[0]));
	}
}
