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

package com.servoy.j2db.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.util.UUID;

/**
 * The {@link RootObjectCache} of an {@link AbstractRepository}: root object
 * metadata by uuid, name and type, loading a release of a root object once and
 * caching it, the active (0) and latest (-1) release, flushing and removing,
 * and a second thread waiting for the load another thread is doing instead of
 * loading it twice.
 */
@SuppressWarnings("nls")
class RootObjectCacheTest {
	/** a repository whose root objects are loaded on demand, counting each load */
	private static final class LoadingRepository extends AbstractRepository {
		final List<RootObjectMetaData> metaDatas = new ArrayList<>();
		final AtomicInteger loads = new AtomicInteger();
		volatile CountDownLatch loadStarted;
		volatile CountDownLatch finishLoad;
		volatile RuntimeException failure;
		volatile boolean loadNothing;
		volatile Runnable duringLoad;

		LoadingRepository() {
			super(null);
		}

		@Override
		protected ContentSpec loadContentSpec() {
			return StaticContentSpecLoader.getContentSpec();
		}

		@Override
		public void setUserProperties(int systemUserId, @SuppressWarnings("rawtypes") java.util.Map props) {
		}

		@Override
		public void setRootObjectActiveRelease(UUID rootObjectId, int releaseNumber) {
		}

		@Override
		public long[] getActiveRootObjectsLastModified(UUID[] rootObjectIds) {
			return null;
		}

		@Override
		public byte[] getMediaBlob(int blob_id) {
			return null;
		}

		@Override
		public java.util.Properties getUserProperties(int user_id) {
			return null;
		}

		@Override
		public void restoreObjectToCurrentRelease(IPersist persist) {
		}

		@Override
		public void updateRootObject(IRootObject root) {
		}

		@Override
		public IRootObject createNewRootObject(String name, int objectTypeId, UUID uuid) throws RepositoryException {
			return createRootObject(createNewRootObjectMetaData(uuid, name, objectTypeId, 1, 1));
		}

		@Override
		protected Collection<RootObjectMetaData> loadRootObjectMetaDatas() {
			return metaDatas;
		}

		@Override
		protected IRootObject loadRootObject(RootObjectMetaData metaData, int releaseNumber)
				throws RepositoryException {
			loads.incrementAndGet();
			if (loadStarted != null)
				loadStarted.countDown();
			if (finishLoad != null) {
				try {
					finishLoad.await(10, TimeUnit.SECONDS);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}
			if (duringLoad != null)
				duringLoad.run();
			if (failure != null)
				throw new RepositoryException(failure);
			if (loadNothing)
				return null;
			AbstractRootObject rootObject = (AbstractRootObject) createRootObject(metaData);
			rootObject.setReleaseNumber(releaseNumber);
			rootObject.setChangeHandler(new ChangeHandler(this));
			return rootObject;
		}

		RootObjectMetaData add(String name, int objectTypeId, int active, int latest) {
			RootObjectMetaData metaData = createRootObjectMetaData(UUID.randomUUID(), name, objectTypeId, active,
					latest);
			metaDatas.add(metaData);
			return metaData;
		}
	}

	private LoadingRepository repository;
	private RootObjectMetaData crm;

	@BeforeEach
	void setUp() {
		repository = new LoadingRepository();
		crm = repository.add("crm", IRepository.SOLUTIONS, 2, 5);
		repository.add("admin", IRepository.SOLUTIONS, 1, 1);
		repository.add("theme", IRepository.STYLES, 1, 1);
	}

	@Test
	void metadataIsFoundByUuidNameAndType() throws Exception {
		assertSame(crm, repository.getRootObjectMetaData(crm.getRootObjectUuid()));
		assertSame(crm, repository.getRootObjectMetaData("crm", IRepository.SOLUTIONS));
		assertNull(repository.getRootObjectMetaData("crm", IRepository.STYLES), "the type is part of the key");
		assertNull(repository.getRootObjectMetaData(null, IRepository.SOLUTIONS));
		assertNull(repository.getRootObjectMetaData(UUID.randomUUID()));
		assertEquals(3, repository.getRootObjectMetaDatas().length);
		assertEquals(List.of("admin", "crm"),
				Arrays.stream(repository.getRootObjectMetaDatasForType(IRepository.SOLUTIONS))
						.map(RootObjectMetaData::getName).toList(),
				"sorted by name");
		assertEquals(2, repository.getSolutionMetaDatas().length);
	}

