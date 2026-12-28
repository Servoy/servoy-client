package com.servoy.j2db;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.dataprocessing.ClientInfo;
import com.servoy.j2db.dataprocessing.IFoundSetManagerInternal;
import com.servoy.j2db.persistence.Solution;

/**
 * Unit tests for {@link ClientIdentityApplicator#applyIdentity} (SVY-21382).
 * Uses Mockito mocks for IApplication and related interfaces.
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
		IFoundSetManagerInternal mockFsm = mock(IFoundSetManagerInternal.class);
		doAnswer(invocation -> {
			setRawTenantValueCalled = true;
			lastRawTenantValueSet = invocation.getArgument(0);
			return null;
		}).when(mockFsm).setRawTenantValue(any());

		IApplication client = mock(IApplication.class);
		when(client.getClientInfo()).thenReturn(clientInfo);
		when(client.getFoundSetManager()).thenReturn(mockFsm);
		return client;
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
}
