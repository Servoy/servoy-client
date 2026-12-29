package com.servoy.j2db.util;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LogUtilsTest {
	@Nested
	class SanitizeForLogCharacters {
		@Test
		void nullBecomesNullString() {
			assertAll(() -> assertEquals("null", LogUtils.sanitizeForLog(null)),
					() -> assertEquals("null", LogUtils.sanitizeForLog(null, 10)));
		}

		@Test
		void plainTextIsUnchanged() {
			assertEquals("john.doe@example.com logged in", LogUtils.sanitizeForLog("john.doe@example.com logged in"));
		}

		@Test
		void emptyStringIsUnchanged() {
			assertEquals("", LogUtils.sanitizeForLog(""));
		}

		@Test
		void nonControlUnicodeIsUnchanged() {
			assertEquals("Jos\u00e9 \u20ac \u4e2d", LogUtils.sanitizeForLog("Jos\u00e9 \u20ac \u4e2d"));
		}

		@Test
		void crLfIsReplacedSoNoForgedLineCanAppear() {
			String result = LogUtils
					.sanitizeForLog("admin\r\n2026-12-29 INFO stateless.login - Login OK for user root");
			assertAll(() -> assertEquals("admin??2026-12-29 INFO stateless.login - Login OK for user root", result),
					() -> assertFalse(result.contains("\r"), "result must not contain CR"),
					() -> assertFalse(result.contains("\n"), "result must not contain LF"),
					() -> assertEquals(1, result.lines().count(), "result must be a single line"));
		}

		@ParameterizedTest
		@ValueSource(strings = { "\t", "\r", "\n", "\u0000", "\u001b", "\u007f", "\u0085", "\u009f" })
		void isoControlCharacterIsReplacedByQuestionMark(String control) {
			assertEquals("a?b", LogUtils.sanitizeForLog("a" + control + "b"));
		}
	}

	@Nested
	class SanitizeForLogLength {
		@Test
		void defaultCapKeepsExactly300Characters() {
			String value = "x".repeat(300);
			assertEquals(value, LogUtils.sanitizeForLog(value));
		}

		@Test
		void defaultCapCutsAt300AndAppendsEllipsis() {
			String value = "y".repeat(300) + "z";
			assertEquals("y".repeat(300) + "...", LogUtils.sanitizeForLog(value));
		}

		@Test
		void customCapKeepsValueOfExactlyThatLength() {
			assertEquals("abcde", LogUtils.sanitizeForLog("abcde", 5));
		}

		@Test
		void customCapCutsLongerValueAndAppendsEllipsis() {
			assertEquals("abc...", LogUtils.sanitizeForLog("abcdefgh", 3));
		}

		@Test
		void customCapAboveDefaultIsHonoured() {
			String value = "q".repeat(400);
			assertEquals(value, LogUtils.sanitizeForLog(value, 400));
		}

		@Test
		void cutValueIsSanitisedAsWell() {
			assertEquals("ab?c...", LogUtils.sanitizeForLog("ab\ncdef", 4));
		}
	}
}
