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

package com.servoy.j2db.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Point;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.query.ColumnType;
import com.servoy.j2db.testutils.InMemRepository;

/**
 * Leftovers of the persistence package: property values to and from their
 * repository text, the order of script variables, css positions, the table
 * change listeners of a server, the encapsulation of a persist in a module, the
 * solution types, the auto enter text of a column, the swapped operator of a
 * relation item, table nodes, beans and the authentication of a solution.
 */
@SuppressWarnings("nls")
class PersistenceLeftoversTest {
	private InMemRepository repository;
	private Solution solution;

	@BeforeEach
	void setUp() throws Exception {
		repository = new InMemRepository();
		solution = InMemRepository.newSolution("crm");
	}

	private Object roundTrip(int type, Object value) throws RepositoryException {
		String text = repository.convertObjectToArgumentString(type, value);
		return repository.convertArgumentStringToObject(type, text);
	}

	@Test
	void aPropertyValueGoesToItsRepositoryTextAndBack() throws Exception {
		assertEquals(new Dimension(10, 20), roundTrip(IRepository.DIMENSION, new Dimension(10, 20)));
		assertEquals(new Point(3, 4), roundTrip(IRepository.POINT, new Point(3, 4)));
		assertEquals(new Insets(1, 2, 3, 4), roundTrip(IRepository.INSETS, new Insets(1, 2, 3, 4)));
		assertEquals(Color.RED, roundTrip(IRepository.COLOR, Color.RED));
		CSSPosition position = new CSSPosition("1", "2", "3", "4", "5", "6");
		assertEquals(position, roundTrip(IRepository.CSSPOSITION, position));
		assertEquals(Integer.valueOf(5), roundTrip(IRepository.INTEGER, Integer.valueOf(5)));
		assertEquals(Integer.valueOf(7), roundTrip(IRepository.BLOBS, Integer.valueOf(7)));
		assertEquals(Boolean.TRUE, roundTrip(IRepository.BOOLEAN, Boolean.TRUE));
		assertEquals("Arial,1,12", roundTrip(IRepository.FONT, "Arial,1,12"),
				"a font stays text, it is made in the client");
		assertEquals("LineBorder,1,#000000", roundTrip(IRepository.BORDER, "LineBorder,1,#000000"));
		for (int type : new int[] { IRepository.STRING, IRepository.STYLES, IRepository.TEMPLATES, IRepository.SERVERS,
				IRepository.TABLES, IRepository.DATASOURCES, IRepository.ELEMENTS }) {
			assertEquals("text", roundTrip(type, "text"), "type " + type);
		}
		JSONObject json = (JSONObject) roundTrip(IRepository.JSON, new JSONObject("{a: 1}"));
		assertEquals(1, json.getInt("a"));
		assertNull(repository.convertObjectToArgumentString(IRepository.STRING, null));
		assertThrows(RepositoryException.class, () -> repository.convertArgumentStringToObject(9999, "x"));
		assertThrows(RepositoryException.class, () -> repository.convertObjectToArgumentString(9999, "x"));
	}

