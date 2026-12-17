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

package com.servoy.j2db.scripting.solutionmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IFormManagerInternal;
import com.servoy.j2db.persistence.CSSPosition;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * The css position of a solution model component ({@link JSCSSPosition}): every
 * side and size read from and written to the css position of the component,
 * also with the chained short setters, and nothing when the component has no
 * css position.
 */
@SuppressWarnings("nls")
class JSCSSPositionTest {
	private JSForm jsForm;

	@BeforeEach
	void setUp() throws Exception {
		Solution solution = InMemRepository.newSolution("crm");
		FlattenedSolution flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(400, 300));
		// a proxy: Mockito cannot mock this interface, it extends JDK interfaces
		IFormManagerInternal formManager = (IFormManagerInternal) java.lang.reflect.Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { IFormManagerInternal.class }, (proxy, method, args) -> {
					if (method.getReturnType() == List.class)
						return List.of();
					return method.getReturnType() == boolean.class ? Boolean.TRUE : null;
				});
		IApplication application = mock(IApplication.class);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		when(application.getFormManager()).thenReturn(formManager);
		jsForm = new JSForm(application, flattened.getForm("orders"), false);
	}

	private JSLabel label(CSSPosition position) {
		JSLabel label = jsForm.newLabel("title", 0, 0, 100, 20);
		label.getBaseComponent(true).setCssPosition(position);
		return label;
	}

	@Test
	void theSidesAndSizesAreReadAndWritten() {
		JSLabel label = label(new CSSPosition("1", "2", "3", "4", "50", "60"));
		ICSSPosition position = label.getCssPosition();
		assertEquals("1", position.getTop());
		assertEquals("2", position.getRight());
		assertEquals("3", position.getBottom());
		assertEquals("4", position.getLeft());
		assertEquals("50", position.getWidth());
		assertEquals("60", position.getHeight());

		position.setTop("10");
		position.setRight("20");
		position.setBottom("30");
		position.setLeft("40");
		position.setWidth("500");
		position.setHeight("600");
		CSSPosition stored = label.getBaseComponent(false).getCssPosition();
		assertEquals("10", stored.top);
		assertEquals("20", stored.right);
		assertEquals("30", stored.bottom);
		assertEquals("40", stored.left);
		assertEquals("500", stored.width);
		assertEquals("600", stored.height);
	}

	@Test
	void theShortSettersCanBeChained() {
		JSLabel label = label(new CSSPosition("0", "-1", "-1", "0", "10", "10"));
		ICSSPosition position = label.getCssPosition();
		assertSame(position, position.t("5").r("6").b("7").l("8").w("90").h("100"));
		CSSPosition stored = label.getBaseComponent(false).getCssPosition();
		assertEquals("5", stored.top);
		assertEquals("6", stored.right);
		assertEquals("7", stored.bottom);
		assertEquals("8", stored.left);
		assertEquals("90", stored.width);
		assertEquals("100", stored.height);
	}

	@Test
	void withoutACssPositionNothingIsReadOrWritten() {
		JSLabel label = label(null);
		ICSSPosition position = label.getCssPosition();
		assertNull(position.getTop());
		assertNull(position.getRight());
		assertNull(position.getBottom());
		assertNull(position.getLeft());
		assertNull(position.getWidth());
		assertNull(position.getHeight());
		position.setTop("1");
		position.setRight("1");
		position.setBottom("1");
		position.setLeft("1");
		position.setWidth("1");
		position.setHeight("1");
		assertSame(position, position.t("1").r("1").b("1").l("1").w("1").h("1"));
		assertNull(label.getBaseComponent(false).getCssPosition(), "still none");
	}
}
