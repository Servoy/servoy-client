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

package com.servoy.j2db.scripting;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.NativeJavaArray;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.Wrapper;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.plugins.IClientPlugin;
import com.servoy.j2db.plugins.IPluginManager;

/**
 * The plugins scope of scripting ({@link PluginScope}): the names and count of
 * the client plugins, a plugin found by name, also by its old name, as its
 * script object that is then kept, and nothing for an unknown name.
 */
@SuppressWarnings("nls")
class PluginScopeTest {
	/** the script object of a test plugin */
	public static class HelloScript implements IScriptable {
		public String js_hello() {
			return "hi";
		}
	}

	private Context cx;
	private IPluginManager pluginManager;
	private PluginScope scope;
	private int scriptObjectCalls;

	@BeforeEach
	void setUp() {
		cx = Context.enter();
		IApplication application = mock(IApplication.class);
		pluginManager = mock(IPluginManager.class);
		when(application.getPluginManager()).thenReturn(pluginManager);
		IClientPlugin window = plugin("window", new HelloScript());
		IClientPlugin http = plugin("http", null);
		when(pluginManager.getPlugins(IClientPlugin.class)).thenReturn(List.of(window, http));
		when(pluginManager.getPlugin(IClientPlugin.class, "window")).thenReturn(window);
		when(pluginManager.getPlugin(IClientPlugin.class, "http")).thenReturn(http);
		scope = new PluginScope(cx.initStandardObjects(), application);
	}

	@AfterEach
	void tearDown() {
		Context.exit();
	}

	/**
	 * Mockito cannot mock IClientPlugin on Java 25, it extends JDK interfaces: a
	 * proxy
	 */
	private IClientPlugin plugin(String name, IScriptable scriptObject) {
		return (IClientPlugin) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { IClientPlugin.class }, (proxy, method, args) -> {
					if ("getName".equals(method.getName()))
						return name;
					if ("getScriptObject".equals(method.getName())) {
						scriptObjectCalls++;
						return scriptObject;
					}
					return null;
				});
	}

	@Test
	void theNamesAndCountOfThePlugins() {
		assertEquals(Integer.valueOf(2), scope.get("length", scope));
		NativeJavaArray names = assertInstanceOf(NativeJavaArray.class, scope.get("allnames", scope));
		assertArrayEquals(new Object[] { "http", "window" }, (Object[]) names.unwrap(), "sorted");
		assertArrayEquals(new Object[] { "http", "window" }, scope.getIds());
	}

	@Test
	void aPluginIsItsScriptObjectThatIsKept() {
		Object window = scope.get("window", scope);
		assertInstanceOf(HelloScript.class, ((Wrapper) window).unwrap());
		assertSame(window, scope.get("window", scope), "kept in the scope");
		assertEquals(1, scriptObjectCalls);
	}

	@Test
	void anOldPluginNameGivesTheNewPlugin() {
		Object menubar = scope.get("menubar", scope);
		assertInstanceOf(HelloScript.class, ((Wrapper) menubar).unwrap());
		assertSame(menubar, scope.get("it2be_menubar", scope));
		assertEquals("window", PluginScope.getUpdatedPluginName("kioskmode"));
		assertEquals("window", PluginScope.getUpdatedPluginName("popupmenu"));
		assertEquals("jasperReports", PluginScope.getUpdatedPluginName("jasperPluginRMI"));
		assertEquals("other", PluginScope.getUpdatedPluginName("other"));
	}

	@Test
	void anUnknownNameOrAPluginWithoutScriptObjectIsNotFound() {
		assertSame(Scriptable.NOT_FOUND, scope.get("unknown", scope));
		assertSame(Scriptable.NOT_FOUND, scope.get("Function", scope));
		assertSame(Scriptable.NOT_FOUND, scope.get("http", scope), "no script object");
	}

	@Test
	void withoutAPluginManagerThereAreNoIds() {
		IApplication application = mock(IApplication.class);
		assertArrayEquals(new Object[0], new PluginScope(cx.initStandardObjects(), application).getIds());
	}
}
