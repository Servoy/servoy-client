package com.servoy.j2db.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;


/**
 * @author jcompagner
 *
 */
public class SchedulerTest
{
	private static final long TIMEOUT_SECONDS = 10;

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

	/**
	 * Creates a task that counts itself, signals that it has started (through the semaphore) and then blocks until the given gate is opened.
	 * Latches and semaphores are used instead of wait/notify on purpose: a countDown/release can never get lost when it happens before the task
	 * is actually waiting, a notify can.
	 */
	private Runnable blockingTask(AtomicInteger counter, Semaphore started, CountDownLatch gate)
	{
		return () -> {
			counter.incrementAndGet();
			started.release();
			try
			{
				gate.await();
			}
			catch (InterruptedException e)
			{
				Thread.currentThread().interrupt();
			}
		};
	}

	private void waitForActiveCount(int expected) throws InterruptedException
	{
		long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS);
		while (executor.getActiveCount() != expected && System.nanoTime() < end)
		{
			Thread.sleep(10);
		}
		assertEquals(expected, executor.getActiveCount());
	}

	@Test
	public void testGrowing() throws Exception
	{
		AtomicInteger counter = new AtomicInteger();
		Semaphore started = new Semaphore(0);
		CountDownLatch firstGate = new CountDownLatch(1);
		Runnable first = blockingTask(counter, started, firstGate);

		// the pool grows up to its maximum of 4, every task gets its own thread because all the others are blocked
		for (int i = 1; i <= 4; i++)
		{
			executor.execute(first);
			assertTrue(started.tryAcquire(TIMEOUT_SECONDS, TimeUnit.SECONDS), "task " + i + " did not start");
			assertEquals(i, counter.get());
		}

		// max of 4 reached, the 5th task must be queued and shouldn't run yet
		executor.execute(first);
		assertFalse(started.tryAcquire(1, TimeUnit.SECONDS), "5th task should not run while the 4 threads are busy");
		assertEquals(4, counter.get());

		// let the running tasks finish, now the queued one can run (the gate stays open so it finishes directly)
		firstGate.countDown();
		assertTrue(started.tryAcquire(TIMEOUT_SECONDS, TimeUnit.SECONDS), "queued task did not start");
		assertEquals(5, counter.get());
		waitForActiveCount(0);

		// a new task runs again on an idle thread
		CountDownLatch secondGate = new CountDownLatch(1);
		executor.execute(blockingTask(counter, started, secondGate));
		assertTrue(started.tryAcquire(TIMEOUT_SECONDS, TimeUnit.SECONDS), "task 6 did not start");
		assertEquals(6, counter.get());
		assertEquals(1, executor.getActiveCount());

		secondGate.countDown();
		waitForActiveCount(0);

		// the executor is created with a core size of 4 (and max 4); idle core threads only time out after the 4 minute keep alive,
		// so the pool does not shrink back to 1 within this test
		assertEquals(4, executor.getCorePoolSize());
		assertEquals(4, executor.getPoolSize());
	}
}
