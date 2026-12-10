package com.servoy.j2db.dataprocessing;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;

import java.util.Properties;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.IApplication;

/**
 * Unit tests for {@link FoundSetManager#getRawTenantValue()} and {@link FoundSetManager#setRawTenantValue(Object)}.
 * The foundset manager is a real one on a mocked application: storing the raw tenant value needs nothing else.
 *
 * @author ai-generated
 */
@SuppressWarnings("nls")
public class FoundSetManagerRawTenantTest
{
	private static FoundSetManager createMinimalFoundSetManager()
	{
		return new FoundSetManager(mock(IApplication.class), new FoundSetManagerConfig(new Properties()), new SwingFoundSetFactory());
	}

	// ===== Tests =====

	@Test
	public void testRawTenantValue_scalarString()
	{
		FoundSetManager fsm = createMinimalFoundSetManager();
		String tenantValue = "acme-corp";

		fsm.setRawTenantValue(tenantValue);

		assertEquals(tenantValue, fsm.getRawTenantValue(), "Scalar string tenant should be retrievable");
	}

	@Test
	public void testRawTenantValue_objectArray()
	{
		FoundSetManager fsm = createMinimalFoundSetManager();
		Object[] tenantValues = { "tenant-1", "tenant-2", "tenant-3" };

		fsm.setRawTenantValue(tenantValues);

		Object raw = fsm.getRawTenantValue();
		assertArrayEquals(tenantValues, (Object[])raw, "Object array tenant should be retrievable");
	}

	@Test
	public void testRawTenantValue_nullByDefault()
	{
		FoundSetManager fsm = createMinimalFoundSetManager();

		assertNull(fsm.getRawTenantValue(), "rawTenantValue should be null by default");
	}

	@Test
	public void testRawTenantValue_overwrite()
	{
		FoundSetManager fsm = createMinimalFoundSetManager();

		fsm.setRawTenantValue("first-tenant");
		assertEquals("first-tenant", fsm.getRawTenantValue(), "First value stored");

		fsm.setRawTenantValue("second-tenant");
		assertEquals("second-tenant", fsm.getRawTenantValue(), "Second value should override first");
	}

	@Test
	public void testRawTenantValue_clearWithNull()
	{
		FoundSetManager fsm = createMinimalFoundSetManager();

		fsm.setRawTenantValue("some-tenant");
		assertEquals("some-tenant", fsm.getRawTenantValue(), "Value set");

		fsm.setRawTenantValue(null);
		assertNull(fsm.getRawTenantValue(), "Value should be cleared to null");
	}
}
