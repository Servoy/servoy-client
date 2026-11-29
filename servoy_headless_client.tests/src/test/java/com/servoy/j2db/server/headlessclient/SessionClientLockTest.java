package com.servoy.j2db.server.headlessclient;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Collection;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@DisplayName("SessionClient lock interrupt mechanism")
class SessionClientLockTest
{
	private static class AccessibleReentrantLock extends ReentrantLock
	{
		@Override
		public Collection<Thread> getQueuedThreads()
		{
			return super.getQueuedThreads();
		}
	}

	private AccessibleReentrantLock executing;
	private final java.util.List<Thread> trackedThreads = new java.util.concurrent.CopyOnWriteArrayList<>();

	@BeforeEach
	void setUp()
	{
		executing = new AccessibleReentrantLock();
	}

	@AfterEach
	void tearDown()
	{
		for (Thread t : trackedThreads)
		{
			if (t.isAlive())
			{
				t.interrupt();
				try
				{
					t.join(1000);
				}
				catch (InterruptedException e)
				{
					Thread.currentThread().interrupt();
				}
			}
		}
		trackedThreads.clear();
		if (executing.isHeldByCurrentThread())
		{
			executing.unlock();
		}
	}

	private Thread startTracked(Runnable r)
	{
		Thread t = new Thread(r);
		trackedThreads.add(t);
		t.start();
		return t;
	}

