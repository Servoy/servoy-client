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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.sql.Types;
import java.util.Date;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.base.persistence.IBaseColumn;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * A {@link ScriptVariable} of a solution or form: the initial value per type
 * from its default value (now, new Date(...), null, numbers that do not parse),
 * the type that falls back for an unknown type, the flags and tags its comment
 * gives, the data provider id with or without scope, the equality of its
 * content and its html.
 */
@SuppressWarnings("nls")
class ScriptVariablePropertiesTest {
	private Solution solution;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
	}

	private ScriptVariable variable(String name, int type, String defaultValue) throws Exception {
		ScriptVariable variable = solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", name, type);
		variable.setDefaultValue(defaultValue);
		return variable;
	}

	@Test
	void theInitValueOfADateVariable() throws Exception {
		assertInstanceOf(Date.class, variable("a", IColumnTypes.DATETIME, "now").getInitValue());
		assertEquals(new Date(1000), variable("b", IColumnTypes.DATETIME, "new Date(1000)").getInitValue());
		assertInstanceOf(Date.class, variable("c", IColumnTypes.DATETIME, "new Date()").getInitValue(), "today");
		Date parsed = (Date) variable("d", IColumnTypes.DATETIME, "new Date(2024, 0, 15)").getInitValue();
		assertEquals(2024 - 1900, parsed.getYear());
		assertInstanceOf(Date.class, variable("e", IColumnTypes.DATETIME, "new Date('2024-01-15')").getInitValue());
		assertEquals("someExpression()", variable("f", IColumnTypes.DATETIME, "someExpression()").getInitValue(),
				"left to the script engine");
	}

	@Test
	void theInitValueOfTextNumbersAndMedia() throws Exception {
		assertEquals("", variable("a", IColumnTypes.TEXT, null).getInitValue());
		assertNull(variable("b", IColumnTypes.TEXT, "null").getInitValue());
		assertEquals("'x'", variable("c", IColumnTypes.TEXT, "'x'").getInitValue());
		assertEquals(Double.valueOf(1.5), variable("d", IColumnTypes.NUMBER, "1.5").getInitValue());
		assertEquals("1 + 1", variable("e", IColumnTypes.NUMBER, "1 + 1").getInitValue(),
				"not a number: the expression");
		assertEquals(Integer.valueOf(3), variable("f", IColumnTypes.INTEGER, "3").getInitValue());
		assertEquals("x", variable("g", IColumnTypes.INTEGER, "x").getInitValue());
		assertNull(variable("h", IColumnTypes.MEDIA, "null").getInitValue());
		assertEquals("[1]", variable("i", IColumnTypes.MEDIA, "[1]").getInitValue());
	}

	@Test
	void anEmptyDefaultValueIsNoDefaultValue() throws Exception {
		assertNull(variable("a", IColumnTypes.TEXT, "").getDefaultValue());
	}

	@Test
	void aFloatBecomesANumberAndAnUnknownTypeIsRefused() throws Exception {
		ScriptVariable variable = variable("a", IColumnTypes.TEXT, null);
		variable.setVariableType(Types.FLOAT);
		assertEquals(IColumnTypes.NUMBER, variable.getVariableType());
		variable.setVariableType(12345);
		assertEquals(IColumnTypes.NUMBER, variable.getVariableType(), "the previous type stays");
	}

	@Test
	void theCommentGivesTheFlagsAndTags() throws Exception {
		ScriptVariable variable = variable("id", IColumnTypes.MEDIA, null);
		assertEquals(IBaseColumn.NORMAL_COLUMN, variable.getFlags());
		assertFalse(variable.isPrivate() || variable.isPublic() || variable.isDeprecated() || variable.isEnum()
				|| variable.isConstant());
		variable.setComment(
				"/**\n * @type {UUID}\n * @private\n * @public\n * @deprecated\n * @enum\n * @constant\n */");
		assertEquals(IBaseColumn.NORMAL_COLUMN | IBaseColumn.UUID_COLUMN, variable.getFlags());
		assertTrue(variable.isPrivate() && variable.isPublic() && variable.isDeprecated() && variable.isEnum()
				&& variable.isConstant());
		assertEquals(IBaseColumn.NORMAL_COLUMN, ScriptVariable.getFlags("/** @type {String} */"));
		assertEquals(IBaseColumn.NORMAL_COLUMN, ScriptVariable.getFlags("no comment end @type {UUID}"));
	}

	@Test
	void aGlobalHasItsScopeInItsIdAndAFormVariableNot() throws Exception {
		ScriptVariable global = variable("counter", IColumnTypes.INTEGER, "1");
		assertEquals("scopes.globals.counter", global.getDataProviderID());
		assertEquals("scopes.globals.counter", global.toString());
		Form form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(10, 10));
		ScriptVariable local = form.createNewScriptVariable(DummyValidator.INSTANCE, "selection", IColumnTypes.TEXT);
		assertEquals("selection", local.getDataProviderID());
		assertEquals(IColumnTypes.TEXT, local.getDataProviderType());
		assertNull(local.getColumnWrapper());
		assertEquals(-1, local.getLength());
		assertTrue(local.isEditable());
	}

	@Test
	void variablesWithTheSameIdTypeAndDefaultHaveTheSameContent() throws Exception {
		ScriptVariable one = variable("a", IColumnTypes.INTEGER, "1");
		Solution other = InMemRepository.newSolution("other");
		ScriptVariable same = other.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "a",
				IColumnTypes.INTEGER);
		same.setDefaultValue("1");
		assertTrue(one.contentEquals(same));
		same.setDefaultValue("2");
		assertFalse(one.contentEquals(same));
		assertFalse(one.contentEquals("a"));
	}

	@Test
	void theHtmlShowsTypeNameAndDefault() throws Exception {
		String html = variable("counter", IColumnTypes.INTEGER, "5").toHTML();
		assertTrue(html.contains("<b>INTEGER&nbsp;counter</b>") && html.contains("defaultvalue: 5"), html);
	}

	@Test
	void lineNumberAndKeywordAreKept() throws Exception {
		ScriptVariable variable = variable("a", IColumnTypes.TEXT, null);
		variable.setLineNumberOffset(12);
		variable.setKeyword("let");
		assertEquals(12, variable.getLineNumberOffset());
		assertEquals("let", variable.getKeyword());
	}
}
