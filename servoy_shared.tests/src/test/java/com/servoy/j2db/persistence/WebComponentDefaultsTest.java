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

import java.awt.Dimension;
import java.awt.Point;

import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sablo.specification.PropertyDescription;
import org.sablo.specification.PropertyDescriptionBuilder;
import org.sablo.specification.property.types.DimensionPropertyType;
import org.sablo.specification.property.types.StringPropertyType;

import com.servoy.j2db.testutils.InMemRepository;
import com.servoy.j2db.util.ServoyJSONObject;
import com.servoy.j2db.util.UUID;

/**
 * The size and location of a {@link WebComponent} without its own value (the
 * design size of the spec, the default of the spec or a fixed fallback), the
 * own value or default of a spec property, the attributes and clearing a
 * property, on a component with a small spec.
 */
@SuppressWarnings("nls")
class WebComponentDefaultsTest {
	private Form form;

	@BeforeEach
	void setUp() throws Exception {
		Solution solution = InMemRepository.newSolution("crm");
		form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false,
				new java.awt.Dimension(300, 200));
	}

	private static PropertyDescription property(String name, Object defaultValue) {
		PropertyDescriptionBuilder builder = new PropertyDescriptionBuilder().withName(name)
				.withType(StringPropertyType.INSTANCE);
		if (defaultValue != null)
			builder.withDefaultValue(defaultValue).withHasDefault(true);
		return builder.build();
	}

	private WebComponent component(PropertyDescription... properties) {
		PropertyDescriptionBuilder spec = new PropertyDescriptionBuilder().withName("test-label")
				.withType(StringPropertyType.INSTANCE);
		for (PropertyDescription pd : properties) {
			spec.withProperty(pd.getName(), pd);
		}
		PropertyDescription specification = spec.build();
		WebComponent component = new WebComponent(form, UUID.randomUUID()) {
			@Override
			public PropertyDescription getPropertyDescription() {
				return specification;
			}
		};
		component.setJson(new ServoyJSONObject());
		component.setTypeName("test-label");
		form.addChild(component);
		return component;
	}

	@Test
	void withoutASizeTheDesignSizeTheSpecDefaultOrTheFallbackIsUsed() {
		PropertyDescription designSize = new PropertyDescriptionBuilder()
				.withName(IContentSpecConstants.PROPERTY_DESIGN_SIZE).withType(DimensionPropertyType.INSTANCE)
				.withDefaultValue(new JSONObject("{\"width\":200,\"height\":40}")).withHasDefault(true).build();
		assertEquals(new Dimension(200, 40), component(designSize).getSize(), "the design size wins");
		assertEquals(new Dimension(80, 25),
				component(property("size", new JSONObject("{\"width\":80,\"height\":25}"))).getSize());
		assertEquals(new Dimension(140, 20), component().getSize(), "the fallback");

		WebComponent sized = component();
		sized.setSize(new Dimension(10, 11));
		assertEquals(new Dimension(10, 11), sized.getSize());
	}

	@Test
	void withoutALocationTheSpecDefaultOrTheFallbackIsUsed() {
		assertEquals(new Point(5, 6),
				component(property("location", new JSONObject("{\"x\":5,\"y\":6}"))).getLocation());
		assertEquals(new Point(10, 10), component().getLocation(), "the fallback");
		WebComponent placed = component();
		placed.setLocation(new Point(1, 2));
		assertEquals(new Point(1, 2), placed.getLocation());
	}

	@Test
	void theDefaultOfASpecPropertyIsACopy() {
		JSONObject defaultValue = new JSONObject("{\"a\":1}");
		WebComponent component = component(property("options", defaultValue));
		JSONObject clone = (JSONObject) component.getPropertyDefaultValueClone("options");
		assertEquals(1, clone.getInt("a"));
		clone.put("a", 2);
		assertEquals(1, defaultValue.getInt("a"), "changing the copy does not change the spec");
		assertNull(component.getPropertyDefaultValueClone("unknown"));
		assertNull(component(property("plain", null)).getPropertyDefaultValueClone("plain"), "no default");
	}

	@Test
	void theOwnValueOfASpecPropertyComesFromTheJson() {
		WebComponent component = component(property("text", "default text"));
		ServoyJSONObject json = new ServoyJSONObject();
		json.put("text", "hello");
		component.setJson(json);
		component.getJson().put("text", "changed");
		assertEquals("hello", component.getOwnPropertyOrDefault("text"),
				"getJson gives a copy: changing it does not change the component");
		assertEquals("orders", ((Form) component.getParent()).getName());
		assertNull(component.getOwnPropertyOrDefault("unknown"));
	}

	@Test
	void attributesAreCustomProperties() {
		WebComponent component = component();
		assertNull(component.getAttribute("data-test"));
		component.putAttributes(java.util.Map.of("data-test", "orders", "data-count", "3"));
		assertEquals("orders", component.getAttribute("data-test"));
		assertEquals(java.util.Map.of("data-test", "orders", "data-count", "3"), component.getAttributes());
		assertNull(component.getAttribute("missing"));
	}

	@Test
	void theTypeNameCannotBeClearedButOtherPropertiesCan() {
		WebComponent component = component(property("text", null));
		component.clearProperty(IContentSpecConstants.PROPERTY_TYPENAME);
		assertEquals("test-label", component.getTypeName());
		component.setName("title");
		component.clearProperty("name");
		assertNull(component.getName());
		assertFalse(component.hasProperty("name"));
	}
}