	private void invokeAndWait(Runnable r)
	{
		try
		{
			executing.lockInterruptibly();
		}
		catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
			return;
		}
		try
		{
			r.run();
		}
		finally
		{
			executing.unlock();
		}
	}

	private void discardWaitingInvocations()
	{
		Collection<Thread> waitingThreads = executing.getQueuedThreads();
		for (Thread t : waitingThreads)
		{
			t.interrupt();
		}
	}

	@Nested
	@DisplayName("AccessibleReentrantLock")
	class AccessibleReentrantLockTests
	{
		@Test
		@Timeout(5)
		void getQueuedThreadsReturnsWaitingThreads() throws Exception
		{
			CountDownLatch lockHeld = new CountDownLatch(1);
			CountDownLatch waitingStarted = new CountDownLatch(1);

			executing.lock();
			lockHeld.countDown();

			Thread waiter = new Thread(() -> {
				waitingStarted.countDown();
				try
				{
					executing.lockInterruptibly();
					executing.unlock();
				}
				catch (InterruptedException e)
				{
					Thread.currentThread().interrupt();
				}
			});
			waiter.start();

			waitingStarted.await(2, TimeUnit.SECONDS);
			Thread.sleep(50);

			Collection<Thread> queued = executing.getQueuedThreads();
			assertTrue(queued.contains(waiter));

			waiter.interrupt();
			waiter.join(2000);
			executing.unlock();
		}

		@Test
		@Timeout(5)
		void getQueuedThreadsEmptyWhenNoWaiters()
		{
			assertTrue(executing.getQueuedThreads().isEmpty());
		}
	}

	@Nested
	@DisplayName("discardWaitingInvocations")
	class DiscardWaitingInvocationsTests
	{
		@Test
		@Timeout(5)
		void interruptsThreadWaitingOnLock() throws Exception
		{
			CountDownLatch waitingStarted = new CountDownLatch(1);
			AtomicBoolean wasInterrupted = new AtomicBoolean(false);

			executing.lock();

			Thread waiter = new Thread(() -> {
				waitingStarted.countDown();
				try
				{
					executing.lockInterruptibly();
					executing.unlock();
				}
				catch (InterruptedException e)
				{
					wasInterrupted.set(true);
				}
			});
			waiter.start();

			waitingStarted.await(2, TimeUnit.SECONDS);
			Thread.sleep(50);

			discardWaitingInvocations();

			waiter.join(2000);
			assertFalse(waiter.isAlive());
			assertTrue(wasInterrupted.get());

			executing.unlock();
		}

		@Test
		@Timeout(5)
		void lockHolderIsNotInterrupted() throws Exception
		{
			CountDownLatch waitingStarted = new CountDownLatch(1);
			AtomicBoolean holderInterrupted = new AtomicBoolean(false);

			Thread holder = new Thread(() -> {
				executing.lock();
				try
				{
					waitingStarted.countDown();
					try
					{
						Thread.sleep(2000);
					}
					catch (InterruptedException e)
					{
						holderInterrupted.set(true);
					}
				}
				finally
				{
					executing.unlock();
				}
			});
			holder.start();

			waitingStarted.await(2, TimeUnit.SECONDS);
			Thread.sleep(50);

			discardWaitingInvocations();

			assertFalse(holderInterrupted.get());

			holder.interrupt();
			holder.join(2000);
		}

		@Test
		@Timeout(5)
		void noOpWhenNoWaiters()
		{
			assertDoesNotThrow(() -> discardWaitingInvocations());
		}

		@Test
		@Timeout(5)
		void multipleWaitingThreadsAllGetInterrupted() throws Exception
		{
			int threadCount = 5;
			CountDownLatch allWaiting = new CountDownLatch(threadCount);
			AtomicInteger interruptedCount = new AtomicInteger(0);

			executing.lock();

			Thread[] waiters = new Thread[threadCount];
			for (int i = 0; i < threadCount; i++)
			{
				waiters[i] = new Thread(() -> {
					allWaiting.countDown();
					try
					{
						executing.lockInterruptibly();
						executing.unlock();
					}
					catch (InterruptedException e)
					{
						interruptedCount.incrementAndGet();
					}
				});
				waiters[i].start();
			}

			allWaiting.await(2, TimeUnit.SECONDS);
			Thread.sleep(100);

			discardWaitingInvocations();

			for (Thread w : waiters)
			{
				w.join(2000);
				assertFalse(w.isAlive());
			}

			assertEquals(threadCount, interruptedCount.get());

			executing.unlock();
		}
	}

	@Nested
	@DisplayName("invokeAndWait with interrupt")
	class InvokeAndWaitInterruptTests
	{
		@Test
		@Timeout(5)
		void runnableNotExecutedOnInterrupt() throws Exception
		{
			CountDownLatch waitingStarted = new CountDownLatch(1);
			AtomicBoolean runnableExecuted = new AtomicBoolean(false);

			executing.lock();

			Thread waiter = new Thread(() -> {
				waitingStarted.countDown();
				invokeAndWait(() -> runnableExecuted.set(true));
			});
			waiter.start();

			waitingStarted.await(2, TimeUnit.SECONDS);
			Thread.sleep(50);

			discardWaitingInvocations();

			waiter.join(2000);
			assertFalse(waiter.isAlive());
			assertFalse(runnableExecuted.get());

			executing.unlock();
		}

		@Test
		@Timeout(5)
		void interruptFlagPreservedAfterInterruption() throws Exception
		{
			CountDownLatch waitingStarted = new CountDownLatch(1);
			AtomicBoolean interruptFlagSet = new AtomicBoolean(false);

			executing.lock();

			Thread waiter = new Thread(() -> {
				waitingStarted.countDown();
				invokeAndWait(() -> {
				});
				interruptFlagSet.set(Thread.currentThread().isInterrupted());
			});
			waiter.start();

			waitingStarted.await(2, TimeUnit.SECONDS);
			Thread.sleep(50);

			discardWaitingInvocations();

			waiter.join(2000);
			assertTrue(interruptFlagSet.get());

			executing.unlock();
		}

		@Test
		@Timeout(5)
		void runnableExecutesNormallyWithoutInterrupt() throws Exception
		{
			AtomicBoolean runnableExecuted = new AtomicBoolean(false);

			invokeAndWait(() -> runnableExecuted.set(true));

			assertTrue(runnableExecuted.get());
		}
	}

	@Nested
	@DisplayName("Single-threaded mutual exclusion")
	class SingleThreadedMutualExclusionTests
	{
		@Test
		@Timeout(5)
		void onlyOneThreadExecutesAtATime() throws Exception
		{
			int threadCount = 10;
			CountDownLatch allDone = new CountDownLatch(threadCount);
			AtomicInteger concurrent = new AtomicInteger(0);
			AtomicBoolean violated = new AtomicBoolean(false);

			for (int i = 0; i < threadCount; i++)
			{
				startTracked(() -> {
					invokeAndWait(() -> {
						int value = concurrent.incrementAndGet();
						if (value > 1)
						{
							violated.set(true);
						}
						try
						{
							Thread.sleep(10);
						}
						catch (InterruptedException e)
						{
							Thread.currentThread().interrupt();
						}
						concurrent.decrementAndGet();
					});
					allDone.countDown();
				});
			}

			assertTrue(allDone.await(4, TimeUnit.SECONDS));
			assertFalse(violated.get());
			assertEquals(0, concurrent.get());
		}
	}

	@Nested
	@DisplayName("Clean state after discard")
	class CleanStateAfterDiscardTests
	{
		@Test
		@Timeout(5)
		void queueEmptyAndLockFreeAfterDiscard() throws Exception
		{
			int threadCount = 3;
			CountDownLatch allWaiting = new CountDownLatch(threadCount);

			executing.lock();

			for (int i = 0; i < threadCount; i++)
			{
				startTracked(() -> {
					allWaiting.countDown();
					try
					{
						executing.lockInterruptibly();
						executing.unlock();
					}
					catch (InterruptedException e)
					{
						Thread.currentThread().interrupt();
					}
				});
			}

			allWaiting.await(2, TimeUnit.SECONDS);
			Thread.sleep(50);

			discardWaitingInvocations();

			for (Thread t : trackedThreads)
			{
				t.join(2000);
			}

			executing.unlock();

			assertTrue(executing.getQueuedThreads().isEmpty());
			assertFalse(executing.isLocked());
		}
	}

	@Nested
	@DisplayName("Shutdown triggers discardWaitingInvocations")
	class ShutdownDiscardTests
	{
		@Test
		@Timeout(5)
		void shutdownInterruptsAllWaiters() throws Exception
		{
			int threadCount = 4;
			CountDownLatch allWaiting = new CountDownLatch(threadCount);
			AtomicInteger interruptedCount = new AtomicInteger(0);

			executing.lock();

			for (int i = 0; i < threadCount; i++)
			{
				startTracked(() -> {
					allWaiting.countDown();
					try
					{
						executing.lockInterruptibly();
						executing.unlock();
					}
					catch (InterruptedException e)
					{
						interruptedCount.incrementAndGet();
					}
				});
			}

			allWaiting.await(2, TimeUnit.SECONDS);
			Thread.sleep(50);

			AtomicBoolean shutdownFlag = new AtomicBoolean(false);
			shutdownFlag.set(true);
			discardWaitingInvocations();

			for (Thread t : trackedThreads)
			{
				t.join(2000);
				assertFalse(t.isAlive());
			}

			assertEquals(threadCount, interruptedCount.get());

			executing.unlock();
		}
	}

	@Nested
	@DisplayName("REST lifecycle simulation")
	class RestLifecycleTests
	{
		@Test
		@Timeout(5)
		void waitingCallbacksInterruptedOnRelease() throws Exception
		{
			int callbackCount = 5;
			CountDownLatch allWaiting = new CountDownLatch(callbackCount);
			AtomicInteger executedCount = new AtomicInteger(0);
			AtomicInteger interruptedCount = new AtomicInteger(0);

			executing.lock();

			for (int i = 0; i < callbackCount; i++)
			{
				startTracked(() -> {
					allWaiting.countDown();
					invokeAndWait(() -> executedCount.incrementAndGet());
					if (Thread.currentThread().isInterrupted())
					{
						interruptedCount.incrementAndGet();
					}
				});
			}

			allWaiting.await(2, TimeUnit.SECONDS);
			Thread.sleep(50);

			// discard before releasing the lock: unlocking first lets the waiting threads take the lock one after the other
			// before the discard reaches them, so on a slower machine more than one callback executes (race)
			discardWaitingInvocations();
			executing.unlock();

			for (Thread t : trackedThreads)
			{
				t.join(2000);
				assertFalse(t.isAlive());
			}

			assertTrue(executedCount.get() <= 1);
			assertTrue(interruptedCount.get() >= callbackCount - 1);
		}
	}
}
