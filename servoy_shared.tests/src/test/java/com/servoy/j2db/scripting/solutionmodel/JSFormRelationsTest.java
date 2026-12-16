/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2024 Servoy BV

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

package com.servoy.j2db.scripting.solutionmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IFormManagerInternal;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * How a {@link JSForm} points at other forms and foundsets: the form it
 * extends, its navigator and its named foundset.
 */
@SuppressWarnings("nls")
class JSFormRelationsTest {
	private Solution solution;
	private FlattenedSolution flattened;
	private IApplication application;
	private JSForm orders;
	private JSForm base;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		solution.createNewForm(DummyValidator.INSTANCE, null, "orders", "db:/crm/orders", false,
				new Dimension(400, 300));
		solution.createNewForm(DummyValidator.INSTANCE, null, "base", "db:/crm/orders", false, new Dimension(400, 300));
		flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		// a proxy: Mockito cannot mock this interface, it extends JDK interfaces
		IFormManagerInternal formManager = (IFormManagerInternal) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { IFormManagerInternal.class }, (proxy, method, args) -> {
					if (method.getReturnType() == List.class)
						return List.of();
					return method.getReturnType() == boolean.class ? Boolean.TRUE : null;
				});
		application = mock(IApplication.class);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		when(application.getFormManager()).thenReturn(formManager);
		IExecutingEnviroment engine = mock(IExecutingEnviroment.class);
		when(engine.getSolutionModifier()).thenReturn(new JSSolutionModel(application));
		when(application.getScriptEngine()).thenReturn(engine);
		orders = new JSForm(application, flattened.getForm("orders"), false);
		base = new JSForm(application, flattened.getForm("base"), false);
	}

	@Test
	void aFormExtendsAFormGivenAsObjectOrByName() throws Exception {
		assertNull(orders.getExtendsForm());
		orders.setExtendsForm(base);
		assertEquals("base", orders.getExtendsForm().getName());
		assertEquals(base.getUUID().toString(), orders.getSupportChild().getExtendsID());

		orders.setExtendsForm(null);
		assertNull(orders.getExtendsForm());
		orders.setExtendsForm("base");
		assertEquals("base", orders.getExtendsForm().getName());
	}

	@Test
	void anUnknownFormToExtendIsRefused() throws Exception {
		assertThrows(RuntimeException.class, () -> orders.setExtendsForm("missing"));
		assertThrows(RuntimeException.class, () -> orders.setExtendsForm(Integer.valueOf(3)));
		assertNull(orders.getSupportChild().getExtendsID());
	}

	@Test
	void theNavigatorIsADefaultKeywordOrAForm() throws Exception {
		orders.setNavigator(Form.NAVIGATOR_NONE);
		assertEquals(Form.NAVIGATOR_NONE, orders.getNavigator());
		orders.setNavigator(Form.NAVIGATOR_IGNORE);
		assertEquals(Form.NAVIGATOR_IGNORE, orders.getNavigator());

		orders.setNavigator(base);
		assertEquals("base", ((JSForm) orders.getNavigator()).getName());
		orders.setNavigator("base");
		assertEquals(base.getSupportChild().getUUID().toString(), orders.getSupportChild().getNavigatorID());

		orders.setNavigator(null);
		assertNull(orders.getSupportChild().getNavigatorID());
		assertNull(orders.getNavigator());
	}

	@Test
	void anUnknownNavigatorIsRefused() throws Exception {
		assertThrows(RuntimeException.class, () -> orders.setNavigator("missing"));
		assertThrows(RuntimeException.class, () -> orders.setNavigator(Integer.valueOf(3)));
	}

	@Test
	void theNamedFoundSetIsEmptySeparateOrAName() throws Exception {
		assertNull(orders.getNamedFoundSet());
		orders.setNamedFoundSet(Form.NAMED_FOUNDSET_EMPTY);
		assertEquals(Form.NAMED_FOUNDSET_EMPTY, orders.getNamedFoundSet());
		orders.setNamedFoundSet(Form.NAMED_FOUNDSET_SEPARATE);
		assertEquals(Form.NAMED_FOUNDSET_SEPARATE, orders.getNamedFoundSet());

		orders.setNamedFoundSet("mine");
		assertEquals("mine", orders.getNamedFoundSet(), "the prefix is not shown");
		assertEquals(Form.NAMED_FOUNDSET_SEPARATE_PREFIX + "mine", orders.getSupportChild().getNamedFoundSet());

		orders.setNamedFoundSet((Object) null);
		assertNull(orders.getNamedFoundSet());
		assertThrows(RuntimeException.class, () -> orders.setNamedFoundSet(Integer.valueOf(3)));
	}

	@Test
	void aRelationThatIsNotGlobalCannotBeTheNamedFoundSet() throws Exception {
		solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "db:/crm/orders", "db:/crm/lines",
				com.servoy.base.query.IQueryConstants.INNER_JOIN);
		assertThrows(RuntimeException.class, () -> orders.setNamedFoundSet("orders_to_lines"));
		assertNull(orders.getSupportChild().getNamedFoundSet());
		assertSame(orders.getSupportChild(), orders.getContainer());
	}
}
