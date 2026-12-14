package com.servoy.j2db.server.ngclient.scripting;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;

@SuppressWarnings("nls")
class WebBaseFunctionTest
{
	private static class TestFunction extends WebBaseFunction
	{
		TestFunction()
		{
			super(null);
		}

		@Override
		public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args)
		{
			return null;
		}
	}

	@Test
	void convertArgumentsOfNullOrEmptyReturnsSameArray()
	{
		TestFunction f = new TestFunction();
		Object[] empty = new Object[0];
		assertNull(f.convertArguments(null, null));
		assertSame(empty, f.convertArguments(empty, null));
	}

	@Test
	void prototypeAndParentScopeAreStored()
	{
		TestFunction f = new TestFunction();
		Scriptable s = new org.mozilla.javascript.NativeObject();
		f.setPrototype(s);
		f.setParentScope(s);
		assertSame(s, f.getPrototype());
		assertSame(s, f.getParentScope());
	}

	@Test
	void scriptableDefaults()
	{
		TestFunction f = new TestFunction();
		assertEquals("Function", f.getClassName());
		assertNull(f.get("a", f));
		assertNull(f.get(0, f));
		assertFalse(f.has("a", f));
		assertFalse(f.has(0, f));
		assertArrayEquals(new Object[0], f.getIds());
		assertNull(f.getDefaultValue(String.class));
		assertFalse(f.hasInstance(f));
		assertNull(f.construct(null, f, new Object[0]));
	}
}
