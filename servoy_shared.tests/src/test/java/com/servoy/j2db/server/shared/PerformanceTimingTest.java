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

package com.servoy.j2db.server.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Date;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.dataprocessing.IDataServer;
import com.servoy.j2db.util.Pair;

/**
 * The performance timings of the application server ({@link PerformanceData},
 * {@link PerformanceTiming}): a started action that ends is added to the
 * aggregate, a nested action is a sub action of the one that runs, time waiting
 * for user input is not counted, nothing is recorded when performance data is
 * off, and the names of the timing types.
 */
@SuppressWarnings("nls")
class PerformanceTimingTest {
	private int maxEntries = 500;
	private IPerformanceRegistry registry;
	private PerformanceData data;

	@BeforeEach
	void setUp() {
		registry = new IPerformanceRegistry() {
			public PerformanceData getPerformanceData(String context) {
				return null;
			}

			public Date getLastCleared(String context) {
				return null;
			}

			public void clearPerformanceData(String context) {
			}

			public Map<String, PerformanceTiming[]> getActiveTimings() {
				return null;
			}

			public String[] getPerformanceTimingContexts() {
				return null;
			}

			public PerformanceTimingAggregate[] getPerformanceTiming(String string) {
				return null;
			}

			public int getMaxNumberOfEntriesPerContext() {
				return maxEntries;
			}

			public void setMaxNumberOfEntriesPerContext(int max) {
				maxEntries = max;
			}

			public String getId() {
				return "test";
			}
		};
		data = new PerformanceData(registry, null, "methods", new PerformanceAggregator(registry));
	}

	private PerformanceTimingAggregate aggregate(String action) {
		for (PerformanceTimingAggregate aggregate : data.getAggregator().toArray()) {
			if (aggregate.getAction().equals(action))
				return aggregate;
		}
		return null;
	}

	@Test
	void anEndedActionIsAddedToTheAggregate() {
		Long id = data.startAction("save", System.currentTimeMillis() - 50, IDataServer.METHOD_CALL, "client1",
				"form1");
		assertNotNull(id);
		PerformanceTiming running = data.getStartedActions()[0];
		assertEquals("save", running.getAction());
		assertEquals("client1", running.getClientUUID());
		assertEquals("form1", running.getCustomObject());
		assertEquals("Function", running.getTypeString());
		assertNull(running.getParentID());
		assertTrue(running.getRunningTimeMS() >= 50, "still running: up to now");
		data.intervalAction(id);
		data.endAction(id, "client1");
		assertEquals(0, data.getStartedActions().length);
		PerformanceTimingAggregate save = aggregate("save");
		assertEquals(1, save.getCount());
		assertTrue(save.getTotalTimeMS() >= 50, String.valueOf(save.getTotalTimeMS()));
	}

	@Test
	void aNestedActionIsASubActionOfTheRunningOne() {
		Long outer = data.startAction("outer", System.currentTimeMillis(), IDataServer.METHOD_CALL, "client1", null);
		Long inner = data.startAction("inner", System.currentTimeMillis(), IDataServer.CUSTOM_QUERY, "client1", null);
		PerformanceTiming outerTiming = data.getStartedActions()[0];
		PerformanceTiming innerTiming = outerTiming.getStartedActions()[0];
		assertEquals("inner", innerTiming.getAction());
		assertEquals(outerTiming.getID(), innerTiming.getParentID());

		data.endAction(inner, "client1");
		assertEquals(0, outerTiming.getStartedActions().length);
		assertEquals(1, outerTiming.getSubTimings().size(), "kept as sub timing of the outer action");
		assertEquals(1, aggregate("inner").getCount(), "the aggregator is shared with the nested timings");
		data.endAction(outer, "client1");
		assertEquals(1, aggregate("outer").getCount());
		assertEquals(0, outerTiming.getSubTimings().size(), "cleared after it was added");
	}

	@Test
	void aSubActionIsStartedAndEndedOnTheRunningAction() {
		assertNull(data.startSubAction("api", System.currentTimeMillis(), IDataServer.CUSTOM_QUERY, "client1", null),
				"no action runs");
		data.endSubAction(null, "client1");
		Long outer = data.startAction("outer", System.currentTimeMillis(), IDataServer.METHOD_CALL, "client1", null);
		Pair<Long, Long> sub = data.startSubAction("api", System.currentTimeMillis(), IDataServer.CUSTOM_QUERY,
				"client1", null);
		assertEquals(outer, sub.getLeft());
		PerformanceTiming outerTiming = data.getStartedActions()[0];
		assertEquals(1, outerTiming.getStartedActions().length);
		data.endSubAction(sub, "client1");
		assertEquals(0, outerTiming.getStartedActions().length);
		data.endAction(outer, "client1");
	}

