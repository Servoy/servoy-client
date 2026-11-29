package com.servoy.j2db.dataprocessing;

import java.sql.Date;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import com.servoy.base.util.Utils;
import com.servoy.j2db.util.UUID;

/**
 * @author gboros
 *
 */
public class PKHashTest
{
	@Test
	public void testCreatePKHashKey()
	{
		Object[] id = new Object[] { "id", Integer.valueOf(1), Long.valueOf(1), Double.valueOf(2.0), new Date(
			System.currentTimeMillis()), UUID.randomUUID().toString() };
		assertEquals(Utils.createPKHashKey(id), RowManager.createPKHashKey(id));
	}

	@Test
	public void testPksimple()
	{
		assertEquals("1.1;", RowManager.createPKHashKey(new Object[] { Integer.valueOf(1) }));
	}

	@Test
	public void testPksComposite()
	{
		assertEquals("1.1;3.bla;", RowManager.createPKHashKey(new Object[] { Integer.valueOf(1), "bla" }));
	}

	@Test
	public void testPksUUID()
	{
		assertEquals("36.f81d4fae-7dec-11d0-a765-00a0c91e6bf6;",
			RowManager.createPKHashKey(new Object[] { UUID.fromString("F81D4FAE-7DEC-11D0-A765-00A0C91E6BF6") }));
	}

	@Test
	public void testPksUUIDString()
	{
		assertEquals("36.f81d4fae-7dec-11d0-a765-00a0c91e6bf6;", RowManager.createPKHashKey(new Object[] { "F81D4FAE-7DEC-11D0-A765-00A0C91E6BF6" }));
	}

	@Test
	public void testPkFloat()
	{
		assertEquals("2.42;", RowManager.createPKHashKey(new Object[] { Float.valueOf(42f) }));
	}

	@Test
	public void testPkLargeFloat()
	{
		assertEquals("8.10000001;", RowManager.createPKHashKey(new Object[] { Float.valueOf(10000001) }));
	}

	@Test
	public void testPkDouble()
	{
		assertEquals("2.42;", RowManager.createPKHashKey(new Object[] { Double.valueOf(42d) }));
	}

	@Test
	public void testPkLargeDouble()
	{
		assertEquals("10.3147483647;", RowManager.createPKHashKey(new Object[] { Double.valueOf(3147483647d) }));
	}

	@Test
	public void testPkDate()
	{
		assertEquals("6.111111;", RowManager.createPKHashKey(new Object[] { new Date(111111) }));
	}

	@Test
	public void testPkByteArray()
	{
		assertEquals("8.AQIDBA==;", RowManager.createPKHashKey(new Object[] { new byte[] { 1, 2, 3, 4 } }));
	}

}
