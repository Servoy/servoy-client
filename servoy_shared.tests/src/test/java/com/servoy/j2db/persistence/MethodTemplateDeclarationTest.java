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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * The script a {@link MethodTemplate} writes for a new method: the doc comment
 * with the description, the user template, the typed and optional parameters
 * and the return type, the private, protected and override tags, the method
 * code, the todo block or the default code, a call of the super method for an
 * override, the substitution of variables; and the xml form of a template and
 * the copy of a plugin template.
 */
@SuppressWarnings("nls")
class MethodTemplateDeclarationTest {
	private static MethodTemplate template() {
		return new MethodTemplate("Handle the event\nsecond line",
				new MethodArgument("onAction", ArgumentType.Boolean, "true when handled"),
				new MethodArgument[] { new MethodArgument("event", ArgumentType.JSEvent, "the event"),
						new MethodArgument("extra", ArgumentType.Object, "anything", true) },
				"return true;", true);
	}

	@Test
	void theDeclarationHasTheDocumentationAndTheDefaultCode() {
		String declaration = template().getMethodDeclaration("myAction", null, null);
		assertEquals(
				"/**\n * Handle the event.\n * second line\n *\n * @param {JSEvent} event the event\n * @param [extra] anything\n *\n"
						+ " * @return {Boolean} true when handled\n */\nfunction myAction(event, extra)\n{\n\t// TODO Auto-generated method stub\n\treturn true;\n}\n",
				declaration);
	}

	@Test
	void givenCodeReplacesTheTodoAndTheDefaultCode() {
		String declaration = template().getMethodDeclaration("myAction", "\tdoIt();", null);
		assertTrue(declaration.endsWith("{\n\tdoIt();\n}\n"), declaration);
		assertFalse(declaration.contains("TODO"));
		assertTrue(template().getMethodDeclaration("myAction", "", null).endsWith("{\n}\n"),
				"empty code: an empty body");
	}

	@Test
	void aCleanTemplateHasNoDescriptions() {
		String declaration = template().getMethodDeclaration("myAction", null, MethodTemplate.PRIVATE_TAG, "@author me",
				null, true);
		assertEquals(
				"/**\n * @author me\n * @param {JSEvent} event\n * @param [extra]\n *\n * @return {Boolean}\n *\n * @private\n */\n"
						+ "function myAction(event, extra)\n{\n\treturn true;\n}\n",
				declaration);
	}

	@Test
	void aUserTemplateAndAProtectedOverrideTagAreAdded() {
		String declaration = template().getMethodDeclaration("myAction", "", MethodTemplate.PROTECTED_TAG, "@author me",
				null, false, true);
		assertTrue(declaration.contains(" * second line\n *\n * @author me\n"), declaration);
		assertTrue(declaration.contains(" * @protected\n * @override\n */"), declaration);
	}

	@Test
	void variablesAreSubstitutedAndUnknownOnesMarked() {
		MethodTemplate template = new MethodTemplate("For ${form}", null,
				new MethodArgument[] { new MethodArgument("record", ArgumentType.valueOf("${recordType}"), null),
						new MethodArgument("other", ArgumentType.valueOf("${unknownType}"), null) },
				null, false);
		String declaration = template.getMethodDeclaration("m", null, MethodTemplate.PUBLIC_TAG, null,
				Map.of("form", "orders", "recordType", "JSRecord"), false);
		assertTrue(declaration.contains(" * For orders.\n"), declaration);
		assertTrue(declaration.contains("@param {JSRecord} record"), declaration);
		assertTrue(declaration.contains("@param other"),
				"no braces for a type variable that is not substituted: " + declaration);
	}

	@Test
	void anOverrideOfASuperFormMethodCallsTheSuperMethod() {
		MethodTemplate withArgs = MethodTemplate.getFormMethodOverrideTemplate(Form.class, "unknownKey",
				new MethodArgument[] { new MethodArgument("a", null, null), new MethodArgument("b", null, null) },
				new MethodArgument("x", ArgumentType.Number, null));
		assertTrue(withArgs.getMethodDeclaration("onShow", null, null).contains("return _super.onShow(a, b)"));

		MethodTemplate withoutArgs = MethodTemplate.getFormMethodOverrideTemplate(Form.class, "unknownKey", null, null);
		assertTrue(withoutArgs.getMethodDeclaration("onShow", null, null)
				.contains("return _super.onShow.apply(this, arguments);"));
	}

	@Test
	void anUnknownKeyGivesTheDefaultTemplate() {
		assertSame(MethodTemplate.DEFAULT_TEMPLATE, MethodTemplate.getTemplate(Form.class, "noSuchMethod"));
		assertSame(MethodTemplate.DEFAULT_TEMPLATE, MethodTemplate.getTemplate(Form.class, null));
	}

	@Test
	void aTemplateSurvivesTheXmlForm() throws Exception {
		Document document = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument();
		MethodTemplate original = template();
		original.setPrivateMethod(true);
		Element element = original.toXML(document);

		MethodTemplate copy = MethodTemplate.fromXML(element);
		assertEquals("onAction", copy.getName());
		assertEquals(ArgumentType.Boolean.getName(), copy.getReturnType().getName());
		assertEquals("Handle the event\nsecond line", copy.getDescription());
		assertEquals("return true;", copy.getDefaultMethodCode());
		assertTrue(copy.hasAddTodoBlock());
		assertEquals(2, copy.getArguments().length);
		assertEquals("event", copy.getArguments()[0].getName());
		assertNull(MethodTemplate.fromXML(document.createElement("other")), "not a method template element");
	}

	@Test
	void aPluginTemplateIsCopied() {
		IMethodTemplate pluginTemplate = MethodTemplatesFactory.getInstance().createMethodTemplate(
				"onLoad", "Loaded", ArgumentType.String, "the result", new IMethodArgument[] { MethodTemplatesFactory
						.getInstance().createMethodArgument("value", ArgumentType.Number, "a value") },
				"return '';", false);
		MethodTemplate copy = new MethodTemplate(pluginTemplate);
		assertEquals("onLoad", copy.getName());
		assertEquals("the result", copy.getReturnTypeDescription());
		assertEquals("value", copy.getArguments()[0].getName());
		assertEquals("return '';", copy.getDefaultMethodCode());
		assertFalse(copy.addTodoBlock());
	}
}
