package com.servoy.j2db.server.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.servoy.j2db.dataprocessing.IDataServer;

/** {@link PerformanceAggregator}: copying an aggregate with its sub actions. */
class PerformanceAggregatorTest {
	@ParameterizedTest
	@ValueSource(ints = { IPerformanceRegistry.UNLIMITED_ENTRIES, IPerformanceRegistry.LOGGING_ONLY, 1, 500 })
	void copy_keepsAllSubActions_forEveryMaxEntriesSetting(int maxEntries) {
		IPerformanceRegistry registry = mock(IPerformanceRegistry.class);
		doReturn(Integer.valueOf(IPerformanceRegistry.UNLIMITED_ENTRIES)).when(registry)
				.getMaxNumberOfEntriesPerContext();
		PerformanceTimingAggregate original = new PerformanceTimingAggregate("main", IDataServer.METHOD_CALL, registry);
		original.updateTime(10, 20, 1);
		original.addTiming("a", 1, 2, IDataServer.METHOD_CALL, null, 1);
		original.addTiming("b", 3, 4, IDataServer.METHOD_CALL, null, 1);
		doReturn(Integer.valueOf(maxEntries)).when(registry).getMaxNumberOfEntriesPerContext();

		PerformanceTimingAggregate copy = new PerformanceTimingAggregate(original);

		assertEquals(2, copy.toArray().length, "the copy keeps both sub actions");
		assertNotSame(original.toArray()[0], copy.toArray()[0], "the sub actions are copied");
		assertEquals(20, copy.getTotalTimeMS());
		assertEquals(1, copy.getCount());
	}
}
