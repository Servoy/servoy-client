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

package com.servoy.j2db.util.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.text.ParseException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The mask of a text field: which characters each mask character accepts, how a
 * value is shown with literals and placeholders, and how typed text is read
 * back with or without the literals.
 */
@SuppressWarnings("nls")
class FixedMaskFormatterTest {
	@ParameterizedTest
	@CsvSource({ //
			"'##-UU', 12-ab, 12-AB", //
			"LL, AB, ab", //
			"HH, af, AF", //
			"AA, 1a, 1a", //
			"'?#', b7, b7", //
			"**, %&, %&", //
			"'''##', '#5', '#5'" })
	void typedTextIsMappedByItsMaskCharacters(String mask, String typed, String parsed) throws Exception {
		assertEquals(parsed, new FixedMaskFormatter(mask).parse(typed));
	}

	@ParameterizedTest
	@CsvSource({ //
			"##, 1x, 1", //
			"UU, a1, 1", //
			"??, 1a, 0", //
			"HH, ag, 1", //
			"##-##, 12x34, 2" })
	void aCharacterTheMaskDoesNotAcceptFailsAtItsPosition(String mask, String typed, int offset) throws Exception {
		ParseException e = assertThrows(ParseException.class, () -> new FixedMaskFormatter(mask).parse(typed));

		assertEquals(offset, e.getErrorOffset());
	}

	@Test
	void theValidAndInvalidCharactersLimitWhatTheMaskAccepts() throws Exception {
		FixedMaskFormatter formatter = new FixedMaskFormatter("##");
		formatter.setValidCharacters("0123");

		assertEquals("12", formatter.parse("12"));
		assertEquals(1, assertThrows(ParseException.class, () -> formatter.parse("15")).getErrorOffset());

		formatter.setValidCharacters(null);
		formatter.setInvalidCharacters("9");
		assertEquals("9", formatter.getInvalidCharacters());
		assertNull(formatter.getValidCharacters());
		assertEquals(0, assertThrows(ParseException.class, () -> formatter.parse("91")).getErrorOffset());
		assertEquals("58", formatter.parse("58"));
	}

	@Test
	void parsedTextLosesTheLiteralsWhenTheValueDoesNotContainThem() throws Exception {
		FixedMaskFormatter formatter = new FixedMaskFormatter("##-##");
		formatter.setValueContainsLiteralCharacters(false);

		assertEquals("1234", formatter.parse("12-34"));
		assertEquals("1234", formatter.stringToValue("12-34"));
		assertEquals("12-34", formatter.valueToString("1234"), "the literals are added when shown");
	}

	@Test
	void aValueIsShownWithItsLiteralsAndPlaceholdersForTheMissingCharacters() throws Exception {
		FixedMaskFormatter formatter = new FixedMaskFormatter("##-UU");

		assertEquals("12-AB", formatter.valueToString("12-ab"));
		assertEquals("1 -  ", formatter.valueToString("1"), "spaces are the default placeholder");
		assertEquals("  -  ", formatter.valueToString(null));

		formatter.setPlaceholderCharacter('_');
		assertEquals("1_-__", formatter.valueToString("1"));
		formatter.setPlaceholder("ab-cd");
		assertEquals("1b-cd", formatter.valueToString("1"), "the placeholder text wins over the placeholder character");
		assertEquals('b', formatter.getPlaceholderCharacter(1));
		assertEquals('_', formatter.getPlaceholderCharacter(9));
	}

	@Test
	void aValueThatDoesNotContainTheLiteralsWhenItShouldFails() throws Exception {
		FixedMaskFormatter formatter = new FixedMaskFormatter("##-##");

		assertEquals(2, assertThrows(ParseException.class, () -> formatter.valueToString("1234")).getErrorOffset());
		assertEquals(0, assertThrows(ParseException.class, () -> formatter.valueToString("x1-23")).getErrorOffset());
	}

	@Test
	void onlyTextThatFillsTheWholeMaskIsAValue() throws Exception {
		FixedMaskFormatter formatter = new FixedMaskFormatter("##-##");

		assertEquals("12-34", formatter.stringToValue("12-34"));
		assertEquals(2, assertThrows(ParseException.class, () -> formatter.stringToValue("12")).getErrorOffset(),
				"too short");
		assertEquals(1, assertThrows(ParseException.class, () -> formatter.stringToValue("1a-34")).getErrorOffset());
		assertEquals(-1, formatter.getInvalidOffset("12-34", true));
		assertEquals(-1, formatter.getInvalidOffset("1 - 4", false),
				"placeholders are allowed when not completely matched");
		assertEquals(1, formatter.getInvalidOffset("1 - 4", true));
	}

	@Test
	void anEmptyFieldIsNoValue() throws Exception {
		FixedMaskFormatter formatter = new FixedMaskFormatter("##-##");

		assertNull(formatter.stringToValue("  -  "));
		assertNull(formatter.parse("  -  "));
		assertEquals("", formatter.parse(""));
		assertNull(formatter.parse(null));
		formatter.setPlaceholder("__-__");
		assertNull(formatter.stringToValue("__-__"));
		assertNull(formatter.parse("__-__"));
	}

	@Test
	void withoutAMaskNothingIsShown() throws Exception {
		FixedMaskFormatter formatter = new FixedMaskFormatter();

		assertNull(formatter.getMask());
		assertEquals("", formatter.valueToString("abc"));
		formatter.setMask("#");
		assertEquals("#", formatter.getMask());
		assertEquals("7", formatter.valueToString("7"));
	}
}
