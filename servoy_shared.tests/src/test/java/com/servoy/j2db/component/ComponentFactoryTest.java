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

package com.servoy.j2db.component;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.awt.Point;
import java.sql.Types;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.persistence.constants.IValueListConstants;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IServiceProvider;
import com.servoy.j2db.dataprocessing.CustomValueList;
import com.servoy.j2db.dataprocessing.IValueList;
import com.servoy.j2db.dataprocessing.InMemFoundSetFixture;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Field;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.GraphicalComponent;
import com.servoy.j2db.persistence.IPersist;
import com.servoy.j2db.persistence.Media;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.ValueList;

/**
 * The shared helpers of {@link ComponentFactory}: the cache of real value lists
 * per client (hard or soft, read only, flushed one, all but the ones a script
 * changed, or all), the fallback value list, the check that a custom value list
 * is not used for two types in the developer, the css lookup names, the sort of
 * elements on position and group, the parse of json and old style properties,
 * and media icons.
 */
@SuppressWarnings("nls")
class ComponentFactoryTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private Solution solution;
	private IApplication application;
	private Map<Object, Object> runtimeProperties;
	private ValueList colors;
	private ValueList sizes;

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		application = (IApplication) fixture.getFoundSetManager().getApplication();
		runtimeProperties = new HashMap<>();
		when(application.getRuntimeProperties()).thenReturn(runtimeProperties);
		when(application.getI18NMessageIfPrefixed(org.mockito.ArgumentMatchers.anyString()))
				.thenAnswer(invocation -> invocation.getArgument(0));
		colors = solution.createNewValueList(DummyValidator.INSTANCE, "colors");
		colors.setValueListType(IValueListConstants.CUSTOM_VALUES);
		colors.setCustomValues("red\ngreen");
		sizes = solution.createNewValueList(DummyValidator.INSTANCE, "sizes");
		sizes.setValueListType(IValueListConstants.CUSTOM_VALUES);
		sizes.setCustomValues("small\nlarge");
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private IValueList real(ValueList valueList, boolean soft) {
		return ComponentFactory.getRealValueList(application, valueList, soft, Types.VARCHAR, null, "color");
	}

	@Test
	void aCustomValueListIsMadeOnceAndKnowsItsDataProviders() {
		IValueList list = real(colors, false);
		CustomValueList custom = assertInstanceOf(CustomValueList.class, list);
		assertEquals(3, custom.getSize(), "the empty value and the two values");
		assertEquals("green", custom.getElementAt(2));
		assertSame(list, real(colors, false), "kept in the cache of the client");
		assertSame(list, real(colors, true), "also when asked with a soft cache");
		assertTrue(custom.getDataProviders().contains("color"));
	}

	@Test
	void aReadOnlyCacheDoesNotKeepTheList() {
		IValueList list = ComponentFactory.getRealValueList(application, colors, false, Types.VARCHAR, null, null,
				true);
		assertNotSame(list, real(colors, false));
	}

	@Test
	void flushingRemovesOneAllButTheChangedOnesOrAll() {
		IValueList first = real(colors, false);
		ComponentFactory.flushValueList(application, colors);
		IValueList second = real(colors, false);
		assertNotSame(first, second);

		IValueList softSizes = real(sizes, true);
		((CustomValueList) second).setRuntimeChanged(true);
		ComponentFactory.flushAllValueLists(application, false);
		assertSame(second, real(colors, false), "a value list changed by a script stays");
		assertNotSame(softSizes, real(sizes, true));

		ComponentFactory.flushAllValueLists(application, true);
		assertNotSame(second, real(colors, false), "all of them");

		ComponentFactory.flushCachedItems(application);
		assertNull(runtimeProperties.get(IServiceProvider.RT_VALUELIST_CACHE));
	}

	@Test
	void aValueListGetsItsFallbackValueList() {
		colors.setFallbackValueListID(sizes.getUUID().toString());
		IValueList list = real(colors, false);
		IValueList fallback = list.getFallbackValueList();
		assertEquals(sizes, fallback.getValueList());
		colors.setFallbackValueListID(colors.getUUID().toString());
		assertNull(ComponentFactory.getFallbackValueList(application, "color", Types.VARCHAR, null, colors),
				"not itself");
	}

	@Test
	void aCustomValueListUsedForTwoTypesIsReportedInTheDeveloper() {
		when(application.isInDeveloper()).thenReturn(Boolean.TRUE);
		real(colors, false);
		ComponentFactory.getRealValueList(application, colors, false, Types.OTHER, null, "any");
		ComponentFactory.getRealValueList(application, colors, false, Types.TIMESTAMP, null, "created");
		verify(application).reportError(eq("Valuelist: colors used with different types"), any());
	}

	@Test
	void theLookupNameIsTheCssSelectorOfTheElement() throws Exception {
		Form form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false,
				new Dimension(100, 100));
		Field field = form.createNewField(new Point(0, 0));
		assertEquals("field", ComponentFactory.getLookupName(field));
		field.setDisplayType(Field.CHECKS);
		assertEquals("check", ComponentFactory.getLookupName(field));
		field.setDisplayType(Field.COMBOBOX);
		assertEquals("combobox", ComponentFactory.getLookupName(field));
		GraphicalComponent label = form.createNewGraphicalComponent(new Point(0, 0));
		assertEquals("label", ComponentFactory.getLookupName(label));
		label.setOnActionMethodID(java.util.UUID.randomUUID().toString());
		label.setShowClick(true);
		assertEquals("button", ComponentFactory.getLookupName(label));
		assertEquals("root", ComponentFactory.getLookupName(form));
		assertEquals("a_b__c", ComponentFactory.stripIllegalCSSChars("a-b$c"));
	}

	@Test
	void elementsAreSortedOnPositionWithTheirGroupTogether() throws Exception {
		Form form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false,
				new Dimension(100, 100));
		Field a = form.createNewField(new Point(0, 0));
		Field b = form.createNewField(new Point(10, 0));
		Field c = form.createNewField(new Point(20, 0));
		a.setGroupID("g");
		c.setGroupID("g");
		List<IPersist> sorted = ComponentFactory.sortElementsOnPositionAndGroup(List.of(c, b, a));
		assertEquals(List.of(a, c, b), sorted);
		assertNull(ComponentFactory.sortElementsOnPositionAndGroup(null));
	}

	@Test
	void propertiesAreJsonOrTheOldFormat() throws Exception {
		Map<String, Object> json = ComponentFactory.parseJSonProperties("{\"a\":\"1\"}");
		assertEquals("1", json.get("a"));
		Map<String, Object> old = ComponentFactory.parseJSonProperties("b=2");
		assertEquals("2", old.get("b"));
		assertNull(ComponentFactory.parseJSonProperties(""));
		assertNull(ComponentFactory.parseJSonProperties(null));
	}

	@Test
	void anIconIsTheDataOfAMedia() throws Exception {
		Media media = solution.createNewMedia(DummyValidator.INSTANCE, "logo.png");
		media.setPermMediaData(new byte[] { 1, 2 });
		assertArrayEquals(new byte[] { 1, 2 },
				ComponentFactory.loadIcon(application.getFlattenedSolution(), "logo.png"));
		assertNull(ComponentFactory.loadIcon(application.getFlattenedSolution(), "missing.png"));
	}
}
