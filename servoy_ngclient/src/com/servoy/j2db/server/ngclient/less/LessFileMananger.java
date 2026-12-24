/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2019 Servoy BV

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

package com.servoy.j2db.server.ngclient.less;

import com.servoy.j2db.server.ngclient.less.resources.ThemeResourceLoader;

@SuppressWarnings("nls")
public class LessFileMananger
{
	public Object readLess(String path, String encoding)
	{
		if (path.startsWith(ThemeResourceLoader.THEME_LESS))
		{
			int index = path.indexOf("version=");
			if (index == -1)
			{
				return ThemeResourceLoader.getLatestTheme();
			}
			else
			{
				String version = path.substring(index + "version=".length());
				return ThemeResourceLoader.getTheme(version);
			}
		}
		if (path.startsWith(ThemeResourceLoader.PROPERTIES_LESS))
		{
			int index = path.indexOf("version=");
			if (index == -1)
			{
				return ThemeResourceLoader.getLatestThemeProperties();
			}
			else
			{
				String version = path.substring(index + "version=".length());
				return ThemeResourceLoader.getThemeProperties(version);
			}
		}
		return null;
	}
}