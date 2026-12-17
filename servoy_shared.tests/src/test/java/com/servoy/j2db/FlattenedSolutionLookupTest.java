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
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IRootObject;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.testutils.InMemRepository;
import com.servoy.j2db.util.Pair;

/**
 * Lookups of a {@link FlattenedSolution} over its main solution and modules:
 * all scopes with the solution they are in, the forms of a named foundset, and
 * a persist (or its copy) found again by its uuid in the solution or a module.
 */
@SuppressWarnings("nls")
class FlattenedSolutionLookupTest {
	private Solution main;
	private Solution module;
	private FlattenedSolution flattened;

	@BeforeEach
	void setUp() throws Exception {
		main = InMemRepository.newSolution("crm");
		module = InMemRepository.newSolution("common");
		main.setModulesNames("common");
		main.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "a", IColumnTypes.TEXT);
		main.createNewScriptVariable(DummyValidator.INSTANCE, "orders", "b", IColumnTypes.TEXT);
		module.createNewScriptVariable(DummyValidator.INSTANCE, "util", "c", IColumnTypes.TEXT);
		flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { main, module });
			}
		};
	}

	@Test
	void allScopesWithTheirSolution() {
		List<Pair<String, IRootObject>> scopes = flattened.getAllScopes();
		assertEquals(Set.of("globals:crm", "orders:crm", "globals:common", "util:common"), scopes.stream()
				.map(pair -> pair.getLeft() + ":" + pair.getRight().getName()).collect(Collectors.toSet()));
		assertTrue(new FlattenedSolution().getAllScopes().isEmpty(), "no solution, no scopes");
	}

	@Test
	void theFormsOfANamedFoundset() throws Exception {
		Form orders = main.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(10, 10));
		orders.setNamedFoundSet("shared");
		Form lines = module.createNewForm(DummyValidator.INSTANCE, null, "lines", null, false, new Dimension(10, 10));
		lines.setNamedFoundSet("shared");
		main.createNewForm(DummyValidator.INSTANCE, null, "other", null, false, new Dimension(10, 10));
		assertEquals(Set.of("orders", "lines"),
				flattened.getFormsForNamedFoundset("shared").stream().map(Form::getName).collect(Collectors.toSet()));
		assertTrue(flattened.getFormsForNamedFoundset("none").isEmpty());
	}

	@Test
	void aPersistIsFoundByItsUuidInTheSolutionOrAModule() throws Exception {
		Form inMain = main.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(10, 10));
		Form inModule = module.createNewForm(DummyValidator.INSTANCE, null, "lines", null, false,
				new Dimension(10, 10));
		assertSame(inMain, flattened.searchPersist(inMain));
		assertSame(inModule, flattened.searchPersist(inModule));

		Form copy = flattened.createPersistCopy(inMain);
		assertNotSame(inMain, copy);
		assertSame(inMain, flattened.searchPersist(inMain),
				"the persist of the solution, not the copy of the solution model");

		Solution elsewhere = InMemRepository.newSolution("elsewhere");
		Form unknown = elsewhere.createNewForm(DummyValidator.INSTANCE, null, "x", null, false, new Dimension(10, 10));
		assertNull(flattened.searchPersist(unknown));
		assertNull(new FlattenedSolution().searchPersist(inMain), "no solution");
	}
}
