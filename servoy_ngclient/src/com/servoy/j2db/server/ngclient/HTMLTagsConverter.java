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

package com.servoy.j2db.server.ngclient;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.json.JSONObject;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Attributes;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.util.Debug;
import com.servoy.j2db.util.Utils;

/**
 * Convert tags inside html content
 * @author gboros
 */
@SuppressWarnings("nls")
public class HTMLTagsConverter
{

	protected static final Logger log = LoggerFactory.getLogger(HTMLTagsConverter.class.getCanonicalName());

	private static final Set<String> scanTags = new HashSet<>(Arrays.asList(
		new String[] { "src", "href", "background", "onsubmit", "onreset", "onselect", "onclick", "ondblclick", "onfocus", "onblur", "onchange", "onkeydown", "onkeypress", "onkeyup", "onmousedown", "onmousemove", "onmouseout", "onmouseover", "onmouseup" })); //$NON-NLS-1$ //$NON-NLS-2$ //$NON-NLS-3$ //$NON-NLS-4$ //$NON-NLS-5$ //$NON-NLS-6$ //$NON-NLS-7$ //$NON-NLS-8$ //$NON-NLS-9$ //$NON-NLS-10$ //$NON-NLS-11$ //$NON-NLS-12$ //$NON-NLS-13$ //$NON-NLS-14$ //$NON-NLS-15$ //$NON-NLS-16$ //$NON-NLS-17$ //$NON-NLS-18$ //$NON-NLS-19$
	private static final String javascriptPrefix = "javascript:"; //$NON-NLS-1$
	private static final String mediaPrefix = "media://"; //$NON-NLS-1$
	private static final String BROWSER_PARAM = "browser:"; //$NON-NLS-1$

	public static String convert(String htmlContent, IServoyDataConverterContext context, boolean convertInlineScript)
	{
		boolean changed = false;

		Document doc = Jsoup.parse(htmlContent);
		Elements bodyElements = doc.body().getAllElements();
		Element e;
		Attributes attrs;
		Attribute attr;
		for (Element bodyElement : bodyElements)
		{
			e = bodyElement;
			attrs = e.attributes();
			for (Attribute element : attrs.asList())
			{
				attr = element;
				if (scanTags.contains(attr.getKey()))
				{
					String replaceContent = attr.getValue();
					if (convertInlineScript && replaceContent.startsWith(javascriptPrefix))
					{
						String script = replaceContent.substring(javascriptPrefix.length());
						ArrayList<String> browserArguments = getBrowserArguments(script);
						StringBuffer browserArgumentsMap = new StringBuffer("{");
						for (String browserArg : browserArguments)
						{
							if (browserArgumentsMap.length() > 1) browserArgumentsMap.append(", ");
							browserArgumentsMap.append("'").append(browserArg).append("' : ").append(browserArg);
						}
						browserArgumentsMap.append("}");
						String formName = "";
						try
						{
							formName = context.getForm().getName();
							// this is legacy behavior, should be trusted content!
							script = context.getSolution().getEncryptionHandler().encryptScript(script);
						}
						catch (Exception ex)
						{
							Debug.error("cannot encrypt javascript", ex);
							script = "";
						}
						if ("href".equals(attr.getKey()))
						{
							if (attrs.hasKey("externalcall"))
							{
								attrs.remove("externalcall");
							}
							else
							{
								attr.setValue("#");
								attrs.put("onclick",
									"executeInlineScript('" + formName + "', '" + script + "', " + browserArgumentsMap.toString() + ");return false;");
							}
						}
						else
						{
							attr.setValue("executeInlineScript('" + formName + "', '" + script + "', " + browserArgumentsMap.toString() + ");return false;");
						}
						changed = true;
					}
					else if (replaceContent.startsWith(mediaPrefix))
					{
						String media = replaceContent.substring(mediaPrefix.length());
						if (!media.startsWith("/servoy_blobloader?"))
						{
							attr.setValue("resources/fs/" + context.getSolution().getName() + media + "?clientnr=" +
								context.getApplication().getWebsocketSession().getSessionKey().getClientnr());
							changed = true;
						}
						else
						{
							// DEPRECATED
							// media:///servoy_blobloader?... URLs are no longer translated automatically in order to improve solution sec.

							// if this is still needed in solutions, the solution needs to call on purpose clientutils.createUrlBlobloaderBuilder(...) and use
							// that in order to get an usable encrypted URL that the client can be given

							// for example if it is already encrypted with clientutils.createUrlBlobloaderBuilder(...), it will be something like
							//    "resources/servoy_blobloader?blob=hBCfMyaV-.._CC&clientnr=2"
							//     so notice that even the "media:///" prefix is missing - so it will not even enter the if (replaceContent.startsWith(mediaPrefix)) above
							// and if it was not encrypted (deprecated usage) it will be something like
							//     "media:///servoy_blobloader?servername=...&tablename=...&dataprovider=...&rowid1=...&filename=..."
							//     so it reaches this branch of code; in this case we do not translate, and even strip it out
							//     completely in order to avoid an unusable URL reaching the client (that contains in it dataprovider, datasource etc.)

							attr.setValue("");
							changed = true;
							log.warn(
								"Automatic blobloader URL encryption was deprecated and will no longer work!" +
									" Please use clientutils.createUrlBlobloaderBuilder(...) in your solution in order to get the" +
									" encrypted blobloader URLs that you need, instead of manually assembling the blobloader URL args" +
									" and waiting for them to be automatically encrypted afterwards. Solution '" +
									(context != null && context.getSolution() != null ? context.getSolution().getName() : "?") +
									"' uses the following deprecated blobloader URL in form '" +
									(context != null && context.getForm() != null ? context.getForm().getName() : "?") +
									"': '" + replaceContent + "'.");
						}
					}
				}
			}
		}

		return changed ? doc.html() : htmlContent;
	}

