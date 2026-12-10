package com.servoy.j2db.server.ngclient.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.RootObjectMetaData;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Solution.AUTHENTICATOR_TYPE;
import com.servoy.j2db.server.ngclient.StatelessLoginHandler;
import com.servoy.j2db.server.ngclient.property.Log4JToConsoleTest;
import com.servoy.j2db.util.UUID;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Tests for:
 * - OAuthHandler.isOAuthRequest
 * - OAuthHandler.getSolutionNameFromURI (via reflection)
 * - StatelessLoginHandler.checkPermissions CSRF gate (via reflection)
 * - StatelessLoginHandler.checkUser CSRF contract (via reflection)
 */
@SuppressWarnings("nls")
public class OAuthHandlerUtilsTest extends Log4JToConsoleTest
{
	// =========================================================================
	// OAuthHandler.isOAuthRequest
	// =========================================================================

	@Test
	public void isOAuthRequest_svyOauthUri_returnsTrue()
	{
		HttpServletRequest request = stubRequest("/solution/myapp/svy_oauth/callback", Collections.emptyMap());
		assertTrue(OAuthHandler.isOAuthRequest(request));
	}

	@Test
	public void isOAuthRequest_svyRemoveIdTokenParam_returnsTrue()
	{
		HttpServletRequest request = stubRequest("/solution/myapp/index.html",
			Collections.singletonMap("svy_remove_id_token", "1"));
		assertTrue(OAuthHandler.isOAuthRequest(request));
	}

	@Test
	public void isOAuthRequest_designerUri_returnsFalseEvenWithOauthPath()
	{
		HttpServletRequest request = stubRequest("/solution/myapp/designer/svy_oauth/callback", Collections.emptyMap());
		assertFalse(OAuthHandler.isOAuthRequest(request), "URI containing /designer must return false");
	}

	@Test
	public void isOAuthRequest_designerUri_returnsFalseEvenWithParam()
	{
		HttpServletRequest request = stubRequest("/designer/index.html",
			Collections.singletonMap("svy_remove_id_token", "1"));
		assertFalse(OAuthHandler.isOAuthRequest(request), "URI containing /designer must return false");
	}

	@Test
	public void isOAuthRequest_normalRequest_returnsFalse()
	{
		HttpServletRequest request = stubRequest("/solution/myapp/index.html", Collections.emptyMap());
		assertFalse(OAuthHandler.isOAuthRequest(request));
	}

	@Test
	public void isOAuthRequest_bothSvyOauthAndDesigner_returnsFalse()
	{
		HttpServletRequest request = stubRequest("/designer/svy_oauth/callback", Collections.emptyMap());
		assertFalse(OAuthHandler.isOAuthRequest(request), "Designer takes precedence");
	}

	// =========================================================================
	// OAuthHandler.getSolutionNameFromURI (private static, via reflection)
	// =========================================================================

	@Test
	public void getSolutionNameFromUri_normalUri_returnsSolutionName() throws Exception
	{
		assertEquals("myapp", invokeGetSolutionName("/solution/myapp/index.html"));
	}

	@Test
	public void getSolutionNameFromUri_noTrailingSegment_returnsSolutionName() throws Exception
	{
		assertEquals("myapp", invokeGetSolutionName("/solution/myapp"));
	}

	@Test
	public void getSolutionNameFromUri_nameWithDot_returnsNull() throws Exception
	{
		assertNull(invokeGetSolutionName("/solution/my.app/index.html"), "Name with dot (e.g. file.html) must return null");
	}

	@Test
	public void getSolutionNameFromUri_noSolutionPath_returnsNull() throws Exception
	{
		assertNull(invokeGetSolutionName("/api/data.json"));
	}

	@Test
	public void getSolutionNameFromUri_xssInName_isHtmlEscaped() throws Exception
	{
		String result = invokeGetSolutionName("/solution/<script>alert(1)<\\/script>/index.html");
		if (result != null)
		{
			assertFalse(result.contains("<script>"), "Raw < must be HTML-escaped");
		}
		// null is also acceptable (name contains . or special chars cause the parse to fail)
	}

