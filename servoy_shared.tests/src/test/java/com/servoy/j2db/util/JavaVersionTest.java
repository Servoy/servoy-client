package com.servoy.j2db.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * @author acostescu
 */
public class JavaVersionTest
{
	@Test
	public void tests()
	{
		// just test that accessing current java version doesn't throw exceptions (in case an unexpected format is used)
		assertTrue(JavaVersion.CURRENT_JAVA_VERSION.major >= 5 &&
			JavaVersion.CURRENT_JAVA_VERSION.major <= 100, "Wow, major java version not between 5 and 100: " + JavaVersion.CURRENT_JAVA_VERSION.major);
		assertTrue(JavaVersion.CURRENT_JAVA_VERSION.update >= 0 && JavaVersion.CURRENT_JAVA_VERSION.update <= 1000,
			"Wow, java version update not between 0 and 1000: " + JavaVersion.CURRENT_JAVA_VERSION.update);

		// known java version formats: 1.7.0_21, 1.8.0, 1.8.0-ea
		JavaVersion jv = new JavaVersion("1.7.0_21");
		assertEquals(7, jv.major, "1.7.0_21");
		assertEquals(21, jv.update, "1.7.0_21");

		jv = new JavaVersion("1.8.0");
		assertEquals(8, jv.major, "1.8.0");
		assertEquals(0, jv.update, "1.8.0");

		jv = new JavaVersion("9.0");
		assertEquals(9, jv.major, "9.0");
		assertEquals(0, jv.update, "9.0");

		jv = new JavaVersion("11.1");
		assertEquals(11, jv.major, "11.1");
		assertEquals(1, jv.update, "11.1");

		jv = new JavaVersion("1.9.0.55");
		assertEquals(9, jv.major, "1.9.0.55");
		assertEquals(55, jv.update, "1.9.0.55");

		jv = new JavaVersion("1.9.0-55");
		assertEquals(9, jv.major, "1.9.0-55");
		assertEquals(55, jv.update, "1.9.0-55");

		jv = new JavaVersion("1.9.3");
		assertEquals(9, jv.major, "1.9.3");
		assertEquals(3, jv.update, "1.9.3");

		jv = new JavaVersion("1.8_update.56");
		assertEquals(8, jv.major, "Strange.string");
		assertEquals(56, jv.update, "Strange.string");

		jv = new JavaVersion("Torm and Jery");
		assertEquals(10000, jv.major, "Torm and Jery");
		assertEquals(0, jv.update, "Torm and Jery");

		jv = new JavaVersion("Strange.string");
		assertEquals(10000, jv.major, "Strange.string");
		assertEquals(0, jv.update, "Strange.string");

		jv = new JavaVersion("1.8?Strange.string");
		assertEquals(10000, jv.major, "Strange.string");
		assertEquals(0, jv.update, "Strange.string");
	}
}
