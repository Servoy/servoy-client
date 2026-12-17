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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.GraphicalComponent;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * How {@link Utils#getScriptableString} writes script objects for
 * application.output: objects as {key:value}, arrays as [values], nested
 * objects, a self reference, and java arrays with script objects in them; and
 * {@link Utils#getBounds} that surrounds form elements.
 */
@SuppressWarnings("nls")
class UtilsScriptableStringAndBoundsTest {
	private Context cx;
	private Scriptable scope;

	@BeforeEach
	void setUp() {
		cx = Context.enter();
		scope = cx.initStandardObjects();
	}

	@AfterEach
	void tearDown() {
		Context.exit();
	}

	private Object eval(String script) {
		return cx.evaluateString(scope, script, "test", 1, null);
	}

	@Test
	void anObjectIsWrittenWithItsKeysAndValues() {
		assertEquals("{a:1,b:x}", Utils.getScriptableString(eval("({a:1, b:'x'})")));
		assertEquals("{a:{b:2}}", Utils.getScriptableString(eval("({a:{b:2}})")), "nested");
	}

	@Test
	void anArrayIsWrittenWithItsValues() {
		assertEquals("[1,2,[3]]", Utils.getScriptableString(eval("[1, 2, [3]]")));
	}

	@Test
	void aSelfReferenceDoesNotLoop() {
		String text = Utils.getScriptableString(eval("var o = {name:'me'}; o.self = o; o"));
		assertTrue(text.contains("Object[SelfRef]"), text);
		assertTrue(text.startsWith("{name:me,self:"), text);
	}

	@Test
	void anEmptyObjectIsWrittenAsItsDefaultValue() {
		assertEquals("[object Object]", Utils.getScriptableString(eval("({})")));
		assertEquals("null", Utils.getScriptableString((Scriptable) null));
		assertEquals("null", Utils.getScriptableString((Object[]) null));
		assertEquals("text", Utils.getScriptableString((Object) "text"));
	}

	@Test
	void aJavaArrayWithScriptObjectsIsWrittenAsAnArray() {
		String text = Utils.getScriptableString(new Object[] { "a", eval("({k:1})") });
		assertTrue(text.contains("a") && text.contains("{k:1}"), text);
	}

	@Test
	void theBoundsSurroundAllElements() throws Exception {
		Solution solution = InMemRepository.newSolution("crm");
		Form form = solution.createNewForm(DummyValidator.INSTANCE, null, "f", null, false, new Dimension(500, 500));
		GraphicalComponent first = form.createNewGraphicalComponent(new Point(10, 20));
		first.setSize(new Dimension(30, 40));
		GraphicalComponent second = form.createNewGraphicalComponent(new Point(100, 5));
		second.setSize(new Dimension(10, 10));

		assertEquals(new Rectangle(10, 5, 100, 55),
				Utils.getBounds(List.of(first, second, "not an element").iterator()));
		assertEquals(new Rectangle(-1, -1, 0, 0), Utils.getBounds(null), "nothing to surround");
	}
}