	@Test
	void scriptVariablesAreOrderedByLineThenBySuperForm() throws Exception {
		Form base = solution.createNewForm(DummyValidator.INSTANCE, null, "base", null, false, new Dimension(10, 10));
		Form sub = solution.createNewForm(DummyValidator.INSTANCE, null, "sub", null, false, new Dimension(10, 10));
		sub.setExtendsForm(base);
		ScriptVariable first = base.createNewScriptVariable(DummyValidator.INSTANCE, "first", IColumnTypes.TEXT);
		first.setLineNumberOffset(1);
		ScriptVariable second = base.createNewScriptVariable(DummyValidator.INSTANCE, "second", IColumnTypes.TEXT);
		second.setLineNumberOffset(5);
		ScriptVariable inSub = sub.createNewScriptVariable(DummyValidator.INSTANCE, "inSub", IColumnTypes.TEXT);
		inSub.setLineNumberOffset(1);

		assertTrue(LineNumberComparator.INSTANCE.compare(first, second) < 0);
		assertTrue(LineNumberComparator.INSTANCE.compare(second, first) > 0);
		assertEquals(0, LineNumberComparator.INSTANCE.compare(first, first));
		assertEquals(1, LineNumberComparator.INSTANCE.compare(inSub, first),
				"a variable of the sub form comes after the super form");
		assertEquals(-1, LineNumberComparator.INSTANCE.compare(first, inSub));
		ScriptVariable sameLine = base.createNewScriptVariable(DummyValidator.INSTANCE, "sameLine", IColumnTypes.TEXT);
		sameLine.setLineNumberOffset(1);
		assertEquals(Integer.signum(first.getUUID().compareTo(sameLine.getUUID())),
				Integer.signum(LineNumberComparator.INSTANCE.compare(first, sameLine)), "the same line: by uuid");

		assertEquals(1, LineNumberComparator.INSTANCE.compare(first, "other"), "a variable comes after anything else");
		assertEquals(-1, LineNumberComparator.INSTANCE.compare("other", first));
		assertEquals(0, LineNumberComparator.INSTANCE.compare(null, null));
		assertEquals(-1, LineNumberComparator.INSTANCE.compare(null, "x"));
		assertEquals(1, LineNumberComparator.INSTANCE.compare("x", null));
	}

	@Test
	void aCssPositionIsEqualByItsSidesAndPrintsThem() {
		CSSPosition position = new CSSPosition("1", "2", "3", "4", "5", "6");
		assertEquals("{top:1,right:2,bottom:3,left:4,width:5,height:6}", position.toString());
		assertEquals(position, new CSSPosition("1", "2", "3", "4", "5", "6"));
		assertNotEquals(position, new CSSPosition("1", "2", "3", "4", "5", "7"));
		assertNotEquals(position, new CSSPosition("0", "2", "3", "4", "5", "6"));
		assertNotEquals(position, "{top:1}");
	}

