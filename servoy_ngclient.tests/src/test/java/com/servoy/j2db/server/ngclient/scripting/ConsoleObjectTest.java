package com.servoy.j2db.server.ngclient.scripting;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.mozilla.javascript.NativeObject;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.IDebugClient;

@SuppressWarnings("nls")
class ConsoleObjectTest
{
	@Test
	void logOnPlainApplicationReportsInfo()
	{
		IApplication app = mock(IApplication.class);
		new ConsoleObject(app).log("hello");
		verify(app).reportJSInfo("hello");
	}

	@Test
	void logOfNullReportsNullString()
	{
		IApplication app = mock(IApplication.class);
		new ConsoleObject(app).log(null);
		verify(app).reportJSInfo("null");
	}

	@Test
	void logOfScriptableUsesScriptableString()
	{
		IApplication app = mock(IApplication.class);
		Scriptable obj = new NativeObject();
		obj.put("a", obj, "b");
		new ConsoleObject(app).log(obj);
		// exact output of Utils.getScriptableString, not obj.toString() ("[object Object]")
		verify(app).reportJSInfo("{a:b}");
	}

	@Test
	void logOnDebugClientGoesToDebuggerAsNonError()
	{
		IDebugClient app = mock(IDebugClient.class);
		new ConsoleObject(app).log("x");
		verify(app).reportToDebugger("x", false);
		verify(app, never()).reportJSInfo(anyString());
	}

	@Test
	void warnOnPlainApplicationReportsWarning()
	{
		IApplication app = mock(IApplication.class);
		new ConsoleObject(app).warn("w");
		verify(app).reportJSWarning("w");
	}

	@Test
	void warnOnDebugClientGoesToDebuggerAsError()
	{
		IDebugClient app = mock(IDebugClient.class);
		new ConsoleObject(app).warn("w");
		verify(app).reportToDebugger("w", true);
	}

	@Test
	void errorOnPlainApplicationReportsMessageAndStackTrace()
	{
		IApplication app = mock(IApplication.class);
		new ConsoleObject(app).error("boom");
		verify(app).reportJSWarning("boom");
		verify(app, org.mockito.Mockito.times(2)).reportJSWarning(anyString());
	}

	@Test
	void errorOnDebugClientGoesToDebuggerAsError()
	{
		IDebugClient app = mock(IDebugClient.class);
		new ConsoleObject(app).error("boom");
		verify(app).reportToDebugger("boom", true);
		verify(app, never()).reportJSWarning(anyString());
	}
}
