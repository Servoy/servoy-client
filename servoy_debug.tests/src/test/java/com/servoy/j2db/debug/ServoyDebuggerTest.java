package com.servoy.j2db.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mozilla.javascript.BeanProperty;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.JavaMembers;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.Wrapper;
import org.mozilla.javascript.debug.DebugFrame;
import org.mozilla.javascript.debug.DebuggableScript;

import com.servoy.j2db.IServiceProvider;
import com.servoy.j2db.J2DBGlobals;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.ScriptObjectRegistry;
import com.servoy.j2db.scripting.annotations.AnnotationManagerReflection;
import com.servoy.j2db.scripting.annotations.JSReadonlyProperty;
import com.servoy.j2db.server.shared.PerformanceData;

class ServoyDebuggerTest {
	private final List<ProfileData> profiles = new ArrayList<>();
	private final List<IProfileListener> listeners = new ArrayList<>();
	private ServoyDebugger debugger;
	private ByteArrayOutputStream wire;

	@BeforeEach
	void setUp() throws Exception {
		Socket socket = mock(Socket.class);
		wire = new ByteArrayOutputStream();
		when(socket.getOutputStream()).thenReturn(wire);
		debugger = new ServoyDebugger(socket, "file.js", "session", mock(Context.class), listeners);
	}

	@AfterEach
	void tearDown() {
		listeners.clear();
	}

	private static ServoyDebugFrame frameWithProfile(String name) {
		ServoyDebugFrame frame = mock(ServoyDebugFrame.class);
		when(frame.getProfileData()).thenReturn(new ProfileData(name, 10, null, "x.js", null, false, null, null));
		return frame;
	}

	@Test
	void constructorSendsInitPacket() {
		String sent = wire.toString();
		assertTrue(sent.contains("<init"), sent);
		assertTrue(sent.contains("session"), sent);
		assertTrue(sent.contains("file.js"), sent);
	}

	@Test
	void nestedFramesAreReportedAsOneProfileTreeWhenOutermostExits() {
		listeners.add(profiles::add);
		ServoyDebugFrame outer = frameWithProfile("outer");
		ServoyDebugFrame inner1 = frameWithProfile("inner1");
		ServoyDebugFrame inner2 = frameWithProfile("inner2");

		debugger.onenter(outer);
		debugger.onenter(inner1);
		debugger.onexit(inner1);
		debugger.onenter(inner2);
		debugger.onexit(inner2);
		assertTrue(profiles.isEmpty(), "nothing is reported before the outermost frame exits");
		debugger.onexit(outer);

		assertEquals(1, profiles.size());
		ProfileData root = profiles.get(0);
		assertEquals("outer", root.getMethodName());
		assertEquals(2, root.getChildren().length);
		assertEquals("inner1", root.getChildren()[0].getMethodName());
		assertEquals("inner2", root.getChildren()[1].getMethodName());
	}

	@Test
	void allListenersReceiveProfileAndStateIsResetForNextCall() {
		List<ProfileData> second = new ArrayList<>();
		listeners.add(profiles::add);
		listeners.add(second::add);

		ServoyDebugFrame first = frameWithProfile("first");
		debugger.onenter(first);
		debugger.onexit(first);
		ServoyDebugFrame next = frameWithProfile("next");
		debugger.onenter(next);
		debugger.onexit(next);

		assertEquals(2, profiles.size());
		assertEquals(2, second.size());
		assertEquals("next", profiles.get(1).getMethodName());
		assertEquals(0, profiles.get(1).getChildren().length, "state of the first call must not leak into the second");
	}

	@Test
	void getFrameGivesProfilingFrameWhenListenersPresent() {
		listeners.add(profiles::add);
		try (MockedStatic<J2DBGlobals> globals = mockStatic(J2DBGlobals.class)) {
			DebugFrame frame = debugger.getFrame(mock(Context.class), mock(DebuggableScript.class));
			assertInstanceOf(ServoyDebugFrame.class, frame);
		}
	}

