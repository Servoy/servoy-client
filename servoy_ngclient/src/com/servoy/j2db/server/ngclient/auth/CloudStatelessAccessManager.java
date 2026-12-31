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

import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodySubscribers;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.apache.commons.codec.binary.Base64;
import org.apache.commons.io.IOUtils;
import org.apache.commons.text.StringEscapeUtils;
import org.json.JSONArray;
import org.json.JSONObject;
import org.owasp.encoder.Encode;
import org.sablo.security.ContentSecurityPolicyConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.auth0.jwt.JWT;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.github.scribejava.apis.openid.OpenIdOAuth2AccessToken;
import com.github.scribejava.core.oauth.OAuth20Service;
import com.github.scribejava.core.revoke.TokenTypeHint;
import com.servoy.base.util.ITagResolver;
import com.servoy.base.util.TagParser;
import com.servoy.j2db.ClientVersion;
import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Solution.AUTHENTICATOR_TYPE;
import com.servoy.j2db.server.ngclient.AngularIndexPageWriter;
import com.servoy.j2db.server.ngclient.StatelessLoginHandler;
import com.servoy.j2db.util.LogUtils;
import com.servoy.j2db.util.Pair;
import com.servoy.j2db.util.Utils;

import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * @author emera
 */
@SuppressWarnings("nls")
public class CloudStatelessAccessManager extends AbstractAuthenticatorManager implements ITokenRevocable
{
	private static final String SVY_REDIRECT = "svyRedirect";

	private static final Logger log = LoggerFactory.getLogger("stateless.login");

	private static final String BASE_CLOUD_URL = System.getProperty("servoy.api.url", "https://middleware-prod.unifiedui.servoy-cloud.eu");
	public static final String CLOUD_REST_API_GET = BASE_CLOUD_URL + "/servoy-service/rest_ws/api/auth_endpoint/getEndpointUI/";
	public static final String CLOUD_REST_API_POST = BASE_CLOUD_URL + "/servoy-service/rest_ws/api/auth_endpoint/submitForm/";
	public static final URI CLOUD_URL = URI.create(BASE_CLOUD_URL + "/servoy-service/rest_ws/api/login_auth/validateAuthUser");
	public static final URI REFRESH_TOKEN_CLOUD_URL = URI.create(BASE_CLOUD_URL + "/servoy-service/rest_ws/api/login_auth/refreshPermissions");
	public static final URI CLOUD_OAUTH_URL = URI.create(BASE_CLOUD_URL + "/servoy-service/rest_ws/api/login_auth/validateOAuthUser");
	public static final String CLOUD_OAUTH_ENDPOINT = "endpoint";

	public CloudStatelessAccessManager(Solution solution)
	{
		super(solution);
	}

	private static java.util.function.Supplier<HttpClient> httpClientFactory = HttpClient::newHttpClient;

	static void setHttpClientFactory(java.util.function.Supplier<HttpClient> factory)
	{
		httpClientFactory = factory;
	}

	static void resetHttpClientFactory()
	{
		httpClientFactory = HttpClient::newHttpClient;
	}

	public static boolean checkCloudOAuthPermissions(HttpServletRequest request, HttpServletResponse response, LoginResult result,
		Solution solution, String payload, Boolean rememberUser,
		String refresh_token, String provider)
	{
		HttpRequest post = HttpRequest.newBuilder(CLOUD_OAUTH_URL).setHeader("Accept", "application/json")
			.setHeader("uuid", sanitizeHeader(solution.getUUID().toString())).POST(BodyPublishers.ofString(payload)).build();


		try (HttpClient httpclient = httpClientFactory.get())
		{
			Pair<Integer, JSONObject> res = httpclient.send(post, new CloudResponseHandler("validateOAuthUser")).body();
			if (res.getLeft().intValue() == HttpURLConnection.HTTP_OK)
			{
				String queryString = StatelessLoginUtils.checkForPossibleSavedDeeplink(request);
				String svyRedirect = request.getRequestURI().replace("/svy_oauth", "");
				if (queryString != null)
				{
					Pattern pattern = Pattern.compile("(?:^|&)svyRedirect=([^&]+)");
					Matcher matcher = pattern.matcher(queryString);
					if (matcher.find())
					{
						svyRedirect = URLDecoder.decode(matcher.group(1), StandardCharsets.UTF_8);
					}
					URI redirectUri = URI.create(svyRedirect);

					if (!request.getServerName().equals(redirectUri.getHost()))
					{
						throw new IllegalArgumentException("Invalid redirect target");
					}
				}
				writeResponse(request, response, solution, res, svyRedirect, rememberUser, refresh_token, provider);
				return true;
			}
		}
		catch (IOException | InterruptedException e)
		{
			log.error("Can't validate user with the Servoy Cloud", e);
		}
		catch (ServletException e)
		{
			log.error("Can't write response for the Servoy Cloud", e);
		}
		return false;
	}

