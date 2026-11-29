package com.servoy.j2db;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link ClientLogin} tenant value support (SVY-21382).
 * Verifies both the new 6-arg constructor and backward compatibility of the 5-arg constructor.
 *
 * @author ai-generated
 */
@SuppressWarnings("nls")
public class ClientLoginTest
{
	private static final String CLIENT_ID = "client-123";
	private static final String USER_UID = "user-uid-456";
	private static final String USER_NAME = "testuser";
	private static final String[] USER_GROUPS = { "Admins", "Editors" };
	private static final String JS_RETURN = "{\"redirect\":\"/home\"}";

	// ===== 6-arg constructor tests =====

	@Test
	public void testSixArgConstructor_allGettersWork()
	{
		String[] tenants = { "acme" };
		ClientLogin login = new ClientLogin(CLIENT_ID, USER_UID, USER_NAME, USER_GROUPS, JS_RETURN, tenants);

		assertEquals(CLIENT_ID, login.getClientId(), "clientId");
		assertEquals(USER_UID, login.getUserUid(), "userUid");
		assertEquals(USER_NAME, login.getUserName(), "userName");
		assertArrayEquals(USER_GROUPS, login.getUserGroups(), "userGroups");
		assertEquals(JS_RETURN, login.getJsReturn(), "jsReturn");
		assertArrayEquals(tenants, login.getTenantValues(), "tenantValues");
	}

	@Test
	public void testSixArgConstructor_nullTenants()
	{
		ClientLogin login = new ClientLogin(CLIENT_ID, USER_UID, USER_NAME, USER_GROUPS, JS_RETURN, null);

		assertNull(login.getTenantValues(), "Null tenants should remain null");
	}

	@Test
	public void testSixArgConstructor_emptyArrayTenants()
	{
		String[] tenants = { };
		ClientLogin login = new ClientLogin(CLIENT_ID, USER_UID, USER_NAME, USER_GROUPS, JS_RETURN, tenants);

		assertArrayEquals(tenants, login.getTenantValues(), "Empty array should be preserved");
		assertEquals(0, login.getTenantValues().length, "Empty array length should be 0");
	}

	// ===== 5-arg constructor tests (backward compatibility) =====

	@Test
	public void testFiveArgConstructor_tenantValuesAreNull()
	{
		ClientLogin login = new ClientLogin(CLIENT_ID, USER_UID, USER_NAME, USER_GROUPS, JS_RETURN);

		assertNull(login.getTenantValues(), "5-arg constructor should set tenants to null");
	}

	@Test
	public void testFiveArgConstructor_allGettersWork()
	{
		ClientLogin login = new ClientLogin(CLIENT_ID, USER_UID, USER_NAME, USER_GROUPS, JS_RETURN);

		assertEquals(CLIENT_ID, login.getClientId(), "clientId");
		assertEquals(USER_UID, login.getUserUid(), "userUid");
		assertEquals(USER_NAME, login.getUserName(), "userName");
		assertArrayEquals(USER_GROUPS, login.getUserGroups(), "userGroups");
		assertEquals(JS_RETURN, login.getJsReturn(), "jsReturn");
	}

	// ===== Edge cases =====

	@Test
	public void testSixArgConstructor_singleTenantValue()
	{
		String[] tenants = { "single-tenant" };
		ClientLogin login = new ClientLogin(null, USER_UID, USER_NAME, null, null, tenants);

		assertArrayEquals(tenants, login.getTenantValues(), "Single tenant value should be stored");
		assertNull(login.getClientId(), "clientId can be null");
		assertNull(login.getUserGroups(), "userGroups can be null");
		assertNull(login.getJsReturn(), "jsReturn can be null");
	}
}
