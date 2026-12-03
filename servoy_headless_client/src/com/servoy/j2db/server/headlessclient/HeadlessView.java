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

import java.awt.Rectangle;
import java.util.List;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.IView;
import com.servoy.j2db.dataprocessing.IFoundSetInternal;

/**
 * The (fake) view of a headless form. FormController needs a non null view (executeFunction ignores all calls while the view is null),
 * but it has no UI: all methods are no-ops, and nothing is ever being edited or displayed.
 *
 * @author jcompagner
 */
public class HeadlessView implements IView
{
	@Override
	public void setModel(IFoundSetInternal fs)
	{
	}

	@Override
	public void start(IApplication app)
	{
	}

	@Override
	public void stop()
	{
	}

	@Override
	public boolean editCellAt(int row)
	{
		return false;
	}

	@Override
	public boolean stopUIEditing(boolean looseFocus)
	{
		return true; // nothing to stop, must be true else FormController.stopUIEditing refuses to continue
	}

	@Override
	public boolean isEditing()
	{
		return false; // BasicFormController.setModel then does not try to stop editing a (non existing) editor
	}

	@Override
	public void requestFocus()
	{
	}

	@Override
	public void ensureIndexIsVisible(int index)
	{
	}

	@Override
	public void setEditable(boolean findMode)
	{
	}

	@Override
	public boolean isDisplayingMoreThanOneRecord()
	{
		return false;
	}

	@Override
	public Rectangle getVisibleRect()
	{
		return null;
	}

	@Override
	public void setVisibleRect(Rectangle scrollPosition)
	{
	}

	@Override
	public void setRowBGColorScript(String bgColorScript, List<Object> args)
	{
	}

	@Override
	public String getRowBGColorScript()
	{
		return null;
	}

	@Override
	public List<Object> getRowBGColorArgs()
	{
		return null;
	}

	@Override
	public void destroy()
	{
	}
}
