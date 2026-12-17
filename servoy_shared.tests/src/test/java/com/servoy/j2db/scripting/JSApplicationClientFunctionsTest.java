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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URL;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.ExitScriptException;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.INGClientApplication;
import com.servoy.j2db.dataprocessing.ClientInfo;
import com.servoy.j2db.dataprocessing.IClientHost;
import com.servoy.j2db.server.shared.IApplicationServerAccess;
import com.servoy.j2db.ui.IComponent;
import com.servoy.j2db.util.ILogLevel;
import com.servoy.j2db.util.ServoyException;
import com.servoy.j2db.util.UUID;

/**
 * The general functions of application in scripting ({@link JSApplication})
 * that pass on to the client: user and servoy properties, client properties,
 * the client info, uuids, time stamps, output, the server counts, the clipboard
 * and media of an NG client, the form and element that triggered a method, and
 * the last error code.
 */
@SuppressWarnings({ "nls", "deprecation" })
class JSApplicationClientFunctionsTest {
	private IApplication application;
	private JSApplication jsApplication;
	private Properties settings;

	@BeforeEach
	void setUp() {
		application = mock(IApplication.class);
		settings = new Properties();
		settings.setProperty("servoy.test", "yes");
		when(application.getSettings()).thenReturn(settings);
		when(Boolean.valueOf(application.haveRepositoryAccess())).thenReturn(Boolean.TRUE);
		jsApplication = new JSApplication(application);
	}

	@Test
	void userAndServoyProperties() {
		when(application.getUserPropertyNames()).thenReturn(new String[] { "theme" });
		when(application.getUserProperty("theme")).thenReturn("dark");
		assertArrayEquals(new String[] { "theme" }, jsApplication.js_getUserPropertyNames());
		assertEquals("dark", jsApplication.getUserProperty("theme"));
		jsApplication.setUserProperty("theme", "light");
		verify(application).setUserProperty("theme", "light");
		jsApplication.removeUserProperty("theme");
		verify(application).removeUserProperty("theme");
		jsApplication.removeAllUserProperties();
		verify(application).removeAllUserProperties();
		assertArrayEquals(new String[] { "servoy.test" }, jsApplication.getServoyPropertyNames());
		assertEquals("yes", jsApplication.getServoyProperty("servoy.test"));
	}

	@Test
	void clientPropertiesAndTheNG2Flag() {
		when(Boolean.valueOf(application.putClientProperty("k", "v"))).thenReturn(Boolean.TRUE);
		assertTrue(jsApplication.js_putClientProperty("k", "v"));
		assertFalse(jsApplication.js_putClientProperty(null, "v"), "no name");
		when(application.getClientProperty("k")).thenReturn("v");
		assertEquals("v", jsApplication.js_getClientProperty("k"));
		Map<Object, Object> runtime = new HashMap<>();
		runtime.put("NG2", Boolean.TRUE);
		when(application.getRuntimeProperties()).thenReturn(runtime);
		assertEquals(Boolean.TRUE, jsApplication.js_getClientProperty("NG2"), "from the runtime properties");
	}

	@Test
	void theClientInfoAndNames() {
		ClientInfo info = new ClientInfo();
		info.setHostName("pc1");
		info.setHostAddress("10.0.0.1");
		when(application.getClientInfo()).thenReturn(info);
		when(application.getClientOSName()).thenReturn("Windows");
		when(application.getSolutionName()).thenReturn("crm");
		when(application.getUserName()).thenReturn("");
		when(Integer.valueOf(application.getApplicationType())).thenReturn(Integer.valueOf(IApplication.NG_CLIENT));
		assertEquals("pc1", jsApplication.js_getHostName());
		assertEquals("10.0.0.1", jsApplication.js_getIPAddress());
		assertEquals("Windows", jsApplication.js_getOSName());
		assertEquals("crm", jsApplication.js_getSolutionName());
		assertNull(jsApplication.js_getUserName(), "an empty name is no name");
		when(application.getUserName()).thenReturn("admin");
		assertEquals("admin", jsApplication.js_getUserName());
		assertEquals(IApplication.NG_CLIENT, jsApplication.getApplicationType());
		assertTrue(jsApplication.js_getVersion().length() > 0);
		assertEquals("JSApplication[Standard functions]", jsApplication.toString());
	}

	@Test
	void uuidsFromTextBytesOrNew() {
		UUID uuid = UUID.randomUUID();
		assertEquals(uuid, jsApplication.js_getUUID(uuid.toString()));
		assertEquals(uuid, jsApplication.js_getUUID(uuid.toBytes()));
		assertNotEquals(jsApplication.js_getUUID(), jsApplication.js_getUUID());
		assertTrue(jsApplication.js_getUUID((String) null) != null && jsApplication.js_getUUID((byte[]) null) != null,
				"null gives a new one");
	}

