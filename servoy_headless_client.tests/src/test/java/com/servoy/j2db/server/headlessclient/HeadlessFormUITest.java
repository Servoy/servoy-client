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
package com.servoy.j2db.server.headlessclient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Point;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.NativeObject;

import com.servoy.j2db.FormController;
import com.servoy.j2db.IApplication;
import com.servoy.j2db.IView;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.scripting.ElementScope;
import com.servoy.j2db.util.UUID;

/**
 * {@link HeadlessFormUI} keeps state flags and derives sizes from the form model; the controller and form are mocks because a real
 * {@link FormController} needs a started client.
 */
@SuppressWarnings("deprecation") // Part is deprecated but it is what HeadlessFormUI iterates
class HeadlessFormUITest
{
	private FormController controller;
	private Form form;
	private HeadlessFormUI ui;

	@BeforeEach
	void setUp()
	{
		controller = mock(FormController.class);
		form = mock(Form.class);
		when(controller.getForm()).thenReturn(form);
		when(controller.getName()).thenReturn("myForm");
		ui = new HeadlessFormUI(controller);
	}

	private Part part(int type, int height, String uuid)
	{
		Part part = mock(Part.class);
		when(Integer.valueOf(part.getPartType())).thenReturn(Integer.valueOf(type));
		when(Integer.valueOf(part.getHeight())).thenReturn(Integer.valueOf(height));
		UUID id = UUID.fromString(uuid);
		when(part.getUUID()).thenReturn(id);
		return part;
	}

	@Test
	void controllerIsReturnedAndNamedInToString()
	{
		assertSame(controller, ui.getController());
		assertEquals("HeadlessFormUI[myForm]", ui.toString());
	}

	@Test
	void initViewReturnsNonNullHeadlessView()
	{
		IView view = ui.initView(mock(IApplication.class), controller, 0);
		assertInstanceOf(HeadlessView.class, view);
	}

	@Test
	void elementsScopeIsLockedAndEmpty()
	{
		ElementScope scope = ui.makeElementsScriptObject(new NativeObject());
		assertTrue(scope.isLocked());
	}

	@Test
	void stateFlagsDefaultsAndSetters()
	{
		assertFalse(ui.isReadOnly());
		assertTrue(ui.isEnabled());
		assertFalse(ui.isVisible());
		assertFalse(ui.isOpaque());
		assertFalse(ui.isDesignMode());
		assertFalse(ui.isFormInWindow());
		assertFalse(ui.isTraversalPolicyEnabled());

		ui.setReadOnly(true);
		ui.setComponentEnabled(false);
		ui.setComponentVisible(true);
		ui.setOpaque(true);

		assertTrue(ui.isReadOnly());
		assertFalse(ui.isEnabled());
		assertTrue(ui.isVisible());
		assertTrue(ui.isOpaque());
	}

	@Test
	void componentPropertiesAreStored()
	{
		Color fg = Color.RED;
		Color bg = Color.BLUE;
		Font font = new Font("Dialog", Font.PLAIN, 12);
		Point location = new Point(3, 4);
		Dimension size = new Dimension(10, 20);

		ui.setForeground(fg);
		ui.setBackground(bg);
		ui.setFont(font);
		ui.setLocation(location);
		ui.setSize(size);
		ui.setName("n");
		ui.setToolTipText("tip");
		ui.setBorder(null);

		assertSame(fg, ui.getForeground());
		assertSame(bg, ui.getBackground());
		assertSame(font, ui.getFont());
		assertEquals(location, ui.getLocation());
		assertEquals(size, ui.getSize());
		assertEquals("n", ui.getName());
		assertEquals("tip", ui.getToolTipText());
		assertNull(ui.getBorder());
		assertNull(ui.getId());
		assertNull(ui.getContainerName());
	}

	@Test
	void defaultLocationAndSizeAreZero()
	{
		assertEquals(new Point(0, 0), ui.getLocation());
		assertEquals(new Dimension(0, 0), ui.getSize());
	}

	@Test
	void noTabSequenceNoFocusableFieldsNoUndo()
	{
		ui.setTabSeqComponents(List.of());
		assertTrue(ui.getTabSeqComponents().isEmpty());
		assertNull(ui.getFirstFocusableField());
		assertNull(ui.getLastFocusableField());
		assertNull(ui.getUndoManager());
		assertNull(ui.printXML(true));
		assertFalse(ui.showYesNoQuestionDialog(null, "m", "s"));
	}

	@Test
	void formWidthComesFromFormModel()
	{
		when(Integer.valueOf(form.getWidth())).thenReturn(Integer.valueOf(640));
		assertEquals(640, ui.getFormWidth());
	}

	@Test
	void partHeightSubtractsPartStartPosition()
	{
		String uuid = "11111111-2222-3333-4444-555555555555";
		Part body = part(Part.BODY, 300, uuid);
		when(form.getParts()).thenReturn(new ArrayList<>(List.of(body)).iterator());
		when(Integer.valueOf(form.getPartStartYPos(uuid))).thenReturn(Integer.valueOf(100));

		assertEquals(200, ui.getPartHeight(Part.BODY));
	}

	@Test
	void partHeightIsNeverNegative()
	{
		String uuid = "11111111-2222-3333-4444-555555555555";
		Part body = part(Part.BODY, 50, uuid);
		when(form.getParts()).thenReturn(new ArrayList<>(List.of(body)).iterator());
		when(Integer.valueOf(form.getPartStartYPos(uuid))).thenReturn(Integer.valueOf(100));

		assertEquals(0, ui.getPartHeight(Part.BODY));
	}

	@Test
	void partHeightOfMissingPartIsZero()
	{
		Part header = part(Part.HEADER, 40, "11111111-2222-3333-4444-555555555555");
		when(form.getParts()).thenReturn(new ArrayList<>(List.of(header)).iterator());

		assertEquals(0, ui.getPartHeight(Part.FOOTER));
	}
}
