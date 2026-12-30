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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.annotation.WebServlet;

/**
 * The META-INF/web-fragment.xml of servoy_ngclient (SVY-22029): the ngclient servlets and filters that the WAR container and the Servoy
 * Developer Tomcat both register from it. It is metadata-complete, declares exactly the five classes the Developer shares with the WAR,
 * with the url patterns and dispatcher types their annotations had, and none of the nine ngclient servlets and filters still carries a
 * (now dead) WebServlet/WebFilter annotation. The runtime registration is covered by the integration test of com.servoy.eclipse.core.
 * <p>
 * Reading the annotations by reflection is the accepted exception to the rule against structural tests: a container reads them at
 * runtime, and with metadata-complete="true" an annotation would be ignored and only mislead.
 * <p>
 * The file is looked up as a class path resource first (this project is a fragment of servoy_ngclient and shares its class loader),
 * picking the one whose &lt;name&gt; is servoy_ngclient; when the host's META-INF is not on the class path (its output folder holds only
 * classes), it is read from the host project next to this project.
 */
@SuppressWarnings("nls")
class NGClientWebFragmentTest
{
	private static final String HOST = "servoy_ngclient";
	private static final String RESOURCE = "META-INF/web-fragment.xml";

	private static Element root;
	/** name to class, in document order */
	private static final Map<String, String> servlets = new LinkedHashMap<>();
	private static final Map<String, String> filters = new LinkedHashMap<>();
	private static final Map<String, List<String>> servletPatterns = new LinkedHashMap<>();
	private static final Map<String, List<String>> filterPatterns = new LinkedHashMap<>();
	private static final Map<String, List<String>> filterDispatchers = new LinkedHashMap<>();

	@BeforeAll
	static void parseTheFragment() throws Exception
	{
		root = load().getDocumentElement();
		for (Element servlet : children(root, "servlet"))
			servlets.put(text(servlet, "servlet-name"), text(servlet, "servlet-class"));
		for (Element mapping : children(root, "servlet-mapping"))
			servletPatterns.computeIfAbsent(text(mapping, "servlet-name"), n -> new ArrayList<>()).addAll(texts(mapping, "url-pattern"));
		for (Element filter : children(root, "filter"))
			filters.put(text(filter, "filter-name"), text(filter, "filter-class"));
		for (Element mapping : children(root, "filter-mapping"))
		{
			String name = text(mapping, "filter-name");
			filterPatterns.computeIfAbsent(name, n -> new ArrayList<>()).addAll(texts(mapping, "url-pattern"));
			filterDispatchers.computeIfAbsent(name, n -> new ArrayList<>()).addAll(texts(mapping, "dispatcher"));
		}
	}

	private static Document load() throws Exception
	{
		Enumeration<URL> urls = NGClientWebFragmentTest.class.getClassLoader().getResources(RESOURCE);
		while (urls.hasMoreElements())
		{
			try (InputStream in = urls.nextElement().openStream())
			{
				Document document = parse(in);
				if (HOST.equals(text(document.getDocumentElement(), "name"))) return document;
			}
		}
		Path file = projectDirectory().resolveSibling(HOST).resolve(RESOURCE);
		assertTrue(Files.isRegularFile(file), "No " + RESOURCE + " of " + HOST + " on the class path or in " + file);
		try (InputStream in = Files.newInputStream(file))
		{
			return parse(in);
		}
	}

	/**
	 * @return the directory of this test project: the first parent of the class output folder that holds the fragment manifest and the
	 *         test sources (bin/ in Eclipse, target/classes/ in Maven), so the result does not depend on the working directory
	 */
	private static Path projectDirectory() throws Exception
	{
		Path location = Paths.get(NGClientWebFragmentTest.class.getProtectionDomain().getCodeSource().getLocation().toURI());
		for (Path dir = location; dir != null; dir = dir.getParent())
		{
			if (Files.isRegularFile(dir.resolve("META-INF/MANIFEST.MF")) && Files.isDirectory(dir.resolve("src/test/java"))) return dir;
		}
		throw new IllegalStateException("The project directory of servoy_ngclient.tests is not a parent of " + location);
	}

	private static Document parse(InputStream in) throws Exception
	{
		DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
		factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
		factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
		factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
		factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
		factory.setXIncludeAware(false);
		factory.setExpandEntityReferences(false);
		return factory.newDocumentBuilder().parse(in);
	}

