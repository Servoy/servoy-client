/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2024 Servoy BV

 This program is free software; you can redistribute it and/or modify it under
 the terms of the GNU Affero General Public License as published by the Free
 Software Foundation; either version 3 of the License, or (at your option) any
 later version.

 This program is distributed in the hope that it will be useful, but WITHOUT
 ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 FOR A PARTICULAR PURPOSE. See the GNU Affero General Public License for more details.

 You should have received a copy of the GNU Affero General Public License along
 with this program; if not, see http://www.gnu.org/licenses or write to the Free
 Software Foundation,Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301
 */

package com.servoy.j2db.scripting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.ClientInfo;
import com.servoy.j2db.dataprocessing.IDataSet;
import com.servoy.j2db.dataprocessing.JSDataSet;
import com.servoy.j2db.server.shared.IUserManager;
import com.servoy.j2db.util.ServoyException;

/**
 * The {@link JSSecurity} object of a solution ("security"): the users and
 * permissions it reads and changes through the user manager of the client, the
 * check of a password, and what it answers when the user manager is not
 * available or refuses.
 */
@SuppressWarnings("nls")
class JSSecurityTest {
	private IApplication application;
	private IUserManager userManager;
	private ClientInfo clientInfo;
	private JSSecurity security;

	@BeforeEach
	void setUp() throws Exception {
		application = mock(IApplication.class);
		userManager = mock(IUserManager.class);
		clientInfo = new ClientInfo();
		when(application.getUserManager()).thenReturn(userManager);
		when(application.getClientInfo()).thenReturn(clientInfo);
		when(application.getClientID()).thenReturn("client1");
		when(application.getScriptEngine()).thenReturn(mock(IExecutingEnviroment.class));
		when(application.getUserUID()).thenReturn("uid-1");
		security = new JSSecurity(application);
	}

	@Test
	void theClientAndTheCurrentUserAreAnswered() throws Exception {
		assertEquals("client1", security.js_getClientID());
		assertEquals("uid-1", security.js_getUserUID());
		when(userManager.getUserUID("client1", "other")).thenReturn("uid-2");
		assertEquals("uid-2", security.js_getUserUID("other"));
		assertEquals("uid-1", security.js_getUserUID(""), "an empty name is the current user");
		assertEquals("uid-2", security.js_getUserId(new Object[] { "other" }));
		assertEquals("uid-1", security.js_getUserId(new Object[0]));
		assertNull(security.js_getUserId(new Object[] { Integer.valueOf(3) }));
		assertFalse(security.setUserName("x"));
		assertEquals(System.getProperty("user.name"), security.js_getSystemUserName());
		assertTrue(security.toString().length() > 0);
	}

	@Test
	void aFailingUserManagerGivesNull() throws Exception {
		when(userManager.getUserUID("client1", "broken")).thenThrow(new ServoyException(0));
		assertNull(security.js_getUserUID("broken"));
	}

	@Test
	void theUserNameIsLookedUpOnceForTheCurrentUser() throws Exception {
		when(userManager.getUserName("client1", "uid-1")).thenReturn("alice");
		when(userManager.getUserName("client1", "42")).thenReturn("bob");
		assertEquals("bob", security.js_getUserName(Integer.valueOf(42)), "a number is turned into a uid text");
		assertEquals("bob", security.js_getUserName("42"));

		assertNull(clientInfo.getUserName());
		assertEquals("alice", security.getUserName());
		assertEquals("alice", clientInfo.getUserName(), "kept for the next call");
	}

	@Test
	void thePermissionsOfTheCurrentUserComeFromTheClientInfo() throws Exception {
		clientInfo.setUserUid("uid-1");
		clientInfo.setUserGroups(new String[] { "Administrators", "Users" });
		when(userManager.getGroupId("client1", "Administrators")).thenReturn(1);
		when(userManager.getGroupId("client1", "Users")).thenReturn(2);

		JSDataSet permissions = security.js_getUserPermissions();
		assertEquals(2, permissions.js_getMaxRowIndex());
		assertEquals("Administrators", permissions.js_getValue(1, 2));
		assertEquals(Integer.valueOf(2), permissions.js_getValue(2, 1));
		assertEquals("group_name", permissions.js_getColumnName(2));

		assertTrue(security.js_hasPermission("Users"));
		assertFalse(security.js_hasPermission("Nobody"));
		assertTrue(security.js_isUserMemberOfGroup("Users"));
		assertEquals(2, security.js_getUserGroups().js_getMaxRowIndex());
		assertTrue(security.js_hasPermission("Users", "uid-1"));
		assertTrue(security.js_isUserMemberOfGroup("Users", "uid-1"));
	}

