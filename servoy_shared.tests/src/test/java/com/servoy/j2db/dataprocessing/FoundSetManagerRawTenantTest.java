package com.servoy.j2db.dataprocessing;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Field;

import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link FoundSetManager#getRawTenantValue()} (SVY-21382).
 * Uses reflection to directly verify the rawTenantValue field, since constructing
 * a full FoundSetManager requires heavy infrastructure.
 *
 * @author ai-generated
 */
@SuppressWarnings("nls")
public class FoundSetManagerRawTenantTest
{
	/**
	 * Helper: uses reflection to set the rawTenantValue field on a FoundSetManager instance.
	 * This simulates what setTenantValue() does at line 4109 without needing the full server/solution infrastructure.
	 */
	private void setRawTenantValueViaReflection(FoundSetManager fsm, Object value) throws Exception
	{
		Field field = FoundSetManager.class.getDeclaredField("rawTenantValue");
		field.setAccessible(true);
		field.set(fsm, value);
	}

	/**
	 * Helper: creates a minimal FoundSetManager using reflection to bypass constructor dependencies.
	 */
	private FoundSetManager createMinimalFoundSetManager() throws Exception
	{
		// Use sun.misc.Unsafe or similar approach to instantiate without calling constructor
		// Actually, we can use the Objenesis-like trick via reflection on Unsafe
		// But simpler: since getRawTenantValue() just reads a field, we can use Unsafe to allocate
		@SuppressWarnings("restriction")
		sun.misc.Unsafe unsafe = getUnsafe();
		@SuppressWarnings("unchecked")
		FoundSetManager fsm = (FoundSetManager)unsafe.allocateInstance(FoundSetManager.class);
		return fsm;
	}

	@SuppressWarnings("restriction")
	private sun.misc.Unsafe getUnsafe() throws Exception
	{
		Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
		f.setAccessible(true);
		return (sun.misc.Unsafe)f.get(null);
	}

	// ===== Tests =====

	@Test
	public void testRawTenantValue_scalarString() throws Exception
	{
		FoundSetManager fsm = createMinimalFoundSetManager();
		String tenantValue = "acme-corp";

		setRawTenantValueViaReflection(fsm, tenantValue);

		assertEquals(tenantValue, fsm.getRawTenantValue(), "Scalar string tenant should be retrievable");
	}

	@Test
	public void testRawTenantValue_objectArray() throws Exception
	{
		FoundSetManager fsm = createMinimalFoundSetManager();
		Object[] tenantValues = { "tenant-1", "tenant-2", "tenant-3" };

		setRawTenantValueViaReflection(fsm, tenantValues);

		Object raw = fsm.getRawTenantValue();
		assertArrayEquals(tenantValues, (Object[])raw, "Object array tenant should be retrievable");
	}

	@Test
	public void testRawTenantValue_nullByDefault() throws Exception
	{
		FoundSetManager fsm = createMinimalFoundSetManager();

		assertNull(fsm.getRawTenantValue(), "rawTenantValue should be null by default");
	}

	@Test
	public void testRawTenantValue_overwrite() throws Exception
	{
		FoundSetManager fsm = createMinimalFoundSetManager();

		setRawTenantValueViaReflection(fsm, "first-tenant");
		assertEquals("first-tenant", fsm.getRawTenantValue(), "First value stored");

		setRawTenantValueViaReflection(fsm, "second-tenant");
		assertEquals("second-tenant", fsm.getRawTenantValue(), "Second value should override first");
	}

	@Test
	public void testRawTenantValue_clearWithNull() throws Exception
	{
		FoundSetManager fsm = createMinimalFoundSetManager();

		setRawTenantValueViaReflection(fsm, "some-tenant");
		assertEquals("some-tenant", fsm.getRawTenantValue(), "Value set");

		setRawTenantValueViaReflection(fsm, null);
		assertNull(fsm.getRawTenantValue(), "Value should be cleared to null");
	}
}
