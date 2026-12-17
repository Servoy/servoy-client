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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.NativeError;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.util.ILogLevel;

/**
 * The logger of scripting ({@link JSLogger}, {@link JSLogBuilder}): its level
 * is set by a builder or a level number, a message is logged at the level of
 * its builder with its parameters, a java exception goes with it, and a
 * javascript error adds its name, message and stack.
 */
@SuppressWarnings("nls")
class JSLoggerTest {
	private static final String NAME = "svy.test.jslogger";

	/** keeps the events that reach it */
	private static final class ListAppender extends AbstractAppender {
		final List<LogEvent> events = new ArrayList<>();

		ListAppender() {
			super("list", null, null, true, Property.EMPTY_ARRAY);
		}

		@Override
		public void append(LogEvent event) {
			events.add(event.toImmutable());
		}
	}

	private ListAppender appender;
	private LoggerConfig loggerConfig;
	private JSLogger logger;

	@BeforeEach
	void setUp() {
		LoggerContext context = (LoggerContext) LogManager.getContext(false);
		Configuration configuration = context.getConfiguration();
		appender = new ListAppender();
		appender.start();
		loggerConfig = new LoggerConfig(NAME, Level.TRACE, false);
		loggerConfig.addAppender(appender, null, null);
		configuration.addLogger(NAME, loggerConfig);
		context.updateLoggers();
		logger = new JSLogger(NAME);
	}

	@AfterEach
	void tearDown() {
		LoggerContext context = (LoggerContext) LogManager.getContext(false);
		context.getConfiguration().removeLogger(NAME);
		context.updateLoggers();
		appender.stop();
	}

	@Test
	void theLevelIsSetByABuilderOrANumber() {
		assertEquals("TRACE", logger.level());
		assertTrue(logger.isTraceEnabled() && logger.isDebugEnabled() && logger.isInfoEnabled()
				&& logger.isWarnEnabled() && logger.isErrorEnabled() && logger.isFatalEnabled());
		logger.setLevel(logger.warn());
		assertEquals("WARN", logger.level());
		assertFalse(logger.isInfoEnabled());
		assertTrue(logger.isWarnEnabled());
		logger.setLevel(ILogLevel.DEBUG);
		assertEquals("DEBUG", logger.level());
		assertThrows(IllegalArgumentException.class, () -> logger.setLevel(12345));
	}

	@Test
	void aMessageIsLoggedAtTheLevelOfItsBuilder() {
		logger.info().log("order {} saved", "12");
		logger.debug().log("debug");
		logger.trace().log("trace");
		logger.warn().log((Object) null);
		assertEquals(4, appender.events.size());
		assertEquals(Level.INFO, appender.events.get(0).getLevel());
		assertEquals("order 12 saved", appender.events.get(0).getMessage().getFormattedMessage());
		assertEquals(Level.DEBUG, appender.events.get(1).getLevel());
		assertEquals(Level.TRACE, appender.events.get(2).getLevel());
		assertEquals(Level.WARN, appender.events.get(3).getLevel());
		assertEquals("", appender.events.get(3).getMessage().getFormattedMessage().trim(), "no message");
	}

	@Test
	void aJavaExceptionGoesWithTheMessage() {
		RuntimeException exception = new RuntimeException("broken");
		logger.error().withException(exception).log("failed");
		LogEvent event = appender.events.get(0);
		assertEquals(Level.ERROR, event.getLevel());
		assertSame(exception, event.getThrown());
		assertTrue(event.getMessage().getFormattedMessage().startsWith("failed"),
				event.getMessage().getFormattedMessage());
		logger.fatal().withException("not an exception").log("x");
		assertEquals(null, appender.events.get(1).getThrown());
	}

	@Test
	void aJavascriptErrorAddsItsNameMessageAndStack() {
		Context cx = Context.enter();
		try {
			Scriptable scope = cx.initStandardObjects();
			NativeError error = (NativeError) cx.evaluateString(scope, "new TypeError('bad value')", "test", 1, null);
			logger.error().withException(error).log("check");
			String message = appender.events.get(0).getMessage().getFormattedMessage();
			assertTrue(message.startsWith("check\n\tbad value\n") && message.contains("test:1"), message); // the name
																											// of the
																											// error is
																											// on its
																											// prototype:
																											// not found
																											// on the
																											// error

			logger.warn().withException(error).log();
			String bare = appender.events.get(1).getMessage().getFormattedMessage();
			assertTrue(bare.startsWith("bad value\n") && bare.contains("test:1"), bare);

			logger.info().log();
			assertEquals(3, appender.events.size(), "a log without anything");
		} finally {
			Context.exit();
		}
	}

	@Test
	void alwaysIsLoggedAtAnyLevel() {
		logger.setLevel(logger.error());
		logger.always().log("always");
		logger.info().log("not");
		assertEquals(1, appender.events.size());
		assertEquals("always", appender.events.get(0).getMessage().getFormattedMessage().trim().split("\n")[0]);
	}
}
