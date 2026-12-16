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

package com.servoy.j2db.dataprocessing;

import static com.servoy.base.query.IQueryConstants.INNER_JOIN;
import static com.servoy.base.query.IQueryConstants.LEFT_OUTER_JOIN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Context;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.LiteralDataprovider;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.RelationItem;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.CompareCondition;
import com.servoy.j2db.query.IQuerySort;
import com.servoy.j2db.query.ISQLTableJoin;
import com.servoy.j2db.query.QueryColumn;
import com.servoy.j2db.query.QueryJoin;
import com.servoy.j2db.query.QuerySelect;
import com.servoy.j2db.query.QuerySort;
import com.servoy.j2db.query.QueryTable;
import com.servoy.j2db.util.WrappedObjectReference;

/**
 * The sorts and relation joins {@link SQLGenerator} adds to a query: sorts on
 * own and related columns with the pk added, the join a relation gives for
 * columns, literals and global values, the comment on a join and a relation
 * without items.
 */
@SuppressWarnings("nls")
class SQLGeneratorSortsAndJoinsTest {
	private Context cx;
	private InMemFoundSetFixture fixture;
	private FoundSetManager fsm;
	private Solution solution;
	private Table orders;
	private Table lines;
	private final Map<String, Object> globals = new HashMap<>();
	private final IGlobalValueEntry provider = new IGlobalValueEntry() {
		public Object setDataProviderValue(String dataProviderID, Object value) {
			return globals.put(dataProviderID, value);
		}

		public Object getDataProviderValue(String dataProviderID) {
			return globals.get(dataProviderID);
		}

		public boolean containsDataProvider(String dataProviderID) {
			return globals.containsKey(dataProviderID);
		}
	};

	@BeforeEach
	void setUp() throws Exception {
		cx = Context.enter();
		solution = InMemFoundSetFixture.newSolution("Test");
		fixture = new InMemFoundSetFixture(solution, cx.initStandardObjects());
		fsm = fixture.getFoundSetManager();
		BufferedDataSet o = new BufferedDataSet(new String[] { "pk", "customer" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.TEXT });
		o.addRow(new Object[] { Integer.valueOf(1), "acme" });
		fsm.insertToDataSource("orders", o, null, new WrappedObjectReference<String[]>(new String[] { "pk" }), true,
				false);
		BufferedDataSet l = new BufferedDataSet(new String[] { "linepk", "orderpk", "product" },
				new int[] { IColumnTypes.INTEGER, IColumnTypes.INTEGER, IColumnTypes.TEXT });
		l.addRow(new Object[] { Integer.valueOf(10), Integer.valueOf(1), "bolt" });
		fsm.insertToDataSource("lines", l, null, new WrappedObjectReference<String[]>(new String[] { "linepk" }), true,
				false);
		ConcurrentHashMap<String, IServer> serverProxies = new ConcurrentHashMap<>();
		serverProxies.put("_sv_inmem", InMemFoundSetFixture.inMemServer());
		solution.setServerProxies(serverProxies);
		orders = (Table) fsm.getTable("mem:orders");
		lines = (Table) fsm.getTable("mem:lines");
	}

	@AfterEach
	void tearDown() {
		fixture.close();
		Context.exit();
	}

	private com.servoy.j2db.FlattenedSolution flattened() {
		return fsm.getApplication().getFlattenedSolution();
	}

