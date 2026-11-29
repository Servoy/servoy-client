package com.servoy.j2db;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.dataprocessing.ClientInfo;
import com.servoy.j2db.dataprocessing.IFoundSetManagerInternal;
import com.servoy.j2db.persistence.Solution;

/**
 * Unit tests for {@link ClientIdentityApplicator#applyIdentity} (SVY-21382).
 * Uses dynamic proxies to mock IApplication and related interfaces.
 *
 * @author ai-generated
 */
@SuppressWarnings("nls")
public class ClientIdentityApplicatorTest
{
	private static final String USER_UID = "uid-test-123";
	private static final String USER_NAME = "testuser";
	private static final String[] PERMISSIONS = { "Admin", "Editor" };
	private static final Object[] TENANTS = { "tenant-a", "tenant-b" };

	private ClientInfo clientInfo;
	private Object lastRawTenantValueSet;
	private boolean setRawTenantValueCalled;

	@BeforeEach
	public void setUp() throws Exception
	{
		clientInfo = new ClientInfo();
		lastRawTenantValueSet = null;
		setRawTenantValueCalled = false;
	}

	private IApplication createMockClient()
	{
		IFoundSetManagerInternal mockFsm = createProxy(IFoundSetManagerInternal.class, (proxy, method, args) -> {
			if ("setRawTenantValue".equals(method.getName()))
			{
				setRawTenantValueCalled = true;
				lastRawTenantValueSet = args[0];
				return null;
			}
			return getDefaultReturnValue(method);
		});

		return createProxy(IApplication.class, (proxy, method, args) -> {
			switch (method.getName())
			{
				case "getClientInfo" :
					return clientInfo;
				case "getFoundSetManager" :
					return mockFsm;
				default :
					return getDefaultReturnValue(method);
			}
		});
	}

	// ===== Basic identity application tests =====

	@Test
	public void testApplyIdentity_setsIdentityFields()
	{
		IApplication client = createMockClient();

		ClientIdentityApplicator.applyIdentity(client, USER_UID, USER_NAME, PERMISSIONS, null);

		assertEquals(USER_UID, clientInfo.getUserUid(), "UserUid should be set");
		assertEquals(USER_NAME, clientInfo.getUserName(), "UserName should be set");
		assertArrayEquals(PERMISSIONS, clientInfo.getUserGroups(), "Permissions should be set as user groups");
	}

	// ===== Null permissions test =====

	@Test
	public void testApplyIdentity_nullPermissions_doesNotSetGroups()
	{
		IApplication client = createMockClient();
		// Pre-set groups to verify they are NOT overwritten with null
		clientInfo.setUserGroups(new String[] { "ExistingGroup" });

		ClientIdentityApplicator.applyIdentity(client, USER_UID, USER_NAME, null, null);

		// Null permissions should NOT call setUserGroups, so existing groups remain
		assertArrayEquals(new String[] { "ExistingGroup" }, clientInfo.getUserGroups(), "Existing groups should remain when permissions is null");
	}

	// ===== Tenants stored on FoundSetManager =====

	@Test
	public void testApplyIdentity_storesRawTenantValueOnFoundSetManager()
	{
		IApplication client = createMockClient();

		ClientIdentityApplicator.applyIdentity(client, USER_UID, USER_NAME, PERMISSIONS, TENANTS);

		assertEquals(true, setRawTenantValueCalled, "setRawTenantValue should have been called");
		assertEquals(TENANTS, lastRawTenantValueSet, "Raw tenant value should match");
	}

	@Test
	public void testApplyIdentity_nullTenants_stillCallsSetRawTenantValue()
	{
		IApplication client = createMockClient();

		ClientIdentityApplicator.applyIdentity(client, USER_UID, USER_NAME, PERMISSIONS, null);

		assertEquals(true, setRawTenantValueCalled, "setRawTenantValue should have been called");
		assertNull(lastRawTenantValueSet, "Raw tenant value should be null");
	}

	// ===== Helper methods =====

	@SuppressWarnings("unchecked")
	private <T> T createProxy(Class<T> iface, InvocationHandler handler)
	{
		return (T)Proxy.newProxyInstance(getClass().getClassLoader(), new Class< ? >[] { iface }, handler);
	}

	private static Object getDefaultReturnValue(Method method)
	{
		Class< ? > returnType = method.getReturnType();
		if (returnType == boolean.class) return Boolean.FALSE;
		if (returnType == int.class) return Integer.valueOf(0);
		if (returnType == long.class) return Long.valueOf(0L);
		if (returnType == double.class) return Double.valueOf(0.0);
		if (returnType == float.class) return Float.valueOf(0.0f);
		if (returnType == char.class) return Character.valueOf('\0');
		if (returnType == byte.class) return Byte.valueOf((byte)0);
		if (returnType == short.class) return Short.valueOf((short)0);
		return null;
	}
}