	@Test
	void aReleaseIsLoadedOnceAndThenServedFromTheCache() throws Exception {
		assertFalse(repository.isSolutionLoaded("crm"), "the cache is not initialized yet");
		IRootObject active = repository.getActiveRootObject(crm.getRootObjectUuid());
		assertEquals(2, active.getReleaseNumber(), "release 0 is the active release");
		assertSame(active, repository.getRootObject(crm.getRootObjectUuid(), 2));
		assertSame(active, repository.getActiveRootObject("crm", IRepository.SOLUTIONS));
		assertEquals(1, repository.loads.get());
		assertTrue(repository.isSolutionLoaded("crm"));
		assertTrue(repository.getRootObjectCache().isRootObjectCached("crm", IRepository.SOLUTIONS, 2));

		IRootObject latest = repository.getRootObject(crm.getRootObjectUuid(), -1);
		assertEquals(5, latest.getReleaseNumber(), "release -1 is the latest release");
		assertSame(latest, repository.getLatestRootObject(crm.getRootObjectUuid()));
		assertTrue(repository.getRootObjectCache().isRootObjectCached("crm", IRepository.SOLUTIONS, -1));
		assertFalse(repository.getRootObjectCache().isRootObjectCached("crm", IRepository.SOLUTIONS, 3));
		assertEquals(2, repository.loads.get());
		assertEquals(5, repository.getRootObjectCache().getLatestRelease(crm.getRootObjectUuid()));
		assertEquals(2, repository.getRootObjectCache().getActiveRelease(crm.getRootObjectUuid()));
	}

	@Test
	void unknownRootObjectsGiveNullOrAnError() throws Exception {
		assertNull(repository.getRootObject(UUID.randomUUID(), 0));
		assertNull(repository.getActiveRootObject("missing", IRepository.SOLUTIONS));
		assertNull(repository.getRootObject("missing", IRepository.SOLUTIONS, 1));
		assertFalse(repository.getRootObjectCache().isRootObjectCached("missing", IRepository.SOLUTIONS, 0));
		RepositoryException e = assertThrows(RepositoryException.class,
				() -> repository.getRootObjectCache().getLatestRelease(UUID.randomUUID()));
		assertTrue(e.getMessage().endsWith("does not exist in the repository"), e.getMessage());

		repository.loadNothing = true;
		assertNull(repository.getActiveRootObject(crm.getRootObjectUuid()), "nothing loaded is not cached");
		repository.loadNothing = false;
		assertTrue(repository.getActiveRootObject(crm.getRootObjectUuid()) != null);
		assertEquals(2, repository.loads.get());
	}

	@Test
	void aFailedLoadIsRethrownAndTriedAgainTheNextTime() throws Exception {
		repository.failure = new IllegalStateException("db down");
		assertThrows(RepositoryException.class, () -> repository.getActiveRootObject(crm.getRootObjectUuid()));
		repository.failure = null;
		assertTrue(repository.getActiveRootObject(crm.getRootObjectUuid()) != null, "the loading flag was cleared");
		assertEquals(2, repository.loads.get());
	}

	@Test
	void loadingTheSameRootObjectAgainWhileLoadingItIsAnError() throws Exception {
		AtomicReference<Throwable> nested = new AtomicReference<>();
		repository.duringLoad = () -> {
			repository.duringLoad = null;
			try {
				repository.getRootObject(crm.getRootObjectUuid(), -1);
			} catch (Throwable t) {
				nested.set(t);
			}
		};
		assertTrue(repository.getActiveRootObject(crm.getRootObjectUuid()) != null);
		assertTrue(nested.get() instanceof RuntimeException, String.valueOf(nested.get()));
		assertTrue(nested.get().getMessage().contains("unexpected recursive getRootObject"), nested.get().getMessage());
	}

