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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.EcmaError;
import org.mozilla.javascript.JavaScriptException;
import org.mozilla.javascript.Scriptable;
import org.slf4j.MDC;

import com.servoy.j2db.IServiceProvider;
import com.servoy.j2db.J2DBGlobals;
import com.servoy.j2db.dataprocessing.ClientInfo;
import com.servoy.j2db.persistence.Solution;

/**
 * The servoy log ({@link Debug}) on a log4j appender of its own: every method
 * logs at its level, a throwable goes with the event, the cause of a wrapped
 * exception and the context of a servoy exception are logged, a javascript
 * error adds its script stack, tracing is switched on and off, and the client
 * of the current service provider is put in the log context while logging.
 */
@SuppressWarnings("nls")
class DebugTest {
	/** keeps the events that reach it, with the log context at that moment */
	private static final class ListAppender extends AbstractAppender {
		final List<LogEvent> events = new ArrayList<>();

		ListAppender() {
			super("debugtest", null, null, true, Property.EMPTY_ARRAY);
		}

		@Override
		public void append(LogEvent event) {
			events.add(event.toImmutable());
		}

		LogEvent last() {
			return events.get(events.size() - 1);
		}
	}

	private static final String NAME = Debug.class.getName();

	private ListAppender appender;
	private boolean tracingBefore;
	private IServiceProvider providerBefore;

	@BeforeEach
	void setUp() {
		LoggerContext context = (LoggerContext) LogManager.getContext(false);
		appender = new ListAppender();
		appender.start();
		LoggerConfig config = new LoggerConfig(NAME, Level.TRACE, false);
		config.addAppender(appender, null, null);
		context.getConfiguration().addLogger(NAME, config);
		context.updateLoggers();
		Debug.init();
		tracingBefore = Debug.tracing();
		providerBefore = J2DBGlobals.getServiceProvider();
	}

	@AfterEach
	void tearDown() {
		if (Debug.tracing() != tracingBefore)
			Debug.toggleTracing();
		J2DBGlobals.setServiceProvider(providerBefore);
		LoggerContext context = (LoggerContext) LogManager.getContext(false);
		context.getConfiguration().removeLogger(NAME);
		context.updateLoggers();
		Debug.init();
		appender.stop();
	}

	private String lastMessage() {
		return appender.last().getMessage().getFormattedMessage();
	}

	@Test
	void everyMethodLogsAtItsLevel() {
		Debug.debug("d");
		Debug.log("i");
		Debug.warn("w");
		Debug.error("e");
		Debug.fatal("f");
		List<Level> levels = appender.events.stream().map(LogEvent::getLevel).toList();
		assertEquals(List.of(Level.DEBUG, Level.INFO, Level.WARN, Level.ERROR, Level.ERROR), levels);
		assertEquals(List.of("d", "i", "w", "e", "f"),
				appender.events.stream().map(e -> e.getMessage().getFormattedMessage()).toList());
		assertTrue(Debug.isDebugEnabled());
	}

	@Test
	void aLevelNumberChoosesTheMethod() {
		Debug.log("d", ILogLevel.DEBUG);
		Debug.log("w", ILogLevel.WARNING);
		Debug.log("e", ILogLevel.ERROR);
		Debug.log("f", ILogLevel.FATAL);
		Debug.log("i", ILogLevel.INFO);
		assertEquals(List.of(Level.DEBUG, Level.WARN, Level.ERROR, Level.ERROR, Level.INFO),
				appender.events.stream().map(LogEvent::getLevel).toList());
	}

	@Test
	void aThrowableGoesWithTheEvent() {
		RuntimeException exception = new RuntimeException("broken");
		Debug.error("failed", exception);
		assertEquals(Level.ERROR, appender.last().getLevel());
		assertEquals("failed", lastMessage());
		assertSame(exception, appender.last().getThrown());

		Debug.error(exception);
		assertEquals("broken", lastMessage(), "the message of the throwable");
		Debug.error(new RuntimeException());
		assertEquals("Throwable", lastMessage(), "a throwable without message");

		Debug.log("careful", exception);
		assertEquals(Level.WARN, appender.last().getLevel());
		assertSame(exception, appender.last().getThrown());
		Debug.log((Object) exception);
		assertEquals(Level.WARN, appender.last().getLevel());
		assertEquals("Throwable", lastMessage());
		Debug.log("no throwable", null);
		assertEquals(Level.INFO, appender.last().getLevel());
		Debug.error("no throwable", null);
		assertEquals(Level.ERROR, appender.last().getLevel());
		assertNull(appender.last().getThrown());
	}

	@Test
	void theContextOfAServoyExceptionIsLogged() {
		ServoyException servoyException = new ServoyException(ServoyException.InternalCodes.CHECKSUM_FAILURE)
				.setContext("form orders");
		Debug.error("save", new RuntimeException("wrapper", servoyException));
		assertTrue(
				appender.events.stream()
						.anyMatch(e -> e.getMessage().getFormattedMessage().contains("Context: form orders")),
				"the context of the cause");
	}

