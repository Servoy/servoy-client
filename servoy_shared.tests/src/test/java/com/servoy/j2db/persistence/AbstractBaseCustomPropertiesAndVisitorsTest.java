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

package com.servoy.j2db.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.Point;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.testutils.InMemRepository;
import com.servoy.j2db.util.Pair;

/**
 * The custom properties of an {@link AbstractBase} (nested paths, clearing,
 * method arguments, design time, mobile and custom event values, merged and
 * unmerged with a super element), clearing a property back to its default, the
 * visitors (breadth and depth first, stopping and skipping), moving a child and
 * the name change tracking.
 */
@SuppressWarnings("nls")
class AbstractBaseCustomPropertiesAndVisitorsTest {
	private Solution solution;
	private Form form;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(300, 200));
	}

	@Test
	void customPropertiesAreStoredInNestedMapsAndClearedUpToTheRoot() throws Exception {
		GraphicalComponent label = form.createNewGraphicalComponent(new Point(0, 0));
		label.clearChanged();
		assertNull(label.clearCustomProperty(new String[] { "a", "b" }), "nothing to clear");

		label.putCustomProperty(new String[] { "a", "b" }, "x");
		label.putCustomProperty(new String[] { "a", "c" }, "y");
		assertEquals("x", label.getCustomProperty(new String[] { "a", "b" }));
		assertTrue(label.isChanged());

		assertEquals("x", label.clearCustomProperty(new String[] { "a", "b" }));
		assertEquals("y", label.getCustomProperty(new String[] { "a", "c" }), "the sibling stays");
		assertNull(label.clearCustomProperty(new String[] { "missing", "b" }));
		assertEquals("y", label.clearCustomProperty(new String[] { "a", "c" }));
		assertNull(label.getCustomProperty(new String[] { "a" }), "the empty map is removed too");
		assertFalse(label.hasProperty(StaticContentSpecLoader.PROPERTY_CUSTOMPROPERTIES.getPropertyName()),
				"no custom properties left");
	}

	@Test
	void methodArgumentsAndParametersArePerMethodKey() throws Exception {
		GraphicalComponent button = form.createNewGraphicalComponent(new Point(0, 0));
		assertNull(button.putMethodArguments(null, List.of("x")));
		button.putMethodArguments("onAction", List.of("1", "'a'"));
		assertEquals(List.of("1", "'a'"), button.getFlattenedMethodArguments("onAction"));
		assertNull(button.getFlattenedMethodArguments(null));

		button.putMethodParameters("onAction", List.of("count", "name"), List.of("2", "'b'"));
		Pair<List<String>, List<Object>> parameters = button.getFlattenedMethodParameters("onAction");
		assertEquals(List.of("count", "name"), parameters.getLeft());
		assertEquals(List.of("2", "'b'"), parameters.getRight());
		assertNull(button.getFlattenedMethodParameters(null));

		assertTrue(button.clearMethodParameters("onAction"));
		assertFalse(button.clearMethodParameters(null));
		assertNull(button.getFlattenedMethodArguments("onAction"));
		assertNull(button.getFlattenedMethodParameters("onAction").getLeft());
	}

	@Test
	void designTimeMobileAndCustomEventValuesAreKeptApart() throws Exception {
		GraphicalComponent label = form.createNewGraphicalComponent(new Point(0, 0));
		assertNull(label.getCustomDesignTimeProperties());
		assertNull(label.getCustomMobileProperties());
		assertTrue(label.getCustomEventsMethods().isEmpty(), "never null");

		label.putCustomDesignTimeProperty("color", "red");
		label.putCustomMobileProperty("headerText", Boolean.TRUE);
		label.putCustomEventValue("orderSaved", "handler-uuid");
		assertEquals("red", label.getCustomDesignTimeProperty("color"));
		assertEquals(Map.of("color", "red"), label.getCustomDesignTimeProperties());
		assertEquals(Boolean.TRUE, label.getCustomMobileProperty("headerText"));
		assertEquals("handler-uuid", label.getCustomEventValue("orderSaved"));
		assertEquals(Map.of("orderSaved", "handler-uuid"), label.getCustomEventsMethods());
		assertNull(label.getCustomDesignTimeProperty(null));
		assertNull(label.putCustomDesignTimeProperty(null, "x"));
		assertNull(label.getCustomEventValue(null));

		assertEquals("red", label.clearCustomDesignTimeProperty("color"));
		assertNull(label.clearCustomDesignTimeProperty(null));
		assertNull(label.getCustomDesignTimeProperties());
	}

	@Test
	void designTimePropertiesAreMergedWithTheSuperElementAndUnmergedAgain() throws Exception {
		Form child = solution.createNewForm(DummyValidator.INSTANCE, null, "child", null, false,
				new Dimension(300, 200));
		child.setExtendsID(form.getUUID().toString());
		child.setExtendsForm(form);
		GraphicalComponent base = form.createNewGraphicalComponent(new Point(0, 0));
		base.putCustomDesignTimeProperty("color", "red");
		base.putCustomDesignTimeProperty("size", "big");
		GraphicalComponent override = child.createNewGraphicalComponent(new Point(0, 0));
		override.setExtendsID(base.getUUID().toString());
		override.putCustomDesignTimeProperty("size", "small");

		assertEquals(Map.of("color", "red", "size", "small"), override.getMergedCustomDesignTimeProperties(),
				"the override wins");

		Map<String, Object> merged = new HashMap<>(Map.of("color", "red", "size", "big", "new", "x"));
		override.setUnmergedCustomDesignTimeProperties(merged);
		base.putCustomDesignTimeProperty("color", "blue");
		base.putCustomDesignTimeProperty("size", "huge");
		assertEquals(Map.of("color", "blue", "size", "huge", "new", "x"),
				override.getMergedCustomDesignTimeProperties(),
				"values equal to the super element were not stored on the override, so they follow the super element");
		assertEquals(3, merged.size(), "the map given is not changed");
	}

	@Test
	void clearingAPropertyGoesBackToTheContentSpecDefault() throws Exception {
		GraphicalComponent label = form.createNewGraphicalComponent(new Point(0, 0));
		label.setText("hello");
		label.clearChanged();
		assertEquals("hello", label.getOwnPropertyOrDefault("text"));
		label.clearProperty("text");
		assertFalse(label.hasProperty("text"));
		assertTrue(label.isChanged());
		assertNull(label.getText());
		assertNull(label.getOwnPropertyOrDefault("text"));
		assertEquals(Boolean.TRUE, label.getOwnPropertyOrDefault("enabled"), "the default of the content spec");
		assertNull(label.getOwnPropertyOrDefault("notAProperty"));

		label.clearChanged();
		label.clearProperty("text");
		assertFalse(label.isChanged(), "not set: nothing to clear");
		label.putCustomProperty(new String[] { "x" }, "1");
		label.clearProperty(StaticContentSpecLoader.PROPERTY_CUSTOMPROPERTIES.getPropertyName());
		assertNull(label.getCustomProperty(new String[] { "x" }));
	}

	@Test
	void visitorsGoBreadthOrDepthFirstAndCanStopOrSkip() throws Exception {
		TabPanel tabs = form.createNewTabPanel("tabs");
		Form other = solution.createNewForm(DummyValidator.INSTANCE, null, "other", null, false, new Dimension(10, 10));
		Tab tab = tabs.createNewTab("first", null, other);
		GraphicalComponent label = form.createNewGraphicalComponent(new Point(0, 0));

		List<IPersist> breadth = new ArrayList<>();
		form.acceptVisitor(o -> {
			breadth.add(o);
			return IPersistVisitor.CONTINUE_TRAVERSAL;
		});
		assertEquals(List.of(form, tabs, tab, label), breadth);

		List<IPersist> depth = new ArrayList<>();
		form.acceptVisitorDepthFirst(o -> {
			depth.add(o);
			return IPersistVisitor.CONTINUE_TRAVERSAL;
		});
		assertEquals(List.of(tab, tabs, label, form), depth, "children before their parent");

		List<IPersist> notDeeper = new ArrayList<>();
		form.acceptVisitor(o -> {
			notDeeper.add(o);
			return o == tabs ? IPersistVisitor.CONTINUE_TRAVERSAL_BUT_DONT_GO_DEEPER
					: IPersistVisitor.CONTINUE_TRAVERSAL;
		});
		assertEquals(List.of(form, tabs, label), notDeeper, "the tab is skipped");

		assertSame(tab, form.acceptVisitor(o -> o instanceof Tab ? o : IPersistVisitor.CONTINUE_TRAVERSAL),
				"a found object stops the visit");
		assertSame(tab, form.acceptVisitorDepthFirst(o -> o instanceof Tab ? o : IPersistVisitor.CONTINUE_TRAVERSAL));
		assertSame(label,
				form.acceptVisitor(o -> o instanceof GraphicalComponent ? o : IPersistVisitor.CONTINUE_TRAVERSAL,
						NameComparator.INSTANCE));
	}

	@Test
	void aChildIsMovedUpOrDownAndFoundByUuid() throws Exception {
		GraphicalComponent a = form.createNewGraphicalComponent(new Point(0, 0));
		GraphicalComponent b = form.createNewGraphicalComponent(new Point(0, 0));
		form.clearChanged();
		form.moveChild(b, true);
		assertEquals(List.of(b, a), form.getAllObjectsAsList());
		assertTrue(form.isChanged());
		form.moveChild(b, false);
		assertEquals(List.of(a, b), form.getAllObjectsAsList());

		assertSame(b, form.getChild(b.getUUID()));
		assertNull(form.getChild(null));
		assertSame(a, AbstractBase.selectByUUID(form.getAllObjectsAsList().iterator(), a.getUUID().toString()));
		assertNull(AbstractBase.selectByUUID(form.getAllObjectsAsList().iterator(), "missing"));
	}

	@Test
	void theFirstOldNameIsRememberedAfterARename() throws Exception {
		GraphicalComponent label = form.createNewGraphicalComponent(new Point(0, 0));
		label.setName("first");
		assertNull(label.getRuntimeProperty(AbstractBase.NameChangeProperty), "setting the first name is no rename");
		label.setName("second");
		label.setName("third");
		assertEquals("first", label.getRuntimeProperty(AbstractBase.NameChangeProperty),
				"only the first rename is kept");
		label.setName("third");
		assertEquals("first", label.getRuntimeProperty(AbstractBase.NameChangeProperty));
	}

	@Test
	void anElementWithOnlyItsExtendsIdHasNoOverrideProperties() throws Exception {
		GraphicalComponent base = form.createNewGraphicalComponent(new Point(0, 0));
		GraphicalComponent override = form.createNewGraphicalComponent(new Point(0, 0));
		for (String property : override.getPropertiesMap().keySet()) {
			override.clearProperty(property);
		}
		assertFalse(override.hasOverrideProperties(), "no properties at all: " + override.getPropertiesMap().keySet());
		override.setExtendsID(base.getUUID().toString());
		assertFalse(override.hasOverrideProperties(), "only the extends id: " + override.getPropertiesMap().keySet());
		override.setText("changed");
		assertTrue(override.hasOverrideProperties());
		assertFalse(override.hasOverrideCustomProperty());
	}
}
