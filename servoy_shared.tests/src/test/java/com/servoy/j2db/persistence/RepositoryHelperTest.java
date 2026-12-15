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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.awt.Point;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.testutils.InMemRepository;
import com.servoy.j2db.util.ComponentFactoryHelper;

/**
 * {@link RepositoryHelper}: sql name limits, bean setters and getters, cloning
 * with flattened overrides, root object type names, the modules of a solution,
 * which properties the properties view and the documentation show, display
 * names and the css of an old style repository.
 */
@SuppressWarnings("nls")
class RepositoryHelperTest {
	private Solution solution;
	private Form form;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(300, 200));
	}

	private static ContentSpec.Element element(int typeId, String name) {
		return StaticContentSpecLoader.getContentSpec().getPropertyForObjectTypeByName(typeId, name);
	}

	@Test
	void anSqlNameIsCutAtTheMaximumLength() {
		assertEquals("orders", RepositoryHelper.limitSQLName("orders"));
		String longName = "x".repeat(80);
		assertEquals(RepositoryHelper.MAX_SQL_NAME_LENGTH, RepositoryHelper.limitSQLName(longName).length());
	}

	@Test
	void settersAndGettersAreFoundByBeanPropertyAndCached() throws Exception {
		GraphicalComponent label = form.createNewGraphicalComponent(new Point(0, 0));
		Map<String, java.lang.reflect.Method> setters = RepositoryHelper.getSetters(label);
		assertEquals("setText", setters.get("text").getName());
		assertTrue(setters.containsKey("name"));
		assertEquals(setters, RepositoryHelper.getSettersViaIntrospection(GraphicalComponent.class),
				"cached per class");
		assertEquals(setters, RepositoryHelper.getSettersViaIntrospection((Object) label));
		assertTrue(RepositoryHelper.getSetters(null).isEmpty());
		assertTrue(RepositoryHelper.getSettersViaIntrospection((Object) null).isEmpty());

		Map<String, java.lang.reflect.Method> getters = RepositoryHelper.getGettersViaIntrospection(label);
		assertEquals("getText", getters.get("text").getName());
		assertTrue(RepositoryHelper.getGettersViaIntrospection(null).isEmpty());
	}

	@Test
	void aCloneOfAnOverrideGetsThePropertiesOfTheWholeHierarchyWhenFlattened() throws Exception {
		Form child = solution.createNewForm(DummyValidator.INSTANCE, null, "child", null, false,
				new Dimension(300, 200));
		child.setExtendsID(form.getUUID().toString());
		child.setExtendsForm(form);
		GraphicalComponent baseLabel = form.createNewGraphicalComponent(new Point(0, 0));
		baseLabel.setText("base text");
		baseLabel.setName("title");
		GraphicalComponent override = child.createNewGraphicalComponent(new Point(0, 0));
		override.setExtendsID(baseLabel.getUUID().toString());
		override.setText("child text");

		GraphicalComponent flattened = child.createNewGraphicalComponent(new Point(0, 0));
		RepositoryHelper.initClone(flattened, override, true);
		assertEquals("child text", flattened.getText(), "the override wins");
		assertEquals("title", flattened.getName(), "inherited from the super element");
		assertNull(flattened.getExtendsID(), "no longer an override");

		GraphicalComponent copy = child.createNewGraphicalComponent(new Point(0, 0));
		RepositoryHelper.initClone(copy, override, false);
		assertEquals("child text", copy.getText());
		assertEquals(baseLabel.getUUID().toString(), copy.getExtendsID(), "a plain copy stays an override");
		assertFalse(copy.getPropertiesMap().containsKey("name"),
				"only its own properties: the name still comes from the super element");
		assertTrue(flattened.getPropertiesMap().containsKey("name"), "a flattened copy holds it itself");
	}

	@Test
	void rootObjectTypesHaveAReadableName() {
		assertEquals("solution", RepositoryHelper.getObjectTypeName(IRepository.SOLUTIONS));
		assertEquals("form", RepositoryHelper.getObjectTypeName(IRepository.FORMS));
		assertEquals("valuelist", RepositoryHelper.getObjectTypeName(IRepository.VALUELISTS));
		assertEquals("media", RepositoryHelper.getObjectTypeName(IRepository.MEDIA));
		assertEquals("menu", RepositoryHelper.getObjectTypeName(IRepository.MENUS));
		assertEquals("relation", RepositoryHelper.getObjectTypeName(IRepository.RELATIONS));
		assertEquals("tab panel", RepositoryHelper.getObjectTypeName(IRepository.TABPANELS));
		assertEquals("<unknown object type>", RepositoryHelper.getObjectTypeName(IRepository.COLUMNS));
	}

	@Test
	void theActiveModulesAreTheSolutionAndItsModulesRecursivelyOnce() throws Exception {
		Solution common = InMemRepository.newSolution("common");
		Solution utils = InMemRepository.newSolution("utils");
		Solution hook = InMemRepository.newSolution("before_import");
		hook.getSolutionMetaData().setSolutionType(SolutionMetaData.PRE_IMPORT_HOOK);
		solution.setModulesNames("common,utils:3," + hook.getUUID());
		common.setModulesNames("utils");
		IDeveloperRepository repository = mock(IDeveloperRepository.class);
		when(repository.getActiveRootObject(solution.getUUID())).thenReturn(solution);
		for (Solution module : List.of(common, utils, hook)) {
			when(repository.getRootObjectMetaData(module.getName(), IRepository.SOLUTIONS))
					.thenReturn(module.getRootObjectMetaData());
			when(repository.getRootObjectMetaData(module.getUUID())).thenReturn(module.getRootObjectMetaData());
			when(repository.getRootObject(module.getUUID(), 0)).thenReturn(module);
		}
		when(repository.getRootObject(utils.getUUID(), 3)).thenReturn(utils);

		List<RootObjectReference> modules = new RepositoryHelper(repository)
				.getActiveSolutionModuleMetaDatas(solution.getUUID());

		assertEquals(List.of("crm", "common", "utils"), modules.stream().map(RootObjectReference::getName).toList(),
				"utils once, the import hook only for an import hook solution");
		assertEquals(0, modules.get(2).getReleaseNumber(), "utils was first reached through common, without a release");
		assertEquals(utils.getUUID(), modules.get(2).getUuid());
	}

	@Test
	void aMissingModuleIsSkippedAndAModuleThatCannotBeLoadedFails() throws Exception {
		Solution broken = InMemRepository.newSolution("broken");
		solution.setModulesNames("unknown,broken");
		IDeveloperRepository repository = mock(IDeveloperRepository.class);
		when(repository.getActiveRootObject(solution.getUUID())).thenReturn(solution);
		when(repository.getRootObjectMetaData("broken", IRepository.SOLUTIONS))
				.thenReturn(broken.getRootObjectMetaData());

		RepositoryException e = assertThrows(RepositoryException.class,
				() -> new RepositoryHelper(repository).getActiveSolutionModuleMetaDatas(solution.getUUID()));
		assertTrue(e.getMessage().contains("broken was not found"), e.getMessage());

		when(repository.getActiveRootObject(solution.getUUID())).thenReturn(null);
		assertTrue(new RepositoryHelper(repository).getActiveSolutionModuleMetaDatas(solution.getUUID()).isEmpty());
	}

	@Test
	void thePropertiesViewHidesPropertiesThatAreSetElsewhereOrDependOnTheLayout() throws Exception {
		assertTrue(RepositoryHelper.hideForProperties("containsFormID", Tab.class, null),
				"edited in the combined property table");
		assertTrue(RepositoryHelper.hideForProperties("groupID", GraphicalComponent.class, null));
		assertTrue(RepositoryHelper.hideForProperties("customProperties", Form.class, null));
		assertTrue(RepositoryHelper.hideForProperties("view", Form.class, form));
		assertTrue(RepositoryHelper.hideForProperties("borderType", Form.class, form), "no border set");
		form.setBorderType("EmptyBorder,0,0,0,0");
		assertFalse(RepositoryHelper.hideForProperties("borderType", Form.class, form));
		assertTrue(RepositoryHelper.hideForProperties("rowBGColorCalculation", Form.class, form), "not set");
		form.setRowBGColorCalculation("calc");
		assertFalse(RepositoryHelper.hideForProperties("rowBGColorCalculation", Form.class, form));
		assertFalse(RepositoryHelper.hideForProperties("name", Form.class, form));

		form.setFormComponent(Boolean.TRUE);
		assertTrue(RepositoryHelper.hideForProperties("navigatorID", Form.class, form),
				"a form component has no navigator");
		Part body = form.createNewPart(Part.BODY, 100);
		assertTrue(RepositoryHelper.hideForProperties("background", Part.class, body),
				"only the height of a part of a form component");
		assertFalse(RepositoryHelper.hideForProperties("height", Part.class, body));
	}

	@Test
	void sizeAndLocationAreReplacedByTheCssPositionInACssPositionForm() throws Exception {
		GraphicalComponent label = form.createNewGraphicalComponent(new Point(0, 0));
		assertFalse(RepositoryHelper.hideForProperties("location", GraphicalComponent.class, label));
		assertTrue(RepositoryHelper.hideForProperties("cssPosition", GraphicalComponent.class, label));

		form.setUseCssPosition(Boolean.TRUE);
		assertTrue(RepositoryHelper.hideForProperties("location", GraphicalComponent.class, label));
		assertTrue(RepositoryHelper.hideForProperties("size", GraphicalComponent.class, label));
		assertFalse(RepositoryHelper.hideForProperties("cssPosition", GraphicalComponent.class, label));

		LayoutContainer row = form.createNewLayoutContainer();
		WebComponent button = row.createNewWebComponent("ok", "bootstrapcomponents-button");
		assertTrue(RepositoryHelper.hideForProperties("cssPosition", WebComponent.class, button),
				"a responsive layout positions it");
		assertTrue(RepositoryHelper.hideForProperties("formIndex", WebComponent.class, button));
	}

	@Test
	void shouldShowHidesDeprecatedInternalAndTypeSpecificProperties() {
		assertFalse(RepositoryHelper.shouldShow("useRTF", element(IRepository.FIELDS, "displayType"), Field.class, -1));
		assertTrue(RepositoryHelper.shouldShow("width", null, Form.class, -1),
				"no content spec but set via another property");
		assertTrue(RepositoryHelper.shouldShow("formComponent", null, Form.class, -1));
		assertFalse(RepositoryHelper.shouldShow("width", null, Field.class, -1));
		assertFalse(RepositoryHelper.shouldShow("locked", element(IRepository.FORMS, "name"), Form.class, -1));
		assertFalse(RepositoryHelper.shouldShow("relationName", element(IRepository.FIELDS, "name"), Field.class, -1));
		assertTrue(RepositoryHelper.shouldShow("relationName", element(IRepository.PORTALS, "relationName"),
				Portal.class, -1));
		assertFalse(
				RepositoryHelper.shouldShow("extendsID", element(IRepository.FIELDS, "extendsID"), Field.class, -1));
		assertTrue(RepositoryHelper.shouldShow("extendsID", element(IRepository.FORMS, "extendsID"), Form.class, -1));

		ContentSpec.Element placeholder = element(IRepository.FIELDS, "placeholderText");
		assertTrue(RepositoryHelper.shouldShow("placeholderText", placeholder, Field.class, Field.TEXT_FIELD));
		assertFalse(RepositoryHelper.shouldShow("placeholderText", placeholder, Field.class, Field.CHECKS));
		ContentSpec.Element scrollbars = element(IRepository.FIELDS, "scrollbars");
		assertFalse(RepositoryHelper.shouldShow("scrollbars", scrollbars, Field.class, Field.TEXT_FIELD));
		assertTrue(RepositoryHelper.shouldShow("scrollbars", scrollbars, Field.class, Field.TEXT_AREA));
		assertFalse(RepositoryHelper.shouldShow("selectOnEnter", element(IRepository.FIELDS, "selectOnEnter"),
				Field.class, Field.RADIOS));
	}

	@Test
	void theDocumentationAndMobilePropertiesHaveTheirOwnExceptions() {
		assertTrue(RepositoryHelper.forceHideInDocs("dataSource", TableNode.class, -1));
		assertTrue(RepositoryHelper.forceHideInDocs("scrollbars", Field.class, Field.COMBOBOX));
		assertFalse(RepositoryHelper.forceHideInDocs("scrollbars", Field.class, Field.TEXT_AREA));

		assertTrue(RepositoryHelper.forceShowInDocs("containsFormID", Tab.class));
		assertTrue(RepositoryHelper.forceShowInDocs("operator", RelationItem.class));
		assertTrue(RepositoryHelper.forceShowInDocs("customValues", ValueList.class));
		assertTrue(RepositoryHelper.forceShowInDocs("partType", Part.class));
		assertTrue(RepositoryHelper.forceShowInDocs("loginSolutionName", Solution.class));
		assertTrue(RepositoryHelper.forceShowInDocs("titleText", ColumnInfo.class));
		assertFalse(RepositoryHelper.forceShowInDocs("name", Field.class));

		assertTrue(RepositoryHelper.hideForMobileProperties("groupID", Field.class, Field.TEXT_FIELD, false));
		assertTrue(RepositoryHelper.hideForMobileProperties("onActionMethodID", GraphicalComponent.class, -1, false),
				"a label has no action");
		assertFalse(RepositoryHelper.hideForMobileProperties("onActionMethodID", GraphicalComponent.class, -1, true));
		assertTrue(RepositoryHelper.hideForMobileProperties("valuelistID", Field.class, Field.TEXT_FIELD, false));
		assertFalse(RepositoryHelper.hideForMobileProperties("valuelistID", Field.class, Field.COMBOBOX, false));
	}

	@Test
	void displayNamesDropTheIdSuffixes() {
		assertEquals("extendsForm", RepositoryHelper.getDisplayName("extendsID", Form.class));
		assertEquals("minHeight", RepositoryHelper.getDisplayName("height", Form.class));
		assertEquals("minWidth", RepositoryHelper.getDisplayName("width", Form.class));
		assertEquals("onSort", RepositoryHelper.getDisplayName("onSortCmdMethodID", Form.class));
		assertEquals("onAction", RepositoryHelper.getDisplayName("onActionMethodID", Field.class));
		assertEquals("valuelist", RepositoryHelper.getDisplayName("valuelistID", Field.class));
		assertEquals("titleText", RepositoryHelper.getDisplayName("text", Field.class));
		assertEquals("text", RepositoryHelper.getDisplayName("text", GraphicalComponent.class));
		assertEquals("height", RepositoryHelper.getDisplayName("height", Part.class));
	}

	@SuppressWarnings("deprecation")
	@Test
	void theCssOfAnOldRepositoryStyleIsGeneratedFromItsPropertyValues() throws Exception {
		InMemRepository repository = new InMemRepository();
		Map<Integer, HashMap<Integer, String>> properties = new LinkedHashMap<>();
		HashMap<Integer, String> field = new HashMap<>();
		field.put(contentId(IRepository.FIELDS, "background"), "#ffffff");
		field.put(contentId(IRepository.FIELDS, "foreground"), "#000000");
		field.put(contentId(IRepository.FIELDS, "fontType"), "Arial,1,12");
		field.put(contentId(IRepository.FIELDS, "horizontalAlignment"), "4");
		field.put(contentId(IRepository.FIELDS, "margin"), "1,2,3,4");
		field.put(contentId(IRepository.FIELDS, "borderType"), ComponentFactoryHelper.LINE_BORDER + ",2,#ff0000");
		properties.put(Integer.valueOf(IRepository.FIELDS), field);
		HashMap<Integer, String> portal = new HashMap<>();
		portal.put(contentId(IRepository.PORTALS, "borderType"), ComponentFactoryHelper.EMPTY_BORDER + ",1,2,3,4");
		properties.put(Integer.valueOf(IRepository.PORTALS), portal);

		String css = RepositoryHelper.generateCSSText(repository, properties);

		assertTrue(css.startsWith("field\n{\n"), css);
		for (String rule : List.of("background-color: #ffffff;", "color: #000000;", "font-family: \"Arial\";",
				"font: bold 12pt;", "text-align: right;", "margin: 1px 2px 3px 4px;", "border-color: #ff0000;",
				"border-width: 2;", "portal\n{", "border-color: transparent;", "border-width: 1px 2px 3px 4px;")) {
			assertTrue(css.contains(rule), rule + " in " + css);
		}
	}

	private static Integer contentId(int typeId, String name) {
		return Integer.valueOf(element(typeId, name).getContentID());
	}
}
