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

package com.servoy.j2db.query;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.base.query.IQueryConstants;
import com.servoy.j2db.util.UUID;
import com.servoy.j2db.util.serialize.ReplacedObject;

/**
 * The query elements that the query builder tests do not reach: custom sql
 * parts, exists and count wrappers, update and delete statements, filters, case
 * expressions, trim specifications and the legacy table format. Each is checked
 * for its text form, its equality, its negation where it has one and for a java
 * serialization round trip, which goes through writeReplace and the
 * ReplacedObject constructor of the class. A serialized query column loses its
 * uuid, so a copy holding columns is compared by its text form, which lists
 * every part.
 */
@SuppressWarnings("nls")
class QueryElementsTest {
	private static final QueryTable ORDERS = new QueryTable("orders", "db:/crm/orders", null, null);
	private static final QueryColumn ORDER_ID = column("order_id", Types.INTEGER, 0);
	private static final QueryColumn STATUS = column("status", Types.VARCHAR, 0);

	/**
	 * a column with a uuid, as Column.queryColumn creates it: a query column
	 * without uuid is only equal to itself
	 */
	private static QueryColumn column(String name, int sqlType, int flags) {
		return new QueryColumn(ORDERS, UUID.randomUUID(), name, ColumnType.getInstance(sqlType, 20, 0), null, flags,
				false);
	}

	@BeforeAll
	static void installSerializationMapping() {
		AbstractBaseQuery.initialize();
	}

