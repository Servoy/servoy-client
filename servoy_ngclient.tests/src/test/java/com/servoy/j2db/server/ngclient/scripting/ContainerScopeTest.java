package com.servoy.j2db.server.ngclient.scripting;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Callable;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.server.ngclient.IWebFormController;
import com.servoy.j2db.server.ngclient.IWebFormUI;

@SuppressWarnings("nls")
class ContainerScopeTest
{
	private ContainersScope parent;
	private IWebFormUI formUI;
	private List<String> classes;
	private ContainerScope scope;

	@BeforeEach
	void setUp()
	{
		parent = mock(ContainersScope.class);
		IWebFormController fc = mock(IWebFormController.class);
		formUI = mock(IWebFormUI.class);
		when(parent.getFormControler()).thenReturn(fc);
		when(fc.getFormUI()).thenReturn(formUI);
		classes = new ArrayList<>(List.of("a", "b"));
		scope = new ContainerScope(parent, "cont", classes);
	}

	private Object call(String fn, Object... args)
	{
		return ((Callable)scope.get(fn, scope)).call(null, scope, scope, args);
	}

	@Test
	void addStyleClassesAddsNewClassAndPushesToClient()
	{
		assertEquals(Boolean.TRUE, call("addStyleClasses", "c"));
		assertTrue(classes.contains("c"));
		verify(formUI).addContainerStyleClass("cont", "c");
	}

	@Test
	void addStyleClassesOfExistingClassReturnsFalseAndDoesNotPush()
	{
		assertEquals(Boolean.FALSE, call("addStyleClasses", "a"));
		verify(formUI, never()).addContainerStyleClass("cont", "a");
	}

	@Test
	void removeStyleClassesRemovesAndPushesToClient()
	{
		assertEquals(Boolean.TRUE, call("removeStyleClasses", "a"));
		assertFalse(classes.contains("a"));
		verify(formUI).removeContainerStyleClass("cont", "a");
	}

	@Test
	void removeStyleClassesOfMissingClassReturnsFalse()
	{
		assertEquals(Boolean.FALSE, call("removeStyleClasses", "zzz"));
		verify(formUI, never()).removeContainerStyleClass("cont", "zzz");
	}

	@Test
	void hasStyleClassesChecksAllGivenClasses()
	{
		assertEquals(Boolean.TRUE, call("hasStyleClasses", "a", "b"));
		assertEquals(Boolean.FALSE, call("hasStyleClasses", "a", "nope"));
	}

	@Test
	void setCSSStyleWithTwoArgsPushesStyle()
	{
		assertEquals(Boolean.TRUE, call("setCSSStyle", "color", "red"));
		verify(formUI).addContainerCSSStyle("cont", "color", "red");
	}

	@Test
	void setCSSStyleWithOneArgDoesNotPushStyle()
	{
		assertEquals(Boolean.TRUE, call("setCSSStyle", "color"));
		verify(formUI, never()).addContainerCSSStyle(anyString(), anyString(), anyString());
	}

	@Test
	void removeCSSStylePushesRemoval()
	{
		call("removeCSSStyle", "color");
		verify(formUI).removeContainerCSSStyle("cont", "color");
	}

	@Test
	void getStyleClassesWithoutArgsReturnsCurrentClasses()
	{
		assertArrayEquals(new String[] { "a", "b" }, (String[])call("getStyleClasses"));
	}

	@Test
	void scriptableBasics()
	{
		assertEquals("Container", scope.getClassName());
		assertSame(parent, scope.getParentScope());
		assertEquals(Scriptable.NOT_FOUND, scope.get(0, scope));
		assertFalse(scope.has("a", scope));
		assertFalse(scope.has(0, scope));
		assertEquals("ContainerScope[cont]", scope.getDefaultValue(String.class));
		assertFalse(scope.hasInstance(scope));
		assertTrue(scope.getIds().length > 0);
	}
}
