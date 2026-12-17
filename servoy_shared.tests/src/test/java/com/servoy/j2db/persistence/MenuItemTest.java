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

import java.util.Map;

import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.testutils.InMemRepository;

/**
 * A {@link MenuItem} of a solution menu: its texts and styles, permissions,
 * extra properties per category, the values of custom properties, nested items
 * and its name, also renamed through a validator.
 */
@SuppressWarnings("nls")
class MenuItemTest {
	private Solution solution;
	private Menu menu;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		menu = solution.createNewMenu(DummyValidator.INSTANCE, "main");
	}

	@Test
	void anItemKeepsItsTextsAndStyles() throws Exception {
		MenuItem item = menu.createNewMenuItem("orders");
		item.setText("Orders");
		item.setToolTipText("all orders");
		item.setStyleClass("menu-orders");
		item.setIconStyleClass("fa fa-list");
		item.setEnabled(false);
		assertEquals("orders", item.getName());
		assertEquals("Orders", item.getText());
		assertEquals("all orders", item.getToolTipText());
		assertEquals("menu-orders", item.getStyleClass());
		assertEquals("fa fa-list", item.getIconStyleClass());
		assertFalse(item.getEnabled());
		assertEquals("orders", item.toString());
		assertEquals("untitled", menu.createNewMenuItem(null).getName());
	}

	@Test
	void itemsCanBeNested() throws Exception {
		MenuItem item = menu.createNewMenuItem("reports");
		MenuItem sub = item.createNewMenuItem("monthly");
		assertSame(item, sub.getParent());
		assertTrue(item.getAllObjectsAsList().contains(sub));
		assertEquals("untitled", item.createNewMenuItem(null).getName());
	}

	@Test
	void permissionsAndExtraProperties() throws Exception {
		MenuItem item = menu.createNewMenuItem("orders");
		JSONObject permissions = new JSONObject("{admin: 3}");
		item.setPermissions(permissions);
		assertEquals(3, item.getPermissions().getInt("admin"));
		assertNull(item.getExtraProperties());
		item.putExtraProperty("Navbar", "isActive", Boolean.TRUE);
		item.putExtraProperty("Sidenav", "badge", "new");
		assertEquals(Boolean.TRUE, item.getExtraProperty("Navbar", "isActive"));
		assertNull(item.getExtraProperty("Navbar", "missing"));
		Map<String, Map<String, Object>> extra = item.getExtraProperties();
		assertEquals("new", extra.get("Sidenav").get("badge"));
	}

	@Test
	void theValuesOfCustomProperties() throws Exception {
		MenuItem item = menu.createNewMenuItem("orders");
		assertTrue(item.getCustomPropertiesValues().isEmpty());
		assertNull(item.putCustomPropertyValue("color", "red"));
		assertEquals("red", item.getCustomPropertyValue("color"));
		assertEquals(Map.of("color", "red"), Map.copyOf(item.getCustomPropertiesValues()));
		assertNull(item.putCustomPropertyValue(null, "x"));
		assertNull(item.getCustomPropertyValue(null));
	}

	@Test
	void anItemIsRenamedThroughAValidator() throws Exception {
		MenuItem item = menu.createNewMenuItem("orders");
		item.updateName(DummyValidator.INSTANCE, "sales");
		assertEquals("sales", item.getName());
		item.updateName(DummyValidator.INSTANCE, "deals", new ValidatorSearchContext(IRepository.MENU_ITEMS));
		assertEquals("deals", item.getName());
		IValidateName refusing = (name, skip, context, sqlRelated) -> {
			throw new RepositoryException("taken");
		};
		assertThrows(RepositoryException.class, () -> item.updateName(refusing, "other"));
		assertEquals("deals", item.getName());
	}
}
