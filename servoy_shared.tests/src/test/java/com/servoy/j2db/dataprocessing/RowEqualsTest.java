package com.servoy.j2db.dataprocessing;

import java.util.Date;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import com.servoy.j2db.util.Utils;

/**
 * @author jblok
 *
 */
public class RowEqualsTest
{
	@Test
	public void testIntegerEquals() throws Exception
	{
		assertTrue(Utils.equalObjects(Integer.valueOf(0), Integer.valueOf(0)));
		assertTrue(Utils.equalObjects(Integer.valueOf(Integer.MAX_VALUE), Integer.valueOf(Integer.MAX_VALUE)));
		assertFalse(Utils.equalObjects(Integer.valueOf(0), Integer.valueOf(1)));
		assertFalse(Utils.equalObjects(Integer.valueOf(Integer.MAX_VALUE), Integer.valueOf(Integer.MAX_VALUE - 1)));
	}

	@Test
	public void testDoubleEquals() throws Exception
	{
		assertTrue(Utils.equalObjects(Double.valueOf(0), Double.valueOf(0)));
		assertTrue(Utils.equalObjects(Double.valueOf(Double.MAX_VALUE), Double.valueOf(Double.MAX_VALUE)));
		assertTrue(Utils.equalObjects(Double.valueOf(Utils.DEFAULT_EQUALS_PRECISION), Double.valueOf(Utils.DEFAULT_EQUALS_PRECISION)));

		assertTrue(Utils.equalObjects(Double.valueOf(Utils.DEFAULT_EQUALS_PRECISION / 10), Double.valueOf(Utils.DEFAULT_EQUALS_PRECISION)));

		assertFalse(Utils.equalObjects(Double.valueOf(0), Double.valueOf(1)));
		assertFalse(Utils.equalObjects(Double.valueOf(2003000002), Double.valueOf(2003000003)));
		assertFalse(Utils.equalObjects(Double.valueOf(1), Double.valueOf(Utils.DEFAULT_EQUALS_PRECISION)));
		assertFalse(Utils.equalObjects(Double.valueOf(0), Double.valueOf(Utils.DEFAULT_EQUALS_PRECISION)));

		assertFalse(Utils.equalObjects(Double.valueOf(2000000000000.0001), Double.valueOf(2000000000000000.0002)));

		assertFalse(Utils.equalObjects(Double.valueOf(2.00000000000001E200), Double.valueOf(2.0000000000000000000001E200)));
	}

	@Test
	public void testMixedNumberEquals()
	{
		assertTrue(Utils.equalObjects(Double.valueOf(0), Integer.valueOf(0)));
		assertTrue(Utils.equalObjects(Double.valueOf(Double.MAX_VALUE), Double.valueOf(Double.MAX_VALUE)));
		assertFalse(Utils.equalObjects(Double.valueOf(0), Integer.valueOf(1)));
		assertFalse(Utils.equalObjects(Double.valueOf(Double.MAX_VALUE), Integer.valueOf(Integer.MAX_VALUE)));

		assertFalse(Utils.equalObjects(Integer.valueOf(2003000002), Double.valueOf(2003000003)));

		assertTrue(Utils.equalObjects(Integer.valueOf(2003), Short.valueOf((short)2003)));
		assertTrue(Utils.equalObjects(Integer.valueOf(2003), Long.valueOf((short)2003)));

		assertTrue(Utils.equalObjects(Long.valueOf(2003l), Short.valueOf((short)2003)));
		assertTrue(Utils.equalObjects(Long.valueOf(2003l), Double.valueOf(2003d)));
		assertTrue(Utils.equalObjects(Long.valueOf(2003l), Integer.valueOf(2003)));
	}

	@Test
	public void testMixedNumberStringEquals()
	{
		assertTrue(Utils.equalObjects(Integer.valueOf(2003000002), "2003000002"));
		assertTrue(Utils.equalObjects(Double.valueOf(2003000003), "2003000003"));
		assertFalse(Utils.equalObjects(Integer.valueOf(2003000002), "2003000003"));
		assertFalse(Utils.equalObjects(Double.valueOf(2003000003), "2003000002"));
	}

	@Test
	public void testDifferentTypesEquals()
	{
		assertFalse(Utils.equalObjects(Double.valueOf(2003000003), new Date(2003000002L)));
	}

	private void check(double a, double b, boolean expected)
	{
		assertTrue(Utils.equalObjects(Double.valueOf(a), Double.valueOf(b)) == expected);
	}

	@Test
	public void testExtremeEquals()
	{
		double a, b;

		a = 0.12345678d;
		b = 0.12345679d;
		check(a, b, true);
		a = 0.123456d;
		b = -0.123457d;
		check(a, b, false);
		a = 1.23456789e28d;
		b = 1.23456788e28d;
		check(a, b, false);
		a = 1.23456e-10d;
		b = 3.45678e-11d;
		check(a, b, true);
		a = 0.000004d;
		b = -0.000004d;
		check(a, b, false);
		a = 1.0e200d;
		b = 1.0e-200d;
		check(a, b, false);
		a = 1.0e-200d;
		b = 1.0e200d;
		check(a, b, false);
		a = 1.0d;
		b = 0.0d;
		check(a, b, false);
		a = 0.0d;
		b = 0.0d;
		check(a, b, true);
		a = -0.0d;
		b = 0.0d;
		check(a, b, true);
		a = 1e-8d;
		b = 0.0d;
		check(a, b, true);
		a = 1.00000001d;
		b = 1.00000000d;
		check(a, b, true);
	}
}
