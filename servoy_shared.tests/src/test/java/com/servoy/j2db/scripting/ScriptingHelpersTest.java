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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.commons.fileupload2.core.FileItem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mozilla.javascript.BaseFunction;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.NativeObject;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.plugins.IFile;
import com.servoy.j2db.server.shared.IPerformanceRegistry;
import com.servoy.j2db.server.shared.PerformanceAggregator;
import com.servoy.j2db.server.shared.PerformanceData;

/**
 * Small scripting helpers without coverage before: a promise that java code
 * resolves or rejects later ({@link Deferred}), a function that is timed in the
 * performance data ({@link FunctionWrapper}), an uploaded file for scripts
 * ({@link JSUpload}), the instanceof check of the top level type names
 * ({@link InstanceOfScope}) and the bounds of a component ({@link JSBounds}).
 */
@SuppressWarnings("nls")
class ScriptingHelpersTest {
	@TempDir
	Path dir;

	private static IApplication application() {
		IApplication application = mock(IApplication.class);
		doAnswer(invocation -> {
			((Runnable) invocation.getArgument(0)).run();
			return null;
		}).when(application).invokeLater(any(Runnable.class));
		when(application.getClientID()).thenReturn("c-1");
		when(application.getSolutionName()).thenReturn("crm");
		return application;
	}

	/**
	 * runs the script with a function makeDeferred() that gives the promise of a
	 * new Deferred, and gives back that Deferred
	 */
	private static Deferred runWithDeferred(Context cx, Scriptable scope, IApplication application, String script) {
		Deferred[] made = new Deferred[1];
		ScriptableObject.putProperty(scope, "makeDeferred", new BaseFunction() {
			@Override
			public Object call(Context c, Scriptable s, Scriptable thisObj, Object[] args) {
				made[0] = new Deferred(application);
				return made[0].getPromise();
			}
		});
		cx.evaluateString(scope, script, "deferred.js", 1, null);
		return made[0];
	}

	@Test
	void aDeferredResolvesItsPromiseLater() {
		Context cx = Context.enter();
		try {
			cx.setLanguageVersion(Context.VERSION_ES6);
			Scriptable scope = cx.initStandardObjects();
			IApplication application = application();
			Deferred deferred = runWithDeferred(cx, scope, application,
					"var result = 'pending'; makeDeferred().then(function(v) { result = 'resolved ' + v; }, function(e) { result = 'rejected ' + e; });");
			assertEquals("pending", String.valueOf(ScriptableObject.getProperty(scope, "result")));
			deferred.resolve("done");
			assertEquals("resolved done", String.valueOf(ScriptableObject.getProperty(scope, "result")));

			Deferred rejected = runWithDeferred(cx, scope, application,
					"var failure = 'pending'; makeDeferred().then(function(v) { failure = 'resolved'; }, function(e) { failure = 'rejected ' + e; });");
			rejected.reject("broken");
			assertEquals("rejected broken", String.valueOf(ScriptableObject.getProperty(scope, "failure")));

			Deferred empty = runWithDeferred(cx, scope, application,
					"var nothing = 'pending'; makeDeferred().then(function(v) { nothing = 'resolved ' + v; });");
			empty.resolve(null);
			assertTrue(String.valueOf(ScriptableObject.getProperty(scope, "nothing")).startsWith("resolved"),
					"a null value also resolves");
		} finally {
			Context.exit();
		}
	}

	private static IPerformanceRegistry registry(int maxEntries) {
		return (IPerformanceRegistry) Proxy.newProxyInstance(ScriptingHelpersTest.class.getClassLoader(),
				new Class<?>[] { IPerformanceRegistry.class }, (proxy, method, args) -> switch (method.getName()) {
				case "getMaxNumberOfEntriesPerContext" -> Integer.valueOf(maxEntries);
				case "getId" -> "test";
				default -> null;
				});
	}

