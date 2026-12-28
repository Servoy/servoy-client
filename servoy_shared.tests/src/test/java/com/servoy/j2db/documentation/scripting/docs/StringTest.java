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

package com.servoy.j2db.documentation.scripting.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Tests for the {@link String} documentation stub (SVY-21306): the replaceAll variants it declares.
 * <p>
 * The js_ methods of this stub are never called; the scripting and documentation layers read them at runtime by
 * reflection (InstanceJavaMembers, QualifiedDocumentationName, the documentation generator). So the test checks each
 * variant they rely on, not how many there are: a new variant must not break it.
 * </p>
 * <p>
 * The name js_replaceAll and its parameter types are written as text and read by reflection on purpose: that name and
 * those signatures are the contract with the code that reads the stub, so they are the behaviour under test.
 * </p>
 * Note: in this package {@code String} is the documentation stub, not {@code java.lang.String}.
 */
@SuppressWarnings("nls")
class StringTest
{
	static Stream<Arguments> replaceAllVariants()
	{
		return Stream.of(
			Arguments.of(RegExp.class, String.class),
			Arguments.of(RegExp.class, Function.class),
			Arguments.of(String.class, String.class),
			Arguments.of(String.class, Function.class));
	}

	@ParameterizedTest
	@MethodSource("replaceAllVariants")
	void declaresReplaceAllVariant(Class< ? > pattern, Class< ? > replacement) throws NoSuchMethodException
	{
		Method method = String.class.getMethod("js_replaceAll", pattern, replacement);
		assertEquals(String.class, method.getReturnType(), "js_replaceAll(" + pattern.getSimpleName() + ", " + replacement.getSimpleName() + ") returns String");
	}
}