	@Test
	void thePermissionsOfAnotherUserComeFromTheUserManager() throws Exception {
		when(userManager.getUserGroups("client1", "uid-2")).thenReturn(new String[] { "Sales" });
		when(userManager.getGroupId("client1", "Sales")).thenReturn(5);
		JSDataSet permissions = security.js_getPermissions("uid-2");
		assertEquals(1, permissions.js_getMaxRowIndex());
		assertEquals("Sales", permissions.js_getValue(1, 2));
		assertTrue(security.js_hasPermission("Sales", "uid-2"));
		assertFalse(security.js_hasPermission("Admin", "uid-2"));
		assertNull(security.js_getPermissions((Object) null));
		assertEquals(1, security.js_getUserGroups("uid-2").js_getMaxRowIndex());
	}

	@Test
	void withoutALoggedInUserThereAreNoPermissions() throws Exception {
		when(application.getUserUID()).thenReturn(null);
		assertFalse(security.js_hasPermission("Users"));
		assertNotNull(security.js_getUserPermissions(), "an empty answer with the login error");
	}

	@Test
	void usersAndPermissionsAreListed() throws Exception {
		IDataSet users = new BufferedDataSet(new String[] { "id", "name" }, new java.util.ArrayList<>());
		users.addRow(new Object[] { "u1", "alice" });
		when(userManager.getUsers("client1")).thenReturn(users);
		IDataSet byGroup = new BufferedDataSet(new String[] { "id", "name" }, new java.util.ArrayList<>());
		when(userManager.getUsersByGroup("client1", "Sales")).thenReturn(byGroup);
		IDataSet groups = new BufferedDataSet(new String[] { "id", "name" }, new java.util.ArrayList<>());
		groups.addRow(new Object[] { Integer.valueOf(1), "Administrators" });
		when(userManager.getGroups("client1")).thenReturn(groups);

		assertEquals(1, security.js_getUsers().js_getMaxRowIndex());
		assertEquals(0, security.js_getUsers("Sales").js_getMaxRowIndex());
		assertEquals(1, security.js_getUsers("").js_getMaxRowIndex(), "an empty group is all users");
		assertEquals(1, security.js_getPermissions().js_getMaxRowIndex());
		assertEquals(1, security.js_getGroups().js_getMaxRowIndex());

		when(userManager.getUsers("client1")).thenReturn(null);
		assertEquals(0, security.js_getUsers().js_getMaxRowIndex());
	}

	@Test
	void usersAreCreatedOnlyWhenTheNameAndUidAreFree() throws Exception {
		assertNull(security.js_createUser(null, "pw"));
		assertNull(security.js_createUser("", "pw"));
		assertNull(security.js_createUser("name", ""));

		when(userManager.getUserIdByUserName("client1", "taken")).thenReturn(7);
		assertNull(security.js_createUser("taken", "pw"), "the name is used");

		when(userManager.getUserIdByUserName("client1", "newuser")).thenReturn(-1);
		when(userManager.getUserName("client1", "wanted-uid")).thenReturn("someone");
		assertNull(security.js_createUser("newuser", "pw", "wanted-uid"), "the uid is used");

		when(userManager.getUserName("client1", "free-uid")).thenReturn(null);
		when(userManager.createUser("client1", "newuser", "pw", "free-uid", false)).thenReturn(11);
		when(userManager.getUserUID("client1", 11)).thenReturn("free-uid");
		assertEquals("free-uid", security.js_createUser("newuser", "pw", "free-uid"));

		when(userManager.createUser("client1", "second", "pw", null, false)).thenReturn(-1);
		when(userManager.getUserIdByUserName("client1", "second")).thenReturn(-1);
		assertNull(security.js_createUser("second", "pw"), "the user manager could not create it");
	}

	@Test
	void usersAreChangedAndRemovedThroughTheUserManager() throws Exception {
		when(userManager.setPassword("client1", "uid-1", "new", true)).thenReturn(Boolean.TRUE);
		assertTrue(security.js_setPassword("uid-1", "new"));
		assertFalse(security.js_setPassword(null, "new"));
		when(userManager.setUserUID("client1", "uid-1", "uid-9")).thenReturn(Boolean.TRUE);
		assertTrue(security.js_setUserUID("uid-1", "uid-9"));
		security.js_setUserId("uid-1", "uid-9");
		assertFalse(security.js_setUserUID(null, "uid-9"));
		when(userManager.checkPasswordForUserUID("client1", "uid-1", "secret")).thenReturn(Boolean.TRUE);
		assertTrue(security.js_checkPassword("uid-1", "secret"));
		assertFalse(security.js_checkPassword("uid-1", "wrong"));
		assertFalse(security.js_checkPassword(null, "secret"));
		when(userManager.deleteUser("client1", "uid-1")).thenReturn(Boolean.TRUE);
		assertTrue(security.js_deleteUser("uid-1"));
		assertFalse(security.js_deleteUser(null));
		when(userManager.changeUserName("client1", "uid-1", "carol")).thenReturn(Boolean.TRUE);
		assertTrue(security.js_changeUserName("uid-1", "carol"));
		assertFalse(security.js_changeUserName("uid-1", ""));
		assertFalse(security.js_changeUserName(null, "carol"));
	}

