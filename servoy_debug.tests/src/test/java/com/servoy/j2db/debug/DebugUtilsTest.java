package com.servoy.j2db.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.eclipse.dltk.rhino.dbgp.DBGPDebugger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mozilla.javascript.EvaluatorException;

import com.servoy.j2db.scripting.IExecutingEnviroment;

class DebugUtilsTest
{
	private final Object owner = new Object();
	private final List<String> captured = new ArrayList<>();
	private DBGPDebugger debugger;
	private RemoteDebugScriptEngine engine;

	@BeforeEach
	void setUp()
	{
		debugger = mock(DBGPDebugger.class);
		engine = mock(RemoteDebugScriptEngine.class);
		when(engine.getDebugger()).thenReturn(debugger);
		DebugUtils.setOutputSink(owner, captured::add);
	}

	@AfterEach
	void tearDown()
	{
		DebugUtils.removeOutputSink(owner);
	}

	@Test
	void stdoutIsTrimmedAndCaptured()
	{
		DebugUtils.stdoutToDebugger(engine, "  hello  ");
		verify(debugger).outputStdOut("hello" + System.lineSeparator());
		assertEquals(List.of("  hello  "), captured);
	}

	@Test
	void nullMessageIsShownAsNull()
	{
		DebugUtils.stdoutToDebugger(engine, null);
		DebugUtils.stderrToDebugger(engine, null);
		verify(debugger).outputStdOut("<null>" + System.lineSeparator());
		verify(debugger).outputStdErr("<null>" + System.lineSeparator());
		assertEquals(List.of("<null>", "<null>"), captured);
	}

	@Test
	void stderrIsForwarded()
	{
		DebugUtils.stderrToDebugger(engine, "bad\n");
		verify(debugger).outputStdErr("bad" + System.lineSeparator());
	}

	@Test
	void infoGetsNewline()
	{
		DebugUtils.infoToDebugger(engine, "info");
		verify(debugger).outputStdOut("info\n");
		assertEquals(List.of("info"), captured);
	}

	@Test
	void nonDebugEngineOrMissingDebuggerIsIgnored()
	{
		DebugUtils.stdoutToDebugger(mock(IExecutingEnviroment.class), "x");
		DebugUtils.stderrToDebugger(mock(IExecutingEnviroment.class), "x");
		DebugUtils.infoToDebugger(mock(IExecutingEnviroment.class), "x");
		DebugUtils.errorToDebugger(mock(IExecutingEnviroment.class), "x", null);
		RemoteDebugScriptEngine noDebugger = mock(RemoteDebugScriptEngine.class);
		DebugUtils.stdoutToDebugger(noDebugger, "x");
		DebugUtils.errorToDebugger(noDebugger, "x", null);
		verify(debugger, never()).outputStdOut(anyString());
		assertTrue(captured.isEmpty());
	}

	@Test
	void staleOwnerCannotRemoveNewerSink()
	{
		Object newer = new Object();
		List<String> newerCaptured = new ArrayList<>();
		DebugUtils.setOutputSink(newer, newerCaptured::add);
		DebugUtils.removeOutputSink(owner);
		DebugUtils.infoToDebugger(engine, "m");
		assertEquals(List.of("m"), newerCaptured);
		assertTrue(captured.isEmpty());
		DebugUtils.removeOutputSink(newer);
		DebugUtils.infoToDebugger(engine, "m2");
		assertEquals(List.of("m"), newerCaptured);
	}

	@Test
	void nullOwnerOrSinkIsIgnored()
	{
		DebugUtils.setOutputSink(null, captured::add);
		DebugUtils.setOutputSink(new Object(), null);
		DebugUtils.removeOutputSink(null);
		DebugUtils.infoToDebugger(engine, "still");
		assertEquals(List.of("still"), captured);
	}

	@Test
	void failingSinkDoesNotBreakForwarding()
	{
		Object failing = new Object();
		Consumer<String> sink = s -> {
			throw new IllegalStateException("sink");
		};
		DebugUtils.setOutputSink(failing, sink);
		DebugUtils.infoToDebugger(engine, "ok");
		verify(debugger).outputStdOut("ok\n");
		DebugUtils.removeOutputSink(failing);
	}

	@Test
	void errorWithMessageOnly()
	{
		DebugUtils.errorToDebugger(engine, "msg", null);
		ArgumentCaptor<String> out = ArgumentCaptor.forClass(String.class);
		verify(debugger).outputStdErr(out.capture());
		assertTrue(out.getValue().startsWith("msg"), out.getValue());
		assertTrue(out.getValue().endsWith("\n"));
	}

	@Test
	void errorWithNullMessageAndNoDetail()
	{
		DebugUtils.errorToDebugger(engine, null, null);
		verify(debugger).outputStdErr("<null>\n");
		assertEquals(List.of("<null>"), captured);
	}

	@Test
	void errorWithObjectDetailAppendsDetail()
	{
		DebugUtils.errorToDebugger(engine, "msg", "detail");
		assertTrue(captured.get(0).startsWith("msg\ndetail"), captured.get(0));
		DebugUtils.errorToDebugger(engine, null, "detail2");
		assertTrue(captured.get(1).startsWith("<null>\ndetail2"), captured.get(1));
	}

	@Test
	void errorWithPlainExceptionIncludesStackTraceOfCause()
	{
		Exception e = new RuntimeException("outer", new IllegalArgumentException("inner-cause"));
		DebugUtils.errorToDebugger(engine, "msg", e);
		assertTrue(captured.get(0).startsWith("msg\n > "), captured.get(0));
		assertTrue(captured.get(0).contains("inner-cause"), captured.get(0));
		DebugUtils.errorToDebugger(engine, null, new RuntimeException("solo"));
		assertTrue(captured.get(1).startsWith("<null>\n > "), captured.get(1));
		assertTrue(captured.get(1).contains("solo"), captured.get(1));
	}

	@Test
	void errorWithRhinoExceptionInCauseChainUsesScriptStack()
	{
		EvaluatorException rhino = new EvaluatorException("rhino-problem");
		DebugUtils.errorToDebugger(engine, "msg", new RuntimeException("wrapper", rhino));
		assertTrue(captured.get(0).startsWith("msg\n"), captured.get(0));
		assertTrue(captured.get(0).contains("rhino-problem"), captured.get(0));
		DebugUtils.errorToDebugger(engine, null, rhino);
		assertTrue(captured.get(1).startsWith("rhino-problem"), captured.get(1));
	}
}