	@Override
	protected String getLoginHTML(HttpServletRequest request, String customHTML) throws IOException
	{
		if (customHTML != null && customHTML.startsWith("<"))
		{
			return customHTML; // CodeQL[java/xss] - customHTML originates from the trusted Servoy Cloud backend response, not user input
		}
		String loginHtml = getCloudLoginPage(request);
		if (loginHtml != null) return loginHtml;
		return super.getLoginHTML(request, customHTML);
	}

	OAuth20Service createOauthService(HttpServletRequest request, JSONObject oauth, Map<String, String> additionalParameters)
	{
		return OAuthUtils.createOauthService(request, oauth, additionalParameters);
	}

	@Override
	public boolean checkPermissions(String username, String password, boolean remember, SvyID oldToken,
		LoginResult result, HttpServletRequest request)
	{
		HttpRequest.Builder builder = HttpRequest.newBuilder()
			.uri(oldToken != null ? REFRESH_TOKEN_CLOUD_URL : CLOUD_URL)
			.GET();


		String provider = null;
		if (oldToken == null)
		{
			String auth = username + ':' + password;
			byte[] encodedAuth = Base64.encodeBase64(auth.getBytes(Charset.forName("ISO-8859-1")));
			String authHeader = "Basic " + new String(encodedAuth);
			builder.setHeader("Authorization", sanitizeHeader(authHeader));
			builder.setHeader(SvyID.REMEMBER, Boolean.toString(remember)); //this is needed until the validateAuthUser endpoint is deprecated
		}
		else
		{
			if (oldToken.getStringClaim(CLOUD_OAUTH_ENDPOINT) != null &&
				oldToken.getStringClaim(StatelessLoginHandler.REFRESH_TOKEN) != null)
			{
				provider = oldToken.getStringClaim(CLOUD_OAUTH_ENDPOINT);
				JSONObject oauth = getOAuthConfigFromTheCloud(solution, request, provider);
				OAuth20Service service = createOauthService(request, oauth, new HashMap<>());
				if (service != null)
				{
					try
					{
						String refresh_token = oldToken.getStringClaim(StatelessLoginHandler.REFRESH_TOKEN);
						OpenIdOAuth2AccessToken token = (OpenIdOAuth2AccessToken)service.refreshAccessToken(refresh_token);
						String id_token = token.getOpenIdToken();
						DecodedJWT decodedJWT = JWT.decode(id_token);
						if (!JWTValidator.verifyJWT(decodedJWT, oauth))
						{
							return false;
						}
					}
					catch (Exception e)
					{
						log.error("Could not refresh the token", e);
						return false;
					}
				}
				else
				{
					log.error("Could not refresh the token, because the oauth service is null");
					return false;
				}
			}
			builder.setHeader(SvyID.USERNAME, sanitizeHeader(oldToken.getUsername()));
			String lastLogin = oldToken.getStringClaim(SvyID.LAST_LOGIN);
			if (lastLogin != null) builder.setHeader(SvyID.LAST_LOGIN, sanitizeHeader(lastLogin));
		}
		builder.setHeader("Accept", "application/json");
		builder.setHeader("uuid", sanitizeHeader(solution.getUUID().toString()));

		try (HttpClient httpclient = httpClientFactory.get())
		{
			Pair<Integer, JSONObject> res = httpclient.send(builder.build(), new CloudResponseHandler("login_auth")).body();
			if (res.getLeft().intValue() == HttpURLConnection.HTTP_OK)
			{
				SvyTokenBuilder tokenBuilder = extractPermissionFromResponse(res,
					oldToken != null ? oldToken.getUsername() : username);
				if (tokenBuilder == null) return false;
				tokenBuilder.withRememberUser(oldToken != null ? Boolean.valueOf(oldToken.rememberUser()) : Boolean.FALSE);
				if (oldToken != null) tokenBuilder.withRefreshToken(oldToken.getStringClaim(StatelessLoginHandler.REFRESH_TOKEN));
				tokenBuilder.withClaim(CLOUD_OAUTH_ENDPOINT, provider);
				String svyToken = tokenBuilder.sign();
				result.setAuthenticated(true);
				result.setToken(svyToken);
				return true;
			}
		}
		catch (IOException | InterruptedException e)
		{
			log.error("Can't validate user with the Servoy Cloud", e);
		}
		return false;
	}

