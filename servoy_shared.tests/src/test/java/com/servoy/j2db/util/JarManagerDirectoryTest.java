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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.servoy.j2db.util.JarManager.Extension;
import com.servoy.j2db.util.JarManager.ExtensionResource;

/**
 * How a {@link JarManager} reads a plugin or bean directory: the jars in name
 * order, the jars of sub directories apart, an empty jar that is removed, the
 * bean classes of a manifest grouped by their common package with the jars of
 * their class path, and the classes of a jar that implement a type.
 */
@SuppressWarnings("nls")
class JarManagerDirectoryTest {
	/** a class a jar can name, found through the parent class loader */
	public static class Found implements Runnable {
		public void run() {
		}
	}

	/** an abstract one is not an extension */
	public static abstract class AbstractFound implements Runnable {
	}

	// Windows they stay locked and the directory cannot be deleted
	@TempDir
	Path dir;

	private final JarManager manager = new JarManager() {
	};

	private File jar(File parent, String name, Manifest manifest, String... entries) throws Exception {
		parent.mkdirs();
		File jar = new File(parent, name);
		try (JarOutputStream out = manifest == null ? new JarOutputStream(Files.newOutputStream(jar.toPath()))
				: new JarOutputStream(Files.newOutputStream(jar.toPath()), manifest)) {
			for (String entry : entries) {
				out.putNextEntry(new ZipEntry(entry));
				out.write(1);
				out.closeEntry();
			}
		}
		return jar;
	}

	private static Manifest beans(String classPath, String... classEntries) {
		Manifest manifest = new Manifest();
		manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
		if (classPath != null)
			manifest.getMainAttributes().put(Attributes.Name.CLASS_PATH, classPath);
		for (String entry : classEntries) {
			Attributes attributes = new Attributes();
			attributes.putValue(JarManager.JAVA_BEAN_ATTRIBUTE, "True");
			manifest.getEntries().put(entry, attributes);
		}
		return manifest;
	}

	private static List<String> names(List<ExtensionResource> resources) {
		return resources.stream().map(r -> r.jarFileName).toList();
	}

	@Test
	void theJarsOfADirectoryAreReadInNameOrderAndAnEmptyOneIsRemoved() throws Exception {
		File base = dir.toFile();
		jar(base, "b.jar", null);
		jar(base, "a.zip", null);
		Files.writeString(base.toPath().resolve("readme.txt"), "not a jar");
		File empty = new File(base, "empty.jar");
		assertTrue(empty.createNewFile());

		List<ExtensionResource> libs = manager.loadLibs(base);
		assertEquals(List.of("a.zip", "b.jar"), names(libs));
		assertFalse(empty.exists(), "an empty jar is left over from an upgrade and removed");
		assertTrue(manager.loadLibs(new File(base, "missing")).isEmpty());
	}

	@Test
	void beanClassesAreGroupedByTheirCommonPackageWithTheJarsOfTheirClassPath() throws Exception {
		File base = dir.toFile();
		jar(base, "lib.jar", null);
		jar(base, "beans.jar",
				beans("lib.jar missing.jar", "com/example/beans/One.class", "com/example/beans/Two.class"));
		jar(base, "plain.jar", beans(null));
		jar(new File(base, "sub"), "subbean.jar", null);

		List<ExtensionResource> baseJars = new ArrayList<>();
		List<ExtensionResource> subJars = new ArrayList<>();
		Map<String, List<ExtensionResource>> packages = new HashMap<>();
		List<String> beanClasses = manager.readDir(base, baseJars, subJars, packages, false);

		assertEquals(List.of("beans.jar", "lib.jar", "plain.jar"), names(baseJars));
		assertTrue(beanClasses.containsAll(List.of("com.example.beans.One", "com.example.beans.Two")),
				beanClasses.toString());
		List<ExtensionResource> beanJars = packages.get("com.example.beans");
		assertEquals(List.of("beans.jar", "lib.jar"), names(beanJars), "the bean jar and its class path jar");
		ExtensionResource beansJar = beanJars.get(0);
		assertTrue(beansJar.refersToBeans);
		assertEquals(List.of("lib.jar"), names(beansJar.libs), "a class path jar that does not exist is skipped");
		assertTrue(packages.keySet().stream().anyMatch(key -> key.startsWith("#")),
				"a jar without beans gets a numbered key");
		assertTrue(names(subJars).containsAll(List.of("lib.jar", "subbean.jar")), names(subJars).toString());
	}

	@Test
	void theCommonPackageIsAsLongAsAllClassesShare() throws Exception {
		ExtensionResource one = new ExtensionResource(new URL("file:/one.jar"), "one.jar", 1L);
		ExtensionResource two = new ExtensionResource(new URL("file:/two.jar"), "two.jar", 1L);
		Map<String, List<ExtensionResource>> packages = new HashMap<>();
		JarManager.addCommonPackageToDefinitions(one, List.of("a.b.c.D", "a.b.c.E"), packages);
		JarManager.addCommonPackageToDefinitions(two, List.of("a.b.x.D", "a.b.y.E"), packages);
		JarManager.addCommonPackageToDefinitions(two, List.of("a.b.c.F"), packages);
		assertEquals(List.of("one.jar", "two.jar"), names(packages.get("a.b.c")), "added to the existing group");
		assertEquals(List.of("two.jar"), names(packages.get("a.b")));
	}

	@Test
	void theClassesOfAJarThatImplementATypeAreItsExtensions() throws Exception {
		String found = Found.class.getName().replace('.', '/') + ".class";
		String abstractFound = AbstractFound.class.getName().replace('.', '/') + ".class";
		String other = String.class.getName().replace('.', '/') + ".class";
		File jar = jar(dir.toFile(), "ext.jar", null, found, abstractFound, other, "missing/NotThere.class");
		File resources = jar(dir.toFile(), "resources.jar", null, "images/logo.png");
		ExtensionResource extJar = new ExtensionResource(jar.toURI().toURL(), "ext.jar", jar.lastModified());
		ExtensionResource resourceJar = new ExtensionResource(resources.toURI().toURL(), "resources.jar",
				resources.lastModified());
		ExtendableURLClassLoader loader = ExtendableURLClassLoader.create(new URL[0], getClass().getClassLoader());

		Extension<Runnable>[] extensions = manager.getExtensions(loader, Runnable.class, List.of(extJar, resourceJar));
		assertEquals(1, extensions.length, "only the concrete class that implements the type");
		assertEquals(Found.class, extensions[0].instanceClass);
		assertEquals(extJar, extensions[0].jar);
		assertTrue(extJar.hasClasses);
		assertFalse(resourceJar.hasClasses, "a jar without classes");
		assertArrayEquals(new Class<?>[] { Found.class },
				manager.getAssignableClasses(loader, Runnable.class, List.of(extJar)));
	}
}
