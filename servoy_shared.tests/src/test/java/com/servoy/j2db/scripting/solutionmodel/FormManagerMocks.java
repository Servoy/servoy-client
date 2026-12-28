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
package com.servoy.j2db.scripting.solutionmodel;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import java.util.List;

import org.mockito.Answers;

import com.servoy.j2db.IFormManagerInternal;
import com.servoy.j2db.persistence.Form;

/**
 * Form managers for the solution model tests, which only need a form manager that does not stand in the way.
 */
final class FormManagerMocks
{
	private FormManagerMocks()
	{
	}

	/**
	 * A form manager that allows everything: every boolean query answers <code>true</code>, lists are empty,
	 * other calls do nothing.
	 */
	static IFormManagerInternal allowingAll()
	{
		return mock(IFormManagerInternal.class, invocation -> invocation.getMethod().getReturnType() == boolean.class
			? Boolean.TRUE : Answers.RETURNS_DEFAULTS.answer(invocation));
	}

	/**
	 * Like {@link #allowingAll()}, and records the name of every form added to it in <code>addedForms</code>.
	 */
	static IFormManagerInternal allowingAll(List<String> addedForms)
	{
		IFormManagerInternal formManager = allowingAll();
		doAnswer(invocation -> addedForms.add(invocation.<Form> getArgument(0).getName())).when(formManager).addForm(any(),
			anyBoolean());
		return formManager;
	}
}