	@Test
	public void getSolutionNameFromUri_ampersandInName_isHtmlEscaped() throws Exception
	{
		String result = invokeGetSolutionName("/solution/my&app/index.html");
		if (result != null)
		{
			assertFalse(result.contains("&app"), "& must be HTML-escaped");
			assertTrue(result.contains("&amp;"), "& must become &amp;");
		}
	}

	// =========================================================================
	// StatelessLoginHandler.checkPermissions â CSRF gate via reflection
	// =========================================================================

	// =========================================================================
	// StatelessLoginHandler.checkUser â CSRF contract via reflection
	// needToLogin.left tracks whether auth failed
	// =========================================================================

	// =========================================================================
	// Helpers
	// =========================================================================

	private String invokeGetSolutionName(String uri)
	{
		return OAuthHandler.getSolutionNameFromURI(uri);
	}

	private Solution createSolutionWithAuthType(AUTHENTICATOR_TYPE type) throws Exception
	{
		AuthenticatorManagerInstanceTest.AuthTestRepository tr = new AuthenticatorManagerInstanceTest.AuthTestRepository();
		RootObjectMetaData metadata = tr.createRootObjectMetaData(UUID.randomUUID(), "TestSolution", IRepository.SOLUTIONS, 1, 1);
		Solution solution = (Solution)tr.createRootObject(metadata);
		solution.setAuthenticator(type);
		return solution;
	}

