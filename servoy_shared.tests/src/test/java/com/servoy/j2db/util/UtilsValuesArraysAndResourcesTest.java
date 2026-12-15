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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.Undefined;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.dataprocessing.IDisplayData;
import com.servoy.j2db.scripting.IScriptable;
import com.servoy.j2db.scripting.IScriptableProvider;
import com.servoy.j2db.ui.runtime.HasRuntimeClientProperty;

/**
 * More of {@link Utils}: converting values to numbers, arrays and tokens,
 * comparing doubles, closing jdbc objects, streams and readers, platform names,
 * calendar times, javascript expressions and the javascript links of a display.
 */
@SuppressWarnings("nls")
class UtilsValuesArraysAndResourcesTest {
	@Nested
	class Numbers {
		@ParameterizedTest
		@CsvSource({ "12, 12", "'12,7', 12", "'-3.9', -3", "true, 1", "false, 0", "abc, 0" })
		void aValueBecomesAnIntegerAndALong(String value, long expected) {
			Object o = "true".equals(value) || "false".equals(value) ? Boolean.valueOf(value) : value;

			assertEquals(expected, Utils.getAsInteger(o, false));
			assertEquals(expected, Utils.getAsLong(o, false));
		}

		@Test
		void numbersAndNullConvertDirectly() {
			assertEquals(7, Utils.getAsInteger(Double.valueOf(7.9), false));
			assertEquals(0, Utils.getAsInteger((Object) null, true));
			assertEquals(5L, Utils.getAsLong(Integer.valueOf(5), true));
			assertEquals(0L, Utils.getAsLong((Object) null, true));
			assertEquals(2.5f, Utils.getAsFloat(Double.valueOf(2.5), true));
			assertEquals(2.5f, Utils.getAsFloat("2,5", true), "a comma is a decimal separator");
			assertEquals(0f, Utils.getAsFloat((Object) null, true));
			assertEquals(1.5, Utils.getAsDouble("1,5", true));
			assertEquals(4.0, Utils.getAsDouble(Integer.valueOf(4), true));
			assertEquals(0.0, Utils.getAsDouble((Object) null, true));
		}

		@Test
		void aTextThatIsNoNumberFailsOnlyWhenAsked() {
			assertEquals(0, Utils.getAsInteger("x", false));
			assertEquals(0L, Utils.getAsLong("x", false));
			assertEquals(0f, Utils.getAsFloat("x", false));
			assertThrows(NumberFormatException.class, () -> Utils.getAsInteger("x", true));
			assertThrows(NumberFormatException.class, () -> Utils.getAsLong("x", true));
			assertThrows(NumberFormatException.class, () -> Utils.getAsFloat("x", true));
			assertThrows(NumberFormatException.class, () -> Utils.getAsFloat(new StringBuilder("x"), true));
		}

		@Test
		void aBooleanTextHasADefault() {
			assertTrue(Utils.getAsBoolean((String) null, true));
			assertFalse(Utils.getAsBoolean((String) null, false));
			assertTrue(Utils.getAsBoolean("true", false));
		}

		@Test
		void aNumberIsRoundedToItsPrecision() {
			assertEquals(new BigDecimal("1.23"), Utils.roundNumber(new BigDecimal("1.2345"), 3, true));
			assertEquals(0, new BigDecimal("12.3").compareTo(Utils.roundNumber(Double.valueOf(12.34), 3, true)));
			assertEquals(0, new BigDecimal("12").compareTo(Utils.roundNumber("12.4", 2, true)));
		}

		@Test
		void doublesAreComparedLikeDoubleCompareTo() {
			assertEquals(-1, Utils.compare(1.0, 2.0));
			assertEquals(1, Utils.compare(2.0, 1.0));
			assertEquals(0, Utils.compare(3.0, 3.0));
			assertEquals(-1, Utils.compare(-0.0, 0.0), "minus zero is less");
			assertEquals(1, Utils.compare(Double.NaN, 1.0), "NaN is greater");
			assertEquals(0, Utils.compare(Double.NaN, Double.NaN));
		}

		@Test
		void aLongIsWrittenInAFixedNumberOfHexDigits() {
			assertEquals("00ff", Utils.longToHexString(255, 4));
			assertEquals("ff", Utils.longToHexString(0xabff, 2), "only the last digits");
		}

		@Test
		void valuesJavascriptCannotManageBecomeNull() {
			assertNull(Utils.mapToNullIfUnmanageble(Undefined.instance));
			assertNull(Utils.mapToNullIfUnmanageble(Scriptable.NOT_FOUND));
			assertNull(Utils.mapToNullIfUnmanageble(Double.valueOf(Double.NaN)));
			assertNull(Utils.mapToNullIfUnmanageble(Double.valueOf(Double.POSITIVE_INFINITY)));
			assertEquals(Integer.valueOf(3), Utils.mapToNullIfUnmanageble(Integer.valueOf(3)));
			assertEquals("x", Utils.mapToNullIfUnmanageble("x"));
		}
	}

