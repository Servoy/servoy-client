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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.PrintWriter;
import java.io.StringWriter;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import com.servoy.j2db.IDebugClientHandler;
import com.servoy.j2db.IDebugNGClient;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.persistence.RootObjectMetaData;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.SolutionMetaData;
import com.servoy.j2db.server.ngclient.property.TestRepository;
import com.servoy.j2db.server.shared.ApplicationServerRegistry;
import com.servoy.j2db.server.shared.IApplicationServerSingleton;
import com.servoy.j2db.util.Settings;
import com.servoy.j2db.util.UUID;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Tests of {@link SelectNGSolutionFilter} with mocked servlet objects. The application server registry is a static singleton,
 * replaced with mockStatic; the solution browsing setting is removed from the {@link Settings} singleton after each test.
 */
@SuppressWarnings("nls")
class SelectNGSolutionFilterTest
{
	private static final String BROWSING_SETTING = "servoy.allowSolutionBrowsing";

	private MockedStatic<ApplicationServerRegistry> registry;
	private IApplicationServerSingleton applicationServer;
	private IRepository repository;
	private HttpServletRequest request;
	private HttpServletResponse response;
	private FilterChain chain;
	private final StringWriter written = new StringWriter();
	private final TestRepository testRepository = new TestRepository()
	{
	};
	private final SelectNGSolutionFilter filter = new SelectNGSolutionFilter();

	@BeforeEach
	void setUp() throws Exception
	{
		applicationServer = mock(IApplicationServerSingleton.class);
		repository = mock(IRepository.class);
		when(applicationServer.getLocalRepository()).thenReturn(repository);
		registry = mockStatic(ApplicationServerRegistry.class);
		registry.when(ApplicationServerRegistry::get).thenReturn(applicationServer);

		request = mock(HttpServletRequest.class);
		response = mock(HttpServletResponse.class);
		chain = mock(FilterChain.class);
		when(response.getWriter()).thenReturn(new PrintWriter(written, true));
	}

	@AfterEach
	void tearDown()
	{
		registry.close();
		Settings.getInstance().remove(BROWSING_SETTING);
	}

	private Solution solution(String name, int solutionType, String titleText) throws Exception
	{
		SolutionMetaData metaData = (SolutionMetaData)testRepository.createRootObjectMetaData(UUID.randomUUID(), name, IRepository.SOLUTIONS, 1, 1);
		metaData.setSolutionType(solutionType);
		Solution solution = (Solution)testRepository.createRootObject(metaData);
		solution.setChangeHandler(new ChangeHandler(testRepository));
		if (titleText != null) solution.setTitleText(titleText);
		return solution;
	}

	private void deployed(Solution... solutions) throws Exception
	{
		RootObjectMetaData[] metaDatas = new RootObjectMetaData[solutions.length];
		for (int i = 0; i < solutions.length; i++)
		{
			metaDatas[i] = (RootObjectMetaData)solutions[i].getMetaData();
			when(repository.getActiveRootObject(solutions[i].getUUID())).thenReturn(solutions[i]);
		}
		when(repository.getRootObjectMetaDatasForType(IRepository.SOLUTIONS)).thenReturn(metaDatas);
	}

	@Test
	void solutionListPageGetsTheAngularAndBootstrapContributions() throws Exception
	{
		when(request.getServletPath()).thenReturn("/servoy-ngclient");

		filter.doFilter(request, response, chain);

		String html = written.toString();
		assertAll(
			() -> verify(response).setContentType("text/html"),
			() -> assertTrue(html.contains("<script src=\"" + NGClientEntryFilter.ANGULAR_JS + "\"></script>"), html),
			() -> assertTrue(html.contains("<link rel=\"stylesheet\" href=\"" + NGClientEntryFilter.BOOTSTRAP_CSS + "\"/>"), html),
			() -> assertFalse(html.contains("<!-- contributions -->"), html),
			() -> verify(chain, never()).doFilter(any(), any()));
	}

