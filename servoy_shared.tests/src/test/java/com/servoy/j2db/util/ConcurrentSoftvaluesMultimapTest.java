package com.servoy.j2db.util;

import static java.util.Collections.emptyList;
import static java.util.stream.Collectors.joining;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Collection;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;


/**
 * @author rgansevles
 *
 */
public class ConcurrentSoftvaluesMultimapTest
{
	private final ConcurrentSoftvaluesMultimap<Integer, String> multimap = new ConcurrentSoftvaluesMultimap<>();

	private final String single = "single";
	private final String one = "one";
	private final String uno = "uno";
	private final String two = "two";
	private final String due = "due";

	@BeforeEach
	public void setup()
	{
		multimap.add(0, single);
		multimap.add(1, one);
		multimap.add(1, uno);
		multimap.add(2, two);
		multimap.add(2, due);
	}

	@Test
	public void get()
	{
		assertEquals("single", join(multimap.get(0)));
		assertEquals("due,two", join(multimap.get(2)));
	}

	@Test
	public void getNonExistent()
	{
		assertEquals(emptyList(), multimap.get(99));
	}

	@Test
	public void allValues()
	{
		assertEquals("due,one,single,two,uno", join(multimap.allValues()));
	}

	@Test
	public void remove()
	{
		String removed = multimap.remove(2, two);

		assertEquals(two, removed);
		assertEquals("single", join(multimap.get(0)));
		assertEquals("one,uno", join(multimap.get(1)));
		assertEquals("due", join(multimap.get(2)));
		assertEquals("due,one,single,uno", join(multimap.allValues()));
	}

	@Test
	public void removeSingle()
	{
		String removed = multimap.remove(0, single);

		assertEquals(single, removed);
		assertEquals("", join(multimap.get(0)));
		assertEquals("one,uno", join(multimap.get(1)));
		assertEquals("due,two", join(multimap.get(2)));
		assertEquals("due,one,two,uno", join(multimap.allValues()));
	}

	@Test
	public void removeForUnknownKey()
	{
		String removed = multimap.remove(99, two);

		assertNull(removed);
		assertEquals("due,one,single,two,uno", join(multimap.allValues()));
	}

	@Test
	public void removeForUnknowValue()
	{
		String removed = multimap.remove(2, "twee");

		assertNull(removed);
		assertEquals("due,one,single,two,uno", join(multimap.allValues()));
	}

	@Test
	public void removeForUnknowSingleValue()
	{
		String removed = multimap.remove(0, "twee");

		assertNull(removed);
		assertEquals("due,one,single,two,uno", join(multimap.allValues()));
	}

	@Test
	public void addSame()
	{
		multimap.add(2, two);

		assertEquals("one,uno", join(multimap.get(1)));
		assertEquals("due,two", join(multimap.get(2)));
		assertEquals("due,one,single,two,uno", join(multimap.allValues()));
	}

	@Test
	public void addEqual()
	{
		String anotherTwo = new StringBuilder(two).toString();

		multimap.add(2, anotherTwo);

		assertEquals("one,uno", join(multimap.get(1)));
		assertEquals("due,two,two", join(multimap.get(2)));
		assertEquals("due,one,single,two,two,uno", join(multimap.allValues()));
	}

	private static String join(Collection<String> collection)
	{
		return collection.stream().sorted().collect(joining(","));
	}

}
