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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.Point;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.dataprocessing.BufferedDataSet;
import com.servoy.j2db.dataprocessing.JSDataSet;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.GraphicalComponent;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.util.PersistIdentifier;

/**
 * The form security of {@link JSSecurity}: the identifiers of a form and its
 * named elements, and security settings that make a form or an element viewable
 * or accessible or not; without settings everything may be used, an unknown
 * form or element may not.
 */
@SuppressWarnings("nls")
class JSSecurityFormAccessTest {
	private Form form;
	private GraphicalComponent title;
	private Context cx;
	private com.servoy.j2db.dataprocessing.InMemFoundSetFixture fixture;
	private JSSecurity security;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Solution solution = com.servoy.j2db.dataprocessing.InMemFoundSetFixture.newSolution("crm");
		form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(300, 200));
		title = form.createNewGraphicalComponent(new Point(0, 0));
		title.setName("title");
		form.createNewGraphicalComponent(new Point(0, 30)); // without a name: not listed
		fixture = new com.servoy.j2db.dataprocessing.InMemFoundSetFixture(solution, cx.initStandardObjects());
		security = new JSSecurity((IApplication) fixture.getFoundSetManager().getApplication());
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
	void theIdentifiersAreTheFormAndItsNamedElements() {
		JSDataSet identifiers = security.js_getFormAndComponentIdentifiers("orders");
		assertEquals(2, identifiers.js_getMaxRowIndex());
		assertEquals(null, identifiers.js_getValue(1, 1), "the form has no name in the list");
		assertEquals(PersistIdentifier.fromPersist(form).toJSONString(), identifiers.js_getValue(1, 2));
		assertEquals("title", identifiers.js_getValue(2, 1));
		assertEquals(PersistIdentifier.fromPersist(title).toJSONString(), identifiers.js_getValue(2, 2));

		JSDataSet uuids = security.js_getElementUUIDs("orders");
		assertEquals(title.getUUID(), uuids.js_getValue(2, 2));
	}

	@Test
	void withoutSettingsEverythingMayBeUsed() {
		assertTrue(security.canView("orders"));
		assertTrue(security.canAccess("orders"));
		assertTrue(security.canView("orders", "title"));
		assertFalse(security.canView("unknown"), "an unknown form");
		assertFalse(security.canView("orders", "unknown"), "an unknown element");
	}

	@Test
	void settingsDecideWhatIsViewableAndAccessible() {
		settings(PersistIdentifier.fromPersist(form).toJSONString(), Integer.valueOf(IRepository.VIEWABLE),
				PersistIdentifier.fromPersist(title).toJSONString(), Integer.valueOf(0));
		assertTrue(security.canView("orders"));
		assertFalse(security.canAccess("orders"), "only viewable");
		assertFalse(security.canView("orders", "title"));
		assertFalse(security.canAccess("orders", "title"));
	}

	@Test
	void aUuidIsAlsoAnIdentifier() {
		settings(title.getUUID(), Integer.valueOf(IRepository.ACCESSIBLE));
		assertTrue(security.canAccess("orders", "title"));
		assertFalse(security.canView("orders", "title"));
	}

	@Test
	void datasetsWithOneColumnOrUnknownIdentifiersChangeNothing() {
		BufferedDataSet oneColumn = new BufferedDataSet(new String[] { "id" }, new int[] { IColumnTypes.TEXT });
		oneColumn.addRow(new Object[] { "x" });
		security.js_setSecuritySettings(oneColumn);
		settings("nodatasource", Integer.valueOf(0));
		assertTrue(security.canView("orders"));
	}
}
