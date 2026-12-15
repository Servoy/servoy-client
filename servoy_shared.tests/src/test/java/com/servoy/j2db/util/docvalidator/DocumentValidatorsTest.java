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

package com.servoy.j2db.util.docvalidator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.text.DecimalFormatSymbols;
import java.util.Locale;

import javax.swing.text.AbstractDocument;
import javax.swing.text.BadLocationException;
import javax.swing.text.PlainDocument;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.servoy.j2db.util.docvalidator.ValidatingDocument.IDocumentValidator;

/**
 * The validators of a text that is typed: a maximum length, numbers only (with
 * the separators of a locale), and the document that applies its validators to
 * each insert and replace.
 */
@SuppressWarnings("nls")
class DocumentValidatorsTest {
	/** a validator that makes the typed text upper case */
	private static final IDocumentValidator UPPER_CASE = new IDocumentValidator() {
		public String validateInsertString(javax.swing.text.Document document, int offs, String str,
				javax.swing.text.AttributeSet a) {
			return str.toUpperCase();
		}

		public String validateReplace(javax.swing.text.Document document, int offset, int length, String text,
				javax.swing.text.AttributeSet attrs) {
			return text.toUpperCase();
		}
	};

	/** a validator that makes the typed text lower case */
	private static final IDocumentValidator LOWER_CASE = new IDocumentValidator() {
		public String validateInsertString(javax.swing.text.Document document, int offs, String str,
				javax.swing.text.AttributeSet a) {
			return str.toLowerCase();
		}

		public String validateReplace(javax.swing.text.Document document, int offset, int length, String text,
				javax.swing.text.AttributeSet attrs) {
			return text.toLowerCase();
		}
	};

	private static PlainDocument document(String text) throws BadLocationException {
		PlainDocument document = new PlainDocument();
		document.insertString(0, text, null);
		return document;
	}

	@Test
	void aLengthValidatorCutsTheTextToWhatStillFits() throws Exception {
		LengthDocumentValidator validator = new LengthDocumentValidator(5);

		assertEquals("cd", validator.validateInsertString(document("abc"), 3, "cdef", null));
		assertNull(validator.validateInsertString(document("abcde"), 5, "f", null), "nothing fits");
		assertEquals("xyz", validator.validateReplace(document("abcde"), 0, 3, "xyzw", null),
				"the replaced characters make room");
		assertNull(validator.validateReplace(document("abcde"), 0, 0, "x", null));
	}

	@Test
	void aLengthOfZeroAllowsAnyText() throws Exception {
		LengthDocumentValidator validator = new LengthDocumentValidator(0);

		assertEquals("long text", validator.validateInsertString(document("abc"), 3, "long text", null));
		assertEquals("long text", validator.validateReplace(document("abc"), 0, 1, "long text", null));
	}

	@ParameterizedTest
	@CsvSource({ "'', 12a3, 123", "'', -1.5, -1.5", "'', 'x', ''" })
	void withoutSymbolsOnlyDigitsPointsCommasAndMinusSignsAreKept(String text, String typed, String kept)
			throws Exception {
		assertEquals(kept,
				new NumberDocumentValidator().validateInsertString(document(text), text.length(), typed, null));
	}

	@Test
	void negativeValuesCanBeForbidden() throws Exception {
		NumberDocumentValidator validator = new NumberDocumentValidator();
		validator.setAllowNegativeValues(false);

		assertEquals("15", validator.validateInsertString(document(""), 0, "-15", null));
	}

	@Test
	void aMaximumNumberOfDigitsRefusesTheWholeInput() throws Exception {
		NumberDocumentValidator validator = new NumberDocumentValidator(3);

		assertEquals("2", validator.validateInsertString(document("1.1"), 3, "2", null));
		assertEquals("", validator.validateInsertString(document("123"), 3, "4", null));
		assertEquals("9", validator.validateReplace(document("123"), 2, 1, "9", null), "a replaced digit makes room");
	}

	@Test
	void theSymbolsOfALocaleDecideWhichSeparatorsAreAllowedAndWhere() throws Exception {
		NumberDocumentValidator dutch = new NumberDocumentValidator(
				DecimalFormatSymbols.getInstance(new Locale("nl", "NL")), -1);

		assertEquals("1.234,5", dutch.validateInsertString(document(""), 0, "1.234,5", null));
		assertEquals("", dutch.validateInsertString(document("1,5"), 3, ",", null), "only one decimal separator");
		assertEquals("", dutch.validateInsertString(document("1,5"), 3, ".", null),
				"no grouping after the decimal separator");
		assertEquals("", dutch.validateInsertString(document("12"), 1, "-", null),
				"a minus sign only at the start or end");
		assertEquals("-", dutch.validateInsertString(document("12"), 0, "-", null));
		assertEquals("%", dutch.validateInsertString(document("12"), 2, "%", null));
		assertEquals("", dutch.validateInsertString(document("12"), 1, "%", null), "a percent sign only at the end");
		assertEquals("", dutch.validateInsertString(document(""), 0, "x", null));
	}

	@Test
	void theDocumentAppliesItsValidatorsInTurnAndSkipsWhatTheyRefuse() throws Exception {
		ValidatingDocument document = new ValidatingDocument(
				new IDocumentValidator[] { UPPER_CASE, new LengthDocumentValidator(4) });

		document.insertString(0, "abc", null);
		document.insertString(3, "def", null);
		document.insertString(4, "x", null);

		assertEquals("ABCD", document.getText(0, document.getLength()));

		document.replace(0, 2, "zz", null);
		assertEquals("ZZCD", document.getText(0, document.getLength()));
	}

	@Test
	void namedValidatorsCanBeSetFoundAndCleared() throws Exception {
		ValidatingDocument document = new ValidatingDocument();
		IDocumentValidator lower = LOWER_CASE;

		document.setValidator("lower", lower);
		assertSame(lower, document.getValidator("lower"));
		document.insertString(0, "ABC", null);
		assertEquals("abc", document.getText(0, document.getLength()));

		document.clearValidators();
		assertNull(document.getValidator("lower"));
		document.insertString(3, "DEF", null);
		assertEquals("abcDEF", document.getText(0, document.getLength()));
	}

	@Test
	void aDocumentWithItsOwnContentStillValidates() throws Exception {
		ValidatingDocument document = new ValidatingDocument(new javax.swing.text.GapContent(),
				new IDocumentValidator[] { new LengthDocumentValidator(2) });

		document.insertString(0, "abc", null);

		assertEquals("ab", document.getText(0, document.getLength()));
	}

	@Test
	void aNumberValidatorCanFilterADocumentDirectly() throws Exception {
		PlainDocument document = new PlainDocument();
		((AbstractDocument) document).setDocumentFilter(new NumberDocumentValidator());

		document.insertString(0, "1a2", null);
		document.replace(0, 1, "x9", null);

		assertEquals("92", document.getText(0, document.getLength()));
	}
}
