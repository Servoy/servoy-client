/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2026 Servoy BV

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

package com.servoy.j2db.server.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.util.SortedList;
import com.servoy.j2db.util.UUID;

/**
 * The security of a group ({@link GroupSecurityInfo}): its name, and a clone
 * with its own lists of table and form security.
 */
@SuppressWarnings("nls")
class GroupSecurityInfoTest {
	@Test
	void aCloneHasItsOwnLists() {
		GroupSecurityInfo group = new GroupSecurityInfo("admins");
		List<SecurityInfo> tableInfos = new SortedList<>(2);
		tableInfos.add(new SecurityInfo("name", 3));
		group.tableSecurity.put("crm.orders", tableInfos);
		UUID formUuid = UUID.randomUUID();
		List<SecurityInfo> formInfos = new ArrayList<>();
		formInfos.add(new SecurityInfo("button", 1));
		group.formSecurity.put(formUuid, formInfos);

		GroupSecurityInfo clone = group.clone();
		assertEquals("admins", clone.getName());
		assertNotSame(tableInfos, clone.tableSecurity.get("crm.orders"));
		assertEquals(1, clone.tableSecurity.get("crm.orders").size());
		assertEquals(1, clone.formSecurity.get(formUuid).size());
		clone.tableSecurity.get("crm.orders").add(new SecurityInfo("other", 1));
		assertEquals(1, tableInfos.size(), "the original is not changed");
		assertTrue(clone.formSecurity.containsKey(formUuid));
	}

	@Test
	void anEmptyGroupClonesEmpty() {
		GroupSecurityInfo clone = new GroupSecurityInfo("none").clone();
		assertTrue(clone.tableSecurity.isEmpty() && clone.formSecurity.isEmpty());
		assertNull(clone.tableSecurity.get("x"));
	}
}
