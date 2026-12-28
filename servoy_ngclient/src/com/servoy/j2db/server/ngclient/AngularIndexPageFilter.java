/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2018 Servoy BV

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

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;

import org.apache.commons.io.IOUtils;
import org.apache.commons.text.StringEscapeUtils;
import org.sablo.security.ContentSecurityPolicyConfig;
import org.sablo.websocket.WebsocketSessionManager;

import com.servoy.j2db.server.ngclient.auth.CloudStatelessAccessManager;
import com.servoy.j2db.server.ngclient.auth.LoginResult;
import com.servoy.j2db.server.ngclient.auth.OAuthHandler;
import com.servoy.j2db.server.ngclient.auth.StatelessLoginUtils;
import com.servoy.j2db.util.Debug;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * @author jcompagner
 * @since 2021.03
 *
 */
@SuppressWarnings("nls")
@WebFilter(urlPatterns = { "/solution/*" }, dispatcherTypes = { DispatcherType.REQUEST, DispatcherType.FORWARD })
public class AngularIndexPageFilter implements Filter
{
	public static final String SOLUTIONS_PATH = "solution/";
	public static final String CLIENT_ENDPOINT = "client";
	private String indexPage = null;

	void initLoginHandler(ServletContext context)
	{
		StatelessLoginHandler.init(context);
	}

	boolean handleShortSolutionRequest(HttpServletRequest request, HttpServletResponse response) throws IOException
	{
		return AngularIndexPageWriter.handleShortSolutionRequest(request, response);
	}

	Integer getClientNr(String requestURI, HttpServletRequest request)
	{
		return AngularIndexPageWriter.getClientNr(requestURI, request);
	}

	INGClientWebsocketSession getWebsocketSession(HttpSession httpSession, int clientnr)
	{
		return (INGClientWebsocketSession)WebsocketSessionManager.getSession(CLIENT_ENDPOINT, httpSession, clientnr);
	}

	boolean handleMaintenanceMode(HttpServletRequest request, HttpServletResponse response, INGClientWebsocketSession wsSession) throws IOException
	{
		return AngularIndexPageWriter.handleMaintenanceMode(request, response, wsSession);
	}

	boolean isOAuthRequest(HttpServletRequest request)
	{
		return OAuthHandler.isOAuthRequest(request);
	}

	LoginResult handleOauth(HttpServletRequest request, HttpServletResponse response) throws IOException
	{
		return OAuthHandler.handleOauth(request, response);
	}

	String checkForPossibleSavedDeeplink(HttpServletRequest request)
	{
		return StatelessLoginUtils.checkForPossibleSavedDeeplink(request);
	}

	LoginResult mustAuthenticate(HttpServletRequest request, HttpServletResponse response, String solutionName) throws ServletException
	{
		return StatelessLoginHandler.mustAuthenticate(request, response, solutionName);
	}

	void writeLoginPage(HttpServletRequest request, HttpServletResponse response, String solutionName, LoginResult loginResult)
		throws IOException, ServletException
	{
		StatelessLoginHandler.writeLoginPage(request, response, solutionName, loginResult);
	}

	ContentSecurityPolicyConfig addContentSecurityPolicyHeader(HttpServletRequest request, HttpServletResponse response)
	{
		return AngularIndexPageWriter.addcontentSecurityPolicyHeader(request, response, false); // for NG2 remove the unsafe-eval
	}

	void writeIndexPage(String page, HttpServletRequest request, HttpServletResponse response, String solutionName, String nonce)
		throws IOException, ServletException
	{
		AngularIndexPageWriter.writeIndexPage(page, request, response, solutionName, nonce);
	}

	boolean handlePossibleCloudRequest(HttpServletRequest request, HttpServletResponse response, String solutionName) throws ServletException
	{
		return CloudStatelessAccessManager.handlePossibleCloudRequest(request, response, solutionName);
	}

	boolean handleDeeplink(HttpServletRequest request, HttpServletResponse response) throws IOException
	{
		return AngularIndexPageWriter.handleDeeplink(request, response);
	}

	@Override
	public void init(FilterConfig filterConfig) throws ServletException
	{
		try (InputStream rs = filterConfig.getServletContext().getResourceAsStream("WEB-INF/angular-index.html"))
		{
			if (rs != null)
			{
				indexPage = IOUtils.toString(rs, Charset.forName("UTF-8"));
			}
		}
		catch (IOException e)
		{
			throw new ServletException(e);
		}
		initLoginHandler(filterConfig.getServletContext());
//		if (indexPage == null) throw new ServletException("Couldn't read 'WEB-INF/angular-index.html' from the context to get the angular index page");
	}

