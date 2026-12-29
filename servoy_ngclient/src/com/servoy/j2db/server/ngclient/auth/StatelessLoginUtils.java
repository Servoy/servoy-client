/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2025 Servoy BV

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

package com.servoy.j2db.server.ngclient.auth;

import java.util.Arrays;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.servoy.j2db.util.LogUtils;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

/**
 * @author emera
 */
public class StatelessLoginUtils
{
	public static final String JWT_Password = "servoy.jwt.logintoken.password";
	public static final String SVYLOGIN_PATH = "svylogin";
	static final Logger log = LoggerFactory.getLogger("stateless.login");

	public static String getServerURL(HttpServletRequest req)
	{
		String scheme = req.getScheme();
		String serverName = req.getServerName();
		int serverPort = req.getServerPort();
		StringBuilder url = new StringBuilder();
		url.append(scheme).append("://").append(serverName);
		if (serverPort != 80 && serverPort != 443)
		{
			url.append(":").append(serverPort);
		}
		url.append(HTMLWriter.getPath(req));
		return url.toString();
	}

	public static String checkForPossibleSavedDeeplink(HttpServletRequest request)
	{
		String state = request.getParameter("state");
		if (state == null)
		{
			return null;
		}
		// if the state itself is just a UUID, then just remove it (was used to identify the config). we don't want to keep it in the url on redirect to index
		if (state.matches("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"))
		{
			return null;
		}
		// remove svyuuid=... and state=...
		String queryString = state.replaceAll("(?:(?<=^)|(?<=&))(state|svyuuid)=[^&]*&?", "");
		queryString = queryString.replaceAll("^&|&$", "");
		return queryString;
	}

	/**
	 * Validates the CSRF token from the request parameter against the CSRF cookie.
	 * @param request
	 * @return true if the CSRF token matches
	 */
	public static boolean checkCSRFToken(HttpServletRequest request)
	{
		String fieldToken = request.getParameter("csrf_token");
		Cookie[] cookies = request.getCookies();
		if (cookies == null || fieldToken == null)
		{
			log.warn("no CSRF token (cookie or hidden field) in the request");
			return false;
		}

		Optional<Cookie> first = Arrays.asList(cookies).stream().filter(cookie -> "csrf_token".equals(cookie.getName())).findFirst();
		if (!first.isPresent())
		{
			log.warn("no CSRF cookie in the request");
			return false;
		}
		Cookie cookie = first.get();
		boolean match = fieldToken.equals(cookie.getValue());
		if (!match)
		{
			// only the first characters, so the full values (which would defeat the check) never end up in the log
			log.warn("CSRF token mismatch, cookie starts with '{}', field starts with '{}'", LogUtils.sanitizeForLog(cookie.getValue(), 4),
				LogUtils.sanitizeForLog(fieldToken, 4));
		}
		return match;
	}
}
