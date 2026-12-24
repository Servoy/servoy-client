package com.servoy.j2db.server.ngclient.less;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.server.ngclient.less.resources.ThemeResourceLoader;

@SuppressWarnings("nls")
class LessFileManangerTest
{
	private final LessFileMananger manager = new LessFileMananger();

	@Test
	void readLessOfThemeWithoutVersionReturnsLatestTheme()
	{
		assertEquals(ThemeResourceLoader.getLatestTheme(), manager.readLess(ThemeResourceLoader.THEME_LESS, "UTF-8"));
	}

	@Test
	void readLessOfPropertiesWithoutVersionReturnsLatestProperties()
	{
		assertEquals(ThemeResourceLoader.getLatestThemeProperties(), manager.readLess(ThemeResourceLoader.PROPERTIES_LESS, "UTF-8"));
	}

	@Test
	void readLessOfOtherPathReturnsNull()
	{
		assertNull(manager.readLess("somethingelse.less", "UTF-8"));
	}
}
