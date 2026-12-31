package com.servoy.j2db.server.ngclient.auth;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import jakarta.servlet.http.HttpServletRequest;

/**
 * The redirect after a cloud login must stay on this server (CWE-601).
 */
@SuppressWarnings("nls")
public class CloudStatelessAccessManagerRedirectTest
{
	private static HttpServletRequest request()
	{
		HttpServletRequest request = mock(HttpServletRequest.class);
		when(request.getServerName()).thenReturn("app.example.com");
		return request;
	}

	@Test
	public void pathsOnThisServerAreAllowed()
	{
		HttpServletRequest request = request();
		assertTrue(CloudStatelessAccessManager.isLocalRedirect(request, "/solution/mysol/index.html"));
		assertTrue(CloudStatelessAccessManager.isLocalRedirect(request, "/solution/mysol/index.html?deeplink=page1&x=2"));
		assertTrue(CloudStatelessAccessManager.isLocalRedirect(request, "index.html"));
	}

	@Test
	public void absoluteUrlOfThisHostIsAllowed()
	{
		HttpServletRequest request = request();
		assertTrue(CloudStatelessAccessManager.isLocalRedirect(request, "https://app.example.com/solution/mysol/index.html"));
		assertTrue(CloudStatelessAccessManager.isLocalRedirect(request, "http://APP.example.com:8080/index.html"));
	}

	@Test
	public void otherHostsAreRefused()
	{
		HttpServletRequest request = request();
		assertFalse(CloudStatelessAccessManager.isLocalRedirect(request, "https://evil.example.org/phish"));
		assertFalse(CloudStatelessAccessManager.isLocalRedirect(request, "https://app.example.com.evil.org/phish"));
		assertFalse(CloudStatelessAccessManager.isLocalRedirect(request, "https://app.example.com@evil.org/phish"));
	}

	@Test
	public void protocolRelativeAndBackslashTricksAreRefused()
	{
		HttpServletRequest request = request();
		assertFalse(CloudStatelessAccessManager.isLocalRedirect(request, "//evil.example.org/phish"));
		assertFalse(CloudStatelessAccessManager.isLocalRedirect(request, "/\\evil.example.org/phish"));
		assertFalse(CloudStatelessAccessManager.isLocalRedirect(request, "\\\\evil.example.org"));
	}

	@Test
	public void otherSchemesAndHeaderSplittingAreRefused()
	{
		HttpServletRequest request = request();
		assertFalse(CloudStatelessAccessManager.isLocalRedirect(request, "javascript:alert(1)"));
		assertFalse(CloudStatelessAccessManager.isLocalRedirect(request, "data:text/html,x"));
		assertFalse(CloudStatelessAccessManager.isLocalRedirect(request, "/ok\r\nSet-Cookie: a=b"));
		assertFalse(CloudStatelessAccessManager.isLocalRedirect(request, ""));
		assertFalse(CloudStatelessAccessManager.isLocalRedirect(request, null));
	}
}
