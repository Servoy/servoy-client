package com.servoy.base.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * TagParser.processTags: %%tag%% resolution through an ITagResolver and i18n keys through an I18NProvider.
 */
@SuppressWarnings("nls")
public class TagParserTest
{
	@Test
	public void testTagResolver_resolvesSolutionTitle()
	{
		ITagResolver resolver = new ITagResolver()
		{
			@Override
			public String getStringValue(String name)
			{
				if ("solutionTitle".equals(name))
				{
					return "Test App";
				}
				return "";
			}
		};

		String result = TagParser.processTags("Welcome to %%solutionTitle%%", resolver, null);
		assertEquals("Welcome to Test App", result);
	}

	@Test
	public void testTagResolver_i18nResolution()
	{
		I18NProvider i18nProvider = new I18NProvider()
		{
			@Override
			public String getI18NMessage(String i18nKey)
			{
				if ("login.error".equals(i18nKey)) return "Login failed";
				if ("login.title".equals(i18nKey)) return "Welcome";
				return i18nKey;
			}

			@Override
			public String getI18NMessage(String i18nKey, String language, String country)
			{
				return getI18NMessage(i18nKey);
			}

			@Override
			public String getI18NMessage(String i18nKey, Object[] array)
			{
				return getI18NMessage(i18nKey);
			}

			@Override
			public String getI18NMessage(String i18nKey, Object[] array, String language, String country)
			{
				return getI18NMessage(i18nKey);
			}

			@Override
			public String getI18NMessageIfPrefixed(String key)
			{
				if (key != null && key.startsWith("i18n:"))
				{
					return getI18NMessage(key.substring(5));
				}
				return key;
			}

			@Override
			public void setI18NMessage(String i18nKey, String value)
			{
			}
		};

		ITagResolver resolver = name -> "";

		String result = TagParser.processTags("%%i18n:login.error%% - %%i18n:login.title%%", resolver, i18nProvider);
		assertEquals("Login failed - Welcome", result);
	}

	@Test
	public void testTagResolver_i18nPrefixedStringAsFullInput()
	{
		I18NProvider i18nProvider = new I18NProvider()
		{
			@Override
			public String getI18NMessage(String i18nKey)
			{
				if ("app.title".equals(i18nKey)) return "My Application";
				return i18nKey;
			}

			@Override
			public String getI18NMessage(String i18nKey, String language, String country)
			{
				return getI18NMessage(i18nKey);
			}

			@Override
			public String getI18NMessage(String i18nKey, Object[] array)
			{
				return getI18NMessage(i18nKey);
			}

			@Override
			public String getI18NMessage(String i18nKey, Object[] array, String language, String country)
			{
				return getI18NMessage(i18nKey);
			}

			@Override
			public String getI18NMessageIfPrefixed(String key)
			{
				if (key != null && key.startsWith("i18n:"))
				{
					return getI18NMessage(key.substring(5));
				}
				return key;
			}

			@Override
			public void setI18NMessage(String i18nKey, String value)
			{
			}
		};

		String result = TagParser.processTags("i18n:app.title", null, i18nProvider);
		assertEquals("My Application", result);
	}
}