	@Nested
	class ArraysAndTokens {
		@Test
		void aSubArrayIsCopiedUnlessItIsTheWholeArray() {
			String[] array = { "a", "b", "c", "d" };

			assertArrayEquals(new String[] { "b", "c" }, Utils.arraySub(array, 1, 3));
			assertSame(array, Utils.arraySub(array, 0, 4));
			assertNull(Utils.arraySub((String[]) null, 0, 1));
			assertThrows(IllegalArgumentException.class, () -> Utils.arraySub(array, 3, 1));
		}

		@Test
		void anIntIsFoundInAnArray() {
			assertTrue(Utils.isInArray(new int[] { 1, 2, 3 }, 2));
			assertFalse(Utils.isInArray(new int[] { 1, 2, 3 }, 4));
			assertEquals(2, Utils.indexOf(new int[] { 5, 6, 7 }, 7));
			assertEquals(-1, Utils.indexOf(new int[] { 5 }, 9));
			assertEquals(-1, Utils.indexOf((int[]) null, 9));
		}

		@Test
		void onlyTheTextTokensAreJoined() {
			assertEquals("a,,b", Utils.getTokenValue(new Object[] { "a", Integer.valueOf(1), "b" }, ","));
			assertNull(Utils.getTokenValue(new Object[0], ","));
			assertNull(Utils.getTokenValue(null, ","));
		}

		@Test
		void theFirstKeyOfAValueIsRemoved() {
			Map<String, String> map = new HashMap<>();
			map.put("a", "x");
			map.put("b", null);

			assertEquals("a", Utils.mapRemoveByValue("x", map));
			assertEquals("b", Utils.mapRemoveByValue(null, map));
			assertNull(Utils.mapRemoveByValue("missing", map));
			assertTrue(map.isEmpty());
		}

		@Test
		void theLastPartOfAPathIsAfterItsLastSeparator() {
			assertEquals("bar", Utils.lastPathComponent("foo.bar", '.'));
			assertEquals("foo", Utils.lastPathComponent("foo", '.'));
			assertNull(Utils.lastPathComponent(null, '.'));
		}

		@Test
		void expressionsAreParsedAndTextIsQuoted() {
			assertArrayEquals(new Object[] { Double.valueOf(1), "x", Boolean.TRUE },
					Utils.parseJSExpressions(List.of("1", "'x'", "true")));
			assertNull(Utils.parseJSExpressions(null));
			assertEquals("'it\\'s'", Utils.makeJSExpression("it's"));
			assertEquals("12", Utils.makeJSExpression(Integer.valueOf(12)));
			assertNull(Utils.makeJSExpression(null));
		}

		@Test
		void aStreamOfAnIteratorOrIterableHasItsElements() {
			assertEquals(List.of("a", "b"), Utils.stream(List.of("a", "b").iterator()).toList());
			assertEquals(List.of("a", "b"), Utils.stream(List.of("a", "b")).toList());
			assertEquals(0, Utils.stream((java.util.Iterator<String>) null).count());
			assertEquals(0, Utils.stream((Iterable<String>) null).count());
		}
	}

	@Nested
	class Resources {
		/**
		 * a jdbc object that records the methods called on it; the jdk's java.sql types
		 * cannot be mocked, so it is a proxy. A method named in failing throws an
		 * SQLException, isClosed answers closed.
		 */
		private <T> T jdbc(Class<T> type, List<String> calls, boolean closed, String failing) {
			return type.cast(java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
					(proxy, method, args) -> {
						calls.add(method.getName());
						if (method.getName().equals(failing))
							throw new SQLException("failed: " + failing);
						if (method.getName().equals("isClosed"))
							return Boolean.valueOf(closed);
						return null;
					}));
		}

		@Test
		void jdbcObjectsAreClosedAndAFailureIsLogged() {
			List<String> connection = new java.util.ArrayList<>();
			List<String> closedConnection = new java.util.ArrayList<>();
			List<String> statement = new java.util.ArrayList<>();
			List<String> resultSet = new java.util.ArrayList<>();

			assertNull(Utils.closeConnection(jdbc(Connection.class, connection, false, null)));
			assertNull(Utils.closeConnection(jdbc(Connection.class, closedConnection, true, null)));
			assertNull(Utils.closeStatement(jdbc(Statement.class, statement, false, null)));
			assertNull(Utils.closeResultSet(jdbc(ResultSet.class, resultSet, false, "close")),
					"a failing close is logged, not thrown");
			assertNull(Utils.closeConnection((Connection) null));
			assertNull(Utils.closeStatement((Statement) null));
			assertNull(Utils.closeResultSet((ResultSet) null));

			assertEquals(List.of("isClosed", "close"), connection);
			assertEquals(List.of("isClosed"), closedConnection, "a closed connection is not closed again");
			assertEquals(List.of("close"), statement);
			assertEquals(List.of("close"), resultSet);
		}

