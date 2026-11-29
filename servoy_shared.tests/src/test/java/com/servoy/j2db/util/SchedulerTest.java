package com.servoy.j2db.util;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;


/**
 * @author jcompagner
 *
 */
public class SchedulerTest
{
	ServoyScheduledExecutor executor;

	@BeforeEach
	protected void setUp() throws Exception
	{
		executor = new ServoyScheduledExecutor(4, 1, "SchedulerTest");
	}

	@AfterEach
	protected void tearDown() throws Exception
	{
		executor.shutdownNow();
	}

	int counter = 0;

	@Test
	public void testGrowing() throws Exception
	{
		final Object counterSync = new Object();

		final Runnable run = new Runnable()
		{
			public void run()
			{
				synchronized (counterSync)
				{
					counter++;
					counterSync.notifyAll();
				}
				synchronized (this)
				{
					try
					{
						this.wait();
					}
					catch (InterruptedException e)
					{
						e.printStackTrace();
					}
				}
			}
		};
		synchronized (counterSync)
		{
			executor.execute(run);
			counterSync.wait(10000);
			assertEquals(1, counter);
			executor.execute(run);
			counterSync.wait(10000);
			assertEquals(2, counter);
			executor.execute(run);
			counterSync.wait(10000);
			assertEquals(3, counter);
			executor.execute(run);
			counterSync.wait(10000);
			assertEquals(4, counter);
			executor.execute(run);
			counterSync.wait(1000); // wait of 1 second because notify cant be called.
			assertEquals(4, counter); // max of 4 now the counter shouldnt be run
		}

		synchronized (run)
		{
			run.notifyAll();
		}

		synchronized (counterSync)
		{
			if (counter < 5)
			{
				counterSync.wait(10000);
			}
			assertEquals(5, counter);
		}

		synchronized (run)
		{
			run.notifyAll();
		}

		Thread.sleep(1000);
		assertEquals(0, executor.getActiveCount());

		synchronized (counterSync)
		{
			executor.execute(run);
			counterSync.wait(10000);
			assertEquals(6, counter);
			assertEquals(1, executor.getActiveCount());
		}

		synchronized (run)
		{
			run.notifyAll();
		}
		Thread.sleep(1000);
		assertEquals(0, executor.getActiveCount());

		// the executor is created with a core size of 4 (and max 4); idle core threads only time out after the 4 minute keep alive,
		// so the pool does not shrink back to 1 within this test
		assertEquals(4, executor.getCorePoolSize());
		assertEquals(4, executor.getPoolSize());

	}
}
