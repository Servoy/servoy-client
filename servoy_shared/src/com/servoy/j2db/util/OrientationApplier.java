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

import java.util.Locale;

import com.servoy.j2db.persistence.Solution;

/**
 * Utility class that is able to set the orientation of all kinds of components to one of the constants
 * defined in {@link Solution}.
 * @author acostescu
 */
public class OrientationApplier
{
	public static final String LTR = "ltr"; //$NON-NLS-1$
	public static final String RTL = "rtl"; //$NON-NLS-1$

	/**
	 * Calculates & returns the value for the "dir" attribute that must be added to HTML tags for the
	 * given orientation/locale value pair. If no such attribute must be added,
	 * returns {@link AttributeModifier#VALUELESS_ATTRIBUTE_REMOVE}.
	 * @param l the locale (needed if the orientation is {@link Solution#TEXT_ORIENTATION_LOCALE_SPECIFIC}).
	 * @param orientation the orientation to set. One of the constants defined in {@link Solution}.
	 * @return the value for the "dir" attribute that must be added to HTML tags for the
	 * given orientation/locale value pair ("ltr", "rtl"). If no such attribute must be added, returns {@link AttributeModifier#VALUELESS_ATTRIBUTE_REMOVE}.
	 */
	public static String getHTMLContainerOrientation(Locale l, int orientation)
	{
		return LTR;
	}

}
