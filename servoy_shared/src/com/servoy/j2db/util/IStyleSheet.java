/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2010 Servoy BV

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

package com.servoy.j2db.util;

import com.servoy.j2db.plugins.IClientPluginAccess;

/**
 * Former StyleSheet interface to retrieve attributes for component decoration. Repository styles are no longer supported:
 * {@link IClientPluginAccess#getStyleSheet(String)} always returns null, the interface is only kept so that plugins that were compiled
 * against it still link. It only holds the css constants that are still used.
 *
 * @author jblok
 * @since 6.0
 * @see IClientPluginAccess
 */
public interface IStyleSheet
{
	public static final String COLOR_TRANSPARENT = "transparent"; //$NON-NLS-1$

	public static final String BORDER_STYLE_DASHED = "dashed"; //$NON-NLS-1$
	public static final String BORDER_STYLE_DOTTED = "dotted"; //$NON-NLS-1$
	public static final String BORDER_STYLE_GROOVE = "groove"; //$NON-NLS-1$
	public static final String BORDER_STYLE_RIDGE = "ridge"; //$NON-NLS-1$
	public static final String BORDER_STYLE_INSET = "inset"; //$NON-NLS-1$
	public static final String BORDER_STYLE_NONE = "none"; //$NON-NLS-1$
	public static final String BORDER_STYLE_OUTSET = "outset"; //$NON-NLS-1$
	public static final String BORDER_STYLE_SOLID = "solid"; //$NON-NLS-1$
	public static final String BORDER_STYLE_DOUBLE = "double"; //$NON-NLS-1$
	public static final String[] BORDER_STYLES = new String[] { BORDER_STYLE_SOLID, BORDER_STYLE_NONE, BORDER_STYLE_DASHED, BORDER_STYLE_DOTTED, BORDER_STYLE_GROOVE, BORDER_STYLE_RIDGE, BORDER_STYLE_INSET, BORDER_STYLE_OUTSET, BORDER_STYLE_DOUBLE };
}