	@Test
	void theDateStampIsTheStartOfToday() {
		Calendar today = Calendar.getInstance();
		Calendar stamp = Calendar.getInstance();
		stamp.setTime(jsApplication.js_getDateStamp());
		assertEquals(today.get(Calendar.DAY_OF_YEAR), stamp.get(Calendar.DAY_OF_YEAR));
		assertEquals(0, stamp.get(Calendar.HOUR_OF_DAY));
		assertEquals(0, stamp.get(Calendar.MINUTE));
	}

	@Test
	void theServerTimeAndCountsComeFromTheServer() throws Exception {
		IClientHost host = mock(IClientHost.class);
		Date serverTime = new Date(1000);
		when(application.getClientID()).thenReturn("c1");
		when(application.getClientHost()).thenReturn(host);
		when(host.getServerTime("c1")).thenReturn(serverTime);
		assertSame(serverTime, jsApplication.js_getServerTimeStamp());

		IApplicationServerAccess access = mock(IApplicationServerAccess.class);
		when(application.getApplicationServerAccess()).thenReturn(access);
		when(access.getLicenseNames()).thenReturn(new String[] { "a" });
		when(Integer.valueOf(access.getClientCountForInfo("x"))).thenReturn(Integer.valueOf(4));
		when(Integer.valueOf(access.getActiveClientCount(null))).thenReturn(Integer.valueOf(7));
		assertArrayEquals(new String[] { "a" }, jsApplication.js_getLicenseNames());
		assertEquals(4, jsApplication.js_getClientCountForInfo("x"));
		assertEquals(7, jsApplication.js_getActiveClientCount(false));
		assertEquals(7, jsApplication.js_getActiveUserCount(false));

		when(access.getClientCountForInfo("y")).thenThrow(new java.rmi.RemoteException("down"));
		assertEquals(-1, jsApplication.js_getClientCountForInfo("y"), "an error gives -1");
	}

	@Test
	void serverCallsNeedAccess() throws Exception {
		when(Boolean.valueOf(application.haveRepositoryAccess())).thenReturn(Boolean.FALSE);
		// the real default method of the client, which checks the repository access
		org.mockito.Mockito.doCallRealMethod().when(application).checkAuthorized();
		assertThrows(ServoyException.class, () -> jsApplication.js_getLicenseNames());
		assertThrows(ServoyException.class, () -> jsApplication.js_getClientCountForInfo("x"));
	}

	@Test
	void outputGoesToTheClientAtItsLevel() {
		jsApplication.output("hello");
		verify(application).output("hello", ILogLevel.INFO);
		jsApplication.js_output("warn", ILogLevel.WARNING);
		verify(application).output("warn", ILogLevel.WARNING);
		jsApplication.js_output(new Object[] { "a", Integer.valueOf(1) }, ILogLevel.DEBUG);
		verify(application).output(
				org.mockito.ArgumentMatchers.argThat(o -> o instanceof String s && s.contains("a") && s.contains("1")),
				org.mockito.ArgumentMatchers.eq(ILogLevel.DEBUG));
		jsApplication.js_assert(false, "broken");
		verify(application).assertCondition(false, "broken");
	}

	@Test
	void theClipboardAndMediaOfAnNGClient() {
		assertNull(jsApplication.js_getClipboardString(), "not an NG client");
		assertNull(jsApplication.getMediaURL("logo.png"));
		jsApplication.js_setClipboardContent("x");

		INGClientApplication ng = mock(INGClientApplication.class);
		JSApplication ngApplication = new JSApplication(ng);
		when(ng.getClipboardContent()).thenReturn("copied");
		when(ng.getMediaURL("logo.png")).thenReturn("resources/logo.png");
		assertEquals("copied", ngApplication.js_getClipboardString());
		assertEquals("resources/logo.png", ngApplication.getMediaURL("logo.png"));
		ngApplication.js_setClipboardContent("text");
		verify(ng).setClipboardContent("text");
		ngApplication.js_setClipboardContent(Integer.valueOf(1));
		verify(ng, org.mockito.Mockito.times(1)).setClipboardContent(any());
	}