	private Relation ordersToLines() throws Exception {
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, "orders_to_lines", "mem:orders",
				"mem:lines", INNER_JOIN);
		relation.createNewRelationItem(fsm, orders.getColumn("pk"), IBaseSQLCondition.EQUALS_OPERATOR,
				lines.getColumn("orderpk"));
		return relation;
	}

	private Relation relationOnValue(String name, String primaryDataProvider) throws Exception {
		Relation relation = solution.createNewRelation(DummyValidator.INSTANCE, name, "mem:orders", "mem:lines",
				LEFT_OUTER_JOIN);
		RelationItem item = (RelationItem) solution.getChangeHandler().createNewObject(relation,
				IRepository.RELATION_ITEMS);
		item.setPrimaryDataProviderID(primaryDataProvider);
		item.setForeignColumnName("orderpk");
		item.setOperator(IBaseSQLCondition.GT_OPERATOR);
		relation.addChild(item);
		return relation;
	}

	private static List<String> sortColumns(QuerySelect select) {
		return select.getSorts().stream().map(IQuerySort::toString).toList();
	}

	@Test
	void aSortOnAnOwnColumnGetsThePkAddedLast() throws Exception {
		QuerySelect select = new QuerySelect(orders.queryTable());
		fsm.getSQLGenerator().addSorts(select, select.getTable(), provider, orders,
				List.of(new SortColumn(orders.getColumn("customer"), null)), true, false);
		List<IQuerySort> sorts = select.getSorts();
		assertEquals(2, sorts.size());
		assertEquals("customer", ((QueryColumn) ((QuerySort) sorts.get(0)).getColumn()).getName());
		assertEquals("pk", ((QueryColumn) ((QuerySort) sorts.get(1)).getColumn()).getName(),
				"the pk makes the sort stable");
		assertTrue(((QuerySort) sorts.get(1)).isAscending());
	}

	@Test
	void aSortOnThePkIsNotRepeated() throws Exception {
		QuerySelect select = new QuerySelect(orders.queryTable());
		SortColumn pkDesc = new SortColumn(orders.getColumn("pk"), null);
		pkDesc.setSortOrder(SortColumn.DESCENDING);
		fsm.getSQLGenerator().addSorts(select, select.getTable(), provider, orders, List.of(pkDesc), true, false);
		assertEquals(1, select.getSorts().size(), sortColumns(select).toString());
		assertFalse(((QuerySort) select.getSorts().get(0)).isAscending());
	}

	@Test
	void aRelatedSortAddsTheJoinOfTheRelation() throws Exception {
		Relation relation = ordersToLines();
		QuerySelect select = new QuerySelect(orders.queryTable());
		fsm.getSQLGenerator().addSorts(select, select.getTable(), provider, orders,
				List.of(new SortColumn(lines.getColumn("product"), new Relation[] { relation })), true, false);

		QueryJoin join = assertInstanceOf(QueryJoin.class, select.getJoins().get(0));
		assertEquals("orders_to_lines", join.getName());
		assertSame(select.getTable(), join.getPrimaryTable());
		assertEquals("product", ((QueryColumn) ((QuerySort) select.getSorts().get(0)).getColumn()).getName());
		assertSame(join.getForeignTable(),
				((QueryColumn) ((QuerySort) select.getSorts().get(0)).getColumn()).getTable());

		QuerySelect notRelated = new QuerySelect(orders.queryTable());
		fsm.getSQLGenerator().addSorts(notRelated, notRelated.getTable(), provider, orders,
				List.of(new SortColumn(lines.getColumn("product"), new Relation[] { relation })), false, false);
		assertNull(notRelated.getJoins(), "related sorts not included");
	}

	@Test
	void aRelationOnColumnsJoinsTheForeignOnThePrimaryColumn() throws Exception {
		Relation relation = ordersToLines();
		QueryTable primary = orders.queryTable();
		QueryTable foreign = lines.queryTable();
		QueryJoin join = assertInstanceOf(QueryJoin.class,
				fsm.getSQLGenerator().createJoin(flattened(), relation, primary, foreign, true, provider));
		assertEquals(INNER_JOIN, join.getJoinType());
		assertTrue(join.isPermanent());
		CompareCondition condition = (CompareCondition) join.getCondition().getAllConditions().get(0);
		assertEquals(IBaseSQLCondition.EQUALS_OPERATOR, condition.getOperator());
		assertEquals("orderpk", ((QueryColumn) condition.getOperand1()).getName());
		assertSame(foreign, ((QueryColumn) condition.getOperand1()).getTable());
		assertEquals("pk", ((QueryColumn) condition.getOperand2()).getName());
		assertSame(primary, ((QueryColumn) condition.getOperand2()).getTable());
	}

	@Test
	void aLiteralIsConvertedToTheForeignColumnTypeAndTheOperatorIsSwapped() throws Exception {
		Relation relation = relationOnValue("by_literal", LiteralDataprovider.LITERAL_PREFIX + "5");
		QueryJoin join = (QueryJoin) fsm.getSQLGenerator().createJoin(flattened(), relation, orders.queryTable(),
				lines.queryTable(), false, provider);
		CompareCondition condition = (CompareCondition) join.getCondition().getAllConditions().get(0);
		assertEquals(Integer.valueOf(5), condition.getOperand2(), "converted to the integer foreign column");
		assertEquals(IBaseSQLCondition.LT_OPERATOR, condition.getOperator(),
				"primary > foreign becomes foreign < primary");
		assertEquals(LEFT_OUTER_JOIN, join.getJoinType());
	}

	@Test
	void aGlobalValueIsTakenFromTheProviderOrNullWhenNotSet() throws Exception {
		solution.createNewScriptVariable(DummyValidator.INSTANCE, "globals", "orderId", IColumnTypes.INTEGER);
		Relation relation = relationOnValue("by_global", "scopes.globals.orderId");

		QueryJoin unset = (QueryJoin) fsm.getSQLGenerator().createJoin(flattened(), relation, orders.queryTable(),
				lines.queryTable(), false, provider);
		assertInstanceOf(ValueFactory.NullValue.class,
				((CompareCondition) unset.getCondition().getAllConditions().get(0)).getOperand2());

		globals.put("scopes.globals.orderId", "7");
		QueryJoin set = (QueryJoin) fsm.getSQLGenerator().createJoin(flattened(), relation, orders.queryTable(),
				lines.queryTable(), false, provider);
		assertEquals(Integer.valueOf(7),
				((CompareCondition) set.getCondition().getAllConditions().get(0)).getOperand2(),
				"converted to the variable type");
	}

	@Test
	void theJoinCommentNamesTheRelationAndAnAlias() throws Exception {
		Relation relation = ordersToLines();
		QueryJoin plain = (QueryJoin) SQLGenerator.createJoin(flattened(), relation, orders.queryTable(),
				lines.queryTable(), false, provider, true, "orders_to_lines");
		assertEquals("relation orders_to_lines", plain.getComment());
		QueryJoin aliased = (QueryJoin) SQLGenerator.createJoin(flattened(), relation, orders.queryTable(),
				lines.queryTable(), false, provider, true, "l");
		assertEquals("join l (orders_to_lines)", aliased.getComment());
		assertEquals("l", aliased.getAlias());
		assertNull(((QueryJoin) SQLGenerator.createJoin(flattened(), relation, orders.queryTable(), lines.queryTable(),
				false, provider, false, "l")).getComment());
	}

	@Test
	void aJoinDefinedOnTheRelationIsClonedOntoTheGivenTables() throws Exception {
		Relation relation = ordersToLines();
		QueryTable definedPrimary = orders.queryTable();
		QueryTable definedForeign = lines.queryTable();
		ISQLTableJoin defined = fsm.getSQLGenerator().createJoin(flattened(), relation, definedPrimary, definedForeign,
				false, provider);
		relation.setRuntimeProperty(Relation.RELATION_JOIN, defined);

		QueryTable primary = orders.queryTable();
		QueryTable foreign = lines.queryTable();
		ISQLTableJoin join = fsm.getSQLGenerator().createJoin(flattened(), relation, primary, foreign, false, provider);
		assertNotSame(defined, join);
		assertSame(primary, join.getPrimaryTable());
		assertSame(foreign, join.getForeignTable());
	}

	@Test
	void aRelationWithoutItemsHasNoJoinCondition() throws Exception {
		Relation empty = solution.createNewRelation(DummyValidator.INSTANCE, "empty", "mem:orders", "mem:lines",
				INNER_JOIN);
		assertThrows(RepositoryException.class, () -> fsm.getSQLGenerator().createJoin(flattened(), empty,
				orders.queryTable(), lines.queryTable(), false, provider));
	}

}