	@Test
	void anErrorOfTheUserManagerIsReportedAndGivesFalse() throws Exception {
		when(userManager.setPassword(anyString(), anyString(), anyString(), anyBoolean()))
				.thenThrow(new ServoyException(0));
		assertFalse(security.js_setPassword("uid-1", "new"));
		when(userManager.deleteUser(anyString(), anyString())).thenThrow(new ServoyException(0));
		assertFalse(security.js_deleteUser("uid-1"));
		when(userManager.changeUserName(anyString(), anyString(), anyString())).thenThrow(new ServoyException(0));
		assertFalse(security.js_changeUserName("uid-1", "carol"));
		when(userManager.checkPasswordForUserUID(anyString(), anyString(), anyString()))
				.thenThrow(new ServoyException(0));
		assertFalse(security.js_checkPassword("uid-1", "x"));
		when(userManager.setUserUID(anyString(), anyString(), anyString())).thenThrow(new ServoyException(0));
		assertFalse(security.js_setUserUID("uid-1", "x"));
	}

	@Test
	void permissionsAreGivenAndTakenByNameOrNumber() throws Exception {
		when(userManager.getUserIdByUID("client1", "uid-1")).thenReturn(3);
		when(userManager.getGroupId("client1", "Sales")).thenReturn(5);
		when(userManager.addUserToGroup("client1", 3, 5)).thenReturn(Boolean.TRUE);
		when(userManager.removeUserFromGroup("client1", 3, 5)).thenReturn(Boolean.TRUE);

		assertTrue(security.js_addPermissionToUser("uid-1", "Sales"));
		assertTrue(security.js_addPermissionToUser("uid-1", Integer.valueOf(5)));
		assertTrue(security.js_addUserToGroup("uid-1", "Sales"));
		assertTrue(security.js_removePermissionFromUser("uid-1", "Sales"));
		assertTrue(security.js_removePermissionFromUser("uid-1", Integer.valueOf(5)));
		assertTrue(security.js_removeUserFromGroup("uid-1", "Sales"));
		assertFalse(security.js_addPermissionToUser(null, "Sales"));
		assertFalse(security.js_addPermissionToUser("uid-1", null));
		assertFalse(security.js_removePermissionFromUser(null, "Sales"));
		assertFalse(security.js_removePermissionFromUser("uid-1", null));

		when(userManager.getUserIdByUID("client1", "ghost")).thenReturn(-1);
		assertFalse(security.js_addPermissionToUser("ghost", "Sales"), "no such user");
		assertFalse(security.js_removePermissionFromUser("ghost", "Sales"));
	}

	@Test
	void groupsAreCreatedRenamedAndDeletedExceptTheAdministrators() throws Exception {
		when(userManager.createGroup("client1", "Sales")).thenReturn(4);
		assertEquals("Sales", security.js_createGroup("Sales"));
		when(userManager.createGroup("client1", "Broken")).thenReturn(-1);
		assertNull(security.js_createGroup("Broken"));

		when(userManager.getGroupId("client1", "Sales")).thenReturn(4);
		when(userManager.deleteGroup("client1", 4)).thenReturn(Boolean.TRUE);
		assertTrue(security.js_deleteGroup("Sales"));
		assertTrue(security.js_deleteGroup(Integer.valueOf(4)));
		assertFalse(security.js_deleteGroup(null));

		when(userManager.changeGroupName("client1", 4, "Marketing")).thenReturn(Boolean.TRUE);
		assertTrue(security.js_changeGroupName("Sales", "Marketing"));
		assertTrue(security.js_changeGroupName(Integer.valueOf(4), "Marketing"));
		assertFalse(security.js_changeGroupName(null, "Marketing"));
		assertFalse(security.js_changeGroupName("Sales", ""));
		assertFalse(security.js_changeGroupName("Sales", com.servoy.j2db.persistence.IRepository.ADMIN_GROUP),
				"the admin group name cannot be taken");
		assertFalse(security.js_changeGroupName(com.servoy.j2db.persistence.IRepository.ADMIN_GROUP, "Other"),
				"the admin group cannot be renamed");

		doThrow(new ServoyException(0)).when(userManager).getGroupId(anyString(), eq("Gone"));
		assertFalse(security.js_deleteGroup("Gone"));
	}

	@Test
	void theTenantValueIsKeptByTheFoundSetManager() throws Exception {
		com.servoy.j2db.dataprocessing.IFoundSetManagerInternal fsm = mock(
				com.servoy.j2db.dataprocessing.IFoundSetManagerInternal.class);
		com.servoy.j2db.FlattenedSolution fs = new com.servoy.j2db.FlattenedSolution();
		when(application.getFoundSetManager()).thenReturn(fsm);
		when(application.getFlattenedSolution()).thenReturn(fs);
		when(fsm.getTenantValue()).thenReturn(new Object[] { "acme" });
		assertEquals("acme", security.getTenantValue()[0]);
		security.setTenantValue("acme");
	}
}