	@SuppressWarnings("unchecked")
	private static <T> T serializeRoundTrip(T object) throws Exception {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
			out.writeObject(object);
		}
		try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
			return (T) in.readObject();
		}
	}

	private static CompareCondition statusIs(String status) {
		return new CompareCondition(IBaseSQLCondition.EQUALS_OPERATOR, STATUS, status);
	}

	@Test
	void aCustomConditionIsNegatedByWrappingAndUnwrappingNot() throws Exception {
		CustomCondition condition = new CustomCondition("status in (?, ?)", new Object[] { "open", "new" });

		CustomCondition negated = (CustomCondition) condition.negate();
		assertEquals("not (status in (?, ?))", negated.getSql());
		assertEquals(condition, negated.negate(), "negating twice gives the original sql");

		assertTrue(new CustomCondition("(a = 1)", null).isBracketed());
		assertFalse(new CustomCondition("(a = 1) or (b = 2)", null).isBracketed(),
				"the first brace closes before the end");
		assertFalse(new CustomCondition("a = 1", null).isBracketed());
		assertEquals("not ((a = 1) or (b = 2))",
				((CustomCondition) new CustomCondition("(a = 1) or (b = 2)", null).negate()).getSql());
		assertEquals("not (not (a = 1) or (b = 2))",
				((CustomCondition) new CustomCondition("not (a = 1) or (b = 2)", null).negate()).getSql(),
				"a not that does not cover the whole sql is kept");

		CustomCondition copy = serializeRoundTrip(condition);
		assertEquals(condition, copy);
		assertEquals(List.of("open", "new"), List.of(copy.getArgs()));
		assertNotEquals(condition, new CustomCondition("status in (?, ?)", new Object[] { "open", "closed" }));
	}

	@Test
	void customSqlElementsKeepTheirSqlAndArguments() throws Exception {
		QueryCustomElement element = new QueryCustomElement("coalesce(?, 0)", new Object[] { Integer.valueOf(5) });
		assertEquals("coalesce(?, 0)", element.getSql());
		assertNull(element.getTable());
		assertTrue(element.toString().startsWith("CUSTOM ELEMENT coalesce(?, 0) ("), element.toString());
		assertEquals(element, serializeRoundTrip(element));
		assertEquals(new QueryCustomElement("x").hashCode(), new QueryCustomElement("x").hashCode());
		assertNotEquals(element, new QueryCustomElement("coalesce(?, 0)"));

		QueryCustomSort sort = new QueryCustomSort("order_date desc nulls last");
		assertEquals("order_date desc nulls last", sort.getSql());
		assertEquals(sort.getSort(), sort.getSql());
		assertNull(sort.getArgs());
		assertEquals("CUSTOM SORT order_date desc nulls last", sort.toString());
		assertEquals(sort, serializeRoundTrip(sort));
		assertNotEquals(sort, new QueryCustomSort("order_date"));

		QueryCustomJoin join = new QueryCustomJoin("cj", ORDERS, "customers c");
		assertEquals("cj", join.getName());
		assertSame(ORDERS, join.getPrimaryTable());
		assertEquals("customers c", join.getForeignTables());
		assertEquals("CUSTOM JOIN cj FROM " + ORDERS + " TO customers c", join.toString());
		join.setOrigin("relation");
		assertEquals("relation", join.getOrigin());
		QueryCustomJoin joinCopy = serializeRoundTrip(join);
		assertEquals(join.toString(), joinCopy.toString(),
				"the serialized copy has the same content; the column uuids are not serialized");
		assertNotEquals(join, new QueryCustomJoin("cj", ORDERS, "products p"));
	}

	@Test
	void anExistsConditionNegatesToNotExists() throws Exception {
		QuerySelect sub = new QuerySelect(ORDERS);
		sub.addColumn(ORDER_ID);
		ExistsCondition exists = new ExistsCondition(sub, true);

		assertTrue(exists.getExists());
		assertSame(sub, exists.getSqlSelect());
		assertEquals("EXISTS (" + sub + ")", exists.toString());
		ExistsCondition notExists = (ExistsCondition) exists.negate();
		assertFalse(notExists.getExists());
		assertEquals("NOT EXISTS (" + sub + ")", notExists.toString());
		assertNotEquals(exists, notExists);
		assertEquals(exists, notExists.negate());

		ExistsCondition copy = serializeRoundTrip(exists);
		assertEquals(exists.toString(), copy.toString(),
				"the serialized copy has the same content; the column uuids are not serialized");
		ExistsCondition clone = AbstractBaseQuery.deepClone(exists);
		assertNotSame(exists.getSqlSelect(), clone.getSqlSelect(), "the subquery is cloned too");
		assertEquals(exists, clone);
	}

	@Test
	void selectAllAndCountWrapAnotherSelect() throws Exception {
		QuerySelect select = new QuerySelect(ORDERS);
		select.addColumn(ORDER_ID);

		QuerySelectAllFrom all = new QuerySelectAllFrom(select, "sub");
		assertSame(select, all.getSelect());
		assertEquals("sub", all.getName());
		assertSame(ORDERS, all.getTable());
		assertEquals("SELECT ALL FROM <" + select + "> sub", all.toString());
		QuerySelectAllFrom allCopy = serializeRoundTrip(all);
		assertEquals(all.toString(), allCopy.toString(),
				"the serialized copy has the same content; the column uuids are not serialized");
		assertNotEquals(all, new QuerySelectAllFrom(select, "other"));

		QuerySelectCountFrom count = new QuerySelectCountFrom(select, "cnt", true);
		assertEquals("SELECT COUNT(DISTINCT) FROM <" + select + "> cnt", count.toString());
		assertEquals("SELECT COUNT() FROM <" + select + "> cnt",
				new QuerySelectCountFrom(select, "cnt", false).toString());
		assertNotEquals(count, new QuerySelectCountFrom(select, "cnt", false));
	}

	@Test
	void anUpdateSetsColumnsToValuesWhereItsConditionHolds() throws Exception {
		QueryUpdate update = new QueryUpdate(ORDERS);
		assertFalse(update.hasValues());
		update.addValue(STATUS, "closed");
		update.addCondition(statusIs("open"));
		update.addCondition("by_id",
				new CompareCondition(IBaseSQLCondition.EQUALS_OPERATOR, ORDER_ID, Integer.valueOf(7)));
		update.setComment("close one");

		assertTrue(update.hasValues());
		assertEquals(List.of(STATUS), update.getColumns());
		assertEquals(List.of("closed"), update.getValues());
		assertSame(ORDERS, update.getTable());
		String text = update.toString();
		assertTrue(text.startsWith("/* close one */ UPDATE " + ORDERS + " SET (" + STATUS + ") = ("), text);
		assertTrue(text.contains(" WHERE "), text);
		assertNotSame(update.getCondition(), update.getConditionClone());
		assertEquals(update.getCondition(), update.getConditionClone());

		QueryUpdate copy = serializeRoundTrip(update);
		assertEquals(update.toString(), copy.toString(),
				"the serialized copy has the same content; the column uuids are not serialized");

		update.setCondition(null);
		assertEquals(
				new AndCondition("by_id",
						new CompareCondition(IBaseSQLCondition.EQUALS_OPERATOR, ORDER_ID, Integer.valueOf(7)))
						.toString(),
				update.getCondition().toString(), "clearing the unnamed condition keeps the named one");
		update.setCondition("by_id", null);
		assertFalse(update.toString().contains(" WHERE "), update.toString());
		assertNotEquals(update, copy);
	}

	@Test
	void aDeleteRemovesTheRowsWhereItsConditionHolds() throws Exception {
		QueryDelete delete = new QueryDelete(ORDERS);
		assertEquals("DELETE FROM " + ORDERS, delete.toString());
		assertNull(delete.getCondition());

		delete.addCondition(statusIs("cancelled"));
		delete.addCondition(new CompareCondition(IBaseSQLCondition.LT_OPERATOR, ORDER_ID, Integer.valueOf(100)));
		assertInstanceOf(AndCondition.class, delete.getCondition(), "two conditions are and-ed");
		assertTrue(delete.toString().startsWith("DELETE FROM " + ORDERS + " WHERE "), delete.toString());
		assertSame(ORDERS, delete.getTable());

		QueryDelete copy = serializeRoundTrip(delete);
		assertEquals(delete.toString(), copy.toString(),
				"the serialized copy has the same content; the column uuids are not serialized");

		delete.setCondition(statusIs("cancelled"));
		assertEquals(new AndCondition(null, statusIs("cancelled")), delete.getCondition(),
				"a single condition is wrapped in an and-condition");
		assertNotEquals(delete, copy);
	}

	@Test
	void aFilterHasJoinsPkColumnsAndACondition() throws Exception {
		QueryFilter simple = new QueryFilter(statusIs("open"));
		assertNull(simple.getJoins());
		assertNull(simple.getPkColumns());
		assertEquals(statusIs("open"), simple.getCondition());

		QueryJoin join = new QueryJoin("orders_to_lines", ORDERS, new QueryTable("lines", "db:/crm/lines", null, null),
				new AndCondition(), IQueryConstants.LEFT_OUTER_JOIN, true);
		QueryFilter filter = new QueryFilter(new ArrayList<>(List.of(join)), new ArrayList<>(List.of(ORDER_ID)),
				statusIs("open"));
		assertEquals(List.of(join), filter.getJoins());
		assertEquals(List.of(ORDER_ID), filter.getPkColumns());
		assertTrue(filter.toString().startsWith("QueryFilter [joins="), filter.toString());
		assertTrue(filter.toString().contains(", condition="), filter.toString());

		QueryFilter copy = serializeRoundTrip(filter);
		assertEquals(filter.toString(), copy.toString());
		QueryFilter clone = AbstractBaseQuery.deepClone(filter);
		assertNotSame(filter.getCondition(), clone.getCondition());
		assertEquals(filter.toString(), clone.toString());
	}

	@Test
	void aCaseExpressionCombinesTheTypesAndFlagsOfItsResults() throws Exception {
		QueryColumnValue big = new QueryColumnValue("BIG", null, true);
		QueryWhenClause when = new QueryWhenClause(
				new CompareCondition(IBaseSQLCondition.GT_OPERATOR, ORDER_ID, Integer.valueOf(1000)), big);
		assertSame(big, when.getResult());
		assertTrue(when.toString().startsWith("WHEN "), when.toString());
		assertTrue(when.toString().endsWith(" THEN " + big), when.toString());
		assertEquals("WHEN <NULL> THEN <NULL>", new QueryWhenClause(null, null).toString());
		assertEquals(when.toString(), serializeRoundTrip(when).toString());
		assertEquals(when.hashCode(), new QueryWhenClause(when.getCondition(), big).hashCode());

		QueryColumn small = column("size_label", Types.VARCHAR, 4);
		QuerySearchedCaseExpression expression = new QuerySearchedCaseExpression(new ArrayList<>(List.of(when)), small,
				"label");
		assertEquals("label", expression.getAlias());
		assertEquals(List.of(when), expression.getWhenClauses());
		assertSame(small, expression.getOtherwiseResult());
		assertEquals("CASE " + when + " ELSE " + small + " AS label", expression.toString());
		assertEquals("CASE " + when + " ELSE <NULL>",
				new QuerySearchedCaseExpression(new ArrayList<>(List.of(when)), null, null).toString());
		assertEquals(4, expression.getFlags(), "the flags of all results are or-ed");
		assertEquals(Types.VARCHAR, expression.getColumnType().getSqlType());

		QuerySearchedCaseExpression renamed = (QuerySearchedCaseExpression) expression.asAlias("other");
		assertEquals("other", renamed.getAlias());
		assertNotEquals(expression, renamed);
		assertEquals(expression, renamed.asAlias("label"));

		QuerySearchedCaseExpression copy = serializeRoundTrip(expression);
		assertEquals(expression.toString(), copy.toString(),
				"the serialized copy has the same content; the column uuids are not serialized");
		assertEquals(expression, AbstractBaseQuery.deepClone(expression));
	}

	@Test
	void aTrimSpecificationIsParsedFromItsName() throws Exception {
		assertEquals("LEADING", QueryTrimSpecification.fromSpecification("leading").toString());
		assertEquals("TRAILING", QueryTrimSpecification.fromSpecification("Trailing").toString());
		QueryTrimSpecification both = QueryTrimSpecification.fromSpecification("BOTH");
		assertEquals("BOTH", both.getTrimSpecification().name());
		assertThrows(IllegalArgumentException.class, () -> QueryTrimSpecification.fromSpecification("middle"));
		assertThrows(IllegalArgumentException.class, () -> QueryTrimSpecification.fromSpecification(null));
		assertNull(both.getAlias());
	}

	@Test
	void aLegacyTableWithoutDataSourceGetsOneAdded() {
		// the v1 format of a table: [name, alias, needsQuoting]
		QueryTable1 legacy = new QueryTable1(new ReplacedObject(AbstractBaseQuery.QUERY_SERIALIZE_DOMAIN,
				QueryTable1.class, new Object[] { "orders", "o", Boolean.TRUE }));
		assertEquals("orders", legacy.getName());
		assertEquals("o", legacy.getAlias());
		assertNull(legacy.getCatalogName(), "regenerated on the server");
		assertNull(legacy.getSchemaName());

		QueryTable table = legacy.addDataSource("db:/crm/orders");
		assertEquals("orders", table.getName());
		assertEquals("o", table.getAlias());
		assertEquals("db:/crm/orders", table.getDataSource());

		// only a name: the alias is generated
		QueryTable1 nameOnly = new QueryTable1(new ReplacedObject(AbstractBaseQuery.QUERY_SERIALIZE_DOMAIN,
				QueryTable1.class, new Object[] { "lines" }));
		assertEquals("lines", nameOnly.getName());
		assertNotNull(nameOnly.getAlias(), "a generated alias");
	}
}
