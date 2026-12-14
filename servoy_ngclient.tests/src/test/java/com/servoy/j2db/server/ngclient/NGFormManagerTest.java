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

package com.servoy.j2db.server.ngclient;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.sablo.InMemPackageReader;

import com.servoy.base.solutionmodel.IBaseSMPart;
import com.servoy.j2db.IFormController;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.scripting.JSWindow;
import com.servoy.j2db.server.ngclient.component.WebFormController;
import com.servoy.j2db.server.ngclient.property.AbstractSolutionTest;
import com.servoy.j2db.util.ServoyException;

/**
 * Behaviour tests of {@link NGFormManager} on a test client: showing forms in the main window, dialogs and frames,
 * the form cache and the scripting read-only states.
 */
@SuppressWarnings("nls")
class NGFormManagerTest extends AbstractSolutionTest
{
	@Override
	protected InMemPackageReader getTestComponents() throws IOException
	{
		return null;
	}

	@Override
	protected void fillTestSolution() throws ServoyException
	{
		for (String name : new String[] { "first", "second", "dialogForm", "child" })
		{
			Form form = solution.createNewForm(validator, null, name, null, false, new Dimension(400, 300));
			form.setNavigatorID(Form.NAVIGATOR_NONE);
			form.createNewPart(IBaseSMPart.BODY, 300);
		}
		solution.getForm("second").setTitleText("Second title");
	}

	@Override
	protected void setupData() throws ServoyException
	{
	}

	private NGFormManager formManager()
	{
		return (NGFormManager)client.getFormManager();
	}

	@Test
	void showFormReplacesTheMainFormAndKeepsTheHistory()
	{
		NGFormManager fm = formManager();

		IFormController first = fm.showFormInCurrentContainer("first");
		IFormController second = fm.showFormInMainPanel("second");

		assertAll(
			() -> assertNotNull(first),
			() -> assertEquals("second", second.getName()),
			() -> assertSame(second, fm.getCurrentForm()),
			() -> assertTrue(second.isFormVisible()),
			() -> assertFalse(first.isFormVisible()),
			() -> assertEquals("second", fm.getHistory(null).getFormName(fm.getHistory(null).getIndex())),
			() -> assertTrue(fm.getHistory(null).getFormIndex("first") >= 0),
			() -> assertTrue(fm.isCurrentTheMainContainer()));
	}

	@Test
	void showingTheVisibleFormAgainReturnsTheSameController()
	{
		NGFormManager fm = formManager();
		IFormController first = fm.showFormInCurrentContainer("first");

		assertSame(first, fm.showFormInCurrentContainer("first"));
	}

	@Test
	void unknownFormIsNotShown()
	{
		assertNull(formManager().showFormInCurrentContainer("doesNotExist"));
	}

	@Test
	void nullFormNameIsRejected()
	{
		NGFormManager fm = formManager();
		assertThrows(IllegalArgumentException.class, () -> fm.showFormInContainer(null, fm.getCurrentContainer(), null, false, null));
	}

	@Test
	void formsAreCachedAfterTheirFirstUse()
	{
		NGFormManager fm = formManager();
		assertNull(fm.getCachedFormController("child"));

		IWebFormController child = fm.getForm("child");

		assertAll(
			() -> assertSame(child, fm.getCachedFormController("child")),
			() -> assertSame(child, fm.leaseFormPanel("child")),
			() -> assertTrue(fm.getCachedFormControllers().contains(child)),
			() -> assertEquals(1, fm.getCachedFormControllers(solution.getForm("child")).size()),
			() -> assertNull(fm.leaseFormPanel(null)),
			() -> assertNull(fm.getForm("doesNotExist")));
	}

	@Test
	void removedControllerIsNoLongerCached()
	{
		NGFormManager fm = formManager();
		IWebFormController child = fm.getForm("child");

		fm.removeFormController((WebFormController)child);

		assertNull(fm.getCachedFormController("child"));
	}

	@Test
	void unknownFormCannotSetTheCurrentWindow()
	{
		RuntimeException e = assertThrows(RuntimeException.class, () -> formManager().getFormAndSetCurrentWindow("doesNotExist"));
		assertEquals("form not found for formname:doesNotExist", e.getMessage());
	}

	@Test
	void shownFormSetsItsWindowAsCurrent()
	{
		NGFormManager fm = formManager();
		IFormController first = fm.showFormInCurrentContainer("first");

		assertSame(first, fm.getFormAndSetCurrentWindow("first"));
		assertEquals(fm.getCurrentContainer().getName(), ((IWebFormController)first).getFormUI().getParentWindowName());
	}

	@Test
	void nonModalDialogShowsTheFormInANewDialogWindow()
	{
		NGFormManager fm = formManager();
		fm.showFormInCurrentContainer("first");

		fm.showFormInDialog("dialogForm", new Rectangle(10, 20, 300, 200), "My dialog", true, false, true, false, "myDialog");

		NGRuntimeWindow dialog = client.getRuntimeWindowManager().getWindow("myDialog");
		assertAll(
			() -> assertNotNull(dialog),
			() -> assertEquals(JSWindow.DIALOG, dialog.getType()),
			() -> assertTrue(dialog.isResizable()),
			() -> assertEquals("dialogForm", dialog.getController().getName()),
			() -> assertEquals("myDialog", dialog.getController().getFormUI().getParentWindowName()));
	}

	@Test
	void frameShowsTheFormInANewWindow()
	{
		NGFormManager fm = formManager();
		fm.showFormInCurrentContainer("first");

		fm.showFormInFrame("second", new Rectangle(0, 0, 500, 400), "Frame", false, false, "myFrame");

		NGRuntimeWindow frame = client.getRuntimeWindowManager().getWindow("myFrame");
		assertAll(
			() -> assertEquals(JSWindow.WINDOW, frame.getType()),
			() -> assertFalse(frame.isResizable()),
			() -> assertEquals("second", frame.getController().getName()));
	}

	@Test
	void dialogWithTheNameOfAFrameReplacesTheFrame()
	{
		NGFormManager fm = formManager();
		fm.showFormInCurrentContainer("first");
		fm.showFormInFrame("second", new Rectangle(0, 0, 500, 400), "Frame", false, false, "win");

		fm.showFormInDialog("dialogForm", new Rectangle(0, 0, 300, 200), "Dialog", false, false, true, false, "win");

		assertEquals(JSWindow.DIALOG, client.getRuntimeWindowManager().getWindow("win").getType());
	}

	@Test
	void childIsReadOnlyByItsOwnOrItsLatestParentState()
	{
		NGFormManager fm = formManager();
		IWebFormController parent = fm.getForm("first");
		IWebFormController child = fm.getForm("child");
		child.setParentFormController(parent);

		assertFalse(fm.getChildReadonlyStateWhenShowingInHierarchy(child, parent), "no read-only state set");

		fm.setFormReadOnlyScriptingState("first", true);
		assertTrue(fm.getChildReadonlyStateWhenShowingInHierarchy(child, parent), "the parent is read-only");

		fm.setFormReadOnlyScriptingState("child", false);
		assertFalse(fm.getChildReadonlyStateWhenShowingInHierarchy(child, parent), "the child state is set later than the parent state");

		fm.setFormReadOnlyScriptingState("child", true);
		assertTrue(fm.getChildReadonlyStateWhenShowingInHierarchy(child, null), "a read-only child is always read-only");
	}
}
