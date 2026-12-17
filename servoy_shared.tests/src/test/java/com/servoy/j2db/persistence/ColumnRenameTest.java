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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.query.ColumnType;

/**
 * Renaming a {@link Column} while its table is made: a new column gets the new
 * sql name, also shortened, a column of the database keeps its name, a name
 * that a column of the table already has is refused, the data provider id is
 * normalized and checked, and a name that the validator refuses is remembered
 * with its message.
 */
@SuppressWarnings("nls")
class ColumnRenameTest {
	private Table table;
	private final List<IColumn> changed = new ArrayList<>();

	@BeforeEach
	void setUp() {
		table = new Table("crm", "orders", true, ITable.TABLE, null, null);
		table.addIColumnListener(new IItemChangeListener<IColumn>() {
			public void itemCreated(IColumn item) {
			}

			public void itemRemoved(IColumn item) {
			}

			public void itemChanged(IColumn item) {
				changed.add(item);
			}

			public void itemChanged(java.util.Collection<IColumn> items) {
				changed.addAll(items);
			}
		});
	}

	private Column column(String name, boolean existInDB) {
		Column column = new Column(table, name, ColumnType.getInstance(Types.VARCHAR, 10, 0), existInDB);
		table.addColumn(column);
		return column;
	}

	@Test
	void aNewColumnGetsTheNewName() throws Exception {
		Column column = column("amount", false);
		changed.clear();
		column.updateName(DummyValidator.INSTANCE, "total");
		assertEquals("total", column.getSQLName());
		assertSame(column, table.getColumn("total"));
		assertNull(table.getColumn("amount"));
		assertTrue(!changed.isEmpty() && changed.stream().allMatch(item -> item == column),
				"the listeners hear of the renamed column");
	}

	@Test
	void aLongNameIsShortened() throws Exception {
		Column column = column("amount", false);
		String longName = "a".repeat(Column.MAX_SQL_OBJECT_NAME_LENGTH + 10);
		column.updateName(DummyValidator.INSTANCE, longName);
		assertEquals(Column.MAX_SQL_OBJECT_NAME_LENGTH, column.getSQLName().length());
	}

	@Test
	void aColumnOfTheDatabaseKeepsItsName() throws Exception {
		Column column = column("amount", true);
		changed.clear();
		column.updateName(DummyValidator.INSTANCE, "total");
		assertEquals("amount", column.getSQLName());
		assertTrue(changed.isEmpty());
	}

	@Test
	void aNameThatIsUsedIsRefused() {
		Column column = column("amount", false);
		column("total", false);
		RepositoryException e = assertThrows(RepositoryException.class,
				() -> column.updateName(DummyValidator.INSTANCE, "total"));
		assertTrue(e.getMessage().contains("total already exists"), e.getMessage());
		assertEquals("amount", column.getSQLName(), "the old name stays");
	}

	@Test
	void theDataProviderIdIsNormalizedAndChecked() throws Exception {
		Column column = column("amount", true);
		column("total", true);
		changed.clear();
		column.updateDataProviderID(DummyValidator.INSTANCE, "Amount Paid");
		assertEquals("amount_paid", column.getDataProviderID());
		assertEquals(List.of(column), changed);
		assertThrows(RepositoryException.class, () -> column.updateDataProviderID(DummyValidator.INSTANCE, "total"));
		column.updateDataProviderID(DummyValidator.INSTANCE, "amount_paid");
		assertEquals("amount_paid", column.getDataProviderID(), "its own id again is fine");
	}

	@Test
	void aBadNameIsRememberedWithItsMessage() {
		Column column = column("select", true);
		int[] checks = { 0 };
		IValidateName refusing = (name, skip, context, sqlRelated) -> {
			checks[0]++;
			throw new NamevalidationException(List.of("reserved word ", name));
		};
		assertTrue(column.hasBadNaming(refusing, false));
		assertEquals("reserved word select", column.getNote());
		assertTrue(column.hasBadNaming(refusing, false));
		assertEquals(1, checks[0], "checked once");

		Column fine = column("amount", true);
		assertFalse(fine.hasBadNaming(DummyValidator.INSTANCE, false));
		assertNull(fine.getNote());
	}
}