	@Test
	void getFrameWithoutListenersGivesPlainFrameThatTracksPerformance() {
		DebuggableScript script = mock(DebuggableScript.class);
		when(script.getSourceName()).thenReturn("scope.js");
		PerformanceData performance = mock(PerformanceData.class);
		when(performance.startAction(anyString(), anyLong(), anyInt(), anyString(), anyString()))
				.thenReturn(Long.valueOf(7));
		debugger.performanceData = performance;
		IServiceProvider client = mock(IServiceProvider.class);
		Solution solution = mock(Solution.class);
		when(solution.getName()).thenReturn("sol");
		when(client.getSolution()).thenReturn(solution);
		when(client.getClientID()).thenReturn("client-1");

		try (MockedStatic<J2DBGlobals> globals = mockStatic(J2DBGlobals.class)) {
			globals.when(J2DBGlobals::getServiceProvider).thenReturn(client);
			DebugFrame frame = debugger.getFrame(mock(Context.class), script);
			assertTrue(!(frame instanceof ServoyDebugFrame));

			frame.onEnter(mock(Context.class), null, null, new Object[0]);
			verify(performance).startAction(org.mockito.ArgumentMatchers.startsWith("scope.js"), anyLong(), anyInt(),
					eq("client-1"), eq("sol"));
			frame.onExit(mock(Context.class), false, null);
			verify(performance).endAction(Long.valueOf(7), "client-1");
		}
	}

	@Test
	void readonlyPropertyShowsDebuggerRepresentationInsteadOfCallingGetter() {
		Wrapper wrapper = mock(Wrapper.class, org.mockito.Mockito.withSettings().extraInterfaces(Scriptable.class));
		when(wrapper.unwrap()).thenReturn("wrapped");
		JavaMembers members = mock(JavaMembers.class);
		BeanProperty property = mock(BeanProperty.class);
		when(members.getField("prop", false)).thenReturn(property);
		JSReadonlyProperty annotation = mock(JSReadonlyProperty.class);
		when(annotation.debuggerRepresentation()).thenReturn("<lazy>");
		AnnotationManagerReflection annotations = mock(AnnotationManagerReflection.class);
		when(annotations.getAnnotation(any(), eq(String.class), eq(JSReadonlyProperty.class))).thenReturn(annotation);

		try (MockedStatic<ScriptObjectRegistry> registry = mockStatic(ScriptObjectRegistry.class);
				MockedStatic<AnnotationManagerReflection> manager = mockStatic(AnnotationManagerReflection.class)) {
			registry.when(() -> ScriptObjectRegistry.getJavaMembers(String.class, null)).thenReturn(members);
			manager.when(AnnotationManagerReflection::getInstance).thenReturn(annotations);

			assertEquals("<lazy>",
					debugger.getDebuggerPropertyValue((Scriptable) wrapper, "prop", (Scriptable) wrapper));
		}
	}

	private static int anyInt() {
		return org.mockito.ArgumentMatchers.anyInt();
	}

	@Test
	void framesCreatedWhileAFrameRunsAreReportedAsItsChildren() {
		listeners.add(profiles::add);
		DebuggableScript outerScript = mock(DebuggableScript.class);
		when(outerScript.getFunctionName()).thenReturn("outer");
		when(outerScript.getSourceName()).thenReturn("outer.js");
		DebuggableScript innerScript = mock(DebuggableScript.class);
		when(innerScript.getFunctionName()).thenReturn("inner");
		when(innerScript.getSourceName()).thenReturn("inner.js");
		Context cx = mock(Context.class);

		try (MockedStatic<J2DBGlobals> globals = mockStatic(J2DBGlobals.class)) {
			DebugFrame outer = debugger.getFrame(cx, outerScript);
			outer.onEnter(cx, null, null, new Object[0]);
			DebugFrame inner = debugger.getFrame(cx, innerScript);
			inner.onEnter(cx, null, null, new Object[0]);
			inner.onExit(cx, false, null);
			assertTrue(profiles.isEmpty(), "the tree is only reported when the outermost frame exits");
			outer.onExit(cx, false, null);
		}

		assertEquals(1, profiles.size());
		ProfileData root = profiles.get(0);
		assertEquals("outer", root.getMethodName());
		assertEquals(1, root.getChildren().length);
		ProfileData child = root.getChildren()[0];
		assertEquals("inner", child.getMethodName());
		assertSame(root, child.getParent());
		assertTrue(child.getParentSourceCall().startsWith("outer.js#"), child.getParentSourceCall());
	}
}
