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

import java.util.ArrayList;
import java.util.List;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.TestFormManager;

/**
 * A {@link RuntimeWindow} without user interface for unit tests: it keeps its
 * bounds and remembers the forms it shows, which it shows in a main container
 * of the {@link TestFormManager} of the client.
 */
public final class TestRuntimeWindow extends RuntimeWindow {
	public int x, y, width, height;
	public boolean visible;
	public final List<String> shown = new ArrayList<>();
	public String cssClass;
	public int toFront, toBack;

	public TestRuntimeWindow(IApplication application, String name, int type, RuntimeWindow parent) {
		super(application, name, type, parent);
	}

	@Override
	public void resetBounds() {
		x = y = width = height = 0;
	}

	@Override
	public void setLocation(int x, int y) {
		this.x = x;
		this.y = y;
	}

	@Override
	public int getX() {
		return x;
	}

	@Override
	public int getY() {
		return y;
	}

	@Override
	public void setSize(int width, int height) {
		this.width = width;
		this.height = height;
	}

	@Override
	public int getWidth() {
		return width;
	}

	@Override
	public int getHeight() {
		return height;
	}

	@Override
	public void setTitle(String title, boolean delayed) {
		setTitle(title);
	}

	@Override
	public boolean isVisible() {
		return visible;
	}

	@Override
	public void toFront() {
		toFront++;
	}

	@Override
	public void toBack() {
		toBack++;
	}

	@Override
	public Object getWrappedObject() {
		return this;
	}

	@Override
	public void hideUI() {
		visible = false;
	}

	@Override
	protected void doOldShow(String formName, boolean closeAll, boolean legacyV3Behavior) {
		shown.add(formName);
		visible = true;
		getApplication().getFormManager().showFormInContainer(formName,
				((TestFormManager) getApplication().getFormManager()).getOrCreateMainContainer(getName()), getTitle(),
				closeAll, getName());
	}

	@Override
	public void setCSSClass(String cssClassName) {
		cssClass = cssClassName;
	}

	@Override
	public void requestFullscreen() {
	}

	/**
	 * whether scripts may change the bounds, by the window.resize.location.enabled
	 * setting
	 */
	public boolean boundsChangeableByScripts() {
		return canChangeBoundsThroughScripting();
	}
}
