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

package com.servoy.j2db.scripting;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.dataprocessing.IModificationListener;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Menu;
import com.servoy.j2db.persistence.MenuItem;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * The menus of scripting ({@link JSMenu}, {@link JSMenuItem}): a menu is made
 * from its design with its nested items, items are added at a place, found,
 * selected and removed, every change is told to the listeners of the item and
 * its menu, and the permissions of the user decide which items are viewable and
 * enabled.
 */
@SuppressWarnings("nls")
class JSMenuTest {
	private static Menu design() throws Exception {
		Solution solution = InMemRepository.newSolution("crm");
		Menu menu = solution.createNewMenu(DummyValidator.INSTANCE, "main");
		menu.setStyleClass("navbar");
		MenuItem orders = menu.createNewMenuItem("orders");
		orders.setText("Orders");
		orders.setStyleClass("item");
		orders.setIconStyleClass("fa fa-list");
		orders.setToolTipText("all orders");
		orders.setPermissions(new JSONObject(
				"{ sales: " + (MenuItem.VIEWABLE | MenuItem.ENABLED) + ", support: " + MenuItem.VIEWABLE + " }"));
		MenuItem open = orders.createNewMenuItem("open");
		open.setText("Open orders");
		menu.createNewMenuItem("reports").setText("Reports");
		return menu;
	}

	@Test
	void aMenuIsMadeFromItsDesignWithItsNestedItems() throws Exception {
		JSMenu menu = new JSMenu(design(), new String[] { "sales" });
		assertEquals("main", menu.getName());
		assertEquals("navbar", menu.getStyleClass());
		assertEquals(2, menu.getMenuItems().length);
		JSMenuItem orders = menu.getMenuItem("orders");
		assertEquals("Orders", orders.getMenuText());
		assertEquals("item", orders.getStyleClass());
		assertEquals("fa fa-list", orders.getIconStyleClass());
		assertEquals("all orders", orders.getTooltipText());
		assertTrue(orders.getEnabled());
		assertNull(menu.getMenuItem("open"), "a nested item is not a direct item");
		assertEquals("Open orders", menu.findMenuItem("open").getMenuText(), "but it is found");
		assertNull(menu.findMenuItem("missing"));
		assertSame(orders, menu.getMenuItemAt(0));
		assertNull(menu.getMenuItemAt(5));
		assertNull(menu.getMenuItemAt(-1));
		assertNull(menu.getCustomPropertiesDefinition(), "a design menu without custom properties");
		assertTrue(new JSMenu("plain", null).getCustomPropertiesDefinition().isEmpty());
	}

	@Test
	void itemsAreAddedAtAPlaceSelectedAndRemoved() {
		JSMenu menu = new JSMenu("side", null);
		List<String> changes = new ArrayList<>();
		IModificationListener listener = event -> changes.add(event.getName() + "=" + event.getValue());
		menu.addChangeListener(listener);
		JSMenuItem first = menu.addMenuItem("first");
		JSMenuItem zero = menu.addMenuItem("zero", 0);
		assertNull(menu.addMenuItem("far", 5), "not past the end");
		assertArrayEquals(new JSMenuItem[] { zero, first }, menu.getMenuItems());
		JSMenuItem nested = first.addMenuItem("nested");
		assertSame(nested, menu.findMenuItem("nested"));

		assertTrue(menu.selectMenuItemById("first"));
		assertSame(first, menu.getSelectedItem());
		assertFalse(menu.selectMenuItemById("missing"));
		assertNull(menu.getSelectedItem());
		menu.selectMenuItem(zero);
		assertSame(zero, menu.getSelectedItem());
		menu.updateSelectedMenuItem(first);
		assertSame(first, menu.getSelectedItem());

		assertTrue(menu.removeMenuItem("zero"));
		assertFalse(menu.removeMenuItem("zero"));
		// a nested item is found, but only removed from the direct items of the menu,
		// so it stays
		assertFalse(menu.removeMenuItem("nested"));
		assertSame(nested, menu.findMenuItem("nested"));
		assertTrue(first.removeMenuItem("nested"), "its own menu item removes it");
		assertEquals(List.of("first"), List.of(menu.getMenuItems()).stream().map(JSMenu::getName).toList());
		menu.setStyleClass("compact");
		assertTrue(changes.contains("styleclass=compact"), changes.toString());
		assertTrue(changes.size() >= 5, changes.toString());
		assertTrue(menu.removeChangeListener(listener));
		assertFalse(menu.removeChangeListener(listener));
	}

	@Test
	void aChangeOfAnItemIsToldToTheItemAndItsMenu() {
		JSMenu menu = new JSMenu("side", null);
		JSMenuItem item = menu.addMenuItem("item");
		List<String> menuChanges = new ArrayList<>();
		List<String> itemChanges = new ArrayList<>();
		menu.addChangeListener(event -> menuChanges.add(event.getName()));
		item.addChangeListener(event -> itemChanges.add(event.getName()));
		item.setMenuText("Item");
		item.setIconStyleClass("fa");
		item.setTooltipText("tip");
		item.setEnabled(false);
		assertEquals(List.of("menutext", "iconstyleclass", "tooltiptext", "enabled"), itemChanges);
		assertEquals(itemChanges, menuChanges);
		assertEquals("Item", item.getMenuText());
		assertEquals("fa", item.getIconStyleClass());
		assertEquals("tip", item.getTooltipText());
		assertFalse(item.getEnabled());

		item.setCallbackArguments(new Object[] { "a", Integer.valueOf(1) });
		assertArrayEquals(new Object[] { "a", Integer.valueOf(1) }, item.getCallbackArguments());
		item.setCustomProperty("badge", "3");
		assertEquals("3", item.getCustomProperty("badge"));
		assertEquals("3", item.getCustomProperties().get("badge"));
		assertNull(item.getExtraProperty("Navbar", "align"));
		item.setExtraProperty("Navbar", "align", "right");
		assertEquals("right", item.getExtraProperty("Navbar", "align"));
		assertEquals("right", item.getExtraProperties().get("Navbar").get("align"));
	}

	@Test
	void thePermissionsOfTheUserDecideWhatIsViewableAndEnabled() throws Exception {
		Menu design = design();
		JSMenu sales = new JSMenu(design, new String[] { "sales" });
		JSMenuItem orders = sales.getMenuItem("orders");
		assertTrue(orders.hasSecurityFlag(MenuItem.VIEWABLE));
		assertTrue(orders.getEnabledWithSecurity());
		assertEquals(2, sales.getMenuItemsWithSecurity().length, "an item without permissions is for everyone");

		JSMenu support = new JSMenu(design, new String[] { "support" });
		assertTrue(support.getMenuItem("orders").hasSecurityFlag(MenuItem.VIEWABLE));
		assertFalse(support.getMenuItem("orders").getEnabledWithSecurity(), "support may see but not use it");

		JSMenu other = new JSMenu(design, new String[] { "guests" });
		assertFalse(other.getMenuItem("orders").hasSecurityFlag(MenuItem.VIEWABLE));
		assertEquals(1, other.getMenuItemsWithSecurity().length);

		JSMenuItem overridden = other.getMenuItem("orders");
		overridden.setSecurityFlags(MenuItem.VIEWABLE);
		assertTrue(overridden.hasSecurityFlag(MenuItem.VIEWABLE), "flags set in scripting win");
		assertFalse(overridden.hasSecurityFlag(MenuItem.ENABLED));
		overridden.setSecurityFlags(-1);
		assertTrue(overridden.hasSecurityFlag(MenuItem.VIEWABLE), "a negative value is ignored");
	}
}