	@Test
	void aSecondThreadWaitsForTheLoadOfTheFirst() throws Exception {
		repository.getRootObjectMetaDatas(); // initialize the cache outside the threads
		repository.loadStarted = new CountDownLatch(1);
		repository.finishLoad = new CountDownLatch(1);
		AtomicReference<IRootObject> first = new AtomicReference<>();
		AtomicReference<IRootObject> second = new AtomicReference<>();
		Thread loader = new Thread(() -> first.set(get()));
		loader.start();
		assertTrue(repository.loadStarted.await(10, TimeUnit.SECONDS));
		Thread waiter = new Thread(() -> second.set(get()));
		waiter.start();
		waiter.join(300);
		assertTrue(waiter.isAlive(), "waiting for the first thread");

		repository.finishLoad.countDown();
		loader.join(10_000);
		waiter.join(10_000);

		assertSame(first.get(), second.get());
		assertEquals(1, repository.loads.get(), "loaded once");
	}

	private IRootObject get() {
		try {
			return repository.getActiveRootObject(crm.getRootObjectUuid());
		} catch (RepositoryException e) {
			throw new RuntimeException(e);
		}
	}

	@Test
	void flushingDropsTheLoadedReleasesButKeepsTheMetadata() throws Exception {
		IRootObject active = repository.getActiveRootObject(crm.getRootObjectUuid());
		IRootObject latest = repository.getRootObject(crm.getRootObjectUuid(), -1);

		repository.flushRootObjectRelease(crm.getRootObjectUuid(), -1);
		assertSame(active, repository.getActiveRootObject(crm.getRootObjectUuid()),
				"only the latest release is flushed");
		assertNotSame(latest, repository.getRootObject(crm.getRootObjectUuid(), -1));
		repository.flushRootObjectRelease(crm.getRootObjectUuid(), 0);
		assertNotSame(active, repository.getActiveRootObject(crm.getRootObjectUuid()));
		assertEquals(4, repository.loads.get());

		repository.flushRootObject(crm.getRootObjectUuid());
		assertFalse(repository.isSolutionLoaded("crm"));
		repository.getActiveRootObject(crm.getRootObjectUuid());
		repository.flushAllCachedData();
		assertFalse(repository.isSolutionLoaded("crm"));
		assertSame(crm, repository.getRootObjectMetaData(crm.getRootObjectUuid()));

		repository.removeRootObject(crm.getRootObjectUuid());
		assertNull(repository.getRootObjectMetaData(crm.getRootObjectUuid()));
		assertNull(repository.getRootObjectMetaData("crm", IRepository.SOLUTIONS));
		repository.flushRootObjectRelease(crm.getRootObjectUuid(), 0); // unknown: nothing happens
	}

	@Test
	void aCachedRootObjectIsNotLoadedAndCannotBeCachedTwice() throws Exception {
		RootObjectMetaData extra = repository.createRootObjectMetaData(UUID.randomUUID(), "extra",
				IRepository.SOLUTIONS, 1, 1);
		AbstractRootObject solution = (AbstractRootObject) repository.createRootObject(extra);
		repository.cacheRootObject(solution);
		assertSame(solution, repository.getActiveRootObject(extra.getRootObjectUuid()));
		assertEquals(0, repository.loads.get());
		assertThrows(RepositoryException.class, () -> repository.cacheRootObject(solution));

		RootObjectMetaData renamed = repository.createRootObjectMetaData(extra.getRootObjectUuid(), "renamed",
				IRepository.SOLUTIONS, 1, 1);
		repository.addRootObjectMetaData(renamed);
		assertSame(renamed, solution.getRootObjectMetaData(), "the cached root object gets the updated metadata");
		assertSame(renamed, repository.getRootObjectMetaData(extra.getRootObjectUuid()));
	}

	@Test
	void theRootObjectsOfATypeAreTheirActiveReleases() throws Exception {
		List<IRootObject> solutions = repository.getActiveRootObjects(IRepository.SOLUTIONS);
		assertEquals(List.of("admin", "crm"), solutions.stream().map(IRootObject::getName).toList());
		assertEquals(List.of(1, 2), solutions.stream().map(s -> Integer.valueOf(s.getReleaseNumber())).toList());
	}
}
