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

package com.servoy.j2db.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.base.query.IQueryConstants;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * The foreign table name of a {@link Relation} for a database, an in memory and
 * another data source, and the encapsulation of a relation where module scope
 * and hide in scripting module scope exclude each other.
 */
@SuppressWarnings("nls")
class RelationNamesAndEncapsulationTest {
	private Relation relation;

	@BeforeEach
	void setUp() throws Exception {
		Solution solution = InMemRepository.newSolution("crm");
		relation = solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "db:/crm/orders",
				"db:/crm/lines", IQueryConstants.INNER_JOIN);
	}

	@Test
	void theForeignTableNameComesFromTheDataSource() {
		assertEquals("lines", relation.getForeignTableName());
		relation.setForeignTableName("items");
		assertEquals("db:/crm/items", relation.getForeignDataSource(), "on the same server");
		relation.setForeignDataSource("mem:cache");
		assertEquals("cache", relation.getForeignTableName());
		relation.setForeignDataSource("other:report");
		assertNull(relation.getForeignTableName());
		relation.setForeignDataSource(null);
		assertNull(relation.getForeignTableName());
	}

	@Test
	void moduleScopeAndHideInScriptingExcludeEachOther() {
		int both = PersistEncapsulation.MODULE_SCOPE | PersistEncapsulation.HIDE_IN_SCRIPTING_MODULE_SCOPE;
		relation.setEncapsulation(PersistEncapsulation.MODULE_SCOPE);
		relation.setEncapsulation(both);
		assertEquals(PersistEncapsulation.HIDE_IN_SCRIPTING_MODULE_SCOPE, relation.getEncapsulation(),
				"the new one wins");
		relation.setEncapsulation(both);
		assertEquals(PersistEncapsulation.MODULE_SCOPE, relation.getEncapsulation(), "and back");
		relation.setEncapsulation(PersistEncapsulation.DEFAULT);
		assertEquals(PersistEncapsulation.DEFAULT, relation.getEncapsulation());
	}
}
