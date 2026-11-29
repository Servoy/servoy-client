/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2012 Servoy BV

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

package com.servoy.j2db.ui.runtime;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.servoy.j2db.ui.scripting.RuntimeAccordionPanel;
import com.servoy.j2db.ui.scripting.RuntimeCheckBoxChoice;
import com.servoy.j2db.ui.scripting.RuntimeCheckbox;
import com.servoy.j2db.ui.scripting.RuntimeDataButton;
import com.servoy.j2db.ui.scripting.RuntimeDataCalendar;
import com.servoy.j2db.ui.scripting.RuntimeDataCombobox;
import com.servoy.j2db.ui.scripting.RuntimeDataField;
import com.servoy.j2db.ui.scripting.RuntimeDataLabel;
import com.servoy.j2db.ui.scripting.RuntimeDataLookupField;
import com.servoy.j2db.ui.scripting.RuntimeDataPassword;
import com.servoy.j2db.ui.scripting.RuntimeHTMLArea;
import com.servoy.j2db.ui.scripting.RuntimeListBox;
import com.servoy.j2db.ui.scripting.RuntimeMediaField;
import com.servoy.j2db.ui.scripting.RuntimePortal;
import com.servoy.j2db.ui.scripting.RuntimeRadioButton;
import com.servoy.j2db.ui.scripting.RuntimeRadioChoice;
import com.servoy.j2db.ui.scripting.RuntimeRectangle;
import com.servoy.j2db.ui.scripting.RuntimeRtfArea;
import com.servoy.j2db.ui.scripting.RuntimeScriptButton;
import com.servoy.j2db.ui.scripting.RuntimeScriptLabel;
import com.servoy.j2db.ui.scripting.RuntimeSpinner;
import com.servoy.j2db.ui.scripting.RuntimeSplitPane;
import com.servoy.j2db.ui.scripting.RuntimeTabPanel;
import com.servoy.j2db.ui.scripting.RuntimeTextArea;

/**
 * Do some static tests on interfaces.
 *
 * @author rgansevles
 *
 */
public class InterfacesTest
{
	static Class< ? >[] RUNTIME_IMPLEMENTATIONS = new Class[] { //
		RuntimeAccordionPanel.class, //
		RuntimeCheckbox.class, //
		RuntimeCheckBoxChoice.class, //
		RuntimeDataButton.class, //
		RuntimeDataCalendar.class, //
		RuntimeDataCombobox.class, //
		RuntimeDataField.class, //
		RuntimeDataLabel.class, //
		RuntimeDataLookupField.class, //
		RuntimeDataPassword.class, //
		RuntimeHTMLArea.class, //
		RuntimeListBox.class, //
		RuntimeMediaField.class, //
		RuntimePortal.class, //
		RuntimeRadioButton.class, //
		RuntimeRadioChoice.class, //
		RuntimeRectangle.class, //
		RuntimeRtfArea.class, //
		RuntimeScriptButton.class, //
		RuntimeScriptLabel.class, //
		RuntimeSpinner.class, //
		RuntimeSplitPane.class, //
		RuntimeTabPanel.class, //
		RuntimeTextArea.class, //
	};

	/*
	 * Get all implemented interfaces, also in superclasses and superinterfaces
	 */
	private void getInterfaces(Class< ? > cls, Set<Class< ? >> interfaces)
	{
		if (cls != null)
		{
			if (cls.isInterface())
			{
				interfaces.add(cls);
			}

			// check superclass
			getInterfaces(cls.getSuperclass(), interfaces);

			// check interfaces of class or superinterfaces of interfaces
			for (Class< ? > interf : cls.getInterfaces())
			{
				getInterfaces(interf, interfaces);
			}
		}
	}

	/**
	 * Check for each runtime interface that the classes implementing the method also implements the interface.
	 * This is needed for javascript exposed methods/properties to work properly.
	 */
	@Test
	public void testRuntimeInterfaces() throws Exception
	{
		Set<Class< ? >> interfaces = new HashSet<Class< ? >>();

		for (Class< ? > impl : RUNTIME_IMPLEMENTATIONS)
		{
			getInterfaces(impl, interfaces);
		}

		Iterator<Class< ? >> it = interfaces.iterator();
		while (it.hasNext())
		{
			// just check the HasXxx interfaces
			if (!it.next().getSimpleName().startsWith("Has"))
			{
				it.remove();
			}
		}

		for (Class< ? > interf : interfaces)
		{
			for (Method ifmet : interf.getMethods())
			{
				if (ifmet.getDeclaringClass() != interf && interfaces.contains(ifmet.getDeclaringClass()))
				{
					// method will be tested with interface that the method is declared in
					continue;
				}
				for (Class< ? > impl : RUNTIME_IMPLEMENTATIONS)
				{
					try
					{
						// Check that where the method is declared, the interface is used
						Method implMethod = impl.getMethod(ifmet.getName(), ifmet.getParameterTypes());
						assertTrue( interf.isAssignableFrom(implMethod.getDeclaringClass()),"class " + impl.getName() + " has method " + ifmet.getName() + " in class " + implMethod.getDeclaringClass() +
							" who does not implement interface " + interf.getName());
					}
					catch (NoSuchMethodException e)
					{
						// ok, class does not have the method
					}
				}
			}
		}
	}
}
