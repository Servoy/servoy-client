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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.NativeJavaArray;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.IBasicFormManager;

/**
 * The forms scope of scripting ({@link CreationalPrototype}): the names of the
 * forms of the solution, a form that is only made when it is asked for on the
 * event thread, a name that is no form, and a client that was shut down.
 */
@SuppressWarnings("nls")
class CreationalPrototypeTest {
	private Context cx;
	private IApplication application;
	private final List<String> leased = new ArrayList<>();
	private CreationalPrototype forms;

	@BeforeEach
	void setUp() {
		cx = Context.enter();
		application = mock(IApplication.class);
		// Mockito cannot mock the form manager on Java 25: a proxy that knows two forms
		// and gives no form panel
		IBasicFormManager formManager = (IBasicFormManager) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { IBasicFormManager.class }, (proxy, method, args) -> {
					switch (method.getName()) {
					case "getPossibleFormNames":
						return List.of("orders", "customers").iterator();
					case "isPossibleForm":
						return Boolean.valueOf(List.of("orders", "customers").contains(args[0]));
					case "leaseFormPanel":
						leased.add((String) args[0]);
						return null;
					default:
						return method.getReturnType() == boolean.class ? Boolean.FALSE : null;
					}
				});
		when(application.getFormManager()).thenReturn(formManager);
		forms = new CreationalPrototype(cx.initStandardObjects(), application);
	}

	@AfterEach
	void tearDown() {
		Context.exit();
	}

	@Test
	void theNamesOfTheForms() {
		assertArrayEquals(new Object[] { "allnames", "length", "orders", "customers" }, forms.getIds());
		assertArrayEquals(new Object[] { "allnames", "length" }, forms.getInitializedIds(), "no form is made yet");
		NativeJavaArray names = assertInstanceOf(NativeJavaArray.class, forms.get("allnames", forms));
		assertArrayEquals(new Object[] { "orders", "customers" }, (Object[]) names.unwrap());
		assertEquals("CreationalPrototype[allnames,length,orders,customers]", forms.getDefaultValue(String.class));
	}

	@Test
	void aFormIsOnlyMadeOnTheEventThread() {
		assertEquals("<Form orders not loaded yet>", forms.get("orders", forms));
		assertEquals(List.of(), leased);
		when(Boolean.valueOf(application.isEventDispatchThread())).thenReturn(Boolean.TRUE);
		assertSame(Scriptable.NOT_FOUND, forms.get("orders", forms), "the form manager gave no form");
		assertEquals(List.of("orders"), leased);
	}

	@Test
	void aNameThatIsNoFormIsNotFound() {
		when(Boolean.valueOf(application.isEventDispatchThread())).thenReturn(Boolean.TRUE);
		assertSame(Scriptable.NOT_FOUND, forms.get("nothing", forms));
		assertEquals(List.of(), leased);
	}

	@Test
	void aClientThatWasShutDownHasNoForms() {
		when(application.getFormManager()).thenReturn(null);
		assertArrayEquals(new Object[0], forms.getInitializedIds());
		assertThrows(IllegalStateException.class, () -> forms.get("allnames", forms));
		assertThrows(IllegalStateException.class, () -> forms.get("orders", forms));
	}
}
