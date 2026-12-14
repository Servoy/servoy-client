package com.servoy.j2db.server.ngclient.endpoint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sablo.websocket.IWindow;

@SuppressWarnings("nls")
class NGClientSideWindowStateTest
{
	private NGClientSideWindowState state;

	@BeforeEach
	void setUp()
	{
		state = new NGClientSideWindowState(mock(IWindow.class));
	}

	@Test
	void addFormIfAbsentOnlyAddsFirstTime()
	{
		assertTrue(state.addFormIfAbsent("f", "url1"));
		assertFalse(state.addFormIfAbsent("f", "url2"));
		assertEquals("url1", state.getFormUrl("f"));
	}

	@Test
	void unknownFormHasNoUrlAndIsNotAttached()
	{
		assertNull(state.getFormUrl("x"));
		assertFalse(state.isFormAttachedToDOM("x"));
		state.setAttachedToDOM("x", true);
		assertFalse(state.isFormAttachedToDOM("x"));
	}

	@Test
	void attachedFlagIsTrackedPerForm()
	{
		state.addFormIfAbsent("f", "u");
		assertFalse(state.isFormAttachedToDOM("f"));
		state.setAttachedToDOM("f", true);
		assertTrue(state.isFormAttachedToDOM("f"));
		state.setAttachedToDOM("f", false);
		assertFalse(state.isFormAttachedToDOM("f"));
	}

	@Test
	void formDestroyedForgetsForm()
	{
		state.addFormIfAbsent("f", "u");
		state.formDestroyed("f");
		assertNull(state.getFormUrl("f"));
		assertTrue(state.addFormIfAbsent("f", "u2"));
	}

	@Test
	void disposeClearsForms()
	{
		state.addFormIfAbsent("f", "u");
		state.dispose();
		assertNull(state.getFormUrl("f"));
	}
}
