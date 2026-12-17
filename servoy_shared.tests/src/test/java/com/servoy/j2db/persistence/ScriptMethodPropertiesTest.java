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

package com.servoy.j2db.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.testutils.InMemRepository;

/**
 * A {@link ScriptMethod}: the tags of its doc comment (deeplink, private,
 * protected, public, constructor) that are found again after the declaration
 * changes, the prefixed name of a global or form method, and the signature with
 * optional arguments and the return type.
 */
@SuppressWarnings("nls")
class ScriptMethodPropertiesTest {
	private Solution solution;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
	}

	private ScriptMethod method(String declaration) throws Exception {
		ScriptMethod method = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", "doIt");
		method.setDeclaration(declaration);
		return method;
	}

	@Test
	void theTagsOfTheDocCommentAreFound() throws Exception {
		ScriptMethod method = method("/**\n * @deeplink\n * @protected\n * @constructor\n */\nfunction doIt() {}");
		assertTrue(method.isDeeplink());
		assertTrue(method.isProtected());
		assertTrue(method.isConstructor());
		assertFalse(method.isPrivate());
		assertFalse(method.isPublic());
	}

	@Test
	void aChangedDeclarationIsReadAgain() throws Exception {
		ScriptMethod method = method("/** @public */\nfunction doIt() {}");
		assertTrue(method.isPublic());
		method.setDeclaration("/** @private @protected */\nfunction doIt() {}");
		assertFalse(method.isPublic());
		assertTrue(method.isPrivate());
		assertFalse(method.isProtected(), "private wins over protected");
	}

	@Test
	void tagsOutsideTheDocCommentDoNotCount() throws Exception {
		ScriptMethod method = method("/** the doc */\nfunction doIt() { // @private\n}");
		assertFalse(method.isPrivate());
		assertFalse(method.isDeeplink());
		ScriptMethod none = method(null);
		assertFalse(
				none.isPrivate() || none.isProtected() || none.isPublic() || none.isConstructor() || none.isDeeplink());
	}

	@Test
	void aGlobalMethodHasItsScopeInItsName() throws Exception {
		ScriptMethod global = method("function doIt() {}");
		assertEquals("scopes.globals.doIt", global.getPrefixedName());
		assertTrue(global.toString().contains("scopes.globals.doIt"), global.toString());
		Form form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(10, 10));
		ScriptMethod local = form.createNewScriptMethod(DummyValidator.INSTANCE, "onShow");
		assertEquals("onShow", local.getPrefixedName());
		local.setShowInMenu(true);
		assertTrue(local.getShowInMenu());
	}

	@Test
	void theSignatureShowsArgumentsAndReturnType() throws Exception {
		ScriptMethod method = method("function doIt(a, b) {}");
		method.setRuntimeProperty(IScriptProvider.METHOD_ARGUMENTS,
				new MethodArgument[] { new MethodArgument("a", ArgumentType.String, null),
						new MethodArgument("b", ArgumentType.Number, null, true) });
		assertEquals("doIt(a:String, [b:Number])", method.getScriptMethodSignature(null, true, true, false, false));
		assertEquals("void call(a, [b])", method.getScriptMethodSignature("call", true, false, true, false),
				"no return type: void");
		method.setRuntimeProperty(IScriptProvider.METHOD_RETURN_TYPE,
				new MethodArgument("r", ArgumentType.valueOf("*"), null));
		assertEquals("doIt(String, [Number]) - Any", method.getScriptMethodSignature(null, false, true, true, true));
		method.setRuntimeProperty(IScriptProvider.METHOD_RETURN_TYPE,
				new MethodArgument("r", ArgumentType.Boolean, null));
		assertEquals("Boolean doIt(, )", method.getScriptMethodSignature(null, false, false, true, false));
	}
}
