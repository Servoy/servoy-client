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

package com.servoy.j2db.server.ngclient.template;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringWriter;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * The generated javascript goes to the browser, so a template error must not put the FreeMarker error page (message, FTL stack, java stack trace) in it (CWE-209).
 */
@SuppressWarnings("nls")
class JSTemplateGeneratorTest
{
	@Test
	void aTemplateErrorIsNotWrittenToTheOutput() throws Exception
	{
		StringWriter out = new StringWriter();

		// the template needs pathname, querystring and more: leaving them out is a template error
		new JSTemplateGenerator().generate("main/startup.js", new HashMap<>(), out);

		String result = out.toString();
		assertFalse(result.toLowerCase().contains("freemarker"), result);
		assertFalse(result.contains("Exception"), result);
	}

	@Test
	void aValidTemplateIsGenerated() throws Exception
	{
		Map<String, Object> substitutions = new HashMap<>();
		substitutions.put("pathname", "/solutions/s/1/main/startup.js");
		substitutions.put("querystring", "a=1");
		substitutions.put("orientation", "1");
		substitutions.put("defaultTranslations", "{}");
		substitutions.put("ipaddr", "1.2.3.4");
		substitutions.put("hostaddr", "host");
		StringWriter out = new StringWriter();

		new JSTemplateGenerator().generate("main/startup.js", substitutions, out);

		String result = out.toString();
		assertTrue(result.contains("window.servoy_remoteaddr = \"1.2.3.4\""), result);
		assertTrue(result.contains("setQueryString(\"a=1\")"), result);
	}
}