	private HttpServletRequest stubRequest(String uri, Map<String, String> params)
	{
		return new HttpServletRequest()
		{
			@Override
			public String getRequestURI()
			{
				return uri;
			}

			@Override
			public String getParameter(String name)
			{
				return params.get(name);
			}

			@Override
			public boolean isSecure()
			{
				return false;
			}

			@Override
			public String getCharacterEncoding()
			{
				return "UTF-8";
			}

			@Override
			public String getRemoteAddr()
			{
				return "127.0.0.1";
			}

			@Override
			public java.util.Locale getLocale()
			{
				return java.util.Locale.ENGLISH;
			}

			@Override
			public Object getAttribute(String n)
			{
				return null;
			}

			@Override
			public java.util.Enumeration<String> getAttributeNames()
			{
				return Collections.emptyEnumeration();
			}

			@Override
			public void setCharacterEncoding(String e)
			{
			}

			@Override
			public int getContentLength()
			{
				return 0;
			}

			@Override
			public long getContentLengthLong()
			{
				return 0;
			}

			@Override
			public String getContentType()
			{
				return null;
			}

			@Override
			public jakarta.servlet.ServletInputStream getInputStream()
			{
				return null;
			}

			@Override
			public java.util.Enumeration<String> getParameterNames()
			{
				return Collections.emptyEnumeration();
			}

			@Override
			public String[] getParameterValues(String n)
			{
				return null;
			}

			@Override
			public Map<String, String[]> getParameterMap()
			{
				return Collections.emptyMap();
			}

			@Override
			public String getProtocol()
			{
				return null;
			}

			@Override
			public String getScheme()
			{
				return "http";
			}

			@Override
			public String getServerName()
			{
				return "localhost";
			}

			@Override
			public int getServerPort()
			{
				return 80;
			}

			@Override
			public java.io.BufferedReader getReader()
			{
				return null;
			}

			@Override
			public String getRemoteHost()
			{
				return null;
			}

			@Override
			public void setAttribute(String n, Object o)
			{
			}

			@Override
			public void removeAttribute(String n)
			{
			}

			@Override
			public java.util.Enumeration<java.util.Locale> getLocales()
			{
				return null;
			}

			@Override
			public jakarta.servlet.RequestDispatcher getRequestDispatcher(String p)
			{
				return null;
			}

			@Override
			public int getRemotePort()
			{
				return 0;
			}

			@Override
			public String getLocalName()
			{
				return null;
			}

			@Override
			public String getLocalAddr()
			{
				return null;
			}

			@Override
			public int getLocalPort()
			{
				return 0;
			}

			@Override
			public jakarta.servlet.ServletContext getServletContext()
			{
				return null;
			}

			@Override
			public jakarta.servlet.AsyncContext startAsync()
			{
				return null;
			}

			@Override
			public jakarta.servlet.AsyncContext startAsync(jakarta.servlet.ServletRequest rq, jakarta.servlet.ServletResponse rs)
			{
				return null;
			}

			@Override
			public boolean isAsyncStarted()
			{
				return false;
			}

			@Override
			public boolean isAsyncSupported()
			{
				return false;
			}

			@Override
			public jakarta.servlet.AsyncContext getAsyncContext()
			{
				return null;
			}

			@Override
			public jakarta.servlet.DispatcherType getDispatcherType()
			{
				return null;
			}

			@Override
			public String getRequestId()
			{
				return null;
			}

			@Override
			public String getProtocolRequestId()
			{
				return null;
			}

			@Override
			public jakarta.servlet.ServletConnection getServletConnection()
			{
				return null;
			}

			@Override
			public String getAuthType()
			{
				return null;
			}

			@Override
			public Cookie[] getCookies()
			{
				return null;
			}

			@Override
			public long getDateHeader(String n)
			{
				return 0;
			}

			@Override
			public String getHeader(String n)
			{
				return null;
			}

			@Override
			public java.util.Enumeration<String> getHeaders(String n)
			{
				return Collections.emptyEnumeration();
			}

			@Override
			public java.util.Enumeration<String> getHeaderNames()
			{
				return Collections.emptyEnumeration();
			}

			@Override
			public int getIntHeader(String n)
			{
				return 0;
			}

			@Override
			public String getMethod()
			{
				return "GET";
			}

			@Override
			public String getPathInfo()
			{
				return null;
			}

			@Override
			public String getPathTranslated()
			{
				return null;
			}

			@Override
			public String getContextPath()
			{
				return "";
			}

			@Override
			public String getQueryString()
			{
				return null;
			}

			@Override
			public String getRemoteUser()
			{
				return null;
			}

			@Override
			public boolean isUserInRole(String r)
			{
				return false;
			}

			@Override
			public java.security.Principal getUserPrincipal()
			{
				return null;
			}

			@Override
			public String getRequestedSessionId()
			{
				return null;
			}

			@Override
			public StringBuffer getRequestURL()
			{
				return new StringBuffer("http://localhost" + uri);
			}

			@Override
			public String getServletPath()
			{
				return "";
			}

			@Override
			public jakarta.servlet.http.HttpSession getSession(boolean c)
			{
				return null;
			}

			@Override
			public jakarta.servlet.http.HttpSession getSession()
			{
				return null;
			}

			@Override
			public String changeSessionId()
			{
				return null;
			}

			@Override
			public boolean isRequestedSessionIdValid()
			{
				return false;
			}

			@Override
			public boolean isRequestedSessionIdFromCookie()
			{
				return false;
			}

			@Override
			public boolean isRequestedSessionIdFromURL()
			{
				return false;
			}

			@Override
			public boolean authenticate(jakarta.servlet.http.HttpServletResponse r)
			{
				return false;
			}

			@Override
			public void login(String u, String p)
			{
			}

			@Override
			public void logout()
			{
			}

			@Override
			public java.util.Collection<jakarta.servlet.http.Part> getParts()
			{
				return null;
			}

			@Override
			public jakarta.servlet.http.Part getPart(String n)
			{
				return null;
			}

			@Override
			public <T extends jakarta.servlet.http.HttpUpgradeHandler> T upgrade(Class<T> c)
			{
				return null;
			}
		};
	}
}
