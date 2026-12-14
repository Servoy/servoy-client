package com.servoy.j2db.debug.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.base.persistence.IMobileProperties;
import com.servoy.base.persistence.constants.IPartConstants;
import com.servoy.j2db.debug.layout.ILayoutWrapper.MobileFormSection;
import com.servoy.j2db.persistence.BaseComponent;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.scripting.solutionmodel.JSComponent;
import com.servoy.j2db.scripting.solutionmodel.JSForm;
import com.servoy.j2db.scripting.solutionmodel.JSPart;

class PartLayoutWrapperTest {
	private JSPart part;
	private JSForm form;

	@BeforeEach
	void setUp() {
		part = mock(JSPart.class);
		form = mock(JSForm.class);
	}

	private JSComponent<?> component(String mobileProperty) {
		JSComponent<?> comp = mock(JSComponent.class);
		BaseComponent base = mock(BaseComponent.class);
		doReturn(base).when(comp).getBaseComponent(false);
		when(base.getCustomMobileProperty(mobileProperty)).thenReturn(Boolean.TRUE);
		return comp;
	}

	@Test
	void headerPartLaysOutOnlyHeaderItems() {
		when(part.getPartType()).thenReturn(IPartConstants.TITLE_HEADER);
		JSComponent<?> headerText = component(IMobileProperties.HEADER_TEXT.propertyName + "x");
		JSComponent<?> headerItem = component(IMobileProperties.HEADER_ITEM.propertyName);
		BaseComponent base = mock(BaseComponent.class);
		when(base.getCustomMobileProperty(IMobileProperties.HEADER_ITEM.propertyName)).thenReturn(Boolean.TRUE);
		when(base.getCustomMobileProperty(IMobileProperties.HEADER_TEXT.propertyName)).thenReturn(Boolean.TRUE);
		doReturn(base).when(headerItem).getBaseComponent(false);
		doReturn(new JSComponent<?>[] { headerText, headerItem }).when(form).getComponents();
		PartLayoutWrapper wrapper = new PartLayoutWrapper(part, form);

		wrapper.setBounds(5, 10, 350, 40);

		verify(part).setHeight(50);
		// a component without the header-item property must not be laid out
		verify(headerText, never()).setX(anyInt());
		verify(headerText, never()).setWidth(anyInt());
		// header text is laid out: width = 350 - 150, centered
		verify(headerItem).setWidth(200);
		verify(headerItem).setX(5 + (350 - 200) / 2);
		verify(headerItem).setY(18);
		verify(headerItem).setHeight(28);
	}

	@Test
	void footerPartAdjustsBodyAndLaysOutFooterItems() {
		when(part.getPartType()).thenReturn(IPartConstants.TITLE_FOOTER);
		JSPart body = mock(JSPart.class);
		doReturn(form).when(part).getJSParent();
		when(form.getBodyPart()).thenReturn(body);
		JSComponent<?> footerItem = component(IMobileProperties.FOOTER_ITEM.propertyName);
		doReturn(new JSComponent<?>[] { footerItem }).when(form).getComponents();
		PartLayoutWrapper wrapper = new PartLayoutWrapper(part, form);

		wrapper.setBounds(0, 200, 350, 50);

		verify(part).setHeight(250);
		verify(body).setHeight(200);
		verify(footerItem).setX(1);
		verify(footerItem).setY(201);
		verify(footerItem).setWidth(49);
		verify(footerItem).setHeight(38);
	}

	@Test
	void footerWithoutBodyPartStillLaysOut() {
		when(part.getPartType()).thenReturn(IPartConstants.TITLE_FOOTER);
		doReturn(form).when(part).getJSParent();
		doReturn(new JSComponent<?>[0]).when(form).getComponents();

		new PartLayoutWrapper(part, form).setBounds(0, 100, 350, 50);

		verify(part).setHeight(150);
	}

	@Test
	void otherPartTypesOnlyGetHeight() {
		when(part.getPartType()).thenReturn(IPartConstants.BODY);

		new PartLayoutWrapper(part, form).setBounds(0, 10, 350, 40);

		verify(part).setHeight(50);
	}

	@Test
	void elementTypeFollowsPartType() {
		when(part.getPartType()).thenReturn(IPartConstants.TITLE_HEADER);
		assertEquals(MobileFormSection.Header, new PartLayoutWrapper(part, form).getElementType());
		when(part.getPartType()).thenReturn(IPartConstants.TITLE_FOOTER);
		assertEquals(MobileFormSection.Footer, new PartLayoutWrapper(part, form).getElementType());
	}

	@Test
	void geometryAccessors() {
		when(part.getHeight()).thenReturn(77);
		PartLayoutWrapper wrapper = new PartLayoutWrapper(part, form);
		assertEquals(77, wrapper.getHeight());
		assertEquals(0, wrapper.getWidth());
		assertEquals(0, wrapper.getX());
		assertEquals(0, wrapper.getY());
		assertEquals(0, wrapper.getPreferredHeight());
	}

	@Test
	void mobilePropertyIsReadFromPart() {
		Part base = mock(Part.class);
		doReturn(base).when(part).getBaseComponent(false);
		when(base.getCustomMobileProperty(IMobileProperties.HEADER_TEXT.propertyName)).thenReturn(Boolean.TRUE);
		PartLayoutWrapper wrapper = new PartLayoutWrapper(part, form);

		assertEquals(Boolean.TRUE, wrapper.getMobileProperty(IMobileProperties.HEADER_TEXT));
		assertNull(wrapper.getMobileProperty(IMobileProperties.HEADER_LEFT_BUTTON));
	}
}
