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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.base.persistence.constants.IValueListConstants;
import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * The {@link JSValueList} of a value list in a solution in memory: its
 * properties, the display and return dataproviders that share three slots, the
 * global method that fills it and the fallback value list.
 */
@SuppressWarnings("nls")
class JSValueListTest {
	private Solution solution;
	private IApplication application;
	private JSValueList colors;
	private ValueList other;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		ValueList valueList = solution.createNewValueList(DummyValidator.INSTANCE, "colors");
		other = solution.createNewValueList(DummyValidator.INSTANCE, "shapes");
		FlattenedSolution flattened = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		application = mock(IApplication.class);
		when(application.getFlattenedSolution()).thenReturn(flattened);
		colors = new JSValueList(flattened.getValueList("colors"), application, false);
		assertNotNull(valueList);
	}

	@Test
	void thePropertiesAreWrittenOnACopyOfTheValueList() throws Exception {
		colors.setCustomValues("red\ngreen");
		colors.setAddEmptyValue(IValueListConstants.EMPTY_VALUE_NEVER);
		colors.setSeparator(" - ");
		colors.setSortOptions("name asc");
		colors.setLazyLoading(true);
		colors.setUseTableFilter(true);
		colors.setRelationName("orders_to_lines");
		colors.setDisplayValueType(4);
		colors.setRealValueType(8);
		colors.setValueListType(IValueListConstants.CUSTOM_VALUES);

		assertEquals("red\ngreen", colors.getCustomValues());
		assertEquals(IValueListConstants.EMPTY_VALUE_NEVER, colors.getAddEmptyValue());
		assertEquals(" - ", colors.getSeparator());
		assertEquals("name asc", colors.getSortOptions());
		assertTrue(colors.getLazyLoading());
		assertTrue(colors.getUseTableFilter());
		assertEquals("orders_to_lines", colors.getRelationName());
		assertEquals(4, colors.getDisplayValueType());
		assertEquals(8, colors.getRealValueType());
		assertEquals(IValueListConstants.CUSTOM_VALUES, colors.getValueListType());
		assertNull(solution.getValueList("colors").getCustomValues(), "the original value list is not changed");
		assertEquals("colors", colors.getName());
		assertEquals(colors.getUUID(), colors.getValueList().getUUID());
	}

	@Test
	void theDatasourceIsSplitInServerAndTable() throws Exception {
		colors.setDataSource("db:/crm/colors");
		assertEquals("db:/crm/colors", colors.getDataSource());
		assertEquals("crm", colors.getServerName());
		assertEquals("colors", colors.getTableName());
		assertThrows(RuntimeException.class, () -> colors.setDataSource("not a uri"));
		colors.setDataSource(null);
		assertNull(colors.getDataSource());
	}

	@Test
	void displayAndReturnDataprovidersShareThreeSlots() throws Exception {
		colors.setDisplayDataProviderIds("name", "code");
		colors.setReturnDataProviderIds("code");
		assertArrayEquals(new Object[] { "name", "code" }, colors.getDisplayDataProviderIds());
		assertArrayEquals(new Object[] { "code" }, colors.getReturnDataProviderIds());

		colors.setDisplayDataProviderIds();
		assertEquals(0, colors.getDisplayDataProviderIds().length);
		assertArrayEquals(new Object[] { "code" }, colors.getReturnDataProviderIds(),
				"the return dataprovider is kept");

		colors.setReturnDataProviderIds("a", "b", "c");
		assertArrayEquals(new Object[] { "a", "b", "c" }, colors.getReturnDataProviderIds());
		assertThrows(RuntimeException.class, () -> colors.setDisplayDataProviderIds("d"),
				"all slots are used by the return dataproviders");
		colors.setReturnDataProviderIds();
		assertEquals(0, colors.getReturnDataProviderIds().length);
	}

	@Test
	void atMostThreeDataprovidersCanBeSet() throws Exception {
		assertThrows(IllegalArgumentException.class,
				() -> colors.setDisplayDataProviderIdsInternal(new String[] { "a", "b", "c", "d" }));
		assertThrows(IllegalArgumentException.class,
				() -> colors.setReturnDataProviderIdsInternal(new String[] { "a", "b", "c", "d" }));
		colors.setDisplayDataProviderIds("x", "y", "z");
		assertEquals(3, colors.getDisplayDataProviderIds().length);
		assertThrows(RuntimeException.class, () -> colors.setReturnDataProviderIds("other"),
				"the slots are used by the display dataproviders");
	}

	@Test
	void aGlobalMethodFillsTheValueList() throws Exception {
		ScriptMethod provider = solution.createNewGlobalScriptMethod(DummyValidator.INSTANCE, "globals", "fillColors");
		provider.setDeclaration("function fillColors() {}");
		assertNull(colors.getGlobalMethod());
		colors.setGlobalMethod(new JSMethod(provider, application, false));
		assertEquals(IValueListConstants.GLOBAL_METHOD_VALUES, colors.getValueListType());
		assertEquals(provider.getUUID().toString(), colors.getCustomValues());

		colors.setGlobalMethod(null);
		assertEquals(IValueListConstants.CUSTOM_VALUES, colors.getValueListType());
		assertNull(colors.getCustomValues());
	}

	@Test
	void aFallbackValueListIsKeptByItsUuid() throws Exception {
		assertNull(colors.getFallbackValueList());
		JSValueList shapes = new JSValueList(application.getFlattenedSolution().getValueList("shapes"), application,
				false);
		colors.setFallbackValueList(shapes);
		assertEquals(other.getUUID().toString(), colors.getValueList().getFallbackValueListID());
		colors.setFallbackValueList(null);
		assertNull(colors.getValueList().getFallbackValueListID());
		assertFalse(colors.equals(shapes));
		assertTrue(colors.equals(colors));
		assertEquals(colors.hashCode(), colors.hashCode());
	}
}
