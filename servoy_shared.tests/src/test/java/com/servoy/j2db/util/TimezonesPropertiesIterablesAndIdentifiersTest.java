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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.io.StringReader;
import java.sql.Time;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * Small helpers of the util package: converting dates between time zones,
 * reading properties in the java properties format into a map, iterating over
 * several iterables in a row, and the identifier of a persist that is sent to
 * the client.
 */
@SuppressWarnings("nls")
class TimezonesPropertiesIterablesAndIdentifiersTest {
	@Nested
	class Timezones {
		private final TimeZone amsterdam = TimeZone.getTimeZone("Europe/Amsterdam");
		private final TimeZone newYork = TimeZone.getTimeZone("America/New_York");

		private long at(TimeZone zone, int hour) {
			GregorianCalendar calendar = new GregorianCalendar(zone);
			calendar.clear();
			calendar.set(2026, Calendar.JUNE, 15, hour, 30, 0);
			return calendar.getTimeInMillis();
		}

		@Test
		void aDateKeepsItsClockTimeInTheOtherTimeZone() {
			assertEquals(at(newYork, 10), TimezoneUtils.convertToTimezone(at(amsterdam, 10), amsterdam, newYork),
					"10:30 in Amsterdam becomes 10:30 in New York");
		}

		@Test
		void withoutBothTimeZonesOrWithTheSameOneTheDateIsKept() {
			long date = at(amsterdam, 10);

			assertEquals(date, TimezoneUtils.convertToTimezone(date, null, newYork));
			assertEquals(date, TimezoneUtils.convertToTimezone(date, amsterdam, null));
			assertEquals(date, TimezoneUtils.convertToTimezone(date, amsterdam, (TimeZone) amsterdam.clone()));
		}

		@Test
		void outgoingDatesGoFromServerToClientInASmartClientAndTheOtherWayElsewhere() {
			long date = at(amsterdam, 10);

			assertEquals(TimezoneUtils.convertToTimezone(date, amsterdam, newYork),
					TimezoneUtils.convertOutgoingDate(date, newYork, amsterdam, true));
			assertEquals(TimezoneUtils.convertToTimezone(date, newYork, amsterdam),
					TimezoneUtils.convertOutgoingDate(date, newYork, amsterdam, false));
		}

		@Test
		void anIncomingDateKeepsItsSqlType() {
			long date = at(newYork, 10);

			Date timestamp = TimezoneUtils.convertIncomingDate(new Timestamp(date), newYork, amsterdam, true);
			Date time = TimezoneUtils.convertIncomingDate(new Time(date), newYork, amsterdam, false);
			Date sqlDate = TimezoneUtils.convertIncomingDate(new java.sql.Date(date), newYork, amsterdam, true);
			Date plain = TimezoneUtils.convertIncomingDate(new Date(date), newYork, amsterdam, true);

			assertInstanceOf(Timestamp.class, timestamp);
			assertInstanceOf(Time.class, time);
			assertInstanceOf(java.sql.Date.class, sqlDate);
			assertEquals(Date.class, plain.getClass());
			assertEquals(at(amsterdam, 10), timestamp.getTime(), "the client clock time in the server time zone");
			assertEquals(TimezoneUtils.convertToTimezone(date, amsterdam, newYork), time.getTime());
		}
	}

	@Nested
	class Properties {
		private OpenProperties load(String text) throws Exception {
			OpenProperties properties = new OpenProperties();
			properties.load(new StringReader(text));
			return properties;
		}

		@Test
		void keysAndValuesAreSplitOnEqualsColonOrWhitespace() throws Exception {
			OpenProperties properties = load("a=1\nb : 2\nc 3\n  d=\n e\n");

			assertEquals(Map.of("a", "1", "b", "2", "c", "3", "d", "", "e", ""), properties);
		}

		@Test
		void commentsAndEmptyLinesAreSkipped() throws Exception {
			assertEquals(Map.of("x", "1"), load("# comment\n! other comment\n\n   \nx=1"));
		}

		@Test
		void aLineEndingInABackslashContinuesOnTheNextLine() throws Exception {
			assertEquals("one two", load("text=one \\\n    two\n").get("text"));
			assertEquals("ends\\", load("path=ends\\\\\n").get("path"),
					"an escaped backslash does not continue the line");
			assertEquals("last", load("x=last\\").get("x"), "a continuation at the end of the text");
		}

		@Test
		void escapesInKeysAndValuesAreConverted() throws Exception {
			OpenProperties properties = load("a\\=b=tab\\there\\nnew\\u00e9\\u00C9\\q\n");

			assertEquals("tab\there\nnew\u00e9\u00c9q", properties.get("a=b"));
		}

		@Test
		void aMalformedUnicodeEscapeFails() {
			assertThrows(IllegalArgumentException.class, () -> load("x=\\u12zz"));
		}
	}

	@Nested
	class Iterables {
		private static <T> List<T> all(Iterable<T> iterable) {
			List<T> list = new ArrayList<>();
			for (T t : iterable) {
				list.add(t);
			}
			return list;
		}

