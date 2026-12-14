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

package com.servoy.j2db.server.ngclient;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.text.DecimalFormatSymbols;
import java.util.Locale;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.sablo.eventthread.IEventDispatcher;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.util.RoundHalfUpDecimalFormat;

/**
 * Tests of {@link I18NService} with a mocked application.
 */
@SuppressWarnings("nls")
class I18NServiceTest
{
	private final IApplication application = mock(IApplication.class);
	private final I18NService service = new I18NService(application);

	@Test
	void getI18NMessagesReturnsTheMessageForEveryKey() throws Exception
	{
		when(application.getI18NMessage("a.key")).thenReturn("A");
		when(application.getI18NMessage("b.key")).thenReturn("B");

		JSONObject result = (JSONObject)service.executeMethod("getI18NMessages", new JSONObject("{'0':'a.key','1':'b.key'}"));

		assertAll(
			() -> assertEquals(2, result.length()),
			() -> assertEquals("A", result.getString("a.key")),
			() -> assertEquals("B", result.getString("b.key")));
	}

	@Test
	void numeralLocaleUsesTheSeparatorsOfLanguageAndCountry() throws Exception
	{
		DecimalFormatSymbols dfs = RoundHalfUpDecimalFormat.getDecimalFormatSymbols(Locale.of("nl", "NL"));

		JSONObject result = (JSONObject)service.executeMethod("generateLocaleForNumeralJS", new JSONObject("{language:'nl', country:'NL'}"));

		assertAll(
			() -> assertEquals(String.valueOf(dfs.getGroupingSeparator()), result.getJSONObject("delimiters").getString("thousands")),
			() -> assertEquals(String.valueOf(dfs.getDecimalSeparator()), result.getJSONObject("delimiters").getString("decimal")),
			() -> assertEquals(",", result.getJSONObject("delimiters").getString("decimal")),
			() -> assertEquals("\u20ac", result.getJSONObject("currency").getString("symbol")),
			() -> assertEquals("k", result.getJSONObject("abbreviations").getString("thousand")),
			() -> assertEquals("t", result.getJSONObject("abbreviations").getString("trillion")));
	}

	@Test
	void numeralLocaleWithoutCountryUsesTheLanguageOnly() throws Exception
	{
		JSONObject result = (JSONObject)service.executeMethod("generateLocaleForNumeralJS", new JSONObject("{language:'en'}"));

		assertAll(
			() -> assertEquals(",", result.getJSONObject("delimiters").getString("thousands")),
			() -> assertEquals(".", result.getJSONObject("delimiters").getString("decimal")));
	}

	@Test
	void unknownMethodReturnsNull() throws Exception
	{
		assertNull(service.executeMethod("other", new JSONObject()));
	}

	@Test
	void onlyTheNumeralLocaleIsASyncApiCall()
	{
		assertAll(
			() -> assertEquals(IEventDispatcher.EVENT_LEVEL_SYNC_API_CALL,
				service.getMethodEventThreadLevel("generateLocaleForNumeralJS", new JSONObject(), 7)),
			() -> assertEquals(7, service.getMethodEventThreadLevel("getI18NMessages", new JSONObject(), 7)));
	}
}
