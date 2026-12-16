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

package com.servoy.j2db.dataprocessing;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.JSMenu;
import com.servoy.j2db.scripting.JSMenuItem;
import com.servoy.j2db.scripting.SolutionScope;

/**
 * The {@link MenuFoundSet} of a {@link JSMenu}: one {@link MenuItemRecord} per
 * menu item that the user may see, the selection, the events that follow when
 * menu items are added or removed, the values of a record and its related
 * foundset of child items, and the operations that a menu foundset refuses.
 */
@SuppressWarnings("nls")
class MenuFoundSetTest {
	private Context cx;
	private JSMenu menu;
	private MenuFoundSet foundSet;
	private IFoundSetManagerInternal manager;
	private final List<String> registered = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		Scriptable topLevel = cx.initStandardObjects();
		IExecutingEnviroment engine = mock(IExecutingEnviroment.class);
		when(engine.getSolutionScope()).thenReturn(new SolutionScope(topLevel));
		IApplication application = mock(IApplication.class);
		when(application.getScriptEngine()).thenReturn(engine);
		when(application.isEventDispatchThread()).thenReturn(Boolean.TRUE);
		manager = mock(IFoundSetManagerInternal.class);
		when(manager.getApplication()).thenReturn(application);

		menu = new JSMenu("main", null);
		JSMenuItem home = menu.addMenuItem("home");
		home.setMenuText("Home");
		home.setTooltipText("Go home");
		home.setIconStyleClass("fa fa-home");
		JSMenuItem orders = menu.addMenuItem("orders");
		orders.setMenuText("Orders");
		orders.setEnabled(false);
		JSMenuItem hidden = menu.addMenuItem("hidden");
		hidden.setSecurityFlags(0);
		foundSet = new MenuFoundSet(menu, manager);
	}

	@AfterEach
	void tearDown() {
		foundSet.destroy();
		Context.exit();
	}

	@Test
	void everyViewableMenuItemIsARecord() throws Exception {
		assertEquals(2, foundSet.getSize(), "the item without security flags is not viewable");
		assertEquals(2, foundSet.getRowCount());
		assertEquals("menu:main", foundSet.getDataSource().replace("menu:", "menu:"));
		assertEquals("main", foundSet.getName());
		assertNull(foundSet.getRelationName());
		assertSame(manager, foundSet.getFoundSetManager());

		MenuItemRecord home = foundSet.getRecord(0);
		assertEquals("home", home.getValue("itemID"));
		assertEquals("Home", home.getValue("menuText"));
		assertEquals("Go home", home.getValue("tooltipText"));
		assertEquals("fa fa-home", home.getValue("iconStyleClass"));
		assertEquals(Boolean.TRUE, home.getValue("enabled"));
		assertEquals(Boolean.FALSE, foundSet.getRecord(1).getValue("enabled"));
		assertSame(foundSet, home.getValue("foundset"));
		assertNull(foundSet.getRecord(-1));
		assertNull(foundSet.getRecord(2));
		assertSame(foundSet.getRecord(1), foundSet.js_getRecord(2), "the scripting index starts at 1");
		assertSame(foundSet.getRecord(1), foundSet.getElementAt(1));
		assertEquals(2, foundSet.getRecords(0, 10).length);
		assertEquals(1, foundSet.getRecords(1, 5).length);
	}

	@Test
	void aRecordKeepsItsValuesAndIsFoundByItsKey() throws Exception {
		MenuItemRecord home = foundSet.getRecord(0);
		assertTrue(home.has("menuText"));
		assertTrue(home.has("MENUTEXT"), "the names are not case sensitive");
		assertTrue(home.has("foundset"));
		assertFalse(home.has("missing"));
		assertEquals(Scriptable.NOT_FOUND, home.getValue("missing"));
		assertEquals(Scriptable.NOT_FOUND, home.get(0, home));
		assertEquals("Home", home.setValue("menutext", "Start"), "the previous value is returned");
		assertEquals("Start", home.getValue("menuText"));
		assertEquals("Start", home.setValue("menutext", "Start"), "nothing changed");
		assertEquals(1, home.getPK().length);
		assertEquals(home.getPK()[0], home.getKey());
		assertNotEquals(home.getKey(), foundSet.getRecord(1).getKey());
		assertSame(home, foundSet.getRecord(home.getPK()));
		assertNull(foundSet.getRecord(new Object[] { "none" }));
		assertEquals(0, foundSet.getRecordIndex(home));
		assertEquals(1, foundSet.getRecordIndex(foundSet.getRecord(1).getPKHashKey(), 0));
		assertEquals(-1, foundSet.getRecordIndex("no such hash", 0));
		assertTrue(home.toString().startsWith("MenuItemRecord["));
		assertEquals(home, foundSet.getRecord(0));
		assertEquals(home.hashCode(), foundSet.getRecord(0).hashCode());
		assertFalse(home.equals(null));
		assertTrue(java.util.Arrays.asList(home.getIds()).contains("menutext"));
		assertEquals("MenuItemRecord", home.getClassName());
		assertEquals(menu.getName(), foundSet.getName());
		assertEquals(foundSet.getDataSource(), home.getDataSource());
		assertSame(foundSet, home.getFoundset());
		assertSame(foundSet, home.getParentFoundSet());
	}

	@Test
	void aRecordIsNeverEditableOrInTheDatabase() throws Exception {
		MenuItemRecord home = foundSet.getRecord(0);
		assertTrue(home.startEditing());
		assertTrue(home.startEditing(true));
		assertFalse(home.isEditing());
		assertEquals(com.servoy.j2db.dataprocessing.ISaveConstants.STOPPED, home.stopEditing());
		assertTrue(home.existInDataSource());
		assertTrue(home.existInDB());
		assertFalse(home.isFlaggedForDeletion());
		assertFalse(home.isLocked());
		assertNull(home.getException());
		assertNull(home.getRawData());
		assertNull(home.getAsTabSeparated());
		assertNull(home.getRecordMarkers());
		assertFalse(foundSet.isRecordEditable(0));
		assertFalse(foundSet.isCellEditable(0));
	}

	@Test
	void theSelectionStartsOnTheFirstRecordAndCanBeMoved() throws Exception {
		assertEquals(0, foundSet.getSelectedIndex());
		assertSame(foundSet.getRecord(0), foundSet.getSelectedRecord());
		assertTrue(foundSet.setSelectedIndex(1));
		assertEquals(1, foundSet.getSelectedIndex());
		assertSame(foundSet.getRecord(1), foundSet.getSelectedRecord());
		assertEquals(1, foundSet.getSelectedRecords().length);
		assertFalse(foundSet.isMultiSelect());
		assertNotNull(foundSet.getSelectionModel());
	}

	@Test
	void aSelectionListenerCanRefuseAMove() throws Exception {
		List<Integer> seen = new ArrayList<>();
		ISelectionChangeListener refuse = (oldSelection, newSelection) -> {
			seen.add(Integer.valueOf(newSelection.length));
			return false;
		};
		foundSet.addSelectionChangeListener(refuse);
		assertFalse(foundSet.setSelectedIndex(1));
		assertEquals(0, foundSet.getSelectedIndex(), "the selection stays");
		assertFalse(foundSet.setSelectedIndexes(new int[] { 1 }));
		assertEquals(List.of(Integer.valueOf(1), Integer.valueOf(1)), seen);
		foundSet.removeSelectionChangeListener(refuse);
		assertTrue(foundSet.setSelectedIndex(1));
	}

	@Test
	void multiSelectionIsPinnedByTheFormThatNeedsItMost() throws Exception {
		foundSet.setMultiSelect(true);
		assertTrue(foundSet.isMultiSelect());
		assertTrue(foundSet.setSelectedIndexes(new int[] { 0, 1 }));
		assertArrayEquals(new int[] { 0, 1 }, foundSet.getSelectedIndexes());
		assertEquals(2, foundSet.getSelectedRecords().length);

		foundSet.pinMultiSelectIfNeeded(false, "formB", 5);
		assertFalse(foundSet.isMultiSelect(), "a form pins the mode");
		foundSet.setMultiSelect(true);
		assertFalse(foundSet.isMultiSelect(), "a script cannot change a pinned mode");
		foundSet.pinMultiSelectIfNeeded(true, "formC", 1);
		assertTrue(foundSet.isMultiSelect(), "a visible form (lower level) takes over");
		foundSet.pinMultiSelectIfNeeded(false, "formA", 1);
		assertFalse(foundSet.isMultiSelect(), "same level: the lowest name wins");
		foundSet.pinMultiSelectIfNeeded(true, "formZ", 1);
		assertFalse(foundSet.isMultiSelect());
		foundSet.pinMultiSelectIfNeeded(true, "formA", 9);
		foundSet.unpinMultiSelectIfNeeded("formA");
		foundSet.setMultiSelect(true);
		assertTrue(foundSet.isMultiSelect(), "the script may change it again once unpinned");
	}

	@Test
	void addingAndRemovingMenuItemsChangesTheRecordsAndFiresEvents() throws Exception {
		List<FoundSetEvent> events = new ArrayList<>();
		foundSet.addFoundSetEventListener(events::add);

		menu.addMenuItem("reports", 1);
		assertEquals(3, foundSet.getSize());
		assertEquals("reports", foundSet.getRecord(1).getValue("itemID"));
		assertEquals(1, events.size());
		assertEquals(FoundSetEvent.CHANGE_INSERT, events.get(0).getChangeType());
		assertEquals(1, events.get(0).getFirstRow());

		assertTrue(menu.removeMenuItem("reports"));
		assertEquals(2, foundSet.getSize());
		assertEquals(2, events.size());
		assertEquals(FoundSetEvent.CHANGE_DELETE, events.get(1).getChangeType());
		assertEquals("orders", foundSet.getRecord(1).getValue("itemID"));
	}

	@Test
	void aRecordFollowsChangesOfItsMenuItem() throws Exception {
		MenuItemRecord home = foundSet.getRecord(0);
		List<String> changed = new ArrayList<>();
		home.addModificationListener(e -> changed.add(e.getName()));
		menu.getMenuItem("home").setMenuText("Start page");
		assertEquals(List.of("menutext"), changed);
		assertEquals("Start page", home.getValue("menutext"));
		home.removeModificationListener(null);
		home.addModificationListner(e -> changed.add("again"));
		menu.getMenuItem("home").setTooltipText("Back");
		assertTrue(changed.contains("again"));
	}

	@Test
	void theChildItemsOfARecordAreItsRelatedFoundSet() throws Exception {
		JSMenuItem home = menu.getMenuItem("home");
		MenuItemRecord record = foundSet.getRecord(0);
		assertNull(record.getRelatedFoundSet("other_relation"));
		assertNull(record.getRelatedFoundSet(null));
		assertTrue(record.isRelatedFoundSetLoaded(MenuItemRecord.MENUITEM_RELATION_NAME, null));
		assertFalse(record.isRelatedFoundSetLoaded("other_relation", null));
		assertNotNull(home);
		MenuFoundSet children = (MenuFoundSet) record.getRelatedFoundSet(MenuItemRecord.MENUITEM_RELATION_NAME);
		assertNotNull(children);
		assertEquals(MenuItemRecord.MENUITEM_RELATION_NAME, children.getRelationName());
		assertSame(children, record.getRelatedFoundSet(MenuItemRecord.MENUITEM_RELATION_NAME), "created once");
		assertEquals(0, children.getSize());
		record.destroy();
	}

	@Test
	void aMenuFoundSetCannotBeChangedLikeADatabaseFoundSet() throws Exception {
		assertThrows(UnsupportedOperationException.class, () -> foundSet.deleteRecord(0));
		assertThrows(UnsupportedOperationException.class, () -> foundSet.deleteRecord(foundSet.getRecord(0)));
		assertThrows(UnsupportedOperationException.class, () -> foundSet.deleteAllRecords());
		assertThrows(UnsupportedOperationException.class, () -> foundSet.deleteAll());
		assertThrows(UnsupportedOperationException.class, () -> foundSet.deleteAllInternal(null));
		assertThrows(UnsupportedOperationException.class, () -> foundSet.newRecord());
		assertThrows(UnsupportedOperationException.class, () -> foundSet.newRecord(true));
		assertThrows(UnsupportedOperationException.class, () -> foundSet.newRecord(true, true));
		assertThrows(UnsupportedOperationException.class, () -> foundSet.newRecord(0, true));
		assertThrows(UnsupportedOperationException.class, () -> foundSet.duplicateRecord(0, 1));
		assertThrows(UnsupportedOperationException.class, () -> foundSet.duplicateRecord(0, true));
		assertEquals(2, foundSet.getSize());
	}

	@Test
	void theDatabaseOnlyOperationsDoNothing() throws Exception {
		assertFalse(foundSet.isInFindMode());
		assertFalse(foundSet.find());
		assertEquals(0, foundSet.search());
		foundSet.loadAllRecords();
		foundSet.browseAll();
		foundSet.clear();
		foundSet.makeEmpty();
		assertEquals(2, foundSet.getSize());
		assertNull(foundSet.getSort());
		assertNull(foundSet.getQuery());
		assertFalse(foundSet.loadByQuery(null));
		assertNull(foundSet.getRecordToStringDataProviderID());
		assertNull(foundSet.getSQLSheet());
		assertNull(foundSet.getTable());
		assertNull(foundSet.getDataProviderNames(0));
		assertFalse(foundSet.containsDataProvider("menuText"));
		assertNull(foundSet.getDataProviderValue("menuText"));
		assertFalse(foundSet.hadMoreRows());
		assertTrue(foundSet.isValidRelation("x"));
		assertSame(foundSet, foundSet.copy(false));
		assertThrows(UnsupportedOperationException.class, () -> foundSet.copyCurrentRecordFoundSet());
		assertEquals(0, foundSet.getColumnCount());
		assertNull(foundSet.getValueAt(0, 0));
		assertEquals(foundSet.getID(), foundSet.getIDInternal());
	}

	@Test
	void theRecordsCanBeWalkedWithAnIteratorOrACallback() throws Exception {
		List<Object> ids = new ArrayList<>();
		for (com.servoy.j2db.dataprocessing.IRecord record : foundSet) {
			ids.add(record.getValue("itemID"));
		}
		assertEquals(List.of("home", "orders"), ids);

		List<Object> seen = new ArrayList<>();
		Object result = foundSet.forEach((record, index, fs) -> {
			seen.add(index + ":" + record.getValue("itemID"));
			return null;
		});
		assertNull(result);
		assertEquals(List.of("0:home", "1:orders"), seen);
		assertEquals("orders", foundSet.forEach((record, index, fs) -> index == 1 ? record.getValue("itemID") : null));
		assertNotNull(foundSet.get(org.mozilla.javascript.SymbolKey.ITERATOR, null));
		assertTrue(foundSet.has(org.mozilla.javascript.SymbolKey.ITERATOR, null));
		assertEquals(Scriptable.NOT_FOUND, foundSet.get(org.mozilla.javascript.SymbolKey.TO_STRING_TAG, null));
	}

	@Test
	void destroyingTheFoundSetStopsItFollowingTheMenu() throws Exception {
		foundSet.destroy();
		assertEquals(0, foundSet.getSize());
		menu.addMenuItem("late");
		assertEquals(0, foundSet.getSize(), "no longer listening");
	}
}
