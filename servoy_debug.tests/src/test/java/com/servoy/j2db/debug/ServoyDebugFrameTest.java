package com.servoy.j2db.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.debug.DebuggableScript;

import com.servoy.j2db.J2DBGlobals;

class ServoyDebugFrameTest
{
	private static DebuggableScript script(String functionName, String sourceName, DebuggableScript parent)
	{
		DebuggableScript node = mock(DebuggableScript.class);
		when(node.getFunctionName()).thenReturn(functionName);
		when(node.getSourceName()).thenReturn(sourceName);
		when(node.getParent()).thenReturn(parent);
		return node;
	}

	@Test
	void profileDataUsesFunctionNameAndSource()
	{
		try (MockedStatic<J2DBGlobals> globals = mockStatic(J2DBGlobals.class))
		{
			ServoyDebugger debugger = mock(ServoyDebugger.class);
			ServoyDebugFrame frame = new ServoyDebugFrame(mock(Context.class), script("doIt", "scope.js", null), debugger, null);
			frame.addDataCallProfileData(new DataCallProfileData("Query", "ds", null, 0, 5, "q", null, 1));

			ProfileData data = frame.getProfileData();

			assertEquals("doIt", data.getMethodName());
			assertEquals("scope.js", data.getSourceName());
			assertFalse(data.isInnerFunction());
			assertEquals(1, data.getDataCallProfileDatas().size());
			assertEquals(5, data.getDataQueriesTime());
		}
	}

	@Test
	void anonymousFunctionTakesNameOfEnclosingFunction()
	{
		try (MockedStatic<J2DBGlobals> globals = mockStatic(J2DBGlobals.class))
		{
			DebuggableScript outer = script("outer", "scope.js", null);
			DebuggableScript inner = script("", "scope.js", outer);
			when(inner.getLineNumbers()).thenReturn(new int[] { 9, 3 });
			ServoyDebugFrame frame = new ServoyDebugFrame(mock(Context.class), inner, mock(ServoyDebugger.class), null);

			ProfileData data = frame.getProfileData();

			assertEquals("outer", data.getMethodName());
			assertTrue(data.isInnerFunction());
			assertEquals(3, data.getLineNumbers()[0]);
		}
	}

	@Test
	void subActionNameOverridesFunctionName()
	{
		try (MockedStatic<J2DBGlobals> globals = mockStatic(J2DBGlobals.class))
		{
			ServoyDebugFrame frame = new ServoyDebugFrame(mock(Context.class), script("doIt", "scope.js", null), mock(ServoyDebugger.class), null,
				"onAction");

			assertEquals("onAction", frame.getProfileData().getMethodName());
		}
	}
}
