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

package com.servoy.j2db.scripting.solutionmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IFormManagerInternal;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * The {@link JSTabPanel} and {@link JSTab} that a {@link JSForm} creates: tabs
 * that show other forms, found by name, listed and removed, and the properties
 * of the tab panel and of a tab.
 */
@SuppressWarnings("nls")
class JSTabPanelTest {
	private JSForm parent;
	private JSForm child;
	private JSForm otherChild;
	private JSTabPanel tabPanel;

	@BeforeEach
	void setUp() throws Exception {
		Solution solution = InMemRepository.newSolution("crm");
		solution.createNewForm(DummyValidator.INSTANCE, null, "parent", "db:/crm/orders", false,
				new Dimension(400, 300));
		solution.createNewForm(DummyValidator.INSTANCE, null, "child", "db:/crm/lines", false, new Dimension(400, 300));
		solution.createNewForm(DummyValidator.INSTANCE, null, "other", "db:/crm/lines", false, new Dimension(400, 300));
		FlattenedSolution flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		// a proxy: Mockito cannot mock this interface, it extends JDK interfaces
		IFormManagerInternal formManager = (IFormManagerInternal) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { IFormManagerInternal.class }, (proxy, method, args) -> {
					if (method.getReturnType() == List.class)
						return List.of();
					return method.getReturnType() == boolean.class ? Boolean.TRUE : null;
				});
		IApplication application = mock(IApplication.class);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		when(application.getFormManager()).thenReturn(formManager);
		IExecutingEnviroment engine = mock(IExecutingEnviroment.class);
		when(engine.getSolutionModifier()).thenReturn(new JSSolutionModel(application));
		when(application.getScriptEngine()).thenReturn(engine);
		parent = new JSForm(application, flattened.getForm("parent"), false);
		child = new JSForm(application, flattened.getForm("child"), false);
		otherChild = new JSForm(application, flattened.getForm("other"), false);
		tabPanel = parent.newTabPanel("tabs", 10, 20, 300, 200);
	}

	@Test
	void tabsAreAddedFoundListedAndRemoved() throws Exception {
		JSTab first = tabPanel.newTab("first", "First", child);
		tabPanel.newTab("second", "Second", otherChild);
		assertEquals("first", first.getName());
		assertEquals("First", first.getText());
		assertEquals("child", first.getContainsForm().getName());
		assertEquals("first", tabPanel.getTab("first").getName());
		assertNull(tabPanel.getTab("missing"));
		assertNull(tabPanel.getTab(null));
		assertEquals(2, tabPanel.getTabs().length);
		assertTrue(tabPanel.toString().contains("tabs"));

		tabPanel.removeTab("first");
		tabPanel.removeTab("first");
		tabPanel.removeTab(null);
		assertEquals(1, tabPanel.getTabs().length);
		assertEquals("second", tabPanel.getTabs()[0].getName());
		assertNotNull(tabPanel.getSupportChild());
	}

	@Test
	void aTabWithAnUnknownRelationIsNotCreated() throws Exception {
		assertNull(tabPanel.newTab("related", "Related", child, "missing_relation"));
		assertEquals(0, tabPanel.getTabs().length);
		assertNotNull(tabPanel.newTab("related", "Related", child, Integer.valueOf(3)),
				"an argument that is no relation gives an unrelated tab");
		assertEquals(1, tabPanel.getTabs().length);
		assertNull(tabPanel.getTabs()[0].getRelationName());
	}

	@Test
	void thePropertiesOfATabAreWritten() throws Exception {
		JSTab tab = tabPanel.newTab("first", "First", child);
		tab.setText("Changed");
		tab.setToolTipText("a tip");
		tab.setForeground("#ff0000");
		tab.setMnemonic("C");
		tab.setX(5);
		tab.setY(6);
		tab.setContainsForm(otherChild);
		tab.setRelationName("rel");
		assertEquals("Changed", tab.getText());
		assertEquals("a tip", tab.getToolTipText());
		assertEquals("#ff0000", tab.getForeground());
		assertEquals("C", tab.getMnemonic());
		assertEquals(5, tab.getX());
		assertEquals(6, tab.getY());
		assertEquals("other", tab.getContainsForm().getName());
		assertEquals("rel", tab.getRelationName());
		assertTrue(tab.toString().contains("first"));

		tab.setName("renamed");
		assertEquals("renamed", tab.getName());
		tab.setContainsForm(null);
		assertNull(tab.getContainsForm());
		assertNull(tab.getImageMedia());
	}

	@Test
	void thePropertiesOfTheTabPanelAreWritten() throws Exception {
		tabPanel.setScrollTabs(true);
		tabPanel.setTabOrientation(3);
		tabPanel.setTabSeq(7);
		assertTrue(tabPanel.getScrollTabs());
		assertEquals(3, tabPanel.getTabOrientation());
		assertEquals(7, tabPanel.getTabSeq());
	}
}
