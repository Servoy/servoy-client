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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.awt.Dimension;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.Media;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * {@link PersistHelper} on a solution with modules: the style sheets of the
 * solution and its modules in module order, each once, and the method of a
 * super form that a form method overrides.
 */
@SuppressWarnings("nls")
class PersistHelperModulesAndMethodsTest {
	private static FlattenedSolution flattened(Solution main, Solution... modules) {
		Solution[] all = new Solution[modules.length + 1];
		all[0] = main;
		System.arraycopy(modules, 0, all, 1, modules.length);
		return new FlattenedSolution() {
			{
				try {
					setSolutionAndModules(main.getName(), all);
				} catch (java.rmi.RemoteException e) {
					throw new IllegalStateException(e);
				}
			}
		};
	}

	private static void styleSheet(Solution solution, String name) throws Exception {
		Media media = solution.createNewMedia(DummyValidator.INSTANCE, name);
		solution.setStyleSheetID(media.getUUID().toString());
	}

	@Test
	void theStyleSheetsComeInModuleOrderEachOnce() throws Exception {
		Solution main = InMemRepository.newSolution("main");
		Solution first = InMemRepository.newSolution("first");
		Solution second = InMemRepository.newSolution("second");
		Solution nested = InMemRepository.newSolution("nested");
		main.setModulesNames("first,second");
		first.setModulesNames("nested");
		styleSheet(main, "main.less");
		styleSheet(second, "second.less");
		styleSheet(nested, "nested.less");
		styleSheet(first, "first.less");

		assertEquals(List.of("main.less", "first.less", "second.less", "nested.less"),
				PersistHelper.getOrderedStyleSheets(flattened(main, nested, second, first)),
				"breadth first, in the order of the module names");
	}

	@Test
	void aSolutionWithoutStyleSheetsHasNone() throws Exception {
		Solution main = InMemRepository.newSolution("plain");
		assertEquals(List.of(), PersistHelper.getOrderedStyleSheets(flattened(main)));
		main.setStyleSheetID(com.servoy.j2db.util.UUID.randomUUID().toString());
		assertEquals(List.of(), PersistHelper.getOrderedStyleSheets(flattened(main)),
				"a style sheet media that is gone is skipped");
	}

	@Test
	void theOverriddenMethodIsTheOneOfTheNearestSuperForm() throws Exception {
		Solution solution = InMemRepository.newSolution("crm");
		Form base = solution.createNewForm(DummyValidator.INSTANCE, null, "base", null, false, new Dimension(10, 10));
		Form middle = solution.createNewForm(DummyValidator.INSTANCE, null, "middle", null, false,
				new Dimension(10, 10));
		Form child = solution.createNewForm(DummyValidator.INSTANCE, null, "child", null, false, new Dimension(10, 10));
		middle.setExtendsForm(base);
		middle.setExtendsID(base.getUUID().toString());
		child.setExtendsForm(middle);
		child.setExtendsID(middle.getUUID().toString());
		ScriptMethod baseOnShow = base.createNewScriptMethod(DummyValidator.INSTANCE, "onShow");
		ScriptMethod childOnShow = child.createNewScriptMethod(DummyValidator.INSTANCE, "onShow");
		ScriptMethod childOnly = child.createNewScriptMethod(DummyValidator.INSTANCE, "onHide");

		assertSame(baseOnShow, PersistHelper.getOverridenMethod(childOnShow), "found through the middle form");
		assertNull(PersistHelper.getOverridenMethod(childOnly));
		assertNull(PersistHelper.getOverridenMethod(baseOnShow), "the base form extends nothing");
		assertNull(
				PersistHelper.getOverridenMethod(
						solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", "onShow")),
				"a global method overrides nothing");
	}
}