	@Test
	void aWrappedFunctionIsTimedAndDelegatesEverything() {
		Context cx = Context.enter();
		try {
			Scriptable scope = cx.initStandardObjects();
			Function function = (Function) cx.evaluateString(scope, "(function twice(x) { return x * 2; })", "f.js", 1,
					null);
			IPerformanceRegistry registry = registry(IPerformanceRegistry.OFF);
			PerformanceData performance = new PerformanceData(registry, org.slf4j.LoggerFactory.getLogger("perf.test"),
					"test", new PerformanceAggregator(registry));
			FunctionWrapper wrapper = new FunctionWrapper(function, "twice", performance, application());
			assertSame(function, wrapper.getWrappedFunction());
			assertEquals(Double.valueOf(8), Double
					.valueOf(Context.toNumber(wrapper.call(cx, scope, scope, new Object[] { Integer.valueOf(4) }))));
			assertEquals(function.getClassName(), wrapper.getClassName());
			assertSame(function.getPrototype(), wrapper.getPrototype());
			assertSame(function.getParentScope(), wrapper.getParentScope());

			wrapper.put("extra", wrapper, "x");
			assertTrue(wrapper.has("extra", wrapper), "put on the wrapper is put on the function");
			assertEquals("x", wrapper.get("extra", wrapper));
			assertEquals("x", function.get("extra", function));
			wrapper.delete("extra");
			assertFalse(function.has("extra", function));
			wrapper.put(0, wrapper, "zero");
			assertTrue(wrapper.has(0, wrapper));
			assertEquals("zero", wrapper.get(0, wrapper));
			wrapper.delete(0);
			assertFalse(wrapper.has(0, wrapper));
			assertArrayEquals(function.getIds(), wrapper.getIds());
			assertEquals(function.getDefaultValue(String.class), wrapper.getDefaultValue(String.class));
			Scriptable constructed = wrapper.construct(cx, scope, new Object[0]);
			assertTrue(wrapper.hasInstance(constructed), "an object made by the function is its instance");

			Scriptable otherPrototype = cx.newObject(scope);
			wrapper.setPrototype(otherPrototype);
			assertSame(otherPrototype, function.getPrototype());
			wrapper.setParentScope(scope);
			assertSame(scope, function.getParentScope());
		} finally {
			Context.exit();
		}
	}

	@Test
	void aTimedFunctionEndsItsActionAlsoWhenItFails() {
		Context cx = Context.enter();
		try {
			Scriptable scope = cx.initStandardObjects();
			Function failing = (Function) cx.evaluateString(scope, "(function fail() { throw 'broken'; })", "f.js", 1,
					null);
			IPerformanceRegistry registry = registry(100);
			PerformanceData performance = new PerformanceData(registry, org.slf4j.LoggerFactory.getLogger("perf.test"),
					"test", new PerformanceAggregator(registry));
			FunctionWrapper wrapper = new FunctionWrapper(failing, "fail", performance, application());
			org.junit.jupiter.api.Assertions.assertThrows(org.mozilla.javascript.JavaScriptException.class,
					() -> wrapper.call(cx, scope, scope, new Object[0]));
			assertEquals(0, performance.getStartedActions().length, "the action is ended in the finally");
		} finally {
			Context.exit();
		}
	}

	/**
	 * an uploaded file item that keeps its bytes in memory and can also be a servoy
	 * file
	 */
	private static FileItem<?> fileItem(String name, byte[] bytes, File file) {
		List<Class<?>> interfaces = new ArrayList<>(List.of(FileItem.class));
		if (file != null)
			interfaces.add(IFile.class);
		boolean[] deleted = new boolean[1];
		return (FileItem<?>) Proxy.newProxyInstance(ScriptingHelpersTest.class.getClassLoader(),
				interfaces.toArray(new Class<?>[0]), (proxy, method, args) -> switch (method.getName()) {
				case "getName" -> name;
				case "getSize" -> Long.valueOf(bytes.length);
				case "isInMemory" -> Boolean.valueOf(!deleted[0]);
				case "get" -> bytes;
				case "getString" -> new String(bytes, StandardCharsets.UTF_8);
				case "getContentType" -> "text/plain";
				case "getInputStream" -> new ByteArrayInputStream(bytes);
				case "write" -> {
					Files.write((Path) args[0], bytes);
					yield proxy;
				}
				case "delete" -> {
					deleted[0] = true;
					yield proxy;
				}
				case "getFile" -> file;
				case "hashCode" -> Integer.valueOf(System.identityHashCode(proxy));
				case "equals" -> Boolean.valueOf(proxy == args[0]);
				default -> null;
				});
	}

	@Test
	void anUploadGivesItsNameBytesTextAndFields() throws Exception {
		byte[] bytes = "hello upload".getBytes(StandardCharsets.UTF_8);
		JSUpload upload = new JSUpload(fileItem("C:\\users\\anna/docs\\notes.txt", bytes, null),
				Map.of("kind", "note"));
		assertEquals("notes.txt", upload.getName(), "only the last part of a windows or unix path");
		assertEquals(bytes.length, upload.getSize());
		assertTrue(upload.isInMemory());
		assertEquals("hello upload", upload.getString());
		assertArrayEquals(bytes, upload.getBytes());
		assertEquals("text/plain", upload.getContentType());
		assertArrayEquals(bytes, upload.getInputStream().readAllBytes());
		assertArrayEquals(new String[] { "kind" }, upload.getFields());
		assertEquals("note", upload.getFieldValue("kind"));
		assertNull(upload.getFieldValue("other"));
		assertNull(upload.getFile(), "an in memory item has no file");
		assertTrue(upload.lastModified() > 0);
		assertTrue(upload.toString().startsWith("JSUpload:notes.txt, size:12"), upload.toString());

		JSUpload withoutFields = new JSUpload(fileItem("a.txt", bytes, null), null);
		assertArrayEquals(new String[0], withoutFields.getFields());
		assertNull(withoutFields.getFieldValue("kind"));
	}

