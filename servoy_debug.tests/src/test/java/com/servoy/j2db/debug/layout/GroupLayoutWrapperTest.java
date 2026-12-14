package com.servoy.j2db.debug.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import com.servoy.base.persistence.IMobileProperties;
import com.servoy.j2db.debug.layout.ILayoutWrapper.MobileFormSection;
import com.servoy.j2db.persistence.FormElementGroup;
import com.servoy.j2db.persistence.ISupportFormElement;
import com.servoy.j2db.scripting.solutionmodel.JSForm;

class GroupLayoutWrapperTest {
	private final FormElementGroup group = mock(FormElementGroup.class);
	private final JSForm form = mock(JSForm.class);

	@Test
	void boundsComeFromGroup() {
		when(group.getBounds()).thenReturn(new Rectangle(1, 2, 30, 40));
		GroupLayoutWrapper wrapper = new GroupLayoutWrapper(group, form);

		assertEquals(1, wrapper.getX());
		assertEquals(2, wrapper.getY());
		assertEquals(30, wrapper.getWidth());
		assertEquals(40, wrapper.getHeight());
		assertEquals(MobileFormSection.ContentElement, wrapper.getElementType());
		assertNull(wrapper.getMobileProperty(IMobileProperties.HEADER_TEXT));
	}

	@Test
	void groupWithoutLayoutableElementsHasNoPreferredHeight() {
		// an element that is neither a portal, field, label nor group has no layout
		// wrapper and is skipped
		ISupportFormElement unsupported = mock(ISupportFormElement.class);
		when(group.getElements()).thenReturn(Collections.singletonList(unsupported).iterator());
		GroupLayoutWrapper wrapper = new GroupLayoutWrapper(group, form);

		assertEquals(0, wrapper.getPreferredHeight());
	}

	private static ILayoutWrapper element(int x, int y, int width, int height) {
		ILayoutWrapper wrapper = mock(ILayoutWrapper.class);
		when(wrapper.getX()).thenReturn(x);
		when(wrapper.getY()).thenReturn(y);
		when(wrapper.getWidth()).thenReturn(width);
		when(wrapper.getHeight()).thenReturn(height);
		return wrapper;
	}

	/**
	 * Makes the group consist of the given fake wrappers: the static element lookup
	 * and wrapper factory are replaced for this thread.
	 */
	private static void groupConsistsOf(MockedStatic<MobileFormLayout> layout, FormElementGroup group, JSForm form,
			ILayoutWrapper... wrappers) {
		List<ISupportFormElement> persists = new ArrayList<>();
		for (int i = 0; i < wrappers.length; i++) {
			persists.add(mock(ISupportFormElement.class));
		}
		layout.when(() -> MobileFormLayout.getGroupElements(group)).thenReturn(persists);
		// consecutive calls hand out the wrappers in the order of the elements
		layout.when(() -> MobileFormLayout.createLayoutWrapper(any(), eq(form))).thenReturn(wrappers[0],
				java.util.Arrays.copyOfRange(wrappers, 1, wrappers.length));
	}

	@Test
	void setLocationWithUnchangedLocationLeavesElementsUntouched() {
		ILayoutWrapper first = element(10, 20, 30, 40);
		ILayoutWrapper second = element(50, 60, 70, 80);
		when(group.getLocation()).thenReturn(new Point(5, 6));
		GroupLayoutWrapper wrapper = new GroupLayoutWrapper(group, form);

		try (MockedStatic<MobileFormLayout> layout = mockStatic(MobileFormLayout.class)) {
			groupConsistsOf(layout, group, form, first, second);

			wrapper.setLocation(5, 6);
		}

		verify(first, never()).setBounds(anyInt(), anyInt(), anyInt(), anyInt());
		verify(second, never()).setBounds(anyInt(), anyInt(), anyInt(), anyInt());
	}

	@Test
	void setLocationShiftsEveryElementByTheDistanceTheGroupMoved() {
		ILayoutWrapper first = element(10, 20, 30, 40);
		ILayoutWrapper second = element(50, 60, 70, 80);
		when(group.getLocation()).thenReturn(new Point(5, 6));
		GroupLayoutWrapper wrapper = new GroupLayoutWrapper(group, form);

		try (MockedStatic<MobileFormLayout> layout = mockStatic(MobileFormLayout.class)) {
			groupConsistsOf(layout, group, form, first, second);

			wrapper.setLocation(8, 2);
		}

		// moved by dx = +3, dy = -4; size is kept
		verify(first).setBounds(13, 16, 30, 40);
		verify(second).setBounds(53, 56, 70, 80);
	}

	@Test
	void setBoundsMovesGroupAndThenLaysOutItsElementsInTheNewBounds() {
		ILayoutWrapper first = element(10, 20, 30, 40);
		when(group.getLocation()).thenReturn(new Point(5, 6));
		GroupLayoutWrapper wrapper = new GroupLayoutWrapper(group, form);

		try (MockedStatic<MobileFormLayout> layout = mockStatic(MobileFormLayout.class)) {
			groupConsistsOf(layout, group, form, first);

			wrapper.setBounds(6, 7, 100, 200);

			verify(first).setBounds(11, 21, 30, 40);
			layout.verify(() -> MobileFormLayout.layoutGroup(eq(6), eq(7), eq(100), eq(200), eq(List.of(first))));
		}
	}
}
