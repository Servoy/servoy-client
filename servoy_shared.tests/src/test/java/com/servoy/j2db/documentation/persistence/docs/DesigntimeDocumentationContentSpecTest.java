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

package com.servoy.j2db.documentation.persistence.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import com.servoy.base.scripting.annotations.ServoyClientSupport;
import com.servoy.j2db.documentation.ServoyDocumented;
import com.servoy.j2db.persistence.ContentSpec;
import com.servoy.j2db.persistence.Field;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.RepositoryHelper;
import com.servoy.j2db.persistence.StaticContentSpecLoader;

/**
 * The design time documentation stubs (Button, Label, TextField, Form, ...)
 * must describe the properties the repository really stores: every property a
 * stub declares itself must be in the content spec of its type code, and every
 * content spec property of that type must be documented by a getter of the stub
 * (its own or one it inherits from the real persist class). The few properties
 * that are documented but not stored in the content spec are listed with the
 * reason.
 */
@SuppressWarnings("nls")
class DesigntimeDocumentationContentSpecTest {
	private static final Class<?>[] STUBS = { DocsBean.class, DocsButton.class, DocsCalendar.class,
			DocsCheckBoxes.class, DocsComboBox.class, DocsFooter.class, DocsForm.class, DocsHeader.class,
			DocsHeaderTitle.class, DocsImage.class, DocsLabel.class, DocsLayoutContainer.class, DocsPassword.class,
			DocsPortal.class, DocsRadioButtons.class, DocsRectShape.class, DocsTabPanel.class, DocsTextArea.class,
			DocsTextField.class };

	/** documented properties that are not a content spec property of the type */
	private static final Map<String, String> NOT_IN_CONTENT_SPEC = new LinkedHashMap<>();
	static {
		NOT_IN_CONTENT_SPEC.put("designTimeProperties", "stored in the customProperties map");
		NOT_IN_CONTENT_SPEC.put("titleText",
				"the text property of a field, shown as titleText (RepositoryHelper.getDisplayName)");
		NOT_IN_CONTENT_SPEC.put("titleDisplaysTags", "a property of the mobile title label, not of the field");
		NOT_IN_CONTENT_SPEC.put("titleDataProviderID",
				"the dataprovider of the mobile title label, not of the component");
		NOT_IN_CONTENT_SPEC.put("dataIcon", "a mobile property (IMobileProperties.DATA_ICON)");
		NOT_IN_CONTENT_SPEC.put("labelSize", "a mobile property");
		NOT_IN_CONTENT_SPEC.put("titleVisible", "a mobile property");
		NOT_IN_CONTENT_SPEC.put("horizontal", "a mobile property (IMobileProperties.RADIO_STYLE)");
		NOT_IN_CONTENT_SPEC.put("sticky", "a mobile property of header and footer");
	}

	/** content spec properties that no stub documents */
	private static final Set<String> NOT_DOCUMENTED = Set.of("Form.labels");

	private static final ContentSpec SPEC = StaticContentSpecLoader.getContentSpec();

	private static String propertyName(Method getter) {
		String name = getter.getName();
		String property = name.startsWith("get") ? name.substring(3) : name.startsWith("is") ? name.substring(2) : "";
		return property.isEmpty() || getter.getParameterCount() != 0 ? null
				: Character.toLowerCase(property.charAt(0)) + property.substring(1);
	}

	private static boolean mobileOnly(Class<?> stub) {
		ServoyClientSupport support = stub.getAnnotation(ServoyClientSupport.class);
		return support != null && support.mc() && !support.ng() && !support.sc() && !support.wc();
	}

	@TestFactory
	Stream<DynamicTest> everyPropertyThatAStubDeclaresIsStoredInTheContentSpec() {
		return Arrays.stream(STUBS).map(stub -> DynamicTest.dynamicTest(stub.getSimpleName(), () -> {
			int typeCode = stub.getAnnotation(ServoyDocumented.class).typeCode();
			Set<String> unknown = new TreeSet<>();
			for (Method method : stub.getMethods()) {
				String property = propertyName(method);
				if (property == null
						|| !method.getDeclaringClass().getPackageName().equals(DocsButton.class.getPackageName()))
					continue;
				if (SPEC.getPropertyForObjectTypeByName(typeCode, property) == null
						&& !NOT_IN_CONTENT_SPEC.containsKey(property)) {
					unknown.add(property);
				}
			}
			assertEquals(Set.of(), unknown,
					stub.getSimpleName() + ": documented properties the repository does not store");
		}));
	}

	@TestFactory
	Stream<DynamicTest> everyContentSpecPropertyIsDocumented() {
		return Arrays.stream(STUBS).filter(stub -> !mobileOnly(stub))
				.map(stub -> DynamicTest.dynamicTest(stub.getSimpleName(), () -> {
					int typeCode = stub.getAnnotation(ServoyDocumented.class).typeCode();
					Set<String> documented = new TreeSet<>();
					Arrays.stream(stub.getMethods()).map(DesigntimeDocumentationContentSpecTest::propertyName)
							.filter(p -> p != null).forEach(documented::add);
					Set<String> missing = new TreeSet<>();
					for (Iterator<ContentSpec.Element> it = SPEC.getPropertiesForObjectType(typeCode); it.hasNext();) {
						ContentSpec.Element element = it.next();
						String qualified = stub.getAnnotation(ServoyDocumented.class).scriptingName() + "."
								+ element.getName();
						if (!element.isDeprecated() && !documented.contains(element.getName())
								&& !NOT_DOCUMENTED.contains(qualified))
							missing.add(element.getName());
					}
					assertEquals(Set.of(), missing, stub.getSimpleName() + ": stored properties without documentation");
				}));
	}

	@Test
	void theExceptionsAreStillNeeded() {
		// an exception that a stub declares and that becomes a content spec property of
		// its type must be removed from the list
		Set<String> used = new TreeSet<>();
		for (Class<?> stub : STUBS) {
			int typeCode = stub.getAnnotation(ServoyDocumented.class).typeCode();
			for (Method method : stub.getMethods()) {
				String property = propertyName(method);
				if (property == null || !NOT_IN_CONTENT_SPEC.containsKey(property)
						|| !method.getDeclaringClass().getPackageName().equals(DocsButton.class.getPackageName()))
					continue;
				used.add(property);
				assertEquals(null, SPEC.getPropertyForObjectTypeByName(typeCode, property),
						stub.getSimpleName() + "." + property);
			}
		}
		assertEquals(NOT_IN_CONTENT_SPEC.keySet(), used, "every exception is declared by a stub");
		ContentSpec.Element labels = SPEC.getPropertyForObjectTypeByName(IRepository.FORMS, "labels");
		assertNotNull(labels, "Form.labels is in the content spec");
		assertTrue(!labels.isDeprecated());
	}

	@Test
	void theTitleTextOfAFieldIsItsTextProperty() {
		assertNotNull(SPEC.getPropertyForObjectTypeByName(IRepository.FIELDS, "text"));
		assertEquals("titleText", RepositoryHelper.getDisplayName("text", Field.class));
	}
}
