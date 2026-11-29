package com.servoy.j2db.dataui;

import java.util.Locale;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import com.servoy.j2db.util.RoundHalfUpDecimalFormat;

public class RoundUpTest
{

	@Test
	public void testRounding()
	{
		RoundHalfUpDecimalFormat formatter = new RoundHalfUpDecimalFormat("0.0", Locale.US);
		assertEquals("0.1", formatter.format(0.14), "Normal rounding");
		assertEquals("0.2", formatter.format(0.16), "Normal rounding");
		assertEquals("0.0", formatter.format(0.000123), "Normal rounding");
		assertEquals("0.1", formatter.format(0.1), "Normal rounding");
		assertEquals("15.6", formatter.format(15.61), "Normal rounding");
		assertEquals("152342.6", formatter.format(152342.61), "Normal rounding");
		assertEquals("-152342.6", formatter.format(-152342.61), "Normal rounding");

		assertEquals("0.2", formatter.format(0.15), "Special rounding + round up"); // 0.1499999...

		assertEquals("0.3", formatter.format(0.25), "Round up");

		formatter = new RoundHalfUpDecimalFormat("0", Locale.US);
		assertEquals("0", formatter.format(0.491), "Previous issues");

		formatter = new RoundHalfUpDecimalFormat("#,###.##", Locale.US);
		assertEquals("10,000,006.75", formatter.format(10000006.745), "round big number half up");
		assertEquals("10,000,006.75", formatter.format(10000006.75), "round big number half up");
		assertEquals("10,000,006.74", formatter.format(10000006.744), "round big number half up");
		assertEquals("-10,000,006.75", formatter.format(-10000006.745), "round big number half up");
		assertEquals("-10,000,006.75", formatter.format(-10000006.75), "round big number half up");
		assertEquals("-10,000,006.74", formatter.format(-10000006.744), "round big number half up");

		assertEquals("10,000,006.7", formatter.format(10000006.7), "round big number half up");
		assertEquals("10,000,006.7", formatter.format(10000006.7), "round big number half up");
		assertEquals("10,000,006.7", formatter.format(10000006.7), "round big number half up");
		assertEquals("-10,000,006.7", formatter.format(-10000006.7), "round big number half up");
		assertEquals("-10,000,006.7", formatter.format(-10000006.7), "round big number half up");
		assertEquals("-10,000,006.7", formatter.format(-10000006.7), "round big number half up");

		formatter = new RoundHalfUpDecimalFormat("#,###.#", Locale.US);
		assertEquals("10,000,006.7", formatter.format(10000006.745), "round big number half up");
		assertEquals("10,000,006.8", formatter.format(10000006.75), "round big number half up");
		assertEquals("10,000,006.7", formatter.format(10000006.744), "round big number half up");
		assertEquals("-10,000,006.7", formatter.format(-10000006.745), "round big number half up");
		assertEquals("-10,000,006.8", formatter.format(-10000006.75), "round big number half up");
		assertEquals("-10,000,006.7", formatter.format(-10000006.744), "round big number half up");


		formatter = new RoundHalfUpDecimalFormat("#,###.00", Locale.US);
		assertEquals("10,000,006.75", formatter.format(10000006.745), "round big number half up");
		assertEquals("10,000,006.75", formatter.format(10000006.75), "round big number half up");
		assertEquals("10,000,006.74", formatter.format(10000006.744), "round big number half up");
		assertEquals("-10,000,006.75", formatter.format(-10000006.745), "round big number half up");
		assertEquals("-10,000,006.75", formatter.format(-10000006.75), "round big number half up");
		assertEquals("-10,000,006.74", formatter.format(-10000006.744), "round big number half up");

		assertEquals("10,000,006.70", formatter.format(10000006.7), "round big number half up");
		assertEquals("10,000,006.70", formatter.format(10000006.7), "round big number half up");
		assertEquals("10,000,006.70", formatter.format(10000006.7), "round big number half up");
		assertEquals("-10,000,006.70", formatter.format(-10000006.7), "round big number half up");
		assertEquals("-10,000,006.70", formatter.format(-10000006.7), "round big number half up");
		assertEquals("-10,000,006.70", formatter.format(-10000006.7), "round big number half up");

		formatter = new RoundHalfUpDecimalFormat("##.00%", Locale.US);
		assertEquals("14.00%", formatter.format(0.14), "round big number half up");
		assertEquals("14.45%", formatter.format(0.14445), "round big number half up");

		formatter = new RoundHalfUpDecimalFormat("##.000‰", Locale.US);
		assertEquals("14.000‰", formatter.format(0.014), "round big number half up");
	}

}