	private static ArrayList<String> getBrowserArguments(String s)
	{
		ArrayList<String> browserArguments = new ArrayList<String>();

		String escapedScriptName = Utils.stringReplace(Utils.stringReplace(s, "\'", "\\\'"), "\"", "&quot;");
		int browserVariableIndex = escapedScriptName.indexOf(BROWSER_PARAM);
		if (browserVariableIndex != -1)
		{
			while (browserVariableIndex != -1)
			{
				// is there a next variable
				int index = searchEndVariable(escapedScriptName, browserVariableIndex + 8);
				if (index == -1)
				{
					Debug.error("illegal script name encountered with browser arguments: " + escapedScriptName);
					break;
				}
				else
				{
					browserArguments.add(escapedScriptName.substring(browserVariableIndex + 8, index));
					browserVariableIndex = escapedScriptName.indexOf(BROWSER_PARAM, index);
				}
			}
		}

		return browserArguments;
	}

	private static int searchEndVariable(String script, int start)
	{
		int counter = start;
		int brace = 0;
		while (counter < script.length())
		{
			switch (script.charAt(counter))
			{
				case '\\' :
					if (brace == 0) return counter;
					break;
				case '&' :
					if (brace == 0) return counter;
					break;
				case '\'' :
					if (brace == 0) return counter;
					break;
				case ',' :
					if (brace == 0) return counter;
					break;
				case '(' :
					brace++;
					break;
				case ')' :
					if (brace == 0) return counter;
					brace--;
					break;
			}
			counter++;
		}
		return -1;
	}

	public static String decryptInlineScript(String encryptedJavascript, JSONObject params, FlattenedSolution fs)
	{
		try
		{
			String javascript = fs.getEncryptionHandler().decryptScript(encryptedJavascript);
			ArrayList<String> browserArguments = getBrowserArguments(javascript);
			if (browserArguments.isEmpty()) return javascript;

			// longest name first, so that browser:ab is not matched as browser:a followed by 'b'
			browserArguments.sort((a, b) -> b.length() - a.length());

			// single pass over the original script; inserted values are never rescanned (no second-order substitution)
			StringBuilder result = new StringBuilder(javascript.length() + 32);
			int i = 0;
			while (i < javascript.length())
			{
				if (javascript.startsWith(BROWSER_PARAM, i))
				{
					int nameStart = i + BROWSER_PARAM.length();
					String matched = null;
					for (String browserArgument : browserArguments)
					{
						if (javascript.startsWith(browserArgument, nameStart))
						{
							matched = browserArgument;
							break;
						}
					}
					if (matched != null)
					{
						Object arg = params != null ? params.opt(matched) : null;
						if (arg == null)
						{
							Debug.error("Missing browser argument '" + matched + "' for inline script");
							return null;
						}
						if (arg instanceof String) result.append('\'').append(escapeJSString((String)arg)).append('\'');
						else result.append(arg.toString());
						i = nameStart + matched.length();
						continue;
					}
				}
				result.append(javascript.charAt(i));
				i++;
			}

			return result.toString();
		}
		catch (Exception ex)
		{
			Debug.error("Cannot decrypt inline javascript: " + encryptedJavascript, ex);
		}
		return null;
	}

	/**
	 * Escapes a value so it can be placed between single quotes in a JavaScript string literal without being able to break out of it.
	 */
	private static String escapeJSString(String value)
	{
		StringBuilder sb = new StringBuilder(value.length() + 16);
		for (int i = 0; i < value.length(); i++)
		{
			char c = value.charAt(i);
			switch (c)
			{
				case '\\' :
					sb.append("\\\\");
					break;
				case '\'' :
					sb.append("\\'");
					break;
				case '"' :
					sb.append("\\\"");
					break;
				case '\r' :
					sb.append("\\r");
					break;
				case '\n' :
					sb.append("\\n");
					break;
				case '\u2028' :
					sb.append("\\u2028");
					break;
				case '\u2029' :
					sb.append("\\u2029");
					break;
				case '\0' :
					sb.append("\\u0000");
					break;
				default :
					sb.append(c);
			}
		}
		return sb.toString();
	}
}
