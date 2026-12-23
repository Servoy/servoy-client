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

package com.servoy.j2db.util;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.ScriptVariable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * {@link PersistHelper#isTestPersist(com.servoy.j2db.persistence.IPersist)}, {@link PersistHelper#isTestForm(Form)} and
 * {@link PersistHelper#isTestScope(Solution, String)}: which persists count as test content (SVY-21490).
 */
@SuppressWarnings("nls")
class PersistHelperTestContentTest
{
	private Solution solution;
	private Form prodForm;
	private Form testForm;
	private ScriptMethod prodFormMethod;
	private ScriptMethod testFormMethod;
	private ScriptMethod prodScopeMethod;
	private ScriptMethod testScopeMethod;
	private ScriptVariable testScopeVariable;

	@BeforeEach
	void setUp() throws Exception
	{
		solution = InMemRepository.newSolution("crm");
		prodForm = solution.createNewForm(DummyValidator.INSTANCE, null, "prodForm", null, false, new Dimension(300, 200));
		testForm = solution.createNewForm(DummyValidator.INSTANCE, null, "testForm", null, false, new Dimension(300, 200));
		testForm.setRuntimeProperty(Form.TEST_FORM, Boolean.TRUE);
		prodFormMethod = prodForm.createNewScriptMethod(DummyValidator.INSTANCE, "prodFormMethod");
		testFormMethod = testForm.createNewScriptMethod(DummyValidator.INSTANCE, "testFormMethod");
		prodScopeMethod = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "prodScope", "prodScopeMethod");
		testScopeMethod = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "testScope", "testScopeMethod");
		testScopeVariable = solution.createNewScriptVariable(DummyValidator.INSTANCE, "testScope", "testVar", 12);
		solution.setRuntimeProperty(Solution.TEST_SCOPE_NAMES, new String[] { "testScope" });
	}

	@Test
	void aFormWithTheTestMarkerIsTestContentAndAProductionFormIsNot()
	{
		assertTrue(PersistHelper.isTestPersist(testForm));
		assertTrue(PersistHelper.isTestForm(testForm));
		assertFalse(PersistHelper.isTestPersist(prodForm));
		assertFalse(PersistHelper.isTestForm(prodForm));
	}

	@Test
	void aFormMarkedFalseIsNotTestContent()
	{
		prodForm.setRuntimeProperty(Form.TEST_FORM, Boolean.FALSE);
		assertFalse(PersistHelper.isTestPersist(prodForm));
		assertFalse(PersistHelper.isTestForm(prodForm));
	}

	@Test
	void descendantsOfATestFormAreTestContentThroughTheParentChain()
	{
		assertTrue(PersistHelper.isTestPersist(testFormMethod));
		assertFalse(PersistHelper.isTestPersist(prodFormMethod));
	}

	@Test
	void scopeMembersAreTestContentOnlyWhenTheScopeIsListed()
	{
		assertTrue(PersistHelper.isTestPersist(testScopeMethod));
		assertTrue(PersistHelper.isTestPersist(testScopeVariable));
		assertFalse(PersistHelper.isTestPersist(prodScopeMethod));
	}

	@Test
	void withoutTheScopeListEverythingIsProduction()
	{
		solution.setRuntimeProperty(Solution.TEST_SCOPE_NAMES, null);
		assertFalse(PersistHelper.isTestPersist(testScopeMethod));
		assertFalse(PersistHelper.isTestPersist(testScopeVariable));
		assertFalse(PersistHelper.isTestScope(solution, "testScope"));
	}

	@Test
	void nullAndTheSolutionItselfAreNotTestContent()
	{
		assertFalse(PersistHelper.isTestPersist(null));
		assertFalse(PersistHelper.isTestPersist(solution));
		assertFalse(PersistHelper.isTestForm(null));
	}

	@Test
	void isTestScopeMatchesTheListedNamesOnly()
	{
		assertTrue(PersistHelper.isTestScope(solution, "testScope"));
		assertFalse(PersistHelper.isTestScope(solution, "prodScope"));
		assertFalse(PersistHelper.isTestScope(solution, "testscope"), "scope names are case sensitive");
		assertFalse(PersistHelper.isTestScope(solution, null));
		assertFalse(PersistHelper.isTestScope(null, "testScope"));
	}

	@Test
	void isTestContextIsTrueOnlyForATestContext()
	{
		assertFalse(PersistHelper.isTestContext(null));
		assertFalse(PersistHelper.isTestContext(prodForm));
		assertFalse(PersistHelper.isTestContext(prodScopeMethod));
		assertTrue(PersistHelper.isTestContext(testForm));
		assertTrue(PersistHelper.isTestContext(testScopeMethod));
	}

	@Test
	void productionCandidatesAreVisibleFromEveryContext()
	{
		assertTrue(PersistHelper.isVisibleFromContext(null, prodForm));
		assertTrue(PersistHelper.isVisibleFromContext(prodForm, prodScopeMethod));
		assertTrue(PersistHelper.isVisibleFromContext(testForm, prodFormMethod));
	}

	@Test
	void testCandidatesAreVisibleOnlyFromATestContext()
	{
		assertFalse(PersistHelper.isVisibleFromContext(null, testForm));
		assertFalse(PersistHelper.isVisibleFromContext(prodForm, testForm));
		assertFalse(PersistHelper.isVisibleFromContext(prodScopeMethod, testScopeVariable));
		assertTrue(PersistHelper.isVisibleFromContext(testForm, testScopeMethod));
		assertTrue(PersistHelper.isVisibleFromContext(testScopeMethod, testFormMethod));
	}

	@Test
	void aNullCandidateIsVisible()
	{
		assertTrue(PersistHelper.isVisibleFromContext(prodForm, null));
		assertTrue(PersistHelper.isVisibleFromContext(null, null));
	}

	@Test
	void productionScopesAreVisibleFromEveryContext()
	{
		assertTrue(PersistHelper.isScopeVisibleFromContext(null, solution, "prodScope"));
		assertTrue(PersistHelper.isScopeVisibleFromContext(prodForm, solution, "prodScope"));
		assertTrue(PersistHelper.isScopeVisibleFromContext(testForm, solution, "prodScope"));
	}

	@Test
	void testScopesAreVisibleOnlyFromATestContext()
	{
		assertFalse(PersistHelper.isScopeVisibleFromContext(null, solution, "testScope"));
		assertFalse(PersistHelper.isScopeVisibleFromContext(prodForm, solution, "testScope"));
		assertTrue(PersistHelper.isScopeVisibleFromContext(testForm, solution, "testScope"));
		assertTrue(PersistHelper.isScopeVisibleFromContext(testScopeMethod, solution, "testScope"));
	}

	@Test
	void aScopeWithoutSolutionIsVisible()
	{
		assertTrue(PersistHelper.isScopeVisibleFromContext(prodForm, null, "testScope"));
	}
}
