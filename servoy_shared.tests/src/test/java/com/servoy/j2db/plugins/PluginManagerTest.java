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

package com.servoy.j2db.plugins;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.beans.PropertyChangeEvent;
import java.io.File;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import javax.swing.Icon;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.servoy.j2db.dataprocessing.IColumnConverter;
import com.servoy.j2db.dataprocessing.IColumnValidator;
import com.servoy.j2db.dataprocessing.IUIConverter;
import com.servoy.j2db.scripting.IScriptable;
import com.servoy.j2db.util.ExtendableURLClassLoader;
import com.servoy.j2db.util.JarManager.ExtensionResource;

/**
 * The plugins of a client and the application server ({@link PluginManager}):
 * plugins contributed as a service are loaded from the jars of the plugins, a
 * client plugin without a name or with a reserved name is left out, the
 * converters and validators of the client plugins are registered, the client
 * plugins hear the solution, locale and window changes, the server plugins are
 * told when the server is initialized and shuts down, all plugins are unloaded
 * on a flush, and the jars of a plugins directory are read, an empty jar is
 * removed.
 */
@SuppressWarnings("nls")
class PluginManagerTest {
	static final List<String> EVENTS = Collections.synchronizedList(new ArrayList<>());

	private static <T> T named(Class<T> type, String name) {
		return type.cast(Proxy.newProxyInstance(PluginManagerTest.class.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> {
					if ("getName".equals(method.getName()))
						return name;
					if (method.getReturnType() == boolean.class)
						return Boolean.FALSE;
					if (method.getReturnType() == int.class)
						return Integer.valueOf(0);
					return null;
				}));
	}

	/** the base of the test client plugins: it records what happens to it */
	public abstract static class RecordingClientPlugin implements IClientPlugin {
		IClientPluginAccess access;

		public void load() {
			EVENTS.add("load " + getName());
		}

		public void unload() {
			EVENTS.add("unload " + getName());
		}

		public Properties getProperties() {
			return null;
		}

		public void initialize(IClientPluginAccess app) {
			access = app;
			EVENTS.add("init " + getName());
		}

		public Icon getImage() {
			return null;
		}

		public IScriptable getScriptObject() {
			return null;
		}

		public void propertyChange(PropertyChangeEvent evt) {
			EVENTS.add(getName() + " heard " + evt.getPropertyName());
		}
	}

	/** a client plugin with converters and a validator */
	public static class GoodPlugin extends RecordingClientPlugin
			implements IColumnConverterProvider, IUIConverterProvider, IColumnValidatorProvider {
		public String getName() {
			return "good";
		}

		public IColumnConverter[] getColumnConverters() {
			return new IColumnConverter[] { named(IColumnConverter.class, "columnConverter"), null };
		}

		public IUIConverter[] getUIConverters() {
			return new IUIConverter[] { named(IUIConverter.class, "uiConverter") };
		}

		public IColumnValidator[] getColumnValidators() {
			return new IColumnValidator[] { named(IColumnValidator.class, "validator") };
		}
	}

	/** a client plugin named with a reserved word */
	public static class ReservedNamePlugin extends RecordingClientPlugin {
		public String getName() {
			return "class";
		}
	}

	/** a client plugin without a name */
	public static class NamelessPlugin extends RecordingClientPlugin {
		public String getName() {
			return " ";
		}
	}

	/** a server plugin that hears the initialization and shutdown of the server */
	public static class ServerPlugin implements IServerPlugin, IPostInitializeListener, IPreShutdownListener {
		public void load() {
			EVENTS.add("load server");
		}

		public void unload() {
			EVENTS.add("unload server");
		}

		public Properties getProperties() {
			return null;
		}

		public void initialize(IServerAccess app) {
			EVENTS.add("init server");
		}

		public Map<String, String> getRequiredPropertyNames() {
			return null;
		}

		public void afterInit() {
			EVENTS.add("after init server");
		}

		public void beforeShutdown() {
			EVENTS.add("before shutdown server");
		}
	}

	@TempDir
	Path temp;

	private PluginManager manager;

	@BeforeEach
	void setUp() throws Exception {
		EVENTS.clear();
		Path services = temp.resolve("services");
		Files.createDirectories(services.resolve("META-INF/services"));
		Files.writeString(services.resolve("META-INF/services/" + IPlugin.class.getName()),
				String.join("\n", GoodPlugin.class.getName(), ReservedNamePlugin.class.getName(),
						NamelessPlugin.class.getName(), ServerPlugin.class.getName()),
				StandardCharsets.UTF_8);
		// the plugin classes are found by the jar they come from: here the classes of
		// the tests
		URL pluginClasses = GoodPlugin.class.getProtectionDomain().getCodeSource().getLocation();
		manager = new PluginManager(List.of(new ExtensionResource(pluginClasses, 0)),
				List.of(new ExtensionResource(services.toUri().toURL(), 0)), getClass().getClassLoader());
	}

