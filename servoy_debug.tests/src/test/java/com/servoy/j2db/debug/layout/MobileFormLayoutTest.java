package com.servoy.j2db.debug.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.servoy.base.persistence.IMobileProperties;
import com.servoy.base.persistence.IMobileProperties.MobileProperty;
import com.servoy.j2db.debug.layout.ILayoutWrapper.MobileFormSection;

class MobileFormLayoutTest
{
	private static final class FakeWrapper implements ILayoutWrapper
	{
		private final MobileFormSection type;
		private final int preferredHeight;
		private final MobileProperty< ? > property;
		int x, y, width, height;

		FakeWrapper(MobileFormSection type, int preferredHeight, MobileProperty< ? > property)
		{
			this.type = type;
			this.preferredHeight = preferredHeight;
			this.property = property;
		}

		@Override
		public void setBounds(int x, int y, int width, int height)
		{
			this.x = x;
			this.y = y;
			this.width = width;
			this.height = height;
		}

		@Override
		public int getPreferredHeight()
		{
			return preferredHeight;
		}

		@Override
		public MobileFormSection getElementType()
		{
			return type;
		}

		@Override
		public int getX()
		{
			return x;
		}

		@Override
		public int getY()
		{
			return y;
		}

		@Override
		public int getWidth()
		{
			return width;
		}

		@Override
		public int getHeight()
		{
			return height;
		}

		@SuppressWarnings("unchecked")
		@Override
		public <T> T getMobileProperty(MobileProperty<T> p)
		{
			return p == property ? (T)Boolean.TRUE : null;
		}
	}

	@Test
	void layoutFormStacksContentAndPinsFooterToMinimumHeight()
	{
		FakeWrapper header = new FakeWrapper(MobileFormSection.Header, 40, null);
		FakeWrapper content1 = new FakeWrapper(MobileFormSection.ContentElement, 0, null);
		FakeWrapper content2 = new FakeWrapper(MobileFormSection.ContentElement, 20, null);
		FakeWrapper footer = new FakeWrapper(MobileFormSection.Footer, 30, null);

		MobileFormLayout.layoutForm(List.of(header, content1, content2, footer));

		// header: full width at 0
		assertEquals(0, header.x);
		assertEquals(0, header.y);
		assertEquals(MobileFormLayout.MOBILE_FORM_WIDTH, header.width);
		assertEquals(40, header.height);
		// content with no preferred height gets 55, inset by 10 on both sides
		assertEquals(10, content1.x);
		assertEquals(41, content1.y);
		assertEquals(MobileFormLayout.MOBILE_FORM_WIDTH - 20, content1.width);
		assertEquals(55, content1.height);
		assertEquals(20, content2.height);
		assertEquals(41 + 55 + 1, content2.y);
		// footer is pushed down so the form is at least 250 high
		assertEquals(250 - 30, footer.y);
		assertEquals(30, footer.height);
	}

	@Test
	void layoutHeaderPlacesLeftTextAndRightAndSkipsOthers()
	{
		FakeWrapper left = new FakeWrapper(MobileFormSection.Header, 0, IMobileProperties.HEADER_LEFT_BUTTON);
		FakeWrapper text = new FakeWrapper(MobileFormSection.Header, 0, IMobileProperties.HEADER_TEXT);
		FakeWrapper right = new FakeWrapper(MobileFormSection.Header, 0, IMobileProperties.HEADER_RIGHT_BUTTON);
		FakeWrapper other = new FakeWrapper(MobileFormSection.Header, 0, null);

		MobileFormLayout.layoutHeader(List.of(left, text, right, other), 10, 20, 350);

		assertEquals(30, left.x);
		assertEquals(28, left.y);
		assertEquals(50, left.width);
		assertEquals(28, left.height);
		assertEquals(200, text.width);
		assertEquals(10 + (350 - 200) / 2, text.x);
		assertEquals(10 + 350 - 50 - 20, right.x);
		assertEquals(0, other.width, "elements without header property are not laid out");
	}

	@Test
	void layoutFooterWrapsToNextLine()
	{
		List<FakeWrapper> items = new ArrayList<>();
		for (int i = 0; i < 8; i++)
		{
			items.add(new FakeWrapper(MobileFormSection.Footer, 0, null));
		}

		MobileFormLayout.layoutFooter(items, 0, 0, 350);

		assertEquals(1, items.get(0).x);
		assertEquals(1, items.get(0).y);
		assertEquals(49, items.get(0).width);
		assertEquals(38, items.get(0).height);
		assertEquals(51, items.get(1).x);
		assertEquals(301, items.get(6).x);
		assertEquals(1, items.get(6).y);
		// the 8th item no longer fits on the first row: x wraps to containerX+2 and y moves down
		assertEquals(2, items.get(7).x);
		assertEquals(1 + 38 + 2, items.get(7).y);
	}

	@Test
	void layoutGroupStacksElementsInsideContainer()
	{
		FakeWrapper a = new FakeWrapper(MobileFormSection.ContentElement, 0, null);
		FakeWrapper b = new FakeWrapper(MobileFormSection.ContentElement, 20, null);

		MobileFormLayout.layoutGroup(10, 10, 100, 500, List.of(a, b));

		assertEquals(12, a.x);
		assertEquals(12, a.y);
		assertEquals(96, a.width);
		assertEquals(38, a.height);
		assertEquals(12 + 38 + 2, b.y);
		assertEquals(20, b.height);
	}

	@Test
	void calculateGroupHeightSumsHeightsPlusSpacing()
	{
		List<ILayoutWrapper> elements = List.of(new FakeWrapper(MobileFormSection.ContentElement, 0, null),
			new FakeWrapper(MobileFormSection.ContentElement, 20, null));
		assertEquals((38 + 2) + (20 + 2), MobileFormLayout.calculateGroupHeight(elements));
		assertEquals(0, MobileFormLayout.calculateGroupHeight(List.of()));
	}
}
