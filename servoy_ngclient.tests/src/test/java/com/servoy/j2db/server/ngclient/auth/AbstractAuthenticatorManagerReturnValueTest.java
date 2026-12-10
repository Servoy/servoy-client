package com.servoy.j2db.server.ngclient.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import com.servoy.base.util.ITagResolver;
import com.servoy.base.util.TagParser;

/**
 * AbstractAuthenticatorManager.convertReturnValueToMap: the return value of a login turned into the values of the login page tags, and those tags
 * resolved the way the login page resolves them.
 */
@SuppressWarnings("nls")
public class AbstractAuthenticatorManagerReturnValueTest
{
	@Test
	public void testConvertReturnValueToMap_validJsonObject() throws Exception
	{
		Map<String, String> map = AbstractAuthenticatorManager.convertReturnValueToMap("{\"errorMessage\":\"Invalid credentials\",\"redirectUrl\":\"/retry\"}");
		assertNotNull(map);
		assertEquals("Invalid credentials", map.get("errorMessage"));
		assertEquals("/retry", map.get("redirectUrl"));
		assertEquals(2, map.size());
	}

	@Test
	public void testConvertReturnValueToMap_emptyJsonObject() throws Exception
	{
		Map<String, String> map = AbstractAuthenticatorManager.convertReturnValueToMap("{}");
		assertNotNull(map);
		assertTrue(map.isEmpty());
	}

	@Test
	public void testConvertReturnValueToMap_nestedObject() throws Exception
	{
		Map<String, String> map = AbstractAuthenticatorManager.convertReturnValueToMap("{\"user\":{\"name\":\"john\",\"age\":30},\"status\":\"ok\"}");
		assertNotNull(map);
		assertEquals("ok", map.get("status"));
		JSONObject nested = new JSONObject(map.get("user"));
		assertEquals("john", nested.getString("name"));
		assertEquals(30, nested.getInt("age"));
		assertEquals(2, nested.length());
		assertEquals(2, map.size());
	}

	@Test
	public void testConvertReturnValueToMap_invalidJson() throws Exception
	{
		Map<String, String> map = AbstractAuthenticatorManager.convertReturnValueToMap("not json at all");
		assertNotNull(map);
		assertEquals("not json at all", map.get("returnValue"));
		assertEquals(1, map.size());
	}

	@Test
	public void testConvertReturnValueToMap_plainString() throws Exception
	{
		Map<String, String> map = AbstractAuthenticatorManager.convertReturnValueToMap("simple error message");
		assertNotNull(map);
		assertEquals("simple error message", map.get("returnValue"));
	}

	@Test
	public void testConvertReturnValueToMap_emptyString() throws Exception
	{
		Map<String, String> map = AbstractAuthenticatorManager.convertReturnValueToMap("");
		assertNotNull(map);
		assertEquals("", map.get("returnValue"));
	}

	@Test
	public void testConvertReturnValueToMap_jsonArray() throws Exception
	{
		Map<String, String> map = AbstractAuthenticatorManager.convertReturnValueToMap("[1,2,3]");
		assertNotNull(map);
		assertEquals("[1,2,3]", map.get("returnValue"));
	}

	@Test
	public void testConvertReturnValueToMap_numericValues() throws Exception
	{
		Map<String, String> map = AbstractAuthenticatorManager.convertReturnValueToMap("{\"count\":42,\"rate\":3.14}");
		assertNotNull(map);
		assertEquals("42", map.get("count"));
		assertEquals("3.14", map.get("rate"));
	}

	@Test
	public void testConvertReturnValueToMap_booleanValues() throws Exception
	{
		Map<String, String> map = AbstractAuthenticatorManager.convertReturnValueToMap("{\"success\":true,\"retry\":false}");
		assertNotNull(map);
		assertEquals("true", map.get("success"));
		assertEquals("false", map.get("retry"));
	}

	@Test
	public void testConvertReturnValueToMap_nullValue() throws Exception
	{
		Map<String, String> map = AbstractAuthenticatorManager.convertReturnValueToMap("{\"key\":null}");
		assertNotNull(map);
		assertEquals("null", map.get("key"));
	}

	@Test
	public void testTagResolver_resolvesKeysFromReturnValueMap()
	{
		LoginResult loginResult = LoginResult.authenticated("token", "{\"errorMessage\":\"Bad password\",\"code\":\"401\"}");
		Map<String, String> returnValueMap = AbstractAuthenticatorManager.convertReturnValueToMap(loginResult.getReturnValue());
		final Map<String, String> resolvedMap = returnValueMap;

		ITagResolver resolver = new ITagResolver()
		{
			@Override
			public String getStringValue(String name)
			{
				if ("solutionTitle".equals(name))
				{
					return "My Solution";
				}
				if (resolvedMap != null && resolvedMap.containsKey(name))
				{
					return resolvedMap.get(name);
				}
				return "";
			}
		};

		String result = TagParser.processTags("Error: %%errorMessage%% (%%code%%)", resolver, null);
		assertEquals("Error: Bad password (401)", result);
	}

