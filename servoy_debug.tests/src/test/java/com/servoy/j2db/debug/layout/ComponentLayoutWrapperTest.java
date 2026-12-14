package com.servoy.j2db.debug.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import com.servoy.base.persistence.IMobileProperties;
import com.servoy.j2db.debug.layout.ILayoutWrapper.MobileFormSection;
import com.servoy.j2db.persistence.BaseComponent;
import com.servoy.j2db.scripting.solutionmodel.JSComponent;

class ComponentLayoutWrapperTest
{
	@Test
	void boundsAreDelegatedToComponent()
	{
		JSComponent< ? > component = mock(JSComponent.class);
		when(component.getX()).thenReturn(1);
		when(component.getY()).thenReturn(2);
		when(component.getWidth()).thenReturn(3);
		when(component.getHeight()).thenReturn(4);
		ComponentLayoutWrapper wrapper = new ComponentLayoutWrapper(component);

		wrapper.setBounds(10, 20, 30, 40);

		verify(component).setX(10);
		verify(component).setY(20);
		verify(component).setWidth(30);
		verify(component).setHeight(40);
		assertEquals(1, wrapper.getX());
		assertEquals(2, wrapper.getY());
		assertEquals(3, wrapper.getWidth());
		assertEquals(4, wrapper.getHeight());
		assertEquals(0, wrapper.getPreferredHeight());
		assertEquals(MobileFormSection.ContentElement, wrapper.getElementType());
	}

	@Test
	void mobilePropertyIsReadFromBaseComponent()
	{
		JSComponent< ? > component = mock(JSComponent.class);
		BaseComponent base = mock(BaseComponent.class);
		org.mockito.Mockito.doReturn(base).when(component).getBaseComponent(false);
		when(base.getCustomMobileProperty(IMobileProperties.HEADER_TEXT.propertyName)).thenReturn(Boolean.TRUE);

		assertEquals(Boolean.TRUE, new ComponentLayoutWrapper(component).getMobileProperty(IMobileProperties.HEADER_TEXT));
		assertEquals(null, new ComponentLayoutWrapper(component).getMobileProperty(IMobileProperties.HEADER_LEFT_BUTTON));
	}
}