	@Test
	void theTableListenersOfAServerAreToldAboutItsTables() {
		IServerInternal server = (IServerInternal) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { IServerInternal.class }, (proxy, method, args) -> switch (method.getName()) {
				case "hashCode" -> Integer.valueOf(System.identityHashCode(proxy));
				case "equals" -> Boolean.valueOf(proxy == args[0]);
				default -> null;
				});
		List<String> events = new ArrayList<>();
		ITableListener listener = new ITableListener.TableListener() {
			@Override
			public void tablesAdded(IServerInternal s, String[] tableNames) {
				events.add("added " + String.join(",", tableNames));
			}

			@Override
			public void tablesRemoved(IServerInternal s, ITable[] tables, boolean deleted) {
				events.add("removed " + tables.length + " " + deleted);
			}

			@Override
			public void hiddenTableChanged(IServerInternal s, ITable table) {
				events.add("hidden " + table.getName());
			}

			@Override
			public void serverStateChanged(IServerInternal s, int oldState, int newState) {
				events.add("state " + oldState + ">" + newState);
			}

			@Override
			public void tableInitialized(Table t) {
				events.add("initialized " + t.getName());
				throw new IllegalStateException("a listener that fails does not stop the others");
			}
		};
		TableChangeHandler handler = TableChangeHandler.getInstance();
		Table orders = new Table("crm", "orders", true, ITable.TABLE, null, null);
		handler.add(server, listener);
		try {
			handler.fireTablesAdded(server, new String[] { "orders", "lines" });
			handler.fireTablesAdded(server, new String[0]);
			handler.fireTablesRemoved(server, new ITable[] { orders }, true);
			handler.fireTablesRemoved(server, null, true);
			handler.fireHiddenChanged(server, orders);
			handler.fireStateChanged(server, ITableListener.ENABLED, ITableListener.ENABLED | ITableListener.VALID);
			handler.fireTableInitialized(server, orders);
			handler.fireTableInitialized(server, null);
			assertEquals(
					List.of("added orders,lines", "removed 1 true", "hidden orders", "state 1>3", "initialized orders"),
					events);
		} finally {
			handler.remove(server, listener);
		}
		handler.fireTablesAdded(server, new String[] { "after" });
		assertEquals(5, events.size(), "a removed listener is not told");
	}

	@Test
	void aPersistInAModuleScopeIsOnlyVisibleInItsOwnSolution() throws Exception {
		Solution other = InMemRepository.newSolution("other");
		Form form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(10, 10));
		assertFalse(PersistEncapsulation.isModuleScope(form, other), "default encapsulation");
		form.setEncapsulation(PersistEncapsulation.MODULE_SCOPE);
		assertTrue(PersistEncapsulation.isModuleScope(form, other));
		assertFalse(PersistEncapsulation.isModuleScope(form, solution), "its own solution");
		assertTrue(PersistEncapsulation.hasEncapsulation(form, PersistEncapsulation.MODULE_SCOPE));
		assertFalse(PersistEncapsulation.hasEncapsulation(form, PersistEncapsulation.HIDE_FOUNDSET));

		FlattenedSolution ownSolution = new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { solution });
			}
		};
		assertFalse(PersistEncapsulation.isHideInScriptingModuleScope(form, ownSolution));
		form.setEncapsulation(PersistEncapsulation.HIDE_IN_SCRIPTING_MODULE_SCOPE);
		assertTrue(PersistEncapsulation.isHideInScriptingModuleScope(form, ownSolution),
				"hidden in scripting, also in its own solution");
		FlattenedSolution otherSolution = new FlattenedSolution() {
			{
				setSolutionAndModules("other", new Solution[] { other });
			}
		};
		assertTrue(PersistEncapsulation.isHideInScriptingModuleScope(form, otherSolution));
	}

	@Test
	void theSolutionTypes() {
		solution.setSolutionType(SolutionMetaData.NG_MODULE);
		assertTrue(SolutionMetaData.isServoyNGSolution(solution));
		assertFalse(SolutionMetaData.isServoyMobileSolution(solution));
		solution.setSolutionType(SolutionMetaData.MOBILE);
		assertTrue(SolutionMetaData.isServoyMobileSolution(solution));
		assertFalse(SolutionMetaData.isServoyNGSolution(solution));
		assertFalse(SolutionMetaData.isServoyNGSolution(null));
		assertFalse(SolutionMetaData.isServoyMobileSolution(null));

		solution.setSolutionType(SolutionMetaData.PRE_IMPORT_HOOK);
		assertTrue(SolutionMetaData.isPreImportHook(solution));
		assertFalse(SolutionMetaData.isPostImportHook(solution));
		solution.setSolutionType(SolutionMetaData.POST_IMPORT_HOOK);
		assertTrue(SolutionMetaData.isPostImportHook(solution));
		assertFalse(SolutionMetaData.isPreImportHook((IRootObject) null));
		assertFalse(SolutionMetaData.isPostImportHook((IRootObject) null));
		assertTrue(SolutionMetaData.isPreImportHook("Before_Import_data"), "by its name");
		assertTrue(SolutionMetaData.isPostImportHook("AFTER_IMPORT_data"));
		assertFalse(SolutionMetaData.isImportHook(null));
		assertTrue(SolutionMetaData.isNGOnlySolution(SolutionMetaData.NG_CLIENT_ONLY));
		assertFalse(SolutionMetaData.isNGOnlySolution(SolutionMetaData.MODULE));
	}

	@Test
	void theAutoEnterOfAColumnHasAText() {
		ColumnInfo info = new ColumnInfo(true);
		assertEquals("creation datetime", info.getAutoEnterSubTypeString(ColumnInfo.SYSTEM_VALUE_AUTO_ENTER,
				ColumnInfo.SYSTEM_VALUE_CREATION_DATETIME));
		assertEquals("modification user uid", info.getAutoEnterSubTypeString(ColumnInfo.SYSTEM_VALUE_AUTO_ENTER,
				ColumnInfo.SYSTEM_VALUE_MODIFICATION_USERUID));
		assertEquals("none",
				info.getAutoEnterSubTypeString(ColumnInfo.SYSTEM_VALUE_AUTO_ENTER, ColumnInfo.NO_SYSTEM_VALUE));
		assertEquals("universally unique identifier",
				info.getAutoEnterSubTypeString(ColumnInfo.SEQUENCE_AUTO_ENTER, ColumnInfo.UUID_GENERATOR));
		assertEquals("database identity",
				info.getAutoEnterSubTypeString(ColumnInfo.SEQUENCE_AUTO_ENTER, ColumnInfo.DATABASE_IDENTITY));
		assertEquals("none",
				info.getAutoEnterSubTypeString(ColumnInfo.SEQUENCE_AUTO_ENTER, ColumnInfo.NO_SEQUENCE_SELECTED));
		info.setDefaultValue("42");
		assertEquals("42", info.getAutoEnterSubTypeString(ColumnInfo.CUSTOM_VALUE_AUTO_ENTER, 0));
		info.setLookupValue("orders_to_x.name");
		assertEquals("orders_to_x.name", info.getAutoEnterSubTypeString(ColumnInfo.LOOKUP_VALUE_AUTO_ENTER, 0));
		assertEquals("", info.getAutoEnterSubTypeString(ColumnInfo.NO_AUTO_ENTER, 0));
	}

	@Test
	void anAutoEnterWithoutSubTypeIsTheSameAsNone() {
		ColumnInfo none = new ColumnInfo(true);
		assertTrue(none.hasSameAutoEnterType(ColumnInfo.SEQUENCE_AUTO_ENTER, ColumnInfo.NO_SEQUENCE_SELECTED, null));
		assertTrue(none.hasSameAutoEnterType(ColumnInfo.SYSTEM_VALUE_AUTO_ENTER, ColumnInfo.NO_SYSTEM_VALUE, null));
		assertFalse(none.hasSameAutoEnterType(ColumnInfo.SEQUENCE_AUTO_ENTER, ColumnInfo.SERVOY_SEQUENCE, null));

		ColumnInfo sequence = new ColumnInfo(true);
		sequence.setAutoEnterType(ColumnInfo.SEQUENCE_AUTO_ENTER);
		sequence.setAutoEnterSubType(ColumnInfo.DATABASE_SEQUENCE);
		sequence.setDatabaseSequenceName("seq_orders");
		assertTrue(sequence.hasSameAutoEnterType(ColumnInfo.SEQUENCE_AUTO_ENTER, ColumnInfo.DATABASE_SEQUENCE,
				"seq_orders"));
		assertFalse(sequence.hasSameAutoEnterType(ColumnInfo.SEQUENCE_AUTO_ENTER, ColumnInfo.DATABASE_SEQUENCE,
				"other_seq"), "another sequence name");
		assertFalse(sequence.hasSameAutoEnterType(ColumnInfo.NO_AUTO_ENTER, 0, null));
		assertFalse(sequence.hasSameAutoEnterType(ColumnInfo.SEQUENCE_AUTO_ENTER, ColumnInfo.SERVOY_SEQUENCE, null));

		ColumnInfo noSequence = new ColumnInfo(true);
		noSequence.setAutoEnterType(ColumnInfo.SEQUENCE_AUTO_ENTER);
		noSequence.setAutoEnterSubType(ColumnInfo.NO_SEQUENCE_SELECTED);
		assertTrue(noSequence.hasSameAutoEnterType(ColumnInfo.NO_AUTO_ENTER, 0, null));
		ColumnInfo system = new ColumnInfo(true);
		system.setAutoEnterType(ColumnInfo.SYSTEM_VALUE_AUTO_ENTER);
		system.setAutoEnterSubType(ColumnInfo.NO_SYSTEM_VALUE);
		assertTrue(system.hasSameAutoEnterType(ColumnInfo.NO_AUTO_ENTER, 0, null));
	}

	@Test
	void theOperatorOfARelationItemIsSwappedWithItsModifiers() {
		assertEquals(IBaseSQLCondition.LT_OPERATOR, RelationItem.swapOperator(IBaseSQLCondition.GT_OPERATOR));
		assertEquals(IBaseSQLCondition.GT_OPERATOR, RelationItem.swapOperator(IBaseSQLCondition.LT_OPERATOR));
		assertEquals(IBaseSQLCondition.LTE_OPERATOR, RelationItem.swapOperator(IBaseSQLCondition.GTE_OPERATOR));
		assertEquals(IBaseSQLCondition.GTE_OPERATOR, RelationItem.swapOperator(IBaseSQLCondition.LTE_OPERATOR));
		assertEquals(IBaseSQLCondition.EQUALS_OPERATOR, RelationItem.swapOperator(IBaseSQLCondition.EQUALS_OPERATOR));
		assertEquals(IBaseSQLCondition.NOT_OPERATOR, RelationItem.swapOperator(IBaseSQLCondition.NOT_OPERATOR));
		assertEquals(IBaseSQLCondition.LIKE_OPERATOR, RelationItem.swapOperator(IBaseSQLCondition.LIKE_OPERATOR));
		assertEquals(IBaseSQLCondition.NOT_LIKE_OPERATOR,
				RelationItem.swapOperator(IBaseSQLCondition.NOT_LIKE_OPERATOR));
		assertEquals(IBaseSQLCondition.LT_OPERATOR | IBaseSQLCondition.CASEINSENSITIVE_MODIFIER,
				RelationItem.swapOperator(IBaseSQLCondition.GT_OPERATOR | IBaseSQLCondition.CASEINSENSITIVE_MODIFIER));
		assertEquals(-1, RelationItem.swapOperator(IBaseSQLCondition.IN_OPERATOR),
				"an operator that cannot be swapped");
	}

	@Test
	void aTableNodeKnowsItsTableAndIsEmptyWithoutContent() throws Exception {
		Table orders = new Table("crm", "orders", true, ITable.TABLE, null, null);
		orders.setDataSource("mem:orders");
		orders.addColumn(new Column(orders, "amount", ColumnType.getInstance(Types.INTEGER, 0, 0), true));
		TableNode node = solution.getOrCreateTableNode("mem:orders");
		assertEquals("orders", node.getTableName());
		assertTrue(node.isEmpty(), "only its data source");
		assertTrue(node.toString().startsWith("TableNode{mem:orders}"), node.toString());
		node.createNewScriptCalculation(DummyValidator.INSTANCE, "total", null, orders);
		assertFalse(node.isEmpty());
		assertTrue(node.toString().contains("total"), node.toString());
		assertEquals("lines", solution.getOrCreateTableNode("db:/crm/lines").getTableName());
		assertNull(solution.getOrCreateTableNode("other:x").getTableName(), "an unknown kind of data source");
	}

	@Test
	void aBeanIsShownByItsNameAndClass() throws Exception {
		Form form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(10, 10));
		Bean bean = form.createNewBean("chart", "com.example.Chart");
		assertEquals("chart [com.example.Chart]", bean.toString());
		assertEquals("com.example.Chart", bean.getBeanClassName());
		bean.setName(null);
		assertEquals("com.example.Chart", bean.toString(), "without a name: the class");
		bean.setBeanXML("<xml/>");
		assertEquals("<xml/>", bean.getBeanXML());
	}

	@Test
	void aSolutionRequiresAuthenticationWhenItMustAuthenticate() {
		assertFalse(solution.requireAuthentication());
		solution.setMustAuthenticate(true);
		assertTrue(solution.requireAuthentication());
	}

	@Test
	void theCodeOfAMethodIsTheBodyOfItsDeclaration() throws Exception {
		Form form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(10, 10));
		ScriptMethod method = form.createNewScriptMethod(DummyValidator.INSTANCE, "save");
		method.setDeclaration("/**\n * @deprecated use store\n */\nfunction save() {\nreturn 1;\n}");
		assertEquals("return 1;", method.getMethodCode());
		assertTrue(method.isDeprecated());
		ScriptMethod plain = form.createNewScriptMethod(DummyValidator.INSTANCE, "plain");
		plain.setDeclaration("function plain() { return 2; }");
		assertFalse(plain.isDeprecated());
		assertEquals(" return 2; ", plain.getMethodCode());
		ScriptMethod expression = form.createNewScriptMethod(DummyValidator.INSTANCE, "expression");
		expression.setDeclaration("1 + 1");
		assertEquals("1 + 1", expression.getMethodCode(), "no function: the whole declaration");

		ScriptMethod copy = form.createNewScriptMethod(DummyValidator.INSTANCE, "copy");
		copy.setDeclaration("function plain() { return 2; }");
		assertFalse(plain.contentEquals(copy), "another name");
		copy.setName("plain");
		assertTrue(plain.contentEquals(copy), "the same name and declaration");
		assertFalse(plain
				.contentEquals(form.createNewScriptVariable(DummyValidator.INSTANCE, "plainVar", IColumnTypes.TEXT)));
	}

	@Test
	void theTypeOfATableHasAText() {
		assertEquals("TABLE", Table.getTableTypeAsString(ITable.TABLE));
		assertEquals("VIEW", Table.getTableTypeAsString(ITable.VIEW));
		assertEquals("ALIAS", Table.getTableTypeAsString(ITable.ALIAS));
		assertEquals("<unknown>", Table.getTableTypeAsString(99));
	}

	@Test
	void aColumnWrapperOfRelationsPrefixesTheColumn() throws Exception {
		Table orders = new Table("crm", "orders", true, ITable.TABLE, null, null);
		Column amount = new Column(orders, "amount", ColumnType.getInstance(Types.INTEGER, 0, 0), true);
		orders.addColumn(amount);
		Relation toLines = solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "db:/crm/orders",
				"db:/crm/lines", com.servoy.base.query.IQueryConstants.INNER_JOIN);
		Relation toItems = solution.createNewRelation(DummyValidator.INSTANCE, "lines_to_items", "db:/crm/lines",
				"db:/crm/items", com.servoy.base.query.IQueryConstants.INNER_JOIN);
		ColumnWrapper wrapper = new ColumnWrapper(amount, new Relation[] { toLines, toItems });
		assertEquals("orders_to_lines.lines_to_items.amount", wrapper.getDataProviderID());
		assertEquals(2, wrapper.getRelations().length);
		RelationList list = wrapper.getRelationList();
		assertEquals("lines_to_items", list.getRelation().getName());
		assertEquals("orders_to_lines.lines_to_items.amount", wrapper.getName(), "the name is prefixed too");
		assertEquals("amount", new ColumnWrapper(amount).getDataProviderID());
		assertNull(new ColumnWrapper(amount).getRelationList());
		assertEquals(wrapper, new ColumnWrapper(amount, new Relation[] { toLines, toItems }));
	}

	@Test
	void aChildIsFoundByNameAndTypeOrByUuidInNestedContainers() throws Exception {
		Form form = solution.createNewForm(DummyValidator.INSTANCE, null, "page", null, false, new Dimension(10, 10));
		LayoutContainer row = form.createNewLayoutContainer();
		LayoutContainer column = row.createNewLayoutContainer();
		WebComponent button = column.createNewWebComponent("save", "bootstrapcomponents-button");
		assertEquals(button, form.findChild("save", IRepository.WEBCOMPONENTS));
		assertNull(form.findChild("save", IRepository.FIELDS), "another type");
		assertEquals(button, form.findChild(button.getUUID()));
		assertNull(form.findChild(com.servoy.j2db.util.UUID.randomUUID()));
		assertEquals(row, button.getParent().getParent());
	}
}
