package com.servoy.j2db.dataprocessing;

import static java.util.Arrays.asList;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * @author rgansevles
 *
 */
public class RowManagerTest
{
	@Test
	public void testExpandWhereargsInvalues()
	{
		assertEquals(RowManager.expandWhereargsInvalues(new Object[] { "a" }), asList(asList("a")));
		assertEquals(RowManager.expandWhereargsInvalues(new Object[] { "a", "b" }), asList(asList("a", "b")));

		assertEquals(RowManager.expandWhereargsInvalues(new Object[] { new Object[] { 1, 2, 3 } }), asList(asList(1), asList(2), asList(3)));

		assertEquals(RowManager.expandWhereargsInvalues(new Object[] { "a", new Object[] { 1, 2, 3 }, "b" }),
			asList(asList("a", 1, "b"), asList("a", 2, "b"), asList("a", 3, "b")));

		assertEquals(RowManager.expandWhereargsInvalues(new Object[] { "a", new Object[] { 1, 2, 3 }, "b", new Object[] { "x", "y" } }), //
			asList( //
				asList("a", 1, "b", "x"), asList("a", 2, "b", "x"), asList("a", 3, "b", "x"), //
				asList("a", 1, "b", "y"), asList("a", 2, "b", "y"), asList("a", 3, "b", "y")) //
		);
	}

}
