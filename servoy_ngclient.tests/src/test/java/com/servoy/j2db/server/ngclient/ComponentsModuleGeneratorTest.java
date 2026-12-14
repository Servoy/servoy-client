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

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.sablo.specification.PackageSpecification;
import org.sablo.specification.SpecProviderState;
import org.sablo.specification.WebComponentSpecProvider;
import org.sablo.specification.WebObjectSpecification;
import org.sablo.specification.WebServiceSpecProvider;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Tests of {@link ComponentsModuleGenerator}. The spec providers are static singletons, replaced with mockStatic.
 */
@SuppressWarnings({ "nls", "unchecked" })
class ComponentsModuleGeneratorTest
{
	private MockedStatic<WebComponentSpecProvider> componentProvider;
	private MockedStatic<WebServiceSpecProvider> serviceProvider;

	private static WebObjectSpecification spec(String name, boolean hasDefinition)
	{
		WebObjectSpecification spec = mock(WebObjectSpecification.class);
		when(spec.getName()).thenReturn(name);
		when(spec.getDefinition()).thenReturn(hasDefinition ? name + ".js" : null);
		return spec;
	}

	@BeforeEach
	void setUp()
	{
		WebObjectSpecification[] componentSpecs = { spec("servoydefault-button", true), spec("titanium-only", false), spec("my-tab-panel", true) };
		WebObjectSpecification[] serviceSpecs = { spec("my-service", true), spec("sablo-array", true), spec("unused-service", true) };
		SpecProviderState components = mock(SpecProviderState.class);
		when(components.getAllWebObjectSpecifications()).thenReturn(componentSpecs);
		SpecProviderState services = mock(SpecProviderState.class);
		when(services.getAllWebObjectSpecifications()).thenReturn(serviceSpecs);
		PackageSpecification<WebObjectSpecification> sablo = mock(PackageSpecification.class);
		WebObjectSpecification sabloArray = spec("sablo-array", true);
		when(sablo.getSpecifications()).thenReturn(Map.of("sablo-array", sabloArray));
		when(services.getWebObjectSpecifications()).thenReturn(Map.of("sablo", sablo));

		componentProvider = mockStatic(WebComponentSpecProvider.class);
		componentProvider.when(WebComponentSpecProvider::getSpecProviderState).thenReturn(components);
		serviceProvider = mockStatic(WebServiceSpecProvider.class);
		serviceProvider.when(WebServiceSpecProvider::getSpecProviderState).thenReturn(services);
	}

	@AfterEach
	void tearDown()
	{
		componentProvider.close();
		serviceProvider.close();
	}

	@Test
	void allSpecsWithADefinitionBecomeCamelCasedModules()
	{
		String module = ComponentsModuleGenerator.generateComponentsModule(null, null).toString();

		assertAll(
			() -> assertTrue(module.startsWith("angular.module('servoy-components', [ "), module),
			() -> assertTrue(module.endsWith("']);"), module),
			() -> assertTrue(module.contains("'servoydefaultButton'"), module),
			() -> assertTrue(module.contains("'myTabPanel'"), module),
			() -> assertTrue(module.contains("'myService'"), module),
			() -> assertTrue(module.contains("'unusedService'"), module),
			() -> assertFalse(module.contains("titanium"), module),
			() -> assertFalse(module.contains(",]"), module));
	}

	@Test
	void onlyTheGivenNamesAndTheSabloServicesAreIncluded()
	{
		String module = ComponentsModuleGenerator.generateComponentsModule(Set.of("my-service"), Set.of("my-tab-panel")).toString();

		assertAll(
			() -> assertTrue(module.contains("'myService'"), module),
			() -> assertTrue(module.contains("'sabloArray'"), module),
			() -> assertTrue(module.contains("'myTabPanel'"), module),
			() -> assertFalse(module.contains("unusedService"), module),
			() -> assertFalse(module.contains("servoydefaultButton"), module));
	}

	@Test
	void doGetWritesTheModuleAsJavascript() throws Exception
	{
		HttpServletRequest request = mock(HttpServletRequest.class);
		when(request.getDateHeader(anyString())).thenReturn(-1L);
		HttpServletResponse response = mock(HttpServletResponse.class);
		StringWriter written = new StringWriter();
		when(response.getWriter()).thenReturn(new PrintWriter(written, true));

		new ComponentsModuleGenerator().doGet(request, response);

		String expected = ComponentsModuleGenerator.generateComponentsModule(null, null).toString();
		assertAll(
			() -> assertEquals(expected.length(), written.toString().length()),
			() -> assertTrue(written.toString().contains("'myTabPanel'")),
			() -> verify(response).setContentType("text/javascript"),
			() -> verify(response).setContentLength(written.toString().length()),
			() -> verify(response).setDateHeader(anyString(), anyLong()));
	}
}
