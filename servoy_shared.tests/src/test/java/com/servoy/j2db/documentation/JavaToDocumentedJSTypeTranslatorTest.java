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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.awt.Color;
import java.util.Date;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mozilla.javascript.NativeArray;
import org.mozilla.javascript.NativeObject;

import com.servoy.j2db.dataprocessing.FoundSet;
import com.servoy.j2db.dataprocessing.IDataSet;
import com.servoy.j2db.dataprocessing.IFoundSet;
import com.servoy.j2db.dataprocessing.JSDataSet;
import com.servoy.j2db.dataprocessing.RelatedFoundSet;
import com.servoy.j2db.scripting.IScriptable;
import com.servoy.j2db.util.ServoyException;

/**
 * The script type of a java class in the documentation
 * ({@link JavaToDocumentedJSTypeTranslator}): java numbers, text, dates,
 * arrays, maps and objects become the built-in script types, the internal
 * foundset, record and dataset interfaces become their documented classes, a
 * documented class has its scripting name, an undocumented scriptable class
 * keeps its name, any other class is a rhino Packages type, arrays keep their
 * dimensions, enums are named as such, bytes stay bytes and null gives nothing.
 */
@SuppressWarnings("nls")
class JavaToDocumentedJSTypeTranslatorTest {
	/** a scriptable class without documentation */
	public static final class Undocumented implements IScriptable {
	}

	/** an enum exposed to scripting */
	public enum Mode {
		ON, OFF
	}

	private final JavaToDocumentedJSTypeTranslator translator = DocumentationUtil.getJavaToJSTypeTranslator();

	@Test
	void javaValuesBecomeTheBuiltInScriptTypes() {
		assertEquals("Number", translator.translateJavaClassToJSTypeName(Integer.TYPE));
		assertEquals("Number", translator.translateJavaClassToJSTypeName(Double.class));
		assertEquals("Boolean", translator.translateJavaClassToJSTypeName(Boolean.class));
		assertEquals("String", translator.translateJavaClassToJSTypeName(String.class));
		assertEquals("String", translator.translateJavaClassToJSTypeName(Character.TYPE));
		assertEquals("String", translator.translateJavaClassToJSTypeName(Color.class),
				"a color is its text in scripting");
		assertEquals("Date", translator.translateJavaClassToJSTypeName(Date.class));
		assertEquals("Array", translator.translateJavaClassToJSTypeName(NativeArray.class));
		assertEquals("Object", translator.translateJavaClassToJSTypeName(Map.class));
		assertEquals("Object", translator.translateJavaClassToJSTypeName(NativeObject.class));
		assertEquals("void", translator.translateJavaClassToJSTypeName(Void.TYPE));
	}

	@Test
	void theInternalInterfacesBecomeTheirDocumentedClasses() {
		assertEquals(FoundSet.class.getName(),
				translator.translateJavaClassToJSDocumentedJavaClassName(IFoundSet.class));
		assertEquals(FoundSet.class.getName(),
				translator.translateJavaClassToJSDocumentedJavaClassName(RelatedFoundSet.class));
		assertEquals(JSDataSet.class.getName(),
				translator.translateJavaClassToJSDocumentedJavaClassName(IDataSet.class));
		assertEquals(ServoyException.class.getName(),
				translator.translateJavaClassToJSDocumentedJavaClassName(Exception.class));
		assertEquals("JSFoundSet", translator.translateJavaClassToJSTypeName(IFoundSet.class),
				"the scripting name of the documented class");
		assertEquals("JSDataSet", translator.translateJavaClassToJSTypeName(IDataSet.class));
	}

	@Test
	void anUndocumentedClassKeepsItsNameOrIsAPackagesType() {
		assertEquals(Undocumented.class.getName(),
				translator.translateJavaClassToJSDocumentedJavaClassName(Undocumented.class));
		assertEquals("Undocumented", translator.translateJavaClassToJSTypeName(Undocumented.class),
				"a scriptable class: its simple name");
		assertEquals("Packages.java.lang.StringBuilder",
				translator.translateJavaClassToJSTypeName(StringBuilder.class));
		assertEquals("Packages.java.lang.StringBuilder",
				translator.translateJavaClassToJSDocumentedJavaClassName(StringBuilder.class));
	}

	@Test
	void arraysEnumsBytesAndNull() {
		assertEquals("Number[]", translator.translateJavaClassToJSTypeName(int[].class));
		assertEquals("String[][]", translator.translateJavaClassToJSTypeName(String[][].class));
		assertEquals("byte[]", translator.translateJavaClassToJSTypeName(byte[].class), "bytes stay bytes");
		assertEquals("byte", translator.translateJavaClassToJSDocumentedJavaClassName(Byte.TYPE));
		assertEquals("enum<Mode>", translator.translateJavaClassToJSTypeName(Mode.class));
		assertNull(translator.translateJavaClassToJSTypeName(null));
		assertNull(translator.translateJavaClassToJSDocumentedJavaClassName(null));
		assertSame(translator, DocumentationUtil.getJavaToJSTypeTranslator(), "one translator");
		assertEquals(translator.translateJavaClassToJSTypeName(int[].class),
				translator.translateJavaClassToJSTypeName(int[].class), "cached");
	}
}