	@Override
	public boolean checkUser(String username, String password, boolean remember, SvyID oldToken,
		LoginResult result, HttpServletRequest request, HttpServletResponse response)
	{
		return checkPermissions(username, password, remember, oldToken, result, request);
	}

	private static JSONObject getOAuthConfigFromTheCloud(Solution solution, HttpServletRequest request, String provider)
	{
		JSONObject oauth = null;
		try (HttpClient httpclient = httpClientFactory.get())
		{
			String[] parts = provider.split("\\?");
			String endpoint = parts[0];
			Map<String, String[]> parameters = parts.length > 1 ? parseQueryString(parts[1]) : new HashMap<>();
			Pair<Integer, JSONObject> providerRequest = executeCloudPostRequest(httpclient, solution, endpoint, request, parameters);
			if (providerRequest.getRight().has("oauth"))
			{
				oauth = providerRequest.getRight().getJSONObject("oauth");
			}
		}
		catch (IOException | InterruptedException e)
		{
			log.error("Can't validate user with the Servoy Cloud", e);
		}
		return oauth;
	}

	public static boolean handlePossibleCloudRequest(HttpServletRequest request, HttpServletResponse response, String solutionName)
		throws ServletException
	{
		Path path = Paths.get(request.getServletPath()).normalize();
		if (solutionName != null && path.getNameCount() > 2 && StatelessLoginUtils.SVYLOGIN_PATH.equals(path.getName(2).toString()))
		{
			Pair<FlattenedSolution, Boolean> _fs = AngularIndexPageWriter.getFlattenedSolution(solutionName, null, request, response);
			FlattenedSolution fs = _fs.getLeft();
			try
			{
				if (fs.getSolution().getAuthenticator() == AUTHENTICATOR_TYPE.SERVOY_CLOUD)
				{
					try (HttpClient httpclient = httpClientFactory.get())
					{
						Solution solution = fs.getSolution();
						Pair<Integer, JSONObject> res = null;
						String[] endpoints = getCloudRestApiEndpoints(request.getServletContext(), httpclient, solution);
						if (endpoints != null)
						{
							String endpoint = path.getName(path.getNameCount() - 1).toString().replace(".html", "");
							if (Arrays.asList(endpoints).contains(endpoint))
							{
								String svyRedirect = Encode.forHtmlAttribute(request.getParameter(SVY_REDIRECT));
								if ("POST".equalsIgnoreCase(request.getMethod()))
								{
									if (!StatelessLoginUtils.checkCSRFToken(request))
									{
										log.warn("CSRF token validation failed for cloud request");
										return false;
									}
									res = executeCloudPostRequest(httpclient, solution, endpoint, request,
										request.getParameterMap());
								}
								else
								{
									res = executeCloudGetRequest(httpclient, solution, endpoint, request);
								}

								if (res != null)
								{
									writeResponse(request, response, solution, res, svyRedirect, null, null, null);
									return true;
								}
								else
								{
									log.atInfo().log(() -> "The endpoint " + endpoint + " returned no result.");
								}
							}
							else
							{
								log.atInfo()
									.log(() -> "The endpoint " + endpoint + " is not available for the solution " + solution.getUUID());
							}
						}
					}
					catch (IOException e)
					{
						log.error("Can't access the Servoy Cloud api", e);
					}
				}
			}
			catch (Exception e)
			{
				log.atInfo().setCause(e).log(() -> "Exception thrown when handling a possible cloud request");
				throw new ServletException(e.getMessage(), e);
			}
		}
		return false;

	}