	@Test
	public void testTagResolver_returnsEmptyForUnknownTags()
	{
		LoginResult loginResult = LoginResult.authenticated("token", "{\"msg\":\"hello\"}");
		Map<String, String> returnValueMap = AbstractAuthenticatorManager.convertReturnValueToMap(loginResult.getReturnValue());
		final Map<String, String> resolvedMap = returnValueMap;

		ITagResolver resolver = new ITagResolver()
		{
			@Override
			public String getStringValue(String name)
			{
				if ("solutionTitle".equals(name))
				{
					return "App";
				}
				if (resolvedMap != null && resolvedMap.containsKey(name))
				{
					return resolvedMap.get(name);
				}
				return "";
			}
		};

		String result = TagParser.processTags("Value: %%unknownKey%%", resolver, null);
		assertEquals("Value: ", result);
	}

	@Test
	public void testTagResolver_handlesNullReturnValue()
	{
		LoginResult loginResult = LoginResult.needsLogin();
		Map<String, String> returnValueMap = null;
		if (loginResult.getReturnValue() != null)
		{
			returnValueMap = AbstractAuthenticatorManager.convertReturnValueToMap(loginResult.getReturnValue());
		}
		final Map<String, String> resolvedMap = returnValueMap;

		ITagResolver resolver = new ITagResolver()
		{
			@Override
			public String getStringValue(String name)
			{
				if ("solutionTitle".equals(name))
				{
					return "App";
				}
				if (resolvedMap != null && resolvedMap.containsKey(name))
				{
					return resolvedMap.get(name);
				}
				return "";
			}
		};

		String result = TagParser.processTags("Title: %%solutionTitle%%, Error: %%error%%", resolver, null);
		assertEquals("Title: App, Error: ", result);
	}

	@Test
	public void testTagResolver_handlesNullLoginResult()
	{
		LoginResult loginResult = null;
		Map<String, String> returnValueMap = null;
		if (loginResult != null && loginResult.getReturnValue() != null)
		{
			returnValueMap = AbstractAuthenticatorManager.convertReturnValueToMap(loginResult.getReturnValue());
		}
		final Map<String, String> resolvedMap = returnValueMap;

		ITagResolver resolver = new ITagResolver()
		{
			@Override
			public String getStringValue(String name)
			{
				if ("solutionTitle".equals(name))
				{
					return "App";
				}
				if (resolvedMap != null && resolvedMap.containsKey(name))
				{
					return resolvedMap.get(name);
				}
				return "";
			}
		};

		String result = TagParser.processTags("%%solutionTitle%% %%anything%%", resolver, null);
		assertEquals("App ", result);
	}

	@Test
	public void testIntegration_authenticatedWithReturnValueResolvedInTemplate()
	{
		LoginResult result = LoginResult.authenticated("token123", "{\"welcomeMsg\":\"Hello John\",\"role\":\"admin\"}");
		assertTrue(result.isAuthenticated());

		Map<String, String> returnValueMap = AbstractAuthenticatorManager.convertReturnValueToMap(result.getReturnValue());
		final Map<String, String> resolvedMap = returnValueMap;

		ITagResolver resolver = new ITagResolver()
		{
			@Override
			public String getStringValue(String name)
			{
				if ("solutionTitle".equals(name))
				{
					return "MyApp";
				}
				if (resolvedMap != null && resolvedMap.containsKey(name))
				{
					return resolvedMap.get(name);
				}
				return "";
			}
		};

		String template = "<h1>%%solutionTitle%%</h1><p>%%welcomeMsg%%</p><span>%%role%%</span>";
		String rendered = TagParser.processTags(template, resolver, null);
		assertEquals("<h1>MyApp</h1><p>Hello John</p><span>admin</span>", rendered);
	}

	@Test
	public void testIntegration_returnValueNonJsonFallsBackToReturnValueKey()
	{
		LoginResult result = LoginResult.authenticated("token", "plain error text");
		Map<String, String> returnValueMap = AbstractAuthenticatorManager.convertReturnValueToMap(result.getReturnValue());
		final Map<String, String> resolvedMap = returnValueMap;

		ITagResolver resolver = new ITagResolver()
		{
			@Override
			public String getStringValue(String name)
			{
				if (resolvedMap != null && resolvedMap.containsKey(name))
				{
					return resolvedMap.get(name);
				}
				return "";
			}
		};

		String rendered = TagParser.processTags("%%returnValue%%", resolver, null);
		assertEquals("plain error text", rendered);
	}
}