	@Test
	void timeWaitingForUserInputIsNotCounted() {
		long start = System.currentTimeMillis() - 1000;
		PerformanceTiming parent = new PerformanceTiming("parent", IDataServer.METHOD_CALL, null, null, start, "c",
				registry, null, "methods", new PerformanceAggregator(registry));
		PerformanceTiming child = new PerformanceTiming("dialog", IDataServer.METHOD_CALL_WAITING_FOR_USER_INPUT,
				parent, null, start, "c", registry, null, "methods", new PerformanceAggregator(registry));
		child.addInputTime(800);
		assertTrue(parent.getRunningTimeMS() < 900,
				"the input time also goes to the parent: " + parent.getRunningTimeMS());
		parent.addTiming(child, 900, 900, 1);
		assertTrue(parent.getRunningTimeMS() < 200, "the waiting time is not counted: " + parent.getRunningTimeMS());
		assertEquals(1, parent.getSubTimings().size());
		assertEquals("Function_userinput", child.getTypeString());
		assertEquals(parent.getID(), child.getParentID());
	}

	@Test
	void nothingIsRecordedWhenOff() {
		maxEntries = IPerformanceRegistry.OFF;
		assertNull(data.startAction("save", 0, IDataServer.METHOD_CALL, "c", null));
		assertNull(data.startSubAction("save", 0, IDataServer.METHOD_CALL, "c", null));
		data.intervalAction(Long.valueOf(1));
		data.endAction(Long.valueOf(1), "c");
		data.endSubAction(new Pair<>(Long.valueOf(1), Long.valueOf(2)), "c");
		assertEquals(0, data.getAggregator().toArray().length);
	}

	@Test
	void withLoggingOnlyNoSubTimingsAreKept() {
		maxEntries = IPerformanceRegistry.LOGGING_ONLY;
		PerformanceTiming parent = new PerformanceTiming("parent", IDataServer.METHOD_CALL, null, null, 0, "c",
				registry, null, "methods", new PerformanceAggregator(registry));
		parent.addTiming(new PerformanceTiming("child", IDataServer.CUSTOM_QUERY, parent, null, 0, "c", registry, null,
				"methods", new PerformanceAggregator(registry)), 1, 1, 1);
		assertEquals(0, parent.getSubTimings().size());
	}

	@Test
	void everyTypeHasAName() {
		assertEquals("Custom", PerformanceTiming.getTypeString(IDataServer.CUSTOM_QUERY));
		assertEquals("Find", PerformanceTiming.getTypeString(IDataServer.FIND_BROWSER_QUERY));
		assertEquals("Relation", PerformanceTiming.getTypeString(IDataServer.RELATION_QUERY));
		assertEquals("Refresh/Rollback", PerformanceTiming.getTypeString(IDataServer.REFRESH_ROLLBACK_QUERY));
		assertEquals("Update", PerformanceTiming.getTypeString(IDataServer.UPDATE_QUERY));
		assertEquals("Insert", PerformanceTiming.getTypeString(IDataServer.INSERT_QUERY));
		assertEquals("Delete", PerformanceTiming.getTypeString(IDataServer.DELETE_QUERY));
		assertEquals("Raw SQL", PerformanceTiming.getTypeString(IDataServer.RAW_QUERY));
		assertEquals("Aggregate SQL", PerformanceTiming.getTypeString(IDataServer.AGGREGATE_QUERY));
		assertEquals("Repository SQL", PerformanceTiming.getTypeString(IDataServer.REPOSITORY_QUERY));
		assertEquals("Load foundset", PerformanceTiming.getTypeString(IDataServer.FOUNDSET_LOAD_QUERY));
		assertEquals("Acquire locks", PerformanceTiming.getTypeString(IDataServer.LOCKS_QUERY));
		assertEquals("Load messages", PerformanceTiming.getTypeString(IDataServer.MESSAGES_QUERY));
		assertEquals("Load valueList", PerformanceTiming.getTypeString(IDataServer.VALUELIST_QUERY));
		assertEquals("Printing", PerformanceTiming.getTypeString(IDataServer.PRINT_QUERY));
		assertEquals("User management", PerformanceTiming.getTypeString(IDataServer.USERMANAGEMENT_QUERY));
		assertEquals("Meta data", PerformanceTiming.getTypeString(IDataServer.META_DATA_QUERY));
		assertEquals("Unknown", PerformanceTiming.getTypeString(-999));
	}
}
