package com.servoy.j2db.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * @author jcompagner
 *
 */
public class InternalizeTest
{
	@Test
	public void testFill() throws Exception
	{
		Internalize.setMaxSize(-1); // clears instance
		Internalize.setMaxSize(5000);
		int counter = 0;
		while (counter < Internalize.maxsize)
		{
			Internalize.intern(Double.valueOf(counter++));
		}

		Double d = Double.valueOf(0);
		assertNotSame(d, Internalize.intern(d));

		d = Double.valueOf(Internalize.maxsize - 1);
		assertNotSame(d, Internalize.intern(d));

		d = Double.valueOf(Internalize.maxsize);
		assertSame(d, Internalize.intern(d));

		// touch all but last 1000
		int touchSize = Internalize.maxsize - Internalize.maxsize / 5;
		counter = 0;
		while (counter < touchSize)
		{
			Double test = Double.valueOf(counter++);
			Internalize.intern(test);
			Internalize.intern(test);
			Internalize.intern(test);
		}

		// this should make room..
		d = Double.valueOf(Internalize.maxsize + 1);
		assertSame(d, Internalize.intern(d));

		// should be made room, so this one should be new..
		d = Double.valueOf(Internalize.maxsize - Internalize.maxsize / 5);
		assertSame(d, Internalize.intern(d));

	}

	@Test
	public void testEnablement()
	{
		Internalize.setMaxSize(10);

		Double d1 = Double.valueOf(0);
		Double d2 = Double.valueOf(0);

		assertSame(Internalize.intern(d1), Internalize.intern(d2));

		Internalize.setMaxSize(0);

		d1 = Double.valueOf(0);
		d2 = Double.valueOf(0);

		assertNotSame(Internalize.intern(d1), Internalize.intern(d2));

	}

	@Test
	public void testSizeAndMakingRoom()
	{
		// start from an empty cache: other tests of the package intern values too (a size of 0 clears it)
		Internalize.setMaxSize(0);
		Internalize.setMaxSize(5);

		// insert 5 values
		Double d1 = Double.valueOf(1);
		Internalize.intern(d1);
		Double d2 = Double.valueOf(2);
		Internalize.intern(d2);
		Double d3 = Double.valueOf(3);
		Internalize.intern(d3);
		Double d4 = Double.valueOf(4);
		Internalize.intern(d4);
		Double d5 = Double.valueOf(5);
		Internalize.intern(d5);

		// touch 4 of them so they should stay.
		assertSame(d1, Internalize.intern(Double.valueOf(1)));
		assertSame(d2, Internalize.intern(Double.valueOf(2)));
		assertSame(d3, Internalize.intern(Double.valueOf(3)));
		assertSame(d4, Internalize.intern(Double.valueOf(4)));

		// insert number 6
		Internalize.intern(Double.valueOf(6));

		assertNotSame(d5, Internalize.intern(Double.valueOf(5)));

	}
}