	@Test
	void aJavascriptErrorAddsItsScriptStack() {
		Context cx = Context.enter();
		try {
			Scriptable scope = cx.initStandardObjects();
			EcmaError error = org.junit.jupiter.api.Assertions.assertThrows(EcmaError.class,
					() -> cx.evaluateString(scope, "\n\nnull.x", "orders.js", 1, null));
			Debug.error("script failed", error);
			assertTrue(lastMessage().startsWith("script failed\n"), lastMessage());
			assertTrue(lastMessage().contains("orders.js:3"), lastMessage());

			JavaScriptException thrown = org.junit.jupiter.api.Assertions.assertThrows(JavaScriptException.class,
					() -> cx.evaluateString(scope, "throw { code: 42 }", "thrower.js", 1, null));
			Debug.error("thrown", thrown);
			assertTrue(lastMessage().startsWith("thrown "), lastMessage());
			assertTrue(lastMessage().contains("42"), "the thrown object: " + lastMessage());

			assertEquals("", Debug.getScriptStacktraceFromContext("x"), "no script is running");
		} finally {
			Context.exit();
		}
		assertEquals("", Debug.getScriptStacktraceFromContext("x"), "no context at all");
	}

	@Test
	void tracingIsSwitchedOnAndOff() {
		boolean before = Debug.tracing();
		Debug.toggleTracing();
		assertEquals(!before, Debug.tracing());
		Debug.toggleTracing();
		assertEquals(before, Debug.tracing());
		assertTrue(
				appender.events.stream().anyMatch(e -> "tracing enabled".equals(e.getMessage().getFormattedMessage())));
		assertTrue(appender.events.stream()
				.anyMatch(e -> "tracing disabled".equals(e.getMessage().getFormattedMessage())));
	}

	@Test
	void aTraceIsOnlyLoggedWhenTracing() {
		if (Debug.tracing())
			Debug.toggleTracing();
		appender.events.clear();
		Debug.trace("hidden");
		assertTrue(appender.events.isEmpty());
		Debug.toggleTracing();
		appender.events.clear();
		Debug.trace("shown");
		Debug.trace("with throwable", new RuntimeException("t"));
		Debug.trace(new RuntimeException("only"));
		// toggled tracing is client tracing: it is logged as info and warn, not as
		// trace
		assertEquals(List.of("shown", "with throwable", "Throwable"),
				appender.events.stream().map(e -> e.getMessage().getFormattedMessage()).toList());
		assertEquals(List.of(Level.INFO, Level.WARN, Level.WARN),
				appender.events.stream().map(LogEvent::getLevel).toList());
	}

	@Test
	void theClientIsPutInTheLogContextWhileLogging() throws Exception {
		Solution solution = com.servoy.j2db.dataprocessing.InMemFoundSetFixture.newSolution("crm");
		ClientInfo clientInfo = new ClientInfo();
		clientInfo.setApplicationType(com.servoy.j2db.IApplication.HEADLESS_CLIENT);
		clientInfo.setHostName("host1");
		IServiceProvider provider = (IServiceProvider) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { IServiceProvider.class },
				(proxy, method, args) -> switch (method.getName()) {
				case "getSolution" -> solution;
				case "getClientID" -> "client-1";
				case "getUserName" -> "anna";
				case "getUserUID" -> "uid-7";
				case "getClientInfo" -> clientInfo;
				default -> method.getReturnType() == boolean.class ? Boolean.FALSE : null;
				});
		J2DBGlobals.setServiceProvider(provider);
		Debug.warn("with client");
		var data = appender.last().getContextData();
		assertEquals("client-1", data.getValue("clientid"));
		assertEquals("crm", data.getValue("solution"));
		assertEquals("anna", data.getValue("username"));
		assertEquals("uid-7", data.getValue("useruuid"));
		assertEquals("host1", data.getValue("hostname"));
		assertEquals(
				com.servoy.j2db.IApplication.getApplicationTypeAsString(com.servoy.j2db.IApplication.HEADLESS_CLIENT),
				data.getValue("clienttype"));
		assertNull(MDC.get("clientid"), "the log context is cleared after logging");

		assertTrue(Debug.insertClientInfo(true));
		assertFalse(Debug.insertClientInfo(true), "already in the log context");
		assertFalse(Debug.insertClientInfo(false));
		assertNull(MDC.get("solution"));
	}

	@Test
	void withoutClientTheLogContextStaysEmpty() {
		J2DBGlobals.setServiceProvider(null);
		assertFalse(Debug.insertClientInfo(true));
		Debug.warn("no client");
		assertNull(appender.last().getContextData().getValue("clientid"));
	}

	@Test
	void theLoggerOfTheServoyLogIsUsedByTheBaseLogger() {
		Debug.LOGGER.log("via base");
		assertEquals("via base", lastMessage());
		assertEquals(Level.INFO, appender.last().getLevel());
		RuntimeException exception = new RuntimeException("base");
		Debug.LOGGER.error("base failed", exception);
		assertEquals("base failed", lastMessage());
		assertSame(exception, appender.last().getThrown());
	}

	@Test
	void allLevelsAreSet() {
		Debug.setAllLevels(Level.ERROR);
		try {
			appender.events.clear();
			Debug.warn("not shown");
			Debug.error("shown");
			assertEquals(List.of("shown"),
					appender.events.stream().map(e -> e.getMessage().getFormattedMessage()).toList());
			assertFalse(Debug.isDebugEnabled());
		} finally {
			Debug.setAllLevels(Level.TRACE);
		}
	}
}
