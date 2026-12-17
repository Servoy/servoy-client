/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2024 Servoy BV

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

package com.servoy.j2db.scripting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Date;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IServiceProvider;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.ScriptVariable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * How a scope evaluates the default values of its variables
 * ({@link ScriptVariableScope}): a trailing line comment is cut off but a // in
 * a string or an object is kept, an object literal is evaluated as an object,
 * the type follows the value (a date, a number, an object), a default value
 * that does not parse gives no value, and a variable whose type did not change
 * keeps its value unless it is overwritten.
 */
@SuppressWarnings("nls")
class ScriptVariableScopeDefaultValuesTest {
	private Context cx;
	private Solution solution;
	private GlobalScope scope;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemRepository.newSolution("crm");
		FlattenedSolution flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		IServiceProvider application = mock(IServiceProvider.class);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		scope = new GlobalScope(cx.initStandardObjects(), "globals", mock(IExecutingEnviroment.class), application);
	}

	@AfterEach
	void tearDown() {
		Context.exit();
	}

	private ScriptVariable variable(String name, int type, String defaultValue) throws Exception {
		ScriptVariable variable = solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", name, type);
		variable.setDefaultValue(defaultValue);
		scope.put(variable, true);
		return variable;
	}

	@Test
	void aTrailingLineCommentIsCutOff() throws Exception {
		variable("count", IColumnTypes.INTEGER, "7; // the start value");
		assertEquals(7, ((Number) scope.get("count")).intValue());
	}

	@Test
	void aDoubleSlashInAStringOrAnObjectIsKept() throws Exception {
		variable("url", IColumnTypes.TEXT, "'http://servoy.com'");
		assertEquals("http://servoy.com", scope.get("url"));
		variable("config", IColumnTypes.MEDIA, "{ link: \"a//b\" }");
		Scriptable config = assertInstanceOf(Scriptable.class, scope.get("config"));
		assertEquals("a//b", config.get("link", config));
	}

	@Test
	void anObjectLiteralIsAnObject() throws Exception {
		variable("point", IColumnTypes.MEDIA, "{ x: 1, y: 2 }");
		Scriptable point = assertInstanceOf(Scriptable.class, scope.get("point"));
		assertEquals(2, ((Number) point.get("y", point)).intValue());
	}

	@Test
	void theTypeFollowsTheValue() throws Exception {
		variable("when", IColumnTypes.TEXT, "new Date(0)");
		assertInstanceOf(Date.class, scope.get("when"));
		scope.put("when", scope, Double.valueOf(1000));
		assertEquals(new Date(1000), scope.get("when"),
				"a date default value makes it a date variable: a number is a time");

		variable("whole", IColumnTypes.INTEGER, "3");
		scope.put("whole", scope, Double.valueOf(4.7));
		assertEquals(4, ((Number) scope.get("whole")).intValue(), "an integer variable stays integer");

		variable("amount", IColumnTypes.TEXT, "1.5");
		scope.put("amount", scope, "2.5");
		assertEquals(2.5, ((Number) scope.get("amount")).doubleValue(),
				"a number default value makes it a number variable");
	}

	@Test
	void aDefaultValueThatDoesNotParseGivesNoValue() throws Exception {
		variable("broken", IColumnTypes.TEXT, "'unterminated");
		assertNull(scope.get("broken"));
	}

	@Test
	void aVariableOfTheSameTypeKeepsItsValueUnlessOverwritten() throws Exception {
		ScriptVariable count = variable("count", IColumnTypes.INTEGER, "1");
		scope.put("count", scope, Integer.valueOf(5));
		scope.put(count, false);
		assertEquals(5, ((Number) scope.get("count")).intValue(), "same type: the value a script set stays");
		scope.put(count, true);
		assertEquals(1, ((Number) scope.get("count")).intValue(), "overwritten with the default value");
	}

	@Test
	void aMediaVariableDeclaredAsUUIDGetsAUUIDFromText() throws Exception {
		ScriptVariable id = solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "id",
				IColumnTypes.MEDIA);
		id.setComment("/** @type {UUID} */");
		scope.put(id, true);
		String text = "c5c1b3a7-3b0f-4d8e-9f1a-2b3c4d5e6f70";
		scope.put("id", scope, text);
		assertEquals(com.servoy.j2db.util.UUID.fromString(text), scope.get("id"), "text becomes a uuid");

		ScriptVariable any = solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "any",
				IColumnTypes.MEDIA);
		scope.put(any, true);
		scope.put("any", scope, text);
		assertEquals(text, scope.get("any"), "without the uuid type the text stays");
	}

	@Test
	void aDatasetPutInATextVariableIsTheListOfItsFirstColumn() throws Exception {
		variable("names", IColumnTypes.TEXT, "''");
		com.servoy.j2db.dataprocessing.BufferedDataSet set = new com.servoy.j2db.dataprocessing.BufferedDataSet(
				new String[] { "n" }, new int[] { IColumnTypes.TEXT });
		set.addRow(new Object[] { "a" });
		set.addRow(new Object[] { "b" });
		scope.put("names", scope, new com.servoy.j2db.dataprocessing.JSDataSet(set));
		assertEquals("\na\nb\n", scope.get("names"));
	}

	@Test
	void aValueThatCannotBeConvertedIsRefusedWithTheName() throws Exception {
		variable("count", IColumnTypes.INTEGER, "1");
		org.mozilla.javascript.WrappedException e = org.junit.jupiter.api.Assertions.assertThrows(
				org.mozilla.javascript.WrappedException.class, () -> scope.put("count", scope, "not a number"));
		assertTrue(e.getWrappedException().getMessage().contains("count"), e.getWrappedException().getMessage());
	}

	@Test
	void aVariableCanBeSetByItsIndex() throws Exception {
		variable("first", IColumnTypes.INTEGER, "1");
		variable("second", IColumnTypes.INTEGER, "2");
		scope.put(1, scope, Integer.valueOf(20));
		assertEquals(20, ((Number) scope.get("second")).intValue());
		assertEquals(1, ((Number) scope.get("first")).intValue(), "the other one is not touched");
	}

	@Test
	void anAssignedChangeIsTold() throws Exception {
		variable("count", IColumnTypes.INTEGER, "1");
		java.util.List<String> changes = new java.util.ArrayList<>();
		scope.getModificationSubject().addModificationListener(e -> changes.add(e.getName() + "=" + e.getValue()));
		scope.put("count", scope, Integer.valueOf(2));
		scope.put("count", scope, Integer.valueOf(2));
		assertEquals(java.util.List.of("scopes.globals.count=2"), changes, "only a real change, with the full name");
	}
}
