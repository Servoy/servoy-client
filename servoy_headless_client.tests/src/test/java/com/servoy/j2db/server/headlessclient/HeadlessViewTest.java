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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The headless view has no UI: the few return values matter because FormController / BasicFormController depend on them.
 */
class HeadlessViewTest
{
	private final HeadlessView view = new HeadlessView();

	@Test
	void stopUIEditingMustAllowFormControllerToContinue()
	{
		assertTrue(view.stopUIEditing(true));
		assertTrue(view.stopUIEditing(false));
	}

	@Test
	void neverEditingAndNeverShowingMoreThanOneRecord()
	{
		assertFalse(view.isEditing());
		assertFalse(view.editCellAt(3));
		assertFalse(view.isDisplayingMoreThanOneRecord());
	}

	@Test
	void noVisibleRectAndNoRowBackgroundScript()
	{
		view.setVisibleRect(new java.awt.Rectangle(1, 2, 3, 4));
		view.setRowBGColorScript("script", java.util.List.of());
		assertNull(view.getVisibleRect());
		assertNull(view.getRowBGColorScript());
		assertNull(view.getRowBGColorArgs());
	}
}