	@Test
	void solutionsScriptListsTheNGCompatibleDeployedSolutions() throws Exception
	{
		when(request.getServletPath()).thenReturn("/servoy-ngclient/solutions.js");
		Solution plain = solution("plain", SolutionMetaData.SOLUTION, "My Title");
		Solution ngOnly = solution("ngOnly", SolutionMetaData.NG_CLIENT_ONLY, "i18n:title.key");
		Solution module = solution("aModule", SolutionMetaData.MODULE, null);
		Solution withHash = solution("withHash", SolutionMetaData.SOLUTION, "Title #1");
		withHash.setMustAuthenticate(true);
		deployed(plain, ngOnly, module, withHash);

		filter.doFilter(request, response, chain);

		String js = written.toString();
		assertAll(
			() -> verify(response).setContentType("text/javascript"),
			() -> assertTrue(js.startsWith("angular.module('solutionsListModule', []).value('$solutionsList', {"), js),
			() -> assertTrue(js.contains("{ name : 'plain', titleText : 'My Title', requiresAuth : false }"), js),
			() -> assertTrue(js.contains("{ name : 'ngOnly', titleText : null, requiresAuth : false }"), js),
			() -> assertTrue(js.contains("{ name : 'withHash', titleText : null, requiresAuth : true }"), js),
			() -> assertFalse(js.contains("aModule"), js),
			() -> assertTrue(js.trim().endsWith("]\n});".replace("\n", System.lineSeparator())), js),
			() -> verify(chain, never()).doFilter(any(), any()));
	}

	@Test
	void solutionWithoutActiveReleaseIsSkipped() throws Exception
	{
		when(request.getServletPath()).thenReturn("/servoy-ngclient/solutions.js");
		Solution plain = solution("plain", SolutionMetaData.SOLUTION, null);
		deployed(plain);
		when(repository.getActiveRootObject(plain.getUUID())).thenReturn(null);

		filter.doFilter(request, response, chain);

		assertFalse(written.toString().contains("plain"), written.toString());
	}

	@Test
	void repositoryErrorGivesAnEmptyList() throws Exception
	{
		when(request.getServletPath()).thenReturn("/servoy-ngclient/solutions.js");
		when(repository.getRootObjectMetaDatasForType(IRepository.SOLUTIONS)).thenThrow(new RepositoryException("broken"));

		filter.doFilter(request, response, chain);

		String js = written.toString();
		assertAll(
			() -> assertTrue(js.contains("ngSolutions: ["), js),
			() -> assertFalse(js.contains("name :"), js));
	}

	@Test
	void inDeveloperOnlyTheActiveDebugSolutionIsListed() throws Exception
	{
		when(request.getServletPath()).thenReturn("/servoy-ngclient/solutions.js");
		when(applicationServer.isDeveloperStartup()).thenReturn(true);
		IDebugClientHandler debugClientHandler = mock(IDebugClientHandler.class);
		IDebugNGClient debugClient = mock(IDebugNGClient.class);
		when(applicationServer.getDebugClientHandler()).thenReturn(debugClientHandler);
		when(debugClientHandler.getDebugNGClient()).thenReturn(debugClient);
		Solution active = solution("active", SolutionMetaData.SOLUTION, null);
		when(debugClient.getSolution()).thenReturn(active);

		filter.doFilter(request, response, chain);

		assertAll(
			() -> assertTrue(written.toString().contains("{ name : 'active', titleText : null, requiresAuth : false }"), written.toString()),
			() -> verify(repository, never()).getRootObjectMetaDatasForType(org.mockito.ArgumentMatchers.anyInt()));
	}

	@Test
	void inDeveloperAModuleIsNotListed() throws Exception
	{
		when(request.getServletPath()).thenReturn("/servoy-ngclient/solutions.js");
		when(applicationServer.isDeveloperStartup()).thenReturn(true);
		IDebugClientHandler debugClientHandler = mock(IDebugClientHandler.class);
		IDebugNGClient debugClient = mock(IDebugNGClient.class);
		when(applicationServer.getDebugClientHandler()).thenReturn(debugClientHandler);
		when(debugClientHandler.getDebugNGClient()).thenReturn(debugClient);
		Solution module = solution("aModule", SolutionMetaData.MODULE, null);
		when(debugClient.getSolution()).thenReturn(module);

		filter.doFilter(request, response, chain);

		assertFalse(written.toString().contains("aModule"), written.toString());
	}

	@Test
	void otherPathGoesToTheChain() throws Exception
	{
		when(request.getServletPath()).thenReturn("/servoy-ngclient/other");

		filter.doFilter(request, response, chain);

		assertAll(
			() -> verify(chain).doFilter(request, response),
			() -> assertEquals("", written.toString()));
	}

	@Test
	void disabledSolutionBrowsingGoesToTheChain() throws Exception
	{
		Settings.getInstance().setProperty(BROWSING_SETTING, "false");
		when(request.getServletPath()).thenReturn("/servoy-ngclient");

		filter.doFilter(request, response, chain);

		assertAll(
			() -> verify(chain).doFilter(request, response),
			() -> assertEquals("", written.toString()));
	}
}
