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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.TimeZone;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Tests for {@link NGClient#getTimeZoneForUtcOffset(String)}, the fallback that turns the utc offset the browser sends
 * (in hours, maybe fractional) into a time zone when the browser does not give a time zone id.
 */
@SuppressWarnings("nls")
class NGClientTimeZoneTest
{
	@ParameterizedTest
	@CsvSource({ //
		"0, 0", //
		"1, 60", //
		"2, 120", //
		"-5, -300", //
		"5.5, 330", // India
		"5.75, 345", // Nepal: was parsed as 5 hours and 450 minutes, an invalid offset that silently became GMT
		"9.25, 555", //
		"-3.5, -210", // Newfoundland
		"-9.5, -570", // Marquesas
		"0.5, 30", // was written with a minus sign because the hours part is 0
		"-0.5, -30", //
		"12.75, 765", // Chatham islands
		"+3, 180", //
		"14, 840", //
		"-12, -720" //
	})
	void offsetInHoursBecomesAFixedOffsetZone(String utcOffsetHours, int expectedMinutes)
	{
		TimeZone zone = NGClient.getTimeZoneForUtcOffset(utcOffsetHours);

		assertEquals(expectedMinutes * 60 * 1000, zone.getRawOffset(), utcOffsetHours);
		assertEquals(0, zone.getDSTSavings(), "a fixed offset zone has no daylight saving");
	}

	@Test
	void whitespaceAroundTheOffsetIsIgnored()
	{
		assertEquals(60 * 60 * 1000, NGClient.getTimeZoneForUtcOffset(" 1 ").getRawOffset());
	}

	@Test
	void aMissingOrInvalidOffsetGivesNoTimeZone()
	{
		assertNull(NGClient.getTimeZoneForUtcOffset(null));
		assertNull(NGClient.getTimeZoneForUtcOffset(""));
		assertNull(NGClient.getTimeZoneForUtcOffset("   "));
		assertNull(NGClient.getTimeZoneForUtcOffset("not a number"));
		assertNull(NGClient.getTimeZoneForUtcOffset("19"), "beyond the +/- 18 hours a zone offset can have");
	}
}