		@Test
		void aConnectionIsRolledBackAndATransactionConnectionReleased() {
			List<String> connection = new java.util.ArrayList<>();
			List<String> failing = new java.util.ArrayList<>();
			List<String> transaction = new java.util.ArrayList<>();

			Utils.rollback(jdbc(Connection.class, connection, false, null));
			Utils.rollback(jdbc(Connection.class, failing, false, "rollback"));
			Utils.rollback(null);
			Utils.releaseConnection(jdbc(ITransactionConnection.class, transaction, false, null));
			Utils.releaseConnection(jdbc(Connection.class, connection, false, null));

			assertEquals(List.of("rollback"), connection, "a plain connection is not released");
			assertEquals(List.of("rollback"), failing, "a failing rollback is logged, not thrown");
			assertEquals(List.of("release"), transaction);
		}

		@Test
		void readersStreamsAndTextAreCopied() throws Exception {
			StringWriter out = new StringWriter();
			Utils.readerWriterCopy(new StringReader("x".repeat(300)), out);

			assertEquals("x".repeat(300), out.toString());
			assertArrayEquals("bytes".getBytes(StandardCharsets.UTF_8),
					Utils.getBytesFromInputStream(new ByteArrayInputStream("bytes".getBytes(StandardCharsets.UTF_8))));
			assertEquals("K\u00f6ln",
					new String(Utils.getUTF8EncodedStream("K\u00f6ln").readAllBytes(), StandardCharsets.UTF_8));
		}
	}

	@Nested
	class PlatformAndTime {
		@ParameterizedTest
		@CsvSource({ "Mac OS X, 2", "Linux, 3", "Windows 11, 1", "SunOS, 0" })
		void thePlatformIsKnownByTheNameOfItsOs(String os, int platform) {
			assertEquals(platform, Utils.getPlatform(os));
		}

		@ParameterizedTest
		@CsvSource({ "aarch64, 2", "ARM64, 2", "amd64, 1", "x86_64, 1", "sparc, 0" })
		void theArchitectureIsKnownByItsName(String arch, int architecture) {
			assertEquals(architecture, Utils.getArchitecture(arch));
		}

		@Test
		void withoutANameThePlatformAndArchitectureAreOther() {
			assertEquals(Utils.PLATFORM_OTHER, Utils.getPlatform(null));
			assertEquals(Utils.ARCH_OTHER, Utils.getArchitecture(null));
			assertTrue(List.of("linux", "mac", "windows", "other").contains(Utils.getPlatformAsString()));
		}

		@Test
		void theTimeOfADayIsSetToItsStart() {
			Calendar calendar = new GregorianCalendar(2026, Calendar.DECEMBER, 15, 14, 30, 12);
			calendar.set(Calendar.MILLISECOND, 345);

			Utils.applyMinTime(calendar);

			assertEquals(new GregorianCalendar(2026, Calendar.DECEMBER, 15).getTimeInMillis(),
					calendar.getTimeInMillis());
		}

		@Test
		void theNameOfACallingMethodIsKnown() {
			assertEquals("theNameOfACallingMethodIsKnown", Utils.getCallerMethodName(0));
			assertEquals("<unknown>", Utils.getCallerMethodName(10_000));
		}
	}

	@Nested
	class Displays {
		private IDisplayData display(Object value, Boolean allowLinks) {
			IDisplayData display = mock(IDisplayData.class, withSettings().extraInterfaces(IScriptableProvider.class));
			when(display.getValueObject()).thenReturn(value);
			IScriptable scriptable = mock(IScriptable.class,
					withSettings().extraInterfaces(HasRuntimeClientProperty.class));
			when(((HasRuntimeClientProperty) scriptable).getClientProperty(IApplication.ALLOW_JAVASCRIPT_LINK_INPUT))
					.thenReturn(allowLinks);
			when(((IScriptableProvider) display).getScriptObject()).thenReturn(scriptable);
			return display;
		}

		@Test
		void aJavascriptLinkIsRemovedFromTheTextOfADisplay() {
			IDisplayData display = display("JavaScript:alert(1)", null);

			assertEquals("alert(1)", Utils.removeJavascripLinkFromDisplay(display, null));
			verify(display).setValueObject("alert(1)");
		}

		@Test
		void aLinkIsKeptWhenTheDisplayAllowsIt() {
			IDisplayData display = display("javascript:x()", Boolean.TRUE);

			assertEquals("javascript:x()", Utils.removeJavascripLinkFromDisplay(display, null));
			assertEquals(Integer.valueOf(5),
					Utils.removeJavascripLinkFromDisplay(display, new Object[] { Integer.valueOf(5) }), "only text");
			verify(display, never()).setValueObject(org.mockito.ArgumentMatchers.any());
		}
	}
}
