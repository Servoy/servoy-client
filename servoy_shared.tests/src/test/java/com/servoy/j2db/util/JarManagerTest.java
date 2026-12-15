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

package com.servoy.j2db.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.servoy.j2db.util.JarManager.ExtensionResource;

/**
 * What the plugin and war code reads from the manifests of jars
 * ({@link JarManager}): the class path, the name and version, the required
 * bundles and the bean classes, and finding the extension resources of a jar.
 */
@SuppressWarnings("nls")
class JarManagerTest {
	@TempDir
	Path dir;

	private URL jar(String name, Manifest manifest) throws Exception {
		Path jar = dir.resolve(name);
		try (JarOutputStream out = manifest == null ? new JarOutputStream(Files.newOutputStream(jar))
				: new JarOutputStream(Files.newOutputStream(jar), manifest)) {
			// only the manifest
		}
		return jar.toUri().toURL();
	}

	private static Manifest manifest(String... keyValues) {
		Manifest manifest = new Manifest();
		Attributes main = manifest.getMainAttributes();
		main.put(Attributes.Name.MANIFEST_VERSION, "1.0");
		for (int i = 0; i < keyValues.length; i += 2) {
			main.putValue(keyValues[i], keyValues[i + 1]);
		}
		return manifest;
	}

	@Test
	void theClassPathOfAJarIsReadFromItsManifest() throws Exception {
		URL jar = jar("plugin.jar", manifest("Class-Path", "lib/a.jar  lib/b.jar"));

		assertEquals(List.of("lib/a.jar", "lib/b.jar"), JarManager.getManifestClassPath(jar));
		assertEquals(List.of(), JarManager.getManifestClassPath(jar("plain.jar", manifest())));
	}

	@Test
	void theNameAndVersionComeFromTheBundleOrModuleHeaders() throws Exception {
		Pair<String, String> bundle = JarManager.getNameAndVersion(
				jar("b.jar", manifest("Bundle-SymbolicName", "com.example.b", "Bundle-Version", "1.2.3")));
		Pair<String, String> module = JarManager.getNameAndVersion(jar("m.jar", manifest("Automatic-Module-Name",
				"com.example.m", "Implementation-Version", "4.5", "Bundle-Version", "9")));

		assertEquals(new Pair<>("com.example.b", "1.2.3"), bundle);
		assertEquals(new Pair<>("com.example.m", "4.5"), module,
				"the implementation version wins over the bundle version");
		assertNull(JarManager.getNameAndVersion(jar("none.jar", null)), "a jar without manifest");
	}

	@Test
	void theRequiredBundlesAreListedWithoutTheirVersions() throws Exception {
		URL jar = jar("r.jar",
				manifest("Require-Bundle", "org.a;bundle-version=\"1.0\", org.b ,org.c;resolution:=optional"));

		assertEquals(List.of("org.a", "org.b", "org.c"), JarManager.getRequiredBundles(jar));
		assertEquals(List.of(), JarManager.getRequiredBundles(jar("n.jar", manifest())));
	}

	@Test
	void unreadableJarsGiveNothing() throws Exception {
		URL missing = dir.resolve("missing.jar").toUri().toURL();

		assertEquals(List.of(), JarManager.getManifestClassPath(missing));
		assertNull(JarManager.getNameAndVersion(missing));
		assertEquals(List.of(), JarManager.getRequiredBundles(missing));
	}

	@Test
	void theClassesMarkedInTheManifestEntriesAreFoundWithoutTheirExtension() {
		Manifest manifest = manifest();
		manifest.getEntries().put("com/example/MyBean.class", attributes("Java-Bean", "True"));
		manifest.getEntries().put("com/example/Proto.ser", attributes("Java-Bean", "true"));
		manifest.getEntries().put("com/example/Other.class", attributes("Java-Bean", "False"));
		manifest.getEntries().put("com/example/NoFlag.class", new Attributes());

		List<String> beans = JarManager.getClassNamesForKey(manifest, JarManager.JAVA_BEAN_ATTRIBUTE);

		assertEquals(2, beans.size(), beans.toString());
		assertTrue(beans.containsAll(List.of("com.example.MyBean", "com.example.Proto")), beans.toString());
	}

	@Test
	void withoutEntriesTheMainAttributesNameTheClass() {
		Manifest manifest = manifest("Name", "com/example/Main.class", "Servoy-Plugin", "TRUE");

		assertEquals(List.of("com.example.Main"),
				JarManager.getClassNamesForKey(manifest, JarManager.SERVOY_PLUGIN_ATTRIBUTE));
	}

	private static Attributes attributes(String key, String value) {
		Attributes attributes = new Attributes();
		attributes.putValue(key, value);
		return attributes;
	}

	@Test
	void anExtensionResourceIsNamedAfterItsJar() throws Exception {
		URL url = new File(dir.toFile(), "plugins/mail.jar").toURI().toURL();

		assertEquals("mail.jar", new ExtensionResource(url, null, 1L).jarFileName);
		assertEquals("plugins/mail.jar", new ExtensionResource(url, "plugins/mail.jar", 1L).jarFileName);
		assertThrows(IllegalArgumentException.class, () -> new ExtensionResource(null, "x.jar", 1L));
	}

	@Test
	void theExtensionsOfAJarAreFoundByItsFileName() throws Exception {
		ExtensionResource mail = new ExtensionResource(new URL("file:/plugins/mail.jar"), "plugins/mail.jar", 1L);
		ExtensionResource lib = new ExtensionResource(new URL("file:/plugins/mail/lib.jar"), "plugins/mail/lib.jar",
				1L);
		List<ExtensionResource> mailGroup = List.of(mail, lib);
		Map<String, List<ExtensionResource>> definitions = new HashMap<>();
		definitions.put("com.servoy.mail", mailGroup);
		definitions.put("com.servoy.pdf",
				List.of(new ExtensionResource(new URL("file:/plugins/pdf.jar"), "pdf.jar", 1L)));

		assertSame(mailGroup, JarManager.getExtensions(definitions, "somewhere/lib.jar"));
		assertSame(mailGroup, JarManager.getExtensions(definitions, "mail.jar"));
		assertNull(JarManager.getExtensions(definitions, "unknown.jar"));
		assertArrayEquals(new URL[] { mail.jarUrl, lib.jarUrl }, JarManager.getUrls(mailGroup));
	}
}
