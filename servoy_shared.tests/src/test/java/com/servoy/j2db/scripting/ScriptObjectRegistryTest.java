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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Date;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.JavaMembers;
import org.mozilla.javascript.Scriptable;

/**
 * The {@link ScriptObjectRegistry} that knows the script object (the
 * documentation) of each class scripting can see: registered objects, found for
 * a subclass too, made from the class itself when it is one, returned types
 * only, and the java members of a class per top level scope.
 */
@SuppressWarnings("nls")
class ScriptObjectRegistryTest {
	/** a script object with documentation for nothing */
	public static class Documentation implements IScriptObject {
		public String getSample(String methodName) {
			return null;
		}

		public String getToolTip(String methodName) {
			return null;
		}

		public String[] getParameterNames(String methodName) {
			return null;
		}

		public boolean isDeprecated(String methodName) {
			return false;
		}

		public Class<?>[] getAllReturnedTypes() {
			return new Class<?>[] { Date.class };
		}
	}

	public static class Documented {
		public String js_getName() {
			return "x";
		}
	}

	public static class SubDocumented extends Documented {
	}

	/** a class that is its own script object */
	public static class SelfDocumented extends Documentation {
	}

	public static class OnlyTypes {
	}

	public static class Plain {
	}

	private Context cx;
	private Scriptable scope;

	@BeforeEach
	void setUp() {
		cx = Context.enter();
		scope = cx.initStandardObjects();
	}

	@AfterEach
	void tearDown() {
		ScriptObjectRegistry.removeEntryFromCache(scope);
		Context.exit();
	}

	@Test
	void aRegisteredObjectIsFoundForItsClassAndSubclasses() {
		Documentation documentation = new Documentation();
		ScriptObjectRegistry.registerScriptObjectForClass(Documented.class, documentation);
		assertSame(documentation, ScriptObjectRegistry.getScriptObjectForClass(Documented.class));
		assertSame(documentation, ScriptObjectRegistry.getScriptObjectForClass(SubDocumented.class),
				"by a super class");
		assertTrue(ScriptObjectRegistry.getRegisteredClasses().contains(Documented.class));
		assertSame(documentation, ScriptObjectRegistry.getAdapterIfAny(documentation), "no xml adapter: itself");
		assertNull(ScriptObjectRegistry.getAdapterIfAny(null));
	}

	@Test
	void aClassThatIsAScriptObjectIsMadeAndKept() {
		IScriptObject made = ScriptObjectRegistry.getScriptObjectForClass(SelfDocumented.class);
		assertNotNull(made);
		assertArrayEquals(new Class<?>[] { Date.class }, made.getAllReturnedTypes());
		assertSame(made, ScriptObjectRegistry.getScriptObjectForClass(SelfDocumented.class));
	}

	@Test
	void onlyReturnedTypesGiveAnEmptyScriptObject() {
		ScriptObjectRegistry.registerReturnedTypesProviderForClass(OnlyTypes.class,
				() -> new Class<?>[] { String.class });
		IScriptObject adapter = ScriptObjectRegistry.getScriptObjectForClass(OnlyTypes.class);
		assertArrayEquals(new Class<?>[] { String.class }, adapter.getAllReturnedTypes());
		assertNull(adapter.getSample("x"));
		assertNull(adapter.getToolTip("x"));
		assertNull(adapter.getParameterNames("x"));
		assertFalse(adapter.isDeprecated("x"));
		ScriptObjectRegistry.registerReturnedTypesProviderForClass(OnlyTypes.class, () -> null);
		assertSame(adapter, ScriptObjectRegistry.getScriptObjectForClass(OnlyTypes.class), "the first one stays");
	}

	@Test
	void aClassWithoutScriptObjectHasNone() {
		assertNull(ScriptObjectRegistry.getScriptObjectForClass(Plain.class));
		assertNull(ScriptObjectRegistry.getScriptObjectByName("NoSuchScriptObject"));
	}

	@Test
	void theJavaMembersAreKeptPerTopLevelScope() {
		assertNull(ScriptObjectRegistry.getJavaMembers(String.class, scope));
		assertNull(ScriptObjectRegistry.getJavaMembers(Integer.class, scope));
		assertNull(ScriptObjectRegistry.getJavaMembers(int[].class, scope));
		assertNull(ScriptObjectRegistry.getJavaMembers(Date.class, scope));

		JavaMembers members = ScriptObjectRegistry.getJavaMembers(Documented.class, scope);
		assertInstanceOf(InstanceJavaMembers.class, members, "it has js_ members");
		assertSame(members, ScriptObjectRegistry.getJavaMembers(Documented.class, scope));
		JavaMembers plain = ScriptObjectRegistry.getJavaMembers(Plain.class, scope);
		assertFalse(plain instanceof InstanceJavaMembers, "no js_ members: plain java members");

		ScriptObjectRegistry.removeEntryFromCache(scope);
		assertNotSame(members, ScriptObjectRegistry.getJavaMembers(Documented.class, scope), "made again");
	}
}
