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
package com.servoy.j2db.server.headlessclient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.FormController;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.persistence.Form;

class DummyMainContainerTest
{
	private final IApplication application = mock(IApplication.class);

	@Test
	void containerNameIsNullForMainWindowAndSetForNamedContainer()
	{
		assertNull(new DummyMainContainer(application).getContainerName());
		assertEquals("dlg", new DummyMainContainer(application, "dlg").getContainerName());
	}

	@Test
	void currentFormFollowsController()
	{
		DummyMainContainer container = new DummyMainContainer(application);
		assertNull(container.getController());
		assertNull(container.getCurrentForm());

		Form form = mock(Form.class);
		FormController controller = mock(FormController.class);
		when(controller.getForm()).thenReturn(form);
		container.setController(controller);

		assertSame(controller, container.getController());
		assertSame(form, container.getCurrentForm());
	}

	@Test
	void setControllerWithRunnablesSetsController()
	{
		DummyMainContainer container = new DummyMainContainer(application);
		FormController controller = mock(FormController.class);
		container.setController(controller, new java.util.ArrayList<>());
		assertSame(controller, container.getController());
	}

	@Test
	void flushCachedItemsClearsControllerAndHistory()
	{
		DummyMainContainer container = new DummyMainContainer(application);
		container.setController(mock(FormController.class));
		assertNotNull(container.getHistory());

		container.flushCachedItems();

		assertNull(container.getController());
		assertTrue(container.getHistory().getLength() == 0);
	}

	@Test
	void historyIsCreatedOnceAndReused()
	{
		DummyMainContainer container = new DummyMainContainer(application);
		assertSame(container.getHistory(), container.getHistory());
	}

	@Test
	void flushCachedItemsWithoutHistoryOnlyClearsController()
	{
		DummyMainContainer container = new DummyMainContainer(application);
		container.setController(mock(FormController.class));
		container.flushCachedItems();
		assertNull(container.getController());
	}

	@Test
	void visualPropertiesAreNotKept()
	{
		DummyMainContainer container = new DummyMainContainer(application);
		container.setComponentVisible(true);
		container.setComponentEnabled(true);
		container.setOpaque(true);
		container.setName("x");
		assertEquals(false, container.isVisible());
		assertEquals(false, container.isEnabled());
		assertEquals(false, container.isOpaque());
		assertNull(container.getName());
		assertNull(container.getNavigator());
		assertNull(container.setNavigator(null));
		assertNull(container.getComponentIterator());
		assertNull(container.getSize());
		assertNull(container.getLocation());
		assertNull(container.getToolTipText());
	}
}
