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

	/** the arguments of the layoutGroup calls of the wrapper made by {@link #groupConsistingOf} */
	private final List<List<Object>> layoutCalls = new ArrayList<>();

	/**
	 * A group wrapper that consists of the given fake wrappers: it overrides the package-private
	 * getLayoutElements() and layoutGroup() of the wrapper, so the static MobileFormLayout is not used.
	 */
	private GroupLayoutWrapper groupConsistingOf(ILayoutWrapper... wrappers) {
		return new GroupLayoutWrapper(group, form) {
			@Override
			List<ILayoutWrapper> getLayoutElements() {
				return List.of(wrappers);
			}

			@Override
			void layoutGroup(int x, int y, int width, int height, List<ILayoutWrapper> elements) {
				layoutCalls.add(List.of(x, y, width, height, elements));
			}
		};
	}

	@Test
	void setLocationWithUnchangedLocationLeavesElementsUntouched() {
		ILayoutWrapper first = element(10, 20, 30, 40);
		ILayoutWrapper second = element(50, 60, 70, 80);
		when(group.getLocation()).thenReturn(new Point(5, 6));
		GroupLayoutWrapper wrapper = groupConsistingOf(first, second);

		wrapper.setLocation(5, 6);

		verify(first, never()).setBounds(anyInt(), anyInt(), anyInt(), anyInt());
		verify(second, never()).setBounds(anyInt(), anyInt(), anyInt(), anyInt());
	}

	@Test
	void setLocationShiftsEveryElementByTheDistanceTheGroupMoved() {
		ILayoutWrapper first = element(10, 20, 30, 40);
		ILayoutWrapper second = element(50, 60, 70, 80);
		when(group.getLocation()).thenReturn(new Point(5, 6));
		GroupLayoutWrapper wrapper = groupConsistingOf(first, second);

		wrapper.setLocation(8, 2);

		// moved by dx = +3, dy = -4; size is kept
		verify(first).setBounds(13, 16, 30, 40);
		verify(second).setBounds(53, 56, 70, 80);
	}

	@Test
	void setBoundsMovesGroupAndThenLaysOutItsElementsInTheNewBounds() {
		ILayoutWrapper first = element(10, 20, 30, 40);
		when(group.getLocation()).thenReturn(new Point(5, 6));
		GroupLayoutWrapper wrapper = groupConsistingOf(first);

		wrapper.setBounds(6, 7, 100, 200);

		verify(first).setBounds(11, 21, 30, 40);
		assertEquals(List.of(List.of(6, 7, 100, 200, List.of(first))), layoutCalls);
	}
}
