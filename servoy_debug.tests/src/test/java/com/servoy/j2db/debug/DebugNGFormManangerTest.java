package com.servoy.j2db.debug;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.ConcurrentMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.persistence.AbstractBase;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.server.ngclient.IWebFormController;
import com.servoy.j2db.server.ngclient.component.WebFormController;

class DebugNGFormManangerTest {
	/**
	 * Test subclass that only exposes the protected state of the manager under
	 * test, to put a cached controller in place.
	 */
	private static final class Exposed extends DebugNGFormMananger {
		Exposed(DebugNGClient client) {
			super(client);
		}

		ConcurrentMap<String, IWebFormController> cached() {
			return createdFormControllers;
		}
	}

	private Exposed manager;

	@BeforeEach
	void setUp() {
		manager = new Exposed(mock(DebugNGClient.class));
	}

	private static Form form(String name, AbstractBase parent) {
		Form form = mock(Form.class);
		when(form.getName()).thenReturn(name);
		org.mockito.Mockito.doReturn(parent).when(form).getParent();
		return form;
	}

	@Test
	void unknownFormIsAddedAsPossibleForm() {
		Form form = form("orders", mock(Solution.class));

		manager.updateForm(form);

		assertSame(form, manager.getPossibleForm("orders"));
	}

	@Test
	void formDeletedFromParentIsRemovedAndItsControllerDestroyed() {
		Solution solution = mock(Solution.class);
		Form form = form("orders", solution);
		manager.addForm(form, false);
		WebFormController controller = mock(WebFormController.class);
		when(controller.getName()).thenReturn("orders");
		manager.cached().put("orders", controller);
		when(solution.getAllObjectsAsList()).thenReturn(List.of());

		manager.updateForm(form);

		assertNull(manager.getPossibleForm("orders"));
		verify(controller).destroy();
		assertNull(manager.getCachedFormController("orders"));
	}

	@Test
	void deletedFormWithoutCachedControllerIsJustRemoved() {
		Solution solution = mock(Solution.class);
		Form form = form("orders", solution);
		manager.addForm(form, false);
		when(solution.getAllObjectsAsList()).thenReturn(List.of());

		manager.updateForm(form);

		assertNull(manager.getPossibleForm("orders"));
	}

	@Test
	void changedFormWithSameNameIsLeftAlone() {
		Solution solution = mock(Solution.class);
		Form form = form("orders", solution);
		manager.addForm(form, false);
		when(solution.getAllObjectsAsList()).thenReturn(List.of(form));

		manager.updateForm(form);

		assertSame(form, manager.getPossibleForm("orders"));
	}

	@Test
	void renamedFormIsReRegisteredUnderItsNewName() {
		Solution solution = mock(Solution.class);
		Form form = form("old", solution);
		manager.addForm(form, false);
		when(solution.getAllObjectsAsList()).thenReturn(List.of(form));
		when(form.getName()).thenReturn("new");

		manager.updateForm(form);

		assertSame(form, manager.getPossibleForm("new"));
		assertNull(manager.getPossibleForm("old"));
	}
}