	private static Pair<Integer, JSONObject> executeCloudPostRequest(HttpClient httpclient, Solution solution, String endpoint,
		HttpServletRequest request, Map<String, String[]> parameters) throws IOException, InterruptedException
	{
		HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
			.GET()
			.uri(URI.create(CLOUD_REST_API_POST + endpoint))
			.setHeader("Accept", "application/json")
			.setHeader("Content-Type", "application/json")
			.setHeader("build-number", String.valueOf(ClientVersion.getReleaseNumber()))
			.setHeader("uuid", sanitizeHeader(solution.getUUID().toString()));
		JSONObject postParameters = new JSONObject();
		for (Map.Entry<String, String[]> entry : parameters.entrySet())
		{
			String[] values = entry.getValue();
			for (String value : values)
			{
				if (SVY_REDIRECT.equals(entry.getKey())) continue;
				postParameters.put(entry.getKey(), value);
			}
		}
		//the request can be null on logout, but the cloud needs the server url
		postParameters.put("serverUrl", request != null ? StatelessLoginUtils.getServerURL(request) : "https://");
		requestBuilder.POST(BodyPublishers.ofString(postParameters.toString()));
		return httpclient.send(requestBuilder.build(), new CloudResponseHandler(endpoint)).body();
	}

	@SuppressWarnings("nls")
	private static Pair<Integer, JSONObject> executeCloudGetRequest(HttpClient httpclient, Solution solution, String endpoint,
		HttpServletRequest request)
	{
		try
		{
			String baseUriString = CLOUD_REST_API_GET + endpoint;

			// 2. Build the query string from parameters using QuerySanitizer
			String queryString;
			try
			{
				queryString = QuerySanitizer.buildQueryString(request.getParameterMap(), Set.of(SVY_REDIRECT));
			}
			catch (IllegalArgumentException e)
			{
				// Sanitization failure or oversized parameters: log and abort the request to cloud
				log.warn("Request parameters rejected when building query string for cloud endpoint {}: {}", endpoint, e.getMessage());
				return null;
			}

			// 3. Combine base URI and query string into a final URI object
			// Use the trusted base URI components for scheme/authority/path so query cannot override host/authority.
			URI finalUri;
			if (queryString.isEmpty())
			{
				finalUri = URI.create(baseUriString);
			}
			else
			{
				// Parse the base URI and rebuild with the sanitized query
				URI base = URI.create(baseUriString);
				finalUri = new URI(base.getScheme(), base.getAuthority(), base.getPath(), queryString, null);
			}


			HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
				.GET()
				.uri(finalUri)
				.setHeader("Accept", "application/json") // HttpHeaders.ACCEPT
				.setHeader("build-number", String.valueOf(ClientVersion.getReleaseNumber()))
				.setHeader("uuid", sanitizeHeader(solution.getUUID().toString()));
			String acceptLang = request.getHeader("Accept-Language");
			if (!Utils.stringIsEmpty(acceptLang)) requestBuilder.setHeader("Accept-Language", acceptLang); // HttpHeaders.ACCEPT_LANGUAGE

			return httpclient.send(requestBuilder.build(), new CloudResponseHandler(endpoint)).body();
		}
		catch (Exception e)
		{
			log.error("Can't execute cloud get request", e);
		}
		return null;
	}

