package com.servoy.j2db.dataprocessing;


import java.util.Date;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import com.servoy.j2db.server.shared.IPerformanceRegistry;
import com.servoy.j2db.server.shared.PerformanceAggregator;
import com.servoy.j2db.server.shared.PerformanceData;
import com.servoy.j2db.server.shared.PerformanceTiming;
import com.servoy.j2db.server.shared.PerformanceTimingAggregate;

/**
 * @author rgansevles
 *
 */
public class PerformanceDataTest
{
	private PerformanceData pd;

	@BeforeEach
	protected void setUp() throws Exception
	{
		IPerformanceRegistry registry = new IPerformanceRegistry()
		{

			@Override
			public void setMaxNumberOfEntriesPerContext(int maxNumberOfEntriesPerContext)
			{
				// TODO Auto-generated method stub

			}

			@Override
			public String[] getPerformanceTimingContexts()
			{
				// TODO Auto-generated method stub
				return null;
			}

			@Override
			public PerformanceTimingAggregate[] getPerformanceTiming(String string)
			{
				// TODO Auto-generated method stub
				return null;
			}

			@Override
			public PerformanceData getPerformanceData(String context)
			{
				return null;
			}

			@Override
			public int getMaxNumberOfEntriesPerContext()
			{
				return 500;
			}

			@Override
			public Date getLastCleared(String context)
			{
				// TODO Auto-generated method stub
				return null;
			}

			@Override
			public String getId()
			{
				// TODO Auto-generated method stub
				return null;
			}

			@Override
			public Map<String, PerformanceTiming[]> getActiveTimings()
			{
				// TODO Auto-generated method stub
				return null;
			}

			@Override
			public void clearPerformanceData(String context)
			{
				// TODO Auto-generated method stub

			}
		};
		pd = new PerformanceData(registry, null, "", new PerformanceAggregator(registry));
	}

	@AfterEach
	protected void tearDown() throws Exception
	{
		pd.getAggregator().clear();
		pd = null;
	}

	@Test
	public void testPerformanceData1() throws Exception
	{
		// test example from http://easycalculation.com/statistics/standard-deviation.php
		pd.startAction("action1", 0, IDataServer.CUSTOM_QUERY, "test", "");
		pd.getAggregator().addTiming("action1", 5, 13, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action1", 10, 23, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action1", 10, 12, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action1", 30, 44, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action1", 1, 55, IDataServer.CUSTOM_QUERY, null, 1);

		assertEquals(19.235, pd.getAggregator().toArray()[0].getStandardDeviation(), 0.01d);
	}

	@Test
	public void testPerformanceData2() throws Exception
	{
		// timings that are very near
		pd.startAction("action2", 0, IDataServer.CUSTOM_QUERY, "test", "");
		pd.getAggregator().addTiming("action2", 8, 10, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action2", 8, 11, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action2", 8, 9, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action2", 8, 10, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action2", 8, 10, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action2", 8, 10, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action2", 8, 10, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action2", 8, 10, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action2", 8, 10, IDataServer.CUSTOM_QUERY, null, 1);

		assertEquals(10, pd.getAggregator().toArray()[0].getAverageTimeMS());
		assertEquals(0.5, pd.getAggregator().toArray()[0].getStandardDeviation(), 0.00000001d);
	}

	@Test
	public void testPerformanceData3() throws Exception
	{
		// timings with 1 peak value
		pd.startAction("action3", 0, IDataServer.CUSTOM_QUERY, "test", "");
		pd.getAggregator().addTiming("action3", 2, 9, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action3", 2, 10, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action3", 2, 8, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action3", 2, 9, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action3", 2, 9, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action3", 2, 9, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action3", 2, 9, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action3", 2, 9, IDataServer.CUSTOM_QUERY, null, 1);
		pd.getAggregator().addTiming("action3", 2, 18, IDataServer.CUSTOM_QUERY, null, 1);

		assertEquals(10, pd.getAggregator().toArray()[0].getAverageTimeMS());
		assertEquals(3.041, pd.getAggregator().toArray()[0].getStandardDeviation(), 0.001d);
	}
}