	private static List<Element> children(Element parent, String tag)
	{
		List<Element> result = new ArrayList<>();
		NodeList nodes = parent.getChildNodes();
		for (int i = 0; i < nodes.getLength(); i++)
		{
			Node node = nodes.item(i);
			if (node instanceof Element element && tag.equals(element.getTagName())) result.add(element);
		}
		return result;
	}

	private static List<String> texts(Element parent, String tag)
	{
		return children(parent, tag).stream().map(e -> e.getTextContent().trim()).toList();
	}

	private static String text(Element parent, String tag)
	{
		List<String> values = texts(parent, tag);
		return values.isEmpty() ? null : values.get(0);
	}

	@Test
	void theFragmentIsTheOneOfServoyNgclient_andMetadataComplete()
	{
		assertEquals(HOST, text(root, "name"));
		assertEquals("true", root.getAttribute("metadata-complete"));
	}

	@Test
	void itDeclaresExactlyTheTwoSharedFilters_inOrder_namedByTheirClass()
	{
		assertEquals(Map.of(NGClientEntryFilter.class.getName(), NGClientEntryFilter.class.getName(), SelectNGSolutionFilter.class.getName(),
			SelectNGSolutionFilter.class.getName()), filters);
		assertEquals(List.of(NGClientEntryFilter.class.getName(), SelectNGSolutionFilter.class.getName()), List.copyOf(filters.values()));
	}

	@Test
	void itDeclaresExactlyTheThreeSharedServlets_namedByTheirClass()
	{
		assertEquals(Map.of(TusServlet.class.getName(), TusServlet.class.getName(), ComponentsModuleGenerator.class.getName(),
			ComponentsModuleGenerator.class.getName(), ClientFunctionsServlet.class.getName(), ClientFunctionsServlet.class.getName()), servlets);
	}

	@Test
	void theFiltersHaveThePatternsAndDispatcherTypesOfTheirFormerAnnotations()
	{
		assertAll(
			() -> assertEquals(List.of("/solutions/*", "/spec/*"), filterPatterns.get(NGClientEntryFilter.class.getName())),
			() -> assertEquals(List.of("REQUEST", "FORWARD"), filterDispatchers.get(NGClientEntryFilter.class.getName())),
			() -> assertEquals(List.of("/servoy-ngclient/solutions.js", "/servoy-ngclient"),
				filterPatterns.get(SelectNGSolutionFilter.class.getName())),
			() -> assertEquals(List.of("REQUEST", "FORWARD"), filterDispatchers.get(SelectNGSolutionFilter.class.getName())));
	}

	@Test
	void theServletsHaveThePatternsOfTheirFormerAnnotations()
	{
		assertAll(
			() -> assertEquals(List.of("/tus/*"), servletPatterns.get(TusServlet.class.getName())),
			() -> assertEquals(List.of("/js/servoy-components.js"), servletPatterns.get(ComponentsModuleGenerator.class.getName())),
			() -> assertEquals(List.of("/clientfunctions.js"), servletPatterns.get(ClientFunctionsServlet.class.getName())));
	}

	@ParameterizedTest
	@ValueSource(classes = { MediaResourcesServlet.class, AngularIndexPageFilter.class, NGLocalesFilter.class, NGCachingFilter.class })
	void theWarOnlyClassesAreNotInTheFragment(Class< ? > warOnly)
	{
		// the Developer replaces or does not use these; they are registered in the WAR web.xml template
		assertAll(() -> assertTrue(!servlets.containsValue(warOnly.getName()), warOnly + " is a servlet of the fragment"),
			() -> assertTrue(!filters.containsValue(warOnly.getName()), warOnly + " is a filter of the fragment"));
	}

	@ParameterizedTest
	@ValueSource(classes = { TusServlet.class, ComponentsModuleGenerator.class, ClientFunctionsServlet.class, MediaResourcesServlet.class, NGClientEntryFilter.class, SelectNGSolutionFilter.class, AngularIndexPageFilter.class, NGLocalesFilter.class, NGCachingFilter.class })
	void noNgclientServletOrFilterCarriesADeadAnnotation(Class< ? > type)
	{
		assertAll(() -> assertNull(type.getAnnotation(WebServlet.class), type + " still has @WebServlet"),
			() -> assertNull(type.getAnnotation(WebFilter.class), type + " still has @WebFilter"));
	}
}
