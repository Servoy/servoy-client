package com.servoy.j2db.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Properties;

import org.junit.jupiter.api.Test;

class DeveloperPreferencesTest {
	@Test
	void defaultsAreUsedWhenNothingIsSet() {
		DeveloperPreferences prefs = new DeveloperPreferences(new Properties());
		assertEquals(DeveloperPreferences.DUMMY_AUTHENTICATION_DEFAULT, prefs.getUseDummyAuth());
		assertEquals(DeveloperPreferences.SERIALIZING_PROXY_DEFAULT, prefs.useSerializingDataserverProxy());
	}

	@Test
	void setUseDummyAuthIsReadBack() {
		Properties props = new Properties();
		DeveloperPreferences prefs = new DeveloperPreferences(props);
		prefs.setUseDummyAuth(false);
		assertFalse(prefs.getUseDummyAuth());
		assertEquals("false", props.getProperty(DeveloperPreferences.DUMMY_AUTHENTICATION_SETTING));
		prefs.setUseDummyAuth(true);
		assertTrue(prefs.getUseDummyAuth());
	}

	@Test
	void serializingProxyFollowsProperty() {
		Properties props = new Properties();
		props.setProperty(DeveloperPreferences.SERIALIZING_PROXY_SETTING, "false");
		assertFalse(new DeveloperPreferences(props).useSerializingDataserverProxy());
		props.setProperty(DeveloperPreferences.SERIALIZING_PROXY_SETTING, "true");
		assertTrue(new DeveloperPreferences(props).useSerializingDataserverProxy());
	}
}