	@AfterEach
	void tearDown() {
		PluginManager.dispose();
	}

	private static IClientPluginAccess access() {
		return (IClientPluginAccess) Proxy.newProxyInstance(PluginManagerTest.class.getClassLoader(),
				new Class<?>[] { IClientPluginAccess.class }, (proxy, method, args) -> null);
	}

	@Test
	void theClientPluginsWithAValidNameAreLoadedAndInitialized() {
		IClientPluginAccess access = access();
		manager.initClientPlugins(null, access);
		IClientPlugin good = manager.getClientPlugin("good");
		assertNotNull(good);
		assertSame(access, ((GoodPlugin) good).access);
		assertNull(manager.getClientPlugin("class"), "a reserved word");
		assertNull(manager.getClientPlugin(" "), "no name");
		assertEquals(List.of(good), manager.getPlugins(IClientPlugin.class));
		assertSame(good, manager.getPlugin(IClientPlugin.class, "good"));
		assertNull(manager.getPlugin(IServerPlugin.class, "good"), "only client plugins by name");
		assertTrue(EVENTS.contains("init good"));
		assertFalse(EVENTS.contains("init class"));
	}

	@Test
	void theConvertersAndValidatorsOfTheClientPluginsAreRegistered() {
		manager.initClientPlugins(null, access());
		assertEquals("columnConverter", manager.getColumnConverterManager().getConverter("columnConverter").getName());
		assertEquals(1,
				((PluginManager.ConverterManager<?>) manager.getColumnConverterManager()).getConverters().size(),
				"a null is skipped");
		assertEquals("uiConverter", manager.getUIConverterManager().getConverter("uiConverter").getName());
		assertEquals("validator", manager.getColumnValidatorManager().getValidator("validator").getName());
		assertNull(manager.getColumnValidatorManager().getValidator("missing"));
	}

	@Test
	void theClientPluginsHearTheSolutionLocaleAndWindowChanges() {
		manager.initClientPlugins(null, access());
		EVENTS.clear();
		for (String property : new String[] { IPlugin.PROPERTY_SOLUTION, IPlugin.PROPERTY_LOCALE,
				IPlugin.PROPERTY_CURRENT_WINDOW, "other" }) {
			manager.propertyChange(new PropertyChangeEvent(this, property, null, "x"));
		}
		assertEquals(List.of("good heard " + IPlugin.PROPERTY_SOLUTION, "good heard " + IPlugin.PROPERTY_LOCALE,
				"good heard " + IPlugin.PROPERTY_CURRENT_WINDOW), EVENTS);
	}

	@Test
	void theServerPluginsAreToldOfTheInitializationAndShutdownOfTheServer() {
		IServerAccess serverAccess = (IServerAccess) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { IServerAccess.class }, (proxy, method, args) -> null);
		manager.initServerPlugins(serverAccess);
		assertEquals(1, manager.getServerPlugins().size());
		assertEquals(manager.getServerPlugins(), manager.getPlugins(IServerPlugin.class));
		assertTrue(EVENTS.containsAll(List.of("load server", "init server", "after init server")), EVENTS.toString());
		manager.notifyShutdownServerPlugins();
		assertTrue(EVENTS.contains("before shutdown server"));
	}

	@Test
	void aFlushUnloadsAllPlugins() {
		manager.initClientPlugins(null, access());
		manager.initServerPlugins((IServerAccess) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { IServerAccess.class }, (proxy, method, args) -> null));
		EVENTS.clear();
		manager.flushCachedItems();
		assertTrue(EVENTS.containsAll(List.of("unload good", "unload server")), EVENTS.toString());
		assertTrue(manager.getServerPlugins().isEmpty(), "forgotten");
	}

	@Test
	void theJarsOfAPluginsDirectoryAreReadAndAnEmptyJarIsRemoved() throws Exception {
		PluginManager.dispose();
		Path dir = Files.createDirectories(temp.resolve("plugins"));
		Path empty = Files.createFile(dir.resolve("empty.jar"));
		Path jar = dir.resolve("real.jar");
		try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(jar))) {
			zip.putNextEntry(new java.util.zip.ZipEntry("readme.txt"));
			zip.write("x".getBytes(StandardCharsets.UTF_8));
			zip.closeEntry();
		}
		PluginManager fromDir = new PluginManager(dir.toString(), getClass().getClassLoader());
		assertEquals(new File(dir.toString()), fromDir.getPluginsDir());
		assertFalse(Files.exists(empty), "a 0 byte jar is left from an upgrade: removed");
		ExtendableURLClassLoader loader = (ExtendableURLClassLoader) fromDir.getClassLoader();
		assertTrue(loader.hasURL(jar.toUri().toURL()),
				"the jar of the directory is on the class loader of the plugins");
		assertSame(loader, fromDir.getClassLoader(), "made once");
	}
}