	@Override
	public void doFilter(ServletRequest servletRequest, ServletResponse servletResponse, FilterChain chain) throws IOException, ServletException
	{
		HttpServletRequest request = (HttpServletRequest)servletRequest;
		HttpServletResponse response = (HttpServletResponse)servletResponse;
		response.setHeader("X-Content-Type-Options", "nosniff");
		response.setHeader("X-Frame-Options", "SAMEORIGIN");
		if (request.isSecure())
		{
			response.setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
		}
		String requestURI = request.getRequestURI();
		String solutionName = getSolutionNameFromURI(requestURI);
		if (("GET".equalsIgnoreCase(request.getMethod()) || "POST".equalsIgnoreCase(request.getMethod())) && solutionName != null)
		{

			if ((requestURI.endsWith("/") || requestURI.endsWith("/" + solutionName) || requestURI.toLowerCase().endsWith("/index.html")) ||
				requestURI.contains("/svy_oauth/"))
			{
				if (handleShortSolutionRequest(request, response))
				{
					return;
				}

				Integer clientnr = getClientNr(requestURI, request);
				INGClientWebsocketSession wsSession = null;
				HttpSession httpSession = request.getSession(false);
				if (clientnr != null && httpSession != null)
				{
					wsSession = getWebsocketSession(httpSession, clientnr.intValue());
				}
				if (handleMaintenanceMode(request, response, wsSession))
				{
					return;
				}
				HttpServletRequest req = request;
				try
				{
					LoginResult showLogin = null;
					if (isOAuthRequest(request))
					{
						showLogin = handleOauth(request, response);
						if (showLogin.isResponseHandled())
						{
							return;
						}
						if (showLogin.isAuthenticated())
						{
							request.getSession().setAttribute(StatelessLoginHandler.ID_TOKEN, showLogin.getToken());
							String queryString = checkForPossibleSavedDeeplink(request);
							String redirectBasePath = request.getRequestURI().replace("/svy_oauth", "");
							if (!redirectBasePath.startsWith("/") || redirectBasePath.startsWith("//"))
							{
								redirectBasePath = "/";
							}

							boolean hasSafeQuery = queryString != null && queryString.indexOf('\r') == -1 && queryString.indexOf('\n') == -1 &&
								!queryString.startsWith("//") && !queryString.contains("://");
							String redirectTarget = hasSafeQuery ? (redirectBasePath + "?" + queryString) : redirectBasePath;
							response.sendRedirect(redirectTarget);
							return;
						}
					}
					else
					{
						showLogin = mustAuthenticate(request, response, solutionName);
					}

					if (!showLogin.isAuthenticated())
					{
						writeLoginPage(request, response, solutionName, showLogin);
						return;
					}
					if (showLogin.getToken() != null)
					{
						HttpSession session = request.getSession(); // we know we are logged in so we can make a session now
						session.setAttribute(StatelessLoginHandler.ID_TOKEN, showLogin.getToken());
					}
				}
				catch (Exception e)
				{
					Debug.error(e);
					return;
				}


				ContentSecurityPolicyConfig contentSecurityPolicyConfig = addContentSecurityPolicyHeader(request, response); // for NG2 remove the unsafe-eval
				if (this.indexPage != null)
				{
					request.getSession(); // now really make a session, we know we are going to render the index page to start a client.
					writeIndexPage(this.indexPage, req, response, solutionName,
						contentSecurityPolicyConfig == null ? null : contentSecurityPolicyConfig.getNonce());
				}
				else
				{
					response.setCharacterEncoding("UTF-8");
					response.setContentType("text/html");
					String indexHtml = "<html><body>No NGClient2 resources exported</body></html>";
					response.setContentLengthLong(indexHtml.length());
					response.getWriter().write(indexHtml);
					Debug.error(
						"Trying to service NGClient2, but no resouces are generatd for that in the exporter (-NG2 flag) or an error happend when exporting");

				}
				return;
			}
			else if (solutionName != null && handlePossibleCloudRequest(request, response, solutionName))
			{
				return;
			}
//			else if (requestURI.toLowerCase().endsWith("/startup.js"))
//			{
//				AngularIndexPageWriter.writeStartupJs(request, (HttpServletResponse)servletResponse, solutionName);
//				return;
//			}
			else if (handleDeeplink(request, (HttpServletResponse)servletResponse))
			{
				return;
			}
		}
		chain.doFilter(servletRequest, servletResponse);
	}

	@Override
	public void destroy()
	{
	}

	private String getSolutionNameFromURI(String uri)
	{
		int solutionIndex = uri.indexOf(SOLUTIONS_PATH);
		int solutionEndIndex = uri.indexOf("/", solutionIndex + SOLUTIONS_PATH.length() + 1);
		if (solutionEndIndex == -1) solutionEndIndex = uri.length();
		if (solutionIndex >= 0 && solutionEndIndex > solutionIndex)
		{
			String possibleSolutionName = uri.substring(solutionIndex + SOLUTIONS_PATH.length(), solutionEndIndex);
			// skip all names that have a . in them
			if (possibleSolutionName.contains(".")) return null;
			return StringEscapeUtils.escapeHtml4(possibleSolutionName);
		}
		return null;
	}

}