	@Override
	public void logoutAndRevokeToken(Solution solution, DecodedJWT jwt)
	{
		String provider = jwt.getClaim(CLOUD_OAUTH_ENDPOINT).asString();
		if (provider != null)
		{
			JSONObject oauth = getOAuthConfigFromTheCloud(solution, null, provider);
			if (oauth != null)
			{
				OAuth20Service service = OAuthUtils.createOauthService(oauth, new HashMap<>(), null);
				if (service != null)
				{
					try
					{
						if (service != null && service.getApi().getRevokeTokenEndpoint() != null)
						{
							service.revokeToken(jwt.getClaim(StatelessLoginHandler.REFRESH_TOKEN).asString(), TokenTypeHint.REFRESH_TOKEN);
						}
					}
					catch (IOException | InterruptedException | ExecutionException | UnsupportedOperationException e)
					{
						log.error("Could not revoke the refresh token.", e);
					}
				}
			}
			else
			{
				log.error("Could not revoke the refresh token, the cloud did not return an oauth config for " + provider);
			}
		}
	}

	private static void writeResponse(HttpServletRequest request, HttpServletResponse response, Solution solution, Pair<Integer, JSONObject> res,
		String initialURL, Boolean rememberUser, String refresh_token, String provider)
		throws IOException, UnsupportedEncodingException, ServletException
	{
		String html = null;
		int status = res.getLeft().intValue();
		JSONObject json = res.getRight();
		if (json != null)
		{
			if (status == HttpURLConnection.HTTP_OK && json.has("html"))
			{
				log.atInfo().log(() -> "The cloud returned html: " + json.get("html"));
				html = json.getString("html");
			}
			else if (json.has("error"))
			{
				log.atInfo().log(() -> "The cloud sent an error response, http status " + res.getLeft());
				String error = json.optString("error", "");
				if (error.startsWith("<html>"))
				{
					html = error;
				}
				else
				{
					try (InputStream rs = StatelessLoginHandler.class.getResourceAsStream("error.html"))
					{
						html = IOUtils.toString(rs, Charset.forName("UTF-8"));
					}
				}
				if (solution != null)
				{
					Solution sol = solution;
					I18NTagResolver i18nProvider = new I18NTagResolver(request.getLocale(), sol);
					html = TagParser.processTags(html, new ITagResolver()
					{
						@Override
						public String getStringValue(String name)
						{
							if ("solutionTitle".equals(name))
							{
								String titleText = sol.getTitleText();
								if (titleText == null) titleText = sol.getName();
								return i18nProvider.getI18NMessageIfPrefixed(titleText);
							}
							if ("error".equals(name))
							{
								return i18nProvider.getI18NMessageIfPrefixed(json.getString("error"));
							}
							return name;
						}
					}, null);
				}
			}
			else if (json.has("oauth"))
			{
				// this is an oauth request
				JSONObject oauth = json.getJSONObject("oauth");
				Path path = Paths.get(request.getRequestURI()).normalize();
				StringBuilder endpointBuilder = new StringBuilder(path.getName(path.getNameCount() - 1).toString().replace(".html", ""));
				endpointBuilder.append("?");
				endpointBuilder.append(requestParamsToString(request.getParameterMap()));
				oauth.put(CLOUD_OAUTH_ENDPOINT, endpointBuilder.toString());
				log.atInfo().log(() -> "The cloud returned an oauth config: " + oauth);
				OAuthHandler.generateOauthCall(request, response, oauth); //TODO move to OAuthHandler?
			}
			else if (json.has("permissions"))
			{
				log.atInfo().log(() -> "The cloud returned permissions: " + json.getJSONArray("permissions").toString(2));
				Pair<Boolean, String> showLogin = new Pair<>(Boolean.TRUE, null);
				SvyTokenBuilder tokenBuilder = extractPermissionFromResponse(res, json.optString(SvyID.USERNAME, ""));
				if (tokenBuilder != null)
				{
					tokenBuilder
						.withRememberUser(
							Boolean.valueOf(json.has(SvyID.REMEMBER) ? json.getBoolean(SvyID.REMEMBER) : rememberUser)) //
						.withRefreshToken(json.optString(StatelessLoginHandler.REFRESH_TOKEN, refresh_token))//
						.withClaim(CLOUD_OAUTH_ENDPOINT, json.optString(CLOUD_OAUTH_ENDPOINT, provider));
					String svyToken = tokenBuilder.sign();
					showLogin.setLeft(Boolean.FALSE);
					showLogin.setRight(svyToken);
				}
				if (!showLogin.getLeft().booleanValue() && showLogin.getRight() != null)
				{
					request.getSession().setAttribute(StatelessLoginHandler.ID_TOKEN, showLogin.getRight());
					String redirectTarget = initialURL != null ? StringEscapeUtils.unescapeHtml4(initialURL) : null;
					if (redirectTarget == null || !isLocalRedirect(request, redirectTarget))
					{
						if (redirectTarget != null) log.warn("Ignoring redirect target that is not on this host: " + LogUtils.sanitizeForLog(redirectTarget, 200));
						redirectTarget = request.getContextPath() + "/index.html";
					}
					response.sendRedirect(redirectTarget);
					return;
				}
				else
				{
					if (showLogin.getLeft().booleanValue())
					{
						if (showLogin.getRight() != null && showLogin.getRight().startsWith("<"))
						{
							log.atInfo().log(() -> "Display html result from the cloud." + showLogin.getRight());
							html = showLogin.getRight();
						}
						else
						{
							log.error("There was a problem when extracting the permissions and creating a svy token.");
						}
					}
					else
					{
						log.error("Cannot redirect to the index page.");
					}
				}
			}
			else
			{
				log.atInfo()
					.log(() -> "Showing the login page. The cloud returned " + status + " http status and unknown response format:" + json);
				// Fall back to the default login page (solution media or classpath)
				new CloudStatelessAccessManager(solution).writeLoginPage(request, response, LoginResult.needsLogin(html));
				return;
			}
			writeHTML(request, response, initialURL, html);
		}

	}

