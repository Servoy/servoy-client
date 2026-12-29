/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2014 Servoy BV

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

/***
 * Utility class for logging
 * 
 *  @author rgansevles
 */
@SuppressWarnings("nls")
public class LogUtils implements ILogLevel
{
	public static String getLogLevelString(int logLevel)
	{
		switch (logLevel)
		{
			case DEBUG :
				return "DEBUG";
			case INFO :
				return "INFO";
			case WARNING :
				return "WARNING";
			case ERROR :
				return "ERROR";
			case FATAL :
				return "FATAL";
		}
		return "*UNKNOWN*";
	}

	/**
	 * Makes a value safe to write to a log: every ISO control character (such as CR, LF and tab) is replaced by '?', so the value cannot forge
	 * extra log lines, and the result is cut to 300 characters.
	 *
	 * @param value the value to sanitise, may be null
	 * @return the sanitised value, or "null" when value is null
	 */
	public static String sanitizeForLog(String value)
	{
		return sanitizeForLog(value, 300);
	}

	/**
	 * Makes a value safe to write to a log: every ISO control character (such as CR, LF and tab) is replaced by '?', so the value cannot forge
	 * extra log lines. When the value is longer than maxLength it is cut to maxLength characters and "..." is appended.
	 *
	 * @param value the value to sanitise, may be null
	 * @param maxLength the maximum number of characters of the value to keep
	 * @return the sanitised value, or "null" when value is null
	 */
	public static String sanitizeForLog(String value, int maxLength)
	{
		if (value == null) return "null";
		boolean truncated = value.length() > maxLength;
		int length = truncated ? Math.max(maxLength, 0) : value.length();
		StringBuilder sb = new StringBuilder(length + (truncated ? 3 : 0));
		for (int i = 0; i < length; i++)
		{
			char c = value.charAt(i);
			sb.append(Character.isISOControl(c) ? '?' : c);
		}
		if (truncated) sb.append("...");
		return sb.toString();
	}
}