	@Test
	void anUploadIsWrittenToAFileOrAPathAndDeleted() throws Exception {
		byte[] bytes = "content".getBytes(StandardCharsets.UTF_8);
		File stored = dir.resolve("stored.bin").toFile();
		JSUpload upload = new JSUpload(fileItem("a.bin", bytes, stored), null);
		assertSame(stored, upload.getFile(), "an item that is a servoy file gives its file");

		File target = dir.resolve("target.bin").toFile();
		assertTrue(upload.write(target));
		assertArrayEquals(bytes, Files.readAllBytes(target.toPath()));
		File byPath = dir.resolve("bypath.bin").toFile();
		assertTrue(upload.write(byPath.getPath()));
		assertArrayEquals(bytes, Files.readAllBytes(byPath.toPath()));
		IFile servoyFile = (IFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { IFile.class },
				(proxy, method, args) -> "getFile".equals(method.getName()) ? dir.resolve("viaifile.bin").toFile()
						: null);
		assertTrue(upload.write(servoyFile));
		assertArrayEquals(bytes, Files.readAllBytes(dir.resolve("viaifile.bin")));
		assertFalse(upload.write(Integer.valueOf(1)), "not a file");
		upload.deleteFile();
		assertFalse(upload.isInMemory());
	}

	@Test
	void anInstanceOfScopeKnowsItsTypeInEveryForm() {
		Context cx = Context.enter();
		try {
			Scriptable scope = cx.initStandardObjects();
			InstanceOfScope dates = new InstanceOfScope("JSDate", java.util.Date.class);
			Scriptable wrappedDate = (Scriptable) cx.getWrapFactory().wrap(cx, scope, new java.util.Date(),
					(Class<?>) null);
			assertTrue(dates.hasInstance(wrappedDate));
			assertFalse(dates.hasInstance((Scriptable) cx.getWrapFactory().wrap(cx, scope, "text", (Class<?>) null)));

			InstanceOfScope objects = new InstanceOfScope("NativeObject", NativeObject.class);
			Scriptable plain = cx.newObject(scope);
			assertTrue(objects.hasInstance(plain));
			Scriptable child = cx.newObject(scope);
			child.setPrototype(plain);
			assertTrue(objects.hasInstance(child), "found on the prototype chain");
			assertTrue(objects.hasInstance(new RecordingScriptable(plain)), "a recording scriptable is unwrapped");
			assertTrue(objects.hasInstance(new RecordingScriptable(child)), "and its prototype chain is followed");

			IInstanceOf named = (IInstanceOf) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { IInstanceOf.class, Scriptable.class },
					(proxy, method, args) -> "isInstance".equals(method.getName())
							? Boolean.valueOf("NativeObject".equals(args[0]))
							: null);
			assertTrue(objects.hasInstance((Scriptable) named));
			assertFalse(dates.hasInstance((Scriptable) named));

			assertEquals("NativeObject", objects.getClassName());
			assertEquals("NativeObject", objects.getDefaultValue(String.class));
			assertNull(objects.get("x", objects));
			assertNull(objects.get(0, objects));
			assertFalse(objects.has("x", objects));
			assertFalse(objects.has(0, objects));
			assertEquals(0, objects.getIds().length);
			objects.put("x", objects, "y");
			objects.put(0, objects, "y");
			objects.delete("x");
			objects.delete(0);
			objects.setParentScope(scope);
			objects.setPrototype(scope);
			assertNull(objects.getParentScope(), "nothing is kept");
			assertNull(objects.getPrototype());
		} finally {
			Context.exit();
		}
	}

	@Test
	void theBoundsOfAComponentKeepTheirValues() {
		JSBounds bounds = new JSBounds(1, 2, 3, 4);
		assertEquals(1, bounds.getX());
		assertEquals(2, bounds.getY());
		assertEquals(3, bounds.getWidth());
		assertEquals(4, bounds.getHeight());
		bounds.setX(10);
		bounds.setY(20);
		bounds.setWidth(30);
		bounds.setHeight(40);
		assertEquals(10, bounds.getX());
		assertEquals(20, bounds.getY());
		assertEquals(30, bounds.getWidth());
		assertEquals(40, bounds.getHeight());
	}
}