		@SuppressWarnings("unchecked")
		@Test
		void theIterablesAreGoneThroughInTheirOrderSkippingNullAndEmptyOnes() {
			CompositeIterable<String> iterable = new CompositeIterable<>(List.of("a", "b"), null, List.of(),
					List.of("c"));

			assertEquals(List.of("a", "b", "c"), all(iterable));
		}

		@SuppressWarnings("unchecked")
		@Test
		void nextAfterTheLastElementGivesNullAndRemoveRemovesFromTheCurrentIterable() {
			List<String> first = new ArrayList<>(List.of("a"));
			List<String> second = new ArrayList<>(List.of("b", "c"));
			Iterator<String> iterator = new CompositeIterable<String>(first, second).iterator();

			assertEquals("a", iterator.next());
			assertEquals("b", iterator.next());
			iterator.remove();
			assertEquals("c", iterator.next());
			assertNull(iterator.next());
			assertFalse(iterator.hasNext());
			assertEquals(List.of("a"), first);
			assertEquals(List.of("c"), second);
		}

		@Test
		void withoutIterablesThereIsNothing() {
			assertFalse(new CompositeIterable<String>((Iterable<String>[]) null).iterator().hasNext());
		}
	}

	@Nested
	class Identifiers {
		@Test
		void aSimpleIdentifierIsTheUuidItself() {
			UUID uuid = UUID.randomUUID();
			PersistIdentifier identifier = PersistIdentifier.fromSimpleUUID(uuid);

			assertEquals(uuid.toString(), identifier.toJSONString());
			assertEquals(identifier, PersistIdentifier.fromJSONString(identifier.toJSONString()));
			assertEquals("12", PersistIdentifier.fromSimpleID(12).toJSONString());
		}

		@Test
		void aPathInsideFormComponentsIsAJsonArray() {
			PersistIdentifier identifier = new PersistIdentifier(new String[] { "U1", "containedForm", "button_1" },
					null);

			assertEquals("[\"U1\",\"containedForm\",\"button_1\"]", identifier.toJSONString());
			assertEquals(identifier, PersistIdentifier.fromJSONString(identifier.toJSONString()));
			assertEquals(new PersistIdentifier(new String[] { "U1" }, null), identifier.parentFCCIdentifier(),
					"the form component container");
		}

		@Test
		void aGhostInsideAComponentIsAJsonObject() {
			PersistIdentifier simple = new PersistIdentifier(new String[] { "U1" }, "G1");
			PersistIdentifier path = new PersistIdentifier(new String[] { "U1", "fc", "b" }, "G2");

			assertEquals("{\"p\":\"U1\",\"g\":\"G1\"}", simple.toJSONString());
			assertEquals(simple, PersistIdentifier.fromJSONString(simple.toJSONString()));
			assertEquals(path, PersistIdentifier.fromJSONString(path.toJSONString()));
			assertTrue(simple.toHTMLEscapedJSONString().contains("&quot;"), simple.toHTMLEscapedJSONString());
		}

		@Test
		void identifiersAreEqualByTheirContent() {
			PersistIdentifier one = new PersistIdentifier(new String[] { "U1", "fc", "b" }, "G");

			assertEquals(one, new PersistIdentifier(new String[] { "U1", "fc", "b" }, "G"));
			assertEquals(one.hashCode(), new PersistIdentifier(new String[] { "U1", "fc", "b" }, "G").hashCode());
			assertNotEquals(one, new PersistIdentifier(new String[] { "U1", "fc", "b" }, null));
			assertNotEquals(one, new PersistIdentifier(new String[] { "U1" }, "G"));
			assertTrue(one.toString().contains("[U1, fc, b]"), one.toString());
		}

		@Test
		void withoutContentThereIsNoIdentifierAndWithoutAContainerNoParent() {
			assertNull(PersistIdentifier.fromJSONString(null));
			assertNull(PersistIdentifier.fromJSONString(""));
			assertThrows(IllegalStateException.class,
					() -> new PersistIdentifier(new String[] { "U1" }, null).parentFCCIdentifier());
		}

		@Test
		void aPersistIsIdentifiedByItsUuidOrItsFormComponentPath() throws Exception {
			Solution solution = InMemRepository.newSolution("crm");
			Form form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false,
					new Dimension(100, 100));

			assertArrayEquals(new String[] { form.getUUID().toString() },
					PersistIdentifier.fromPersist(form).persistUUIDAndFCPropAndComponentPath());

			form.setRuntimeProperty(PersistIdentifier.FC_COMPONENT_AND_PROPERTY_NAME_PATH,
					new String[] { "U9", "fc", "orders" });
			assertEquals(Arrays.asList("U9", "fc", "orders"),
					Arrays.asList(PersistIdentifier.fromPersist(form).persistUUIDAndFCPropAndComponentPath()));
			assertNull(PersistIdentifier.fromPersist(form).customTypeOrComponentTypePropertyUUIDInsidePersist());
		}
	}
}
