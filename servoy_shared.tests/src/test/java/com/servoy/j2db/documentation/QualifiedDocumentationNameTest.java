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

package com.servoy.j2db.documentation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * A {@link QualifiedDocumentationName}, a link in documentation text to a class
 * or a member: parsed from text with or without a class, a member and argument
 * types, without the js_ prefixes, ordered by class, member and arguments, and
 * the argument lists as text.
 */
@SuppressWarnings("nls")
class QualifiedDocumentationNameTest {
	@Test
	void aLinkToAMemberWithArguments() {
		QualifiedDocumentationName name = QualifiedDocumentationName
				.fromString(" com.x.Foo # js_bar( String , Number ) ", "Default");
		assertEquals("com.x.Foo", name.getClassName());
		assertEquals("bar", name.getMemberName());
		assertArrayEquals(new String[] { "String", "Number" }, name.getArgumentsTypes());
		assertEquals("com.x.Foo#bar(String,Number)", name.toString());
	}

	@Test
	void aLinkWithoutArgumentsOrClass() {
		QualifiedDocumentationName noArgs = QualifiedDocumentationName.fromString("Foo#jsFunction_run", "Default");
		assertEquals("run", noArgs.getMemberName());
		assertSame(QualifiedDocumentationName.NO_ARGUMENTS, noArgs.getArgumentsTypes());
		assertEquals("Foo#run[no arguments]", noArgs.toString());

		QualifiedDocumentationName emptyArgs = QualifiedDocumentationName.fromString("Foo#run()", "Default");
		assertSame(QualifiedDocumentationName.NO_ARGUMENTS, emptyArgs.getArgumentsTypes());

		QualifiedDocumentationName member = QualifiedDocumentationName.fromString("run", "Default");
		assertEquals("Default", member.getClassName(), "a name without a dot is a member of the default object");
		assertEquals("run", member.getMemberName());

		QualifiedDocumentationName type = QualifiedDocumentationName.fromString("com.x.Foo", "Default");
		assertEquals("com.x.Foo", type.getClassName());
		assertNull(type.getMemberName());
		assertNull(type.getArgumentsTypes());
		assertEquals("com.x.Foo", type.toString());
	}

	@Test
	void twoHashesKeepOnlyTheClass() {
		QualifiedDocumentationName name = QualifiedDocumentationName.fromString("Foo#a#b", "Default");
		assertEquals("Foo", name.getClassName());
		assertNull(name.getMemberName());
	}

	@Test
	void aMemberWithoutAClassIsRefused() {
		assertThrows(IllegalArgumentException.class, () -> QualifiedDocumentationName.fromString("run", null));
	}

	@Test
	void namesAreOrderedByClassMemberAndArguments() {
		QualifiedDocumentationName a = QualifiedDocumentationName.fromString("A#m(String)", "D");
		assertEquals(0, a.compareTo(QualifiedDocumentationName.fromString("A#m(String)", "D")));
		assertEquals(a, QualifiedDocumentationName.fromString("A # m(String)", "D"));
		assertTrue(a.compareTo(QualifiedDocumentationName.fromString("B#m(String)", "D")) < 0);
		assertTrue(a.compareTo(QualifiedDocumentationName.fromString("A#n(String)", "D")) < 0);
		assertTrue(a.compareTo(QualifiedDocumentationName.fromString("A#m(String,Number)", "D")) < 0,
				"fewer arguments first");
		assertTrue(QualifiedDocumentationName.fromString("A#m(String,Number)", "D").compareTo(a) > 0);
		assertTrue(a.compareTo(QualifiedDocumentationName.fromString("A#m(Number)", "D")) > 0, "by argument type");
		assertTrue(a.compareTo(QualifiedDocumentationName.fromString("A.B", "D")) < 0);
		QualifiedDocumentationName type = QualifiedDocumentationName.fromString("A.x", "D");
		assertTrue(QualifiedDocumentationName.fromString("A.x#m", "D").compareTo(type) > 0, "a member after its class");
		assertNotEquals(a, "A#m(String)");
		assertNotEquals(a, null);
	}

	@Test
	void argumentListsAsText() {
		assertArrayEquals(new String[] { "a", "b" }, QualifiedDocumentationName.argumentsString2Array(" a, b "));
		assertSame(QualifiedDocumentationName.NO_ARGUMENTS, QualifiedDocumentationName.argumentsString2Array(null));
		assertSame(QualifiedDocumentationName.NO_ARGUMENTS, QualifiedDocumentationName.argumentsString2Array("  "));
		assertEquals("a,b", QualifiedDocumentationName.argumentsArray2String(new String[] { "a", "b" }));
		assertNull(QualifiedDocumentationName.argumentsArray2String(null));
		assertNull(QualifiedDocumentationName.argumentsArray2String(QualifiedDocumentationName.NO_ARGUMENTS));
	}
}