	@Test
	void theFormAndElementThatTriggeredTheMethod() {
		assertNull(jsApplication.js_getMethodTriggerFormName(), "nothing triggered");
		IComponent button = mock(IComponent.class);
		when(button.getName()).thenReturn("save");
		JSApplication.FormAndComponent trigger = new JSApplication.FormAndComponent(button, "orders");
		jsApplication.pushLastNames(trigger);
		assertEquals("orders", jsApplication.js_getMethodTriggerFormName());
		assertEquals("save", jsApplication.js_getMethodTriggerElementName());
		jsApplication.popLastStackNames(new JSApplication.FormAndComponent(null, "other"));
		assertEquals("orders", jsApplication.js_getMethodTriggerFormName(), "only the same trigger is taken off");
		jsApplication.popLastStackNames(trigger);
		assertNull(jsApplication.js_getMethodTriggerFormName());

		IComponent generated = mock(IComponent.class);
		when(generated.getName()).thenReturn(com.servoy.j2db.component.ComponentFactory.WEB_ID_PREFIX + "1");
		jsApplication.pushLastNames(new JSApplication.FormAndComponent(generated, "orders"));
		assertNull(jsApplication.js_getMethodTriggerElementName(), "a generated name is no element name");
	}

	@Test
	void theLastErrorCodeIsReadOnce() {
		assertFalse(jsApplication.isCapturingErrors());
		jsApplication.js_setErrorCapture(true);
		assertTrue(jsApplication.isCapturingErrors());
		jsApplication.setLastErrorCode(42);
		assertEquals(42, jsApplication.js_getLastErrorCode());
		assertEquals(0, jsApplication.js_getLastErrorCode(), "reset after reading");
		jsApplication.setLastKeyModifiers(2);
		assertEquals(2, jsApplication.js_getLastKeyModifiers());
		jsApplication.setDidLastPrintPreviewPrint(true);
		assertTrue(jsApplication.js_isLastPrintPreviewPrinted());
	}

	@Test
	void theServerUrlComesFromTheClient() throws Exception {
		when(application.getServerURL()).thenReturn(new URL("http://localhost:8080"));
		assertTrue(jsApplication.getServerURL().startsWith("http://localhost:8080"), jsApplication.getServerURL());
		jsApplication.setServerURL("ignored");
	}

	@Test
	void callsThatGoToTheClient() throws Exception {
		jsApplication.js_setValueListItems("colors", new Object[] { "Red" }, new Object[] { "1" }, Boolean.TRUE);
		verify(application).setValueListItems("colors", new Object[] { "Red" }, new Object[] { "1" }, true);
		when(Boolean.valueOf(application.showURL("http://x", "_blank", null, 5, true))).thenReturn(Boolean.TRUE);
		assertTrue(jsApplication.js_showURL("http://x", "_blank", null, Integer.valueOf(5)));
		jsApplication.js_updateUI(10);
		verify(application).updateUI(100);
		jsApplication.js_updateUI(500);
		verify(application).updateUI(500);
		jsApplication.js_setStatusText(null, "tip");
		verify(application).setStatusText("", "tip");
		when(application.generateBrowserFunction("function(){}")).thenReturn("generated");
		assertEquals("generated", jsApplication.generateBrowserFunction("function(){}"));
		when(Boolean.valueOf(application.putClientProperty("p", "v"))).thenReturn(Boolean.TRUE);
		assertTrue(jsApplication.js_setUIProperty("p", "v"));
		jsApplication.js_sleep(0);
		verify(application).sleep(0);
	}

	@Test
	void logoutAndExitAreRefusedInTheDeveloper() {
		when(Boolean.valueOf(application.isInDeveloper())).thenReturn(Boolean.TRUE);
		settings.setProperty("window.resize.location.enabled", "false");
		jsApplication.js_logout();
		jsApplication.js_exit();
		verify(application).reportInfo("Solution tried to logout");
		verify(application).reportInfo("Solution tried to close the developer");
		verify(application, org.mockito.Mockito.never()).logout(any());

		when(Boolean.valueOf(application.isInDeveloper())).thenReturn(Boolean.FALSE);
		jsApplication.js_logout();
		verify(application).logout(null);
	}

	@Test
	void closingTheSolutionEndsTheScript() {
		org.mockito.Mockito.doAnswer(invocation -> {
			((Runnable) invocation.getArgument(0)).run();
			return null;
		}).when(application).invokeAndWait(any(Runnable.class));
		assertThrows(com.servoy.j2db.ExitScriptException.class,
				() -> jsApplication.js_closeSolution("other", "start", "arg"));
		verify(application).closeSolution(false, new Object[] { "other", "start", "arg" });
		assertThrows(com.servoy.j2db.ExitScriptException.class, () -> jsApplication.js_closeSolution(null, null, null));
		verify(application).closeSolution(false, null);
	}
}
