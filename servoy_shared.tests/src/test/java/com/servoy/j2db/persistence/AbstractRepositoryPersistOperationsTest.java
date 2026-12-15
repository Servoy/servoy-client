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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.awt.Point;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.testutils.InMemRepository;
import com.servoy.j2db.util.UUID;

/**
 * The persist operations of an {@link AbstractRepository}: searching a persist
 * by uuid or by the path of another tree, creating a persist in a solution from
 * a value map, copying a persist into an editing solution, a solution copy,
 * deleting and undeleting with the registered new and removed objects; and its
 * server lookups, mime types and repository uuid.
 */
@SuppressWarnings("nls")
class AbstractRepositoryPersistOperationsTest {
	private Solution solution;
	private AbstractRepository repository;
	private Form form;
	private GraphicalComponent label;

	@BeforeEach
	void setUp() throws Exception {
		solution = InMemRepository.newSolution("crm");
		repository = (AbstractRepository) solution.getRepository();
		form = solution.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(300, 200));
		label = form.createNewGraphicalComponent(new Point(1, 2));
		label.setText("title");
	}

	@Test
	void aPersistIsFoundByUuidAnywhereInTheTree() {
		assertSame(label, AbstractRepository.searchPersist(solution, label.getUUID()));
		assertSame(solution, AbstractRepository.searchPersist(solution, solution.getUUID()));
		assertSame(label, AbstractRepository.searchPersist(solution, label.getUUID(), form),
				"only children of the given parent");
		assertNull(AbstractRepository.searchPersist(solution, label.getUUID(), solution));
		assertNull(AbstractRepository.searchPersist(solution, UUID.randomUUID()));
		assertNull(AbstractRepository.searchPersist(solution, (UUID) null));
		assertNull(AbstractRepository.searchPersist(null, label.getUUID()));
	}

	@Test
	void theSamePersistInACopyOfTheTreeIsFoundByItsPath() throws Exception {
		Solution copy = repository.createSolutionCopy(solution);
		repository.copyPersistIntoSolution(form, copy, true);
		IPersist labelCopy = repository.copyPersistIntoSolution(label, copy, true);

		assertSame(labelCopy, AbstractRepository.searchPersist(copy, label));
		assertSame(copy, AbstractRepository.searchPersist(copy, solution), "the root itself");
		assertNull(AbstractRepository.searchPersist(copy, (IPersist) null));
		GraphicalComponent elsewhere = InMemRepository.newSolution("other")
				.createNewForm(DummyValidator.INSTANCE, null, "f", null, false, new Dimension(1, 1))
				.createNewGraphicalComponent(new Point(0, 0));
		assertNull(AbstractRepository.searchPersist(copy, elsewhere), "not in this tree");
	}

	@Test
	void aSolutionCopyHasTheSamePropertiesButNoChildren() throws Exception {
		solution.setTitleText("CRM");
		Solution copy = repository.createSolutionCopy(solution);
		assertNotSame(solution, copy);
		assertEquals(solution.getUUID(), copy.getUUID());
		assertEquals("CRM", copy.getTitleText());
		assertTrue(copy.getAllObjectsAsList().isEmpty());
	}

	@Test
	void copyingAPersistIntoASolutionAddsOrUpdatesIt() throws Exception {
		Solution copy = repository.createSolutionCopy(solution);
		IPersist formCopy = repository.copyPersistIntoSolution(form, copy, true);
		GraphicalComponent labelCopy = (GraphicalComponent) repository.copyPersistIntoSolution(label, copy, true);

		assertEquals(label.getUUID(), labelCopy.getUUID());
		assertSame(formCopy, labelCopy.getParent());
		assertEquals("title", labelCopy.getText());

		label.setText("changed");
		assertSame(labelCopy, repository.copyPersistIntoSolution(label, copy, true), "an existing persist is updated");
		assertEquals("changed", labelCopy.getText());
		assertSame(copy, repository.copyPersistIntoSolution(solution, copy, false));

		form.setFormCss(".a {}");
		repository.copyPersistIntoSolution(form, copy, true);
		assertEquals(".a {}", ((Form) formCopy).getFormCss(), "the css of a form is copied too");
	}

	@Test
	void aMethodCopyKeepsItsRuntimeScriptProperties() throws Exception {
		ScriptMethod method = form.createNewScriptMethod(DummyValidator.INSTANCE, "onShow");
		method.setRuntimeProperty(IScriptProvider.COMMENT, "/** shows */");
		Solution copy = repository.createSolutionCopy(solution);
		repository.copyPersistIntoSolution(form, copy, true);
		ScriptMethod methodCopy = (ScriptMethod) repository.copyPersistIntoSolution(method, copy, true);
		assertEquals("/** shows */", methodCopy.getRuntimeProperty(IScriptProvider.COMMENT));
	}

	@Test
	void aPersistIsCreatedUnderItsParentFromAValueMap() throws Exception {
		UUID uuid = UUID.randomUUID();
		IPersist created = repository.createNewPersistInSolution(solution, form.getUUID(),
				IRepository.GRAPHICALCOMPONENTS, uuid, Map.of("text", "new label"));
		assertEquals(uuid, created.getUUID());
		assertSame(form, created.getParent());
		assertEquals("new label", ((GraphicalComponent) created).getText());

		assertSame(created, repository.createNewPersistInSolution(solution, form.getUUID(),
				IRepository.GRAPHICALCOMPONENTS, uuid, Map.of("text", "again")), "an existing child is reused");
		assertEquals("again", ((GraphicalComponent) created).getText());
		assertNull(repository.createNewPersistInSolution(solution, label.getUUID(), IRepository.GRAPHICALCOMPONENTS,
				UUID.randomUUID(), Map.of()), "a label has no children");
	}

	@Test
	void deletingAndUndeletingRegistersTheObjectsOnTheRootObject() throws Exception {
		solution.clearRegisteredNewObjects(); // as after a save: the label is no longer new
		repository.deleteObject(label);
		assertFalse(form.getAllObjectsAsList().contains(label));
		assertTrue(solution.isRegisteredRemoved(label));

		repository.undeleteObject(form, label, 0);
		assertTrue(form.getAllObjectsAsList().contains(label));
		assertFalse(solution.isRegisteredRemoved(label), "undeleting a removed object only unregisters it");

		GraphicalComponent fresh = form.createNewGraphicalComponent(new Point(0, 0));
		assertTrue(solution.isRegisteredNew(fresh), "a created object is registered as new");
		repository.deleteObject(fresh);
		assertFalse(solution.isRegisteredNew(fresh), "deleting a new object only unregisters it");
		assertFalse(solution.isRegisteredRemoved(fresh));
	}

	@Test
	void theContentTypeComesFromTheFileExtension() {
		assertEquals("image/png", repository.getContentType("logo.PNG"));
		assertEquals("image/gif", repository.getContentType("a.b.gif"));
		assertNull(repository.getContentType("readme"));
		assertNull(repository.getContentType(null));
		assertNull(repository.getContentType("data.xyz"));
		repository.registerMimeTypes(Map.of("xyz", "application/x-test"));
		assertEquals("application/x-test", repository.getContentType("data.xyz"));
	}

	/** a repository with a server manager and stored system properties */
	private static final class ServerRepository extends AbstractRepository {
		final Properties systemProperties = new Properties();
		int storedProperties;

		ServerRepository(IServerManager serverManager) {
			super(serverManager);
		}

		@Override
		public Properties getUserProperties(int user_id) {
			return systemProperties;
		}

		@Override
		public void setUserProperties(int systemUserId, @SuppressWarnings("rawtypes") Map props) {
			storedProperties++;
		}

		@Override
		protected ContentSpec loadContentSpec() {
			return StaticContentSpecLoader.getContentSpec();
		}

		@Override
		protected Collection<RootObjectMetaData> loadRootObjectMetaDatas() {
			return List.of();
		}

		@Override
		protected IRootObject loadRootObject(RootObjectMetaData romd, int releaseNumber) {
			return null;
		}

		@Override
		public IRootObject createNewRootObject(String name, int objectTypeId, UUID uuid) {
			return null;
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
		public void restoreObjectToCurrentRelease(IPersist persist) {
		}

		@Override
		public void updateRootObject(IRootObject root) {
		}
	}

	@Test
	void theRepositoryUuidIsCreatedOnceAndStored() throws Exception {
		ServerRepository serverRepository = new ServerRepository(mock(IServerManager.class));
		UUID uuid = serverRepository.getRepositoryUUID();
		assertSame(uuid, serverRepository.getRepositoryUUID());
		assertEquals(1, serverRepository.storedProperties);
		assertEquals(uuid.toString(), serverRepository.systemProperties.getProperty("repository_uuid"));

		ServerRepository existing = new ServerRepository(mock(IServerManager.class));
		existing.systemProperties.setProperty("repository_uuid", uuid.toString());
		assertEquals(uuid, existing.getRepositoryUUID());
		assertEquals(0, existing.storedProperties, "an existing uuid is not stored again");
	}

	@Test
	void onlyValidDataModelClonesAreReturned() {
		IServerManager serverManager = mock(IServerManager.class);
		IServer valid = mock(IServer.class);
		IServer invalid = mock(IServer.class);
		try {
			when(valid.getName()).thenReturn("clone_ok");
			when(invalid.getName()).thenReturn("clone_broken");
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
		when(serverManager.getDataModelCloneServers("crm")).thenReturn(new IServer[] { valid, invalid });
		when(serverManager.getServer("clone_ok", true, true)).thenReturn(valid);
		when(serverManager.getServer("crm", true, false)).thenReturn(valid);
		when(serverManager.getDuplicateServerNames("crm", true, false)).thenReturn(new String[] { "crm", "crm_copy" });
		ServerRepository serverRepository = new ServerRepository(serverManager);

		assertArrayEquals(new IServer[] { valid }, serverRepository.getValidDataModelCloneServers("crm"));
		assertNull(serverRepository.getValidDataModelCloneServers(null));
		assertArrayEquals(new IServer[0], serverRepository.getValidDataModelCloneServers("other"));
		assertSame(valid, serverRepository.getServer("crm"));
		assertArrayEquals(new String[] { "crm", "crm_copy" }, serverRepository.getDuplicateServerNames("crm"));
	}
}
