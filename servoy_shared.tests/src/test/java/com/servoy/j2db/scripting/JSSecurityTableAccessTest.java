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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.EditRecordList;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.dataprocessing.JSDataSet;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.ColumnType;

/**
 * The table security of {@link JSSecurity#js_setSecuritySettings}: a
 * server.table identifier gives the access to that table, which the edit record
 * list then checks; a table of an unknown server, an unknown table or a table
 * without a pk gets no setting, and new settings replace the old ones.
 */
@SuppressWarnings("nls")
class JSSecurityTableAccessTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private JSSecurity security;
	private EditRecordList editRecordList;
	private Table orders;
	private Table notes;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = InMemFoundSetFixture.newSolution("crm");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		IApplication application = (IApplication) fixture.getFoundSetManager().getApplication();
		security = new JSSecurity(application);
		editRecordList = fixture.getFoundSetManager().getEditRecordList();

		orders = new Table("crm", "orders", true, ITable.TABLE, null, null);
		Column id = new Column(orders, "id", ColumnType.getInstance(IColumnTypes.INTEGER, 0, 0), true);
		id.setDatabasePK(true);
		orders.addColumn(id);
		notes = new Table("crm", "notes", true, ITable.TABLE, null, null);
		notes.addColumn(new Column(notes, "text", ColumnType.getInstance(IColumnTypes.TEXT, 50, 0), true));
		IServer crm = mock(IServer.class);
		when(crm.getTable("orders")).thenReturn(orders);
		when(crm.getTable("notes")).thenReturn(notes);
		solution.getServerProxies().put("crm", crm);
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private void settings(Object... identifiersAndAccess) {
		BufferedDataSet set = new BufferedDataSet(new String[] { "id", "access" },
				new int[] { IColumnTypes.TEXT, IColumnTypes.INTEGER });
		for (int i = 0; i < identifiersAndAccess.length; i += 2) {
			set.addRow(new Object[] { identifiersAndAccess[i], identifiersAndAccess[i + 1] });
		}
		security.js_setSecuritySettings(new JSDataSet(set));
	}

	@Test
	void aServerAndTableIdentifierGivesTheAccessToThatTable() {
		settings("crm.orders", Integer.valueOf(IRepository.READ | IRepository.INSERT));
		assertTrue(editRecordList.hasAccess(orders, IRepository.READ));
		assertTrue(editRecordList.hasAccess(orders, IRepository.INSERT));
		assertFalse(editRecordList.hasAccess(orders, IRepository.UPDATE));
		assertFalse(editRecordList.hasAccess(orders, IRepository.DELETE));
	}

	@Test
	void newSettingsReplaceTheOldOnes() {
		settings("crm.orders", Integer.valueOf(IRepository.READ));
		assertFalse(editRecordList.hasAccess(orders, IRepository.UPDATE));
		settings("crm.orders", Integer.valueOf(IRepository.READ | IRepository.UPDATE));
		assertTrue(editRecordList.hasAccess(orders, IRepository.UPDATE),
				"the cached access of the edit record list was cleared");
	}

	@Test
	void anUnknownServerTableOrATableWithoutPkGetsNoSetting() {
		settings("other.orders", Integer.valueOf(0), "crm.missing", Integer.valueOf(0), "crm.notes", Integer.valueOf(0),
				"crm.orders.id", Integer.valueOf(0));
		assertTrue(editRecordList.hasAccess(orders, IRepository.UPDATE), "none of them reached the orders table");
	}

	@Test
	void withoutATableOnlyReadingIsAllowed() {
		assertTrue(editRecordList.hasAccess(null, IRepository.READ));
		assertFalse(editRecordList.hasAccess(null, IRepository.INSERT));
		assertFalse(editRecordList.hasAccess(null, IRepository.DELETE));
	}
}