	/**
	 * True when the redirect target stays on this server: a path on this host, or an absolute url with the host of this request.
	 * Anything else (another host, a protocol-relative "//host" url, a backslash trick, another scheme) is refused so the login cannot be used as an open redirect.
	 */
	static boolean isLocalRedirect(HttpServletRequest request, String target)
	{
		if (target == null || target.isEmpty()) return false;
		if (target.indexOf('\\') >= 0 || target.indexOf('\r') >= 0 || target.indexOf('\n') >= 0) return false;
		if (target.startsWith("//")) return false;
		if (target.startsWith("/")) return true;
		try
		{
			URI uri = new URI(target);
			if (uri.getScheme() == null && uri.getHost() == null) return true; // relative path
			return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme())) && request.getServerName().equalsIgnoreCase(uri.getHost());
		}
		catch (java.net.URISyntaxException e)
		{
			return false;
		}
	}

	private static void writeHTML(HttpServletRequest request, HttpServletResponse response, String initialURL, String htmlToWrite)
		throws UnsupportedEncodingException, IOException
	{
		if (htmlToWrite != null)
		{
			String html = htmlToWrite;
			ContentSecurityPolicyConfig contentSecurityPolicyConfig = addCloudCspHeader(request, response);
			String contentSecurityPolicyNonce = contentSecurityPolicyConfig != null ? contentSecurityPolicyConfig.getNonce() : null;
			if (contentSecurityPolicyNonce != null)
			{
				html = html.replace("<script ", "<script nonce='" + contentSecurityPolicyNonce + '\'');
				html = html.replace("<style", "<style nonce='" + contentSecurityPolicyNonce + '\'');
			}
			if (initialURL != null)
			{
				String encodedInitialURL = Encode.forHtmlAttribute(initialURL);
				html = html.replace("</form>", "<input type='hidden' name='" + SVY_REDIRECT + "' value='" + encodedInitialURL + "'></form>");
			}

			// Add CSRF token to all forms in the cloud HTML
			long csrfToken = new java.security.SecureRandom().nextLong();
			html = html.replaceAll("(?i)</form>", "<input type='hidden' name='csrf_token' value='" + csrfToken + "'></form>");
			Cookie csrfCookie = new Cookie("csrf_token", Long.toString(csrfToken));
			csrfCookie.setPath("/");
			csrfCookie.setHttpOnly(true);
			csrfCookie.setSecure(request.isSecure());
			response.addCookie(csrfCookie);

			HTMLWriter.writeHTML(request, response, html);
		}
		else
		{
			log.error("The cloud did not return html.");
		}
	}

	private static String requestParamsToString(Map<String, String[]> parameterMap)
	{
		StringBuilder params = new StringBuilder();
		parameterMap.forEach((key, values) -> Arrays.asList(values).stream().forEach(val -> params.append("&").append(key).append("=").append(val)));
		return params.toString().replaceFirst("&", "");
	}

	private static Map<String, String[]> parseQueryString(String query)
	{
		Map<String, List<String>> tempMap = new HashMap<>();
		String[] pairs = query.split("&");
		for (String pair : pairs)
		{
			String[] keyValue = pair.split("=", 2);
			String key = URLDecoder.decode(keyValue[0], StandardCharsets.UTF_8);
			String value = keyValue.length > 1 ? URLDecoder.decode(keyValue[1], StandardCharsets.UTF_8) : null;
			tempMap.computeIfAbsent(key, k -> new ArrayList<>()).add(value);
		}

		Map<String, String[]> result = new HashMap<>();
		tempMap.forEach((key, values) -> result.put(key, values.toArray(new String[0])));

		return result;
	}

	private static String[] getCloudRestApiEndpoints(ServletContext servletContext, HttpClient httpclient, Solution solution)
	{
		String[] endpoints = (String[])servletContext.getAttribute("endpoints");
		if (endpoints != null)
		{
			long expire = Utils.getAsLong(servletContext.getAttribute("endpoints_expire"));
			if (expire < System.currentTimeMillis())
			{
				endpoints = null;
			}
		}
		if (endpoints == null)
		{
			HttpRequest.Builder requestBuilder = HttpRequest.newBuilder(URI.create(CLOUD_REST_API_GET))
				.GET()
				.setHeader("Accept", "application/json")
				.setHeader("uuid", sanitizeHeader(solution.getUUID().toString()));
			try
			{
				endpoints = getArrayProperty(httpclient, requestBuilder.build(), "endpoints",
					"Error when getting the endpoints from the servoycloud: ");
				if (endpoints != null)
				{
					servletContext.setAttribute("endpoints", endpoints);
					servletContext.setAttribute("endpoints_expire", Long.valueOf(System.currentTimeMillis() + 10 * 60 * 1000));
				}
				else
				{
					log.atInfo().log(() -> "No endpoints were returned for solution " + solution.getUUID());
				}
			}
			catch (IOException | InterruptedException e)
			{
				log.error("Can't get the rest api endpoints", e);
				servletContext.setAttribute("endpoints", null);
			}
		}

		return endpoints;
	}

	private static SvyTokenBuilder extractPermissionFromResponse(
		Pair<Integer, JSONObject> res, String user)
	{
		JSONObject loginTokenJSON = res.getRight();
		if (loginTokenJSON != null)
		{
			if (loginTokenJSON.has("permissions") && loginTokenJSON.getJSONArray("permissions").length() > 0)
			{
				log.atInfo().log(() -> "Extracting cloud permissions from response: " + loginTokenJSON.getJSONArray("permissions").toString(2));
				String[] permissions = null, tenants = null;
				JSONArray permissionsArray = loginTokenJSON.getJSONArray("permissions");
				if (permissionsArray != null)
				{
					permissions = new String[permissionsArray.length()];
					for (int i = 0; i < permissions.length; i++)
					{
						permissions[i] = permissionsArray.getString(i);
					}
				}
				if (loginTokenJSON.optJSONArray("tenantValues") != null)
				{
					JSONArray tenantValues = loginTokenJSON.getJSONArray("tenantValues");
					if (tenantValues.length() > 0)
					{
						tenants = new String[tenantValues.length()];
						for (int i = 0; i < tenants.length; i++)
						{
							tenants[i] = tenantValues.getString(i);
						}
					}
				}

				if (permissions != null)
				{
					String username = user;

					if (username == null || loginTokenJSON.has("username")) username = loginTokenJSON.getString("username");

					SvyTokenBuilder builder = new SvyTokenBuilder(username, username, permissions)//
						.withLastLogin(loginTokenJSON.optString("lastLogin")) //
						.withTenants(tenants);
					return builder;
				}
			}
		}
		return null;
	}

	private static String sanitizeHeader(String headerValue)
	{
		return headerValue.replaceAll("[\n\r]+", " ");
	}

	private static String[] getArrayProperty(HttpClient httpclient, HttpRequest httpget, String property, String error) throws IOException, InterruptedException
	{
		String[] permissions = httpclient.send(httpget, responseInfo -> BodySubscribers.mapping(
			BodySubscribers.ofString(StandardCharsets.UTF_8), // Upstream subscriber gives us a String
			(String responseString) -> { // This function converts the String to JSONObject
				if (responseInfo.statusCode() == HttpURLConnection.HTTP_OK)
				{
					JSONObject loginTokenJSON = new JSONObject(responseString);
					JSONArray permissionsArray = loginTokenJSON.getJSONArray(property);
					if (permissionsArray != null)
					{
						String[] prmsns = new String[permissionsArray.length()];
						for (int i = 0; i < prmsns.length; i++)
						{
							prmsns[i] = permissionsArray.getString(i);
						}
						return prmsns;
					}
					return null;
				}
				else
				{
					log.error(error + responseInfo.statusCode() + " " + responseInfo);
					return null;
				}
			})).body();
		return permissions;
	}

	private String getCloudLoginPage(HttpServletRequest request) throws IOException
	{
		try (HttpClient httpclient = httpClientFactory.get())
		{
			Pair<Integer, JSONObject> result = executeCloudGetRequest(httpclient, solution, "login", request);
			if (result != null)
			{
				int status = result.getLeft().intValue();
				JSONObject res = result.getRight();
				if (status == HttpURLConnection.HTTP_OK && res != null)
				{
					String loginHtml = res.optString("html", null);
					if (loginHtml != null && loginHtml.contains("</form>"))
					{
						String queryString = request.getQueryString() != null ? "?" + Encode.forHtmlAttribute(request.getQueryString()) : "";
						String requestURL = Encode.forHtmlAttribute(request.getRequestURL().toString());
						loginHtml = loginHtml.replace("</form>", "<input type='hidden' name='" + SVY_REDIRECT + "' value='" +
							requestURL + queryString + "'></form>");
					}
					return loginHtml;
				}
			}
		}
		return null;
	}

	@Override
	public ContentSecurityPolicyConfig addContentSecurityPolicyHeader(HttpServletRequest request, HttpServletResponse response)
	{
		return addCloudCspHeader(request, response);
	}

	private static ContentSecurityPolicyConfig addCloudCspHeader(HttpServletRequest request, HttpServletResponse response)
	{
		ContentSecurityPolicyConfig contentSecurityPolicyConfig = AngularIndexPageWriter.getContentSecurityPolicyConfig(request);
		if (contentSecurityPolicyConfig != null)
		{
			String val = contentSecurityPolicyConfig.getDirectives().entrySet().stream()
				.map(entry -> {
					String key = entry.getKey();
					String value = entry.getValue();
					if ("script-src".equals(key) || "style-src".equals(key))
					{
						value += " " + BASE_CLOUD_URL;
					}
					return key + ' ' + value;
				})
				.collect(Collectors.joining("; "));
			response.addHeader("Content-Security-Policy", val);
		}
		return contentSecurityPolicyConfig;
	}
}
