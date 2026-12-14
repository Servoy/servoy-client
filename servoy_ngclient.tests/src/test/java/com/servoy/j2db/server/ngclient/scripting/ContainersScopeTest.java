package com.servoy.j2db.server.ngclient.scripting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Collections;

import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.server.ngclient.INGApplication;
import com.servoy.j2db.server.ngclient.IWebFormController;

@SuppressWarnings("nls")
class ContainersScopeTest
{
	private static IWebFormController emptyFormController()
	{
		IWebFormController fc = mock(IWebFormController.class);
		Form form = mock(Form.class);
		INGApplication app = mock(INGApplication.class);
		when(fc.getForm()).thenReturn(form);
		when(fc.getApplication()).thenReturn(app);
		when(app.getFlattenedSolution()).thenReturn(mock(FlattenedSolution.class));
		when(form.getAllLayoutContainers()).thenReturn(Collections.emptyIterator());
		when(form.getWebComponents()).thenReturn(Collections.emptyIterator());
		return fc;
	}

	@Test
	void formWithoutLayoutContainersHasNoNames()
	{
		IWebFormController fc = emptyFormController();
		ContainersScope scope = new ContainersScope(fc);
		assertFalse(scope.has("anything", scope));
		assertEquals(Scriptable.NOT_FOUND, scope.get("anything", scope));
		assertEquals(Scriptable.NOT_FOUND, scope.get(0, scope));
		assertFalse(scope.has(0, scope));
	}

	@Test
	void exposesFormControllerAndParentScope()
	{
		IWebFormController fc = emptyFormController();
		Scriptable formScope = mock(com.servoy.j2db.scripting.FormScope.class);
		when(fc.getFormScope()).thenReturn((com.servoy.j2db.scripting.FormScope)formScope);
		ContainersScope scope = new ContainersScope(fc);
		assertSame(fc, scope.getFormControler());
		assertSame(formScope, scope.getParentScope());
		assertEquals("LayoutContainers", scope.getClassName());
		assertFalse(scope.hasInstance(scope));
	}

	@Test
	void getAllLayoutNamesOfFormWithoutContainersIsEmpty()
	{
		Form form = mock(Form.class);
		when(form.getAllLayoutContainers()).thenReturn(Collections.emptyIterator());
		assertEquals(0, ContainersScope.getAllLayoutNames(form, mock(FlattenedSolution.class)).size());
	}
}
