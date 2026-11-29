package com.servoy.j2db.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.servoy.base.query.IBaseSQLCondition;
import com.servoy.j2db.dataprocessing.TableFilter;
import com.servoy.j2db.persistence.Column;
import com.servoy.j2db.persistence.IColumnTypes;
import com.servoy.j2db.persistence.ITable;
import com.servoy.j2db.persistence.Table;
import com.servoy.j2db.query.ColumnType;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Test creation and methods on table filters, not applying them, that is done in a separate solution.
 *
 * @author rgansevles
 *
 */
public class TableFilterTest
{
	private Table table;

	@BeforeEach
	protected void setUp() throws Exception
	{
		table = new Table("testserver", "test table", false, ITable.TABLE, null, null);
		table.addColumn(new Column(table, "aap", ColumnType.getInstance(IColumnTypes.TEXT, 50, 0), false));
	}

	@AfterEach
	protected void tearDown() throws Exception
	{
		table = null;
	}

	@Test
	public void testIsContainedIn()
	{
		TableFilter filter1 = new TableFilter("f", table.getServerName(), table.getName(), table.getSQLName(), "aap", IBaseSQLCondition.IN_OPERATOR,
			new Object[] { Integer.valueOf(12), Integer.valueOf(34) });
		TableFilter filter2 = new TableFilter("f", table.getServerName(), table.getName(), table.getSQLName(), "aap", IBaseSQLCondition.IN_OPERATOR,
			new Object[] { Integer.valueOf(12), Integer.valueOf(34) });
		TableFilter filter2n = new TableFilter(null, table.getServerName(), table.getName(), table.getSQLName(), "aap", IBaseSQLCondition.IN_OPERATOR,
			new Object[] { Integer.valueOf(12), Integer.valueOf(34) });
		TableFilter filter3 = new TableFilter("f", table.getServerName(), table.getName(), table.getSQLName(), "aap", IBaseSQLCondition.IN_OPERATOR,
			new Object[] { Integer.valueOf(12), Integer.valueOf(34), Integer.valueOf(56) });
		TableFilter filter4 = new TableFilter("f", table.getServerName(), table.getName(), table.getSQLName(), "aap", IBaseSQLCondition.EQUALS_OPERATOR, null);
		TableFilter filter5 = new TableFilter("f", null, table.getName(), table.getSQLName(), "aap", IBaseSQLCondition.EQUALS_OPERATOR, null);

		assertFalse(filter1.isContainedIn(null));
		assertFalse(filter1.isContainedIn(List.of()));
		assertTrue(filter1.isContainedIn(Collections.singletonList(filter1)));
		assertTrue(filter1.isContainedIn(Collections.singletonList(filter2)));
		assertFalse(filter1.isContainedIn(Collections.singletonList(filter3)));
		assertFalse(filter3.isContainedIn(Collections.singletonList(filter2)));
		assertFalse(filter2.isContainedIn(Collections.singletonList(filter2n)));
		assertFalse(filter2n.isContainedIn(Collections.singletonList(filter2)));
		assertTrue(filter2n.isContainedIn(Collections.singletonList(filter2n)));
		assertFalse(filter4.isContainedIn(Collections.singletonList(filter3)));
		assertFalse(filter3.isContainedIn(Collections.singletonList(filter4)));
		assertTrue(filter4.isContainedIn(Collections.singletonList(filter4)));
		assertTrue(filter5.isContainedIn(Collections.singletonList(filter5)));
		assertFalse(filter5.isContainedIn(List.of()));
		assertFalse(filter5.isContainedIn(Collections.singletonList(filter4)));
		assertFalse(filter4.isContainedIn(Collections.singletonList(filter5)));

		List<TableFilter> list = new ArrayList<>();
		list.add(null);
		list.add(filter2);
		list.add(filter1);
		assertFalse(filter3.isContainedIn(list));
		list.add(filter3);
		assertTrue(filter3.isContainedIn(list));
	}
}
