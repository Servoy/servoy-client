package com.servoy.j2db;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import com.servoy.j2db.ui.scripting.AbstractHTMLSubmitRuntimeLabel;
import com.servoy.j2db.ui.scripting.AbstractRuntimeButton;
import com.servoy.j2db.ui.scripting.RuntimeCheckBoxChoice;
import com.servoy.j2db.ui.scripting.RuntimeCheckbox;
import com.servoy.j2db.ui.scripting.RuntimeDataCalendar;
import com.servoy.j2db.ui.scripting.RuntimeDataField;
import com.servoy.j2db.ui.scripting.RuntimeRtfArea;
import com.servoy.j2db.ui.scripting.RuntimeRadioChoice;
import com.servoy.j2db.ui.scripting.RuntimeScriptButton;
import com.servoy.j2db.ui.scripting.RuntimeScriptLabel;
import com.servoy.j2db.ui.scripting.RuntimeTextArea;


public class CompileTimeScriptMethodsCheck
{
	@Test
	public void testBaseLabelMethods() throws Exception
	{
		AbstractHTMLSubmitRuntimeLabel re;
		assertEquals(true, true);
		if (true) return;

		re.getBgcolor();

		re.getFgcolor();

		re.getHeight();

		re.getLocationX();

		re.getLocationY();

		re.getName();

		re.js_getParameterValue(null);

		re.getThumbnailJPGImage();
		re.getThumbnailJPGImage(20, 30);

		re.getToolTipText();

		re.getWidth();

		re.isEnabled();

		re.isTransparent();

		re.isVisible();

		re.setBgcolor(null);

		re.setEnabled(false);

		re.setFgcolor(null);

		re.setFont(null);

		re.setImageURL(null);

		re.setLocation(0, 0);

		re.setSize(0, 0);

		re.setToolTipText(null);

		re.setTransparent(false);

		re.setVisible(false);
	}

	@Test
	public void testScriptLabelMethods() throws Exception
	{
		RuntimeScriptLabel re;
		assertEquals(true, true);
		if (true) return;

		re.getText();

		re.setText(null);
	}

	@Test
	public void testDataLabelMethods() throws Exception
	{
		assertEquals(true, true);
		if (true) return;

		//no js_ methods
	}

	@Test
	public void testBaseButtonMethods() throws Exception
	{
		AbstractRuntimeButton re;
		assertEquals(true, true);
		if (true) return;

		re.requestFocus();

		re.requestFocus(false);

		re.getBgcolor();

		re.getFgcolor();

		re.getHeight();

		re.getLocationX();

		re.getLocationY();

		re.getName();

		re.getThumbnailJPGImage();
		re.getThumbnailJPGImage(20, 30);

		re.getToolTipText();

		re.getWidth();

		re.isEnabled();

		re.isTransparent();

		re.isVisible();

		re.setBgcolor(null);

		re.setEnabled(false);

		re.setFgcolor(null);

		re.setFont(null);

		re.setImageURL(null);

		re.setLocation(0, 0);

		re.setSize(0, 0);

		re.setToolTipText(null);

		re.setTransparent(false);

		re.setVisible(false);
	}

	@Test
	public void testScriptButtonMethods() throws Exception
	{
		RuntimeScriptButton re;
		assertEquals(true, true);
		if (true) return;

		re.getText();

		re.setText(null);
	}

	@Test
	public void testDataButtonMethods() throws Exception
	{
		assertEquals(true, true);
		if (true) return;

		//no js_ methods
	}

	@Test
	public void testDataCalendarMethods() throws Exception
	{
		RuntimeDataCalendar re;
		assertEquals(true, true);
		if (true) return;

		re.getDataProviderID();

		re.getFormat();

		re.isEditable();

		re.setEditable(true);

		re.setFormat(null);

		re.requestFocus();

		re.requestFocus(false);

		re.getBgcolor();

		re.getFgcolor();

		re.getHeight();

		re.getLocationX();

		re.getLocationY();

		re.getName();

		re.getToolTipText();

		re.getWidth();

		re.isEnabled();

		re.isTransparent();

		re.isVisible();

		re.setBgcolor(null);

		re.setEnabled(false);

		re.setFgcolor(null);

		re.setFont(null);

		re.setLocation(0, 0);

		re.setSize(0, 0);

		re.setToolTipText(null);

		re.setTransparent(false);

		re.setVisible(false);
	}

	@Test
	public void testDataCheckBoxMethods() throws Exception
	{
		RuntimeCheckbox re;
		assertEquals(true, true);
		if (true) return;

		re.getValueListName();

		re.getDataProviderID();

		re.requestFocus();

		re.requestFocus(false);

		re.getBgcolor();

		re.getFgcolor();

		re.getHeight();

		re.getLocationX();

		re.getLocationY();

		re.getName();

		re.getToolTipText();

		re.getWidth();

		re.isEnabled();

		re.isTransparent();

		re.isVisible();

		re.setBgcolor(null);

		re.setEnabled(false);

		re.setFgcolor(null);

		re.setFont(null);

		re.setLocation(0, 0);

		re.setSize(0, 0);

		re.setToolTipText(null);

		re.setTransparent(false);

		re.setVisible(false);
	}

	@Test
	public void testDataChoiceMethods() throws Exception
	{
		RuntimeRadioChoice re;
		RuntimeCheckBoxChoice we1;
		assertEquals(true, true);
		if (true) return;

		re.getScrollX();
		we1.getScrollX();

		re.getScrollY();
		we1.getScrollY();

		re.setScroll(0, 0);
		we1.setScroll(0, 0);

		re.getSelectedElements();
		we1.getSelectedElements();

		re.getValueListName();
		we1.getValueListName();

		re.getDataProviderID();
		we1.getDataProviderID();

		re.requestFocus();
		we1.requestFocus();
		re.requestFocus(false);
		we1.requestFocus(false);

		re.getBgcolor();
		we1.getBgcolor();

		re.getFgcolor();
		we1.getFgcolor();

		re.getHeight();
		we1.getHeight();

		re.getLocationX();
		we1.getLocationX();

		re.getLocationY();
		we1.getLocationY();

		re.getName();
		we1.getName();

		re.getToolTipText();
		we1.getToolTipText();

		re.getWidth();
		we1.getWidth();

		re.isEnabled();
		we1.isEnabled();

		re.isTransparent();
		we1.isTransparent();

		re.isVisible();
		we1.isVisible();

		re.setBgcolor(null);
		we1.setBgcolor(null);

		re.setEnabled(false);
		we1.setEnabled(false);

		re.setFgcolor(null);
		we1.setFgcolor(null);

		re.setFont(null);
		we1.setFont(null);

		re.setLocation(0, 0);
		we1.setLocation(0, 0);

		re.setSize(0, 0);
		we1.setSize(0, 0);

		re.setToolTipText(null);
		we1.setToolTipText(null);

		re.setTransparent(false);
		we1.setTransparent(false);

		re.setVisible(false);
		we1.setVisible(false);
	}

	@Test
	public void testDataFieldMethods() throws Exception
	{
		RuntimeDataField re;
		assertEquals(true, true);
		if (true) return;

		re.getCaretPosition();
		re.setCaretPosition(0);

		re.getFormat();
		re.setFormat(null);

		re.getSelectedText();
		re.replaceSelectedText(null);
		re.selectAll();

		re.isEditable();

		re.setEditable(true);

		re.setReadOnly(true);

		re.isReadOnly();

		re.getValueListName();

		re.getDataProviderID();

		re.requestFocus();

		re.requestFocus(false);

		re.getBgcolor();

		re.getFgcolor();

		re.getHeight();

		re.getLocationX();

		re.getLocationY();

		re.getName();

		re.getToolTipText();

		re.getWidth();

		re.isEnabled();

		re.isTransparent();

		re.isVisible();

		re.setBgcolor(null);

		re.setEnabled(false);

		re.setFgcolor(null);

		re.setFont(null);

		re.setLocation(0, 0);

		re.setSize(0, 0);

		re.setToolTipText(null);

		re.setTransparent(false);

		re.setVisible(false);
	}

	@Test
	public void testDataTextAreaMethods() throws Exception
	{
		RuntimeTextArea re;
		assertEquals(true, true);
		if (true) return;

		re.getCaretPosition();
		re.setCaretPosition(0);

		re.getSelectedText();
		re.replaceSelectedText(null);
		re.selectAll();

		re.isEditable();

		re.setEditable(true);

		re.setReadOnly(true);

		re.isReadOnly();

		re.getDataProviderID();

		re.requestFocus();

		re.requestFocus(false);

		re.getBgcolor();

		re.getFgcolor();

		re.getHeight();

		re.getLocationX();

		re.getLocationY();

		re.getName();

		re.getToolTipText();

		re.getWidth();

		re.isEnabled();

		re.isTransparent();

		re.isVisible();

		re.setBgcolor(null);

		re.setEnabled(false);

		re.setFgcolor(null);

		re.setFont(null);

		re.setLocation(0, 0);

		re.setSize(0, 0);

		re.setToolTipText(null);

		re.setTransparent(false);

		re.setVisible(false);
	}

	@Test
	public void testDataTextEditorMethods() throws Exception
	{
		RuntimeRtfArea re;
		assertEquals(true, true);
		if (true) return;

		re.getAsPlainText();

		re.getURL();

		re.setURL(null);

		re.getCaretPosition();
		re.setCaretPosition(0);

		re.getSelectedText();
		re.replaceSelectedText(null);
		re.selectAll();

		re.isEditable();

		re.setEditable(true);

		re.setReadOnly(true);

		re.isReadOnly();

		re.getDataProviderID();

		re.requestFocus();

		re.requestFocus(false);

		re.getBgcolor();

		re.getFgcolor();

		re.getHeight();

		re.getLocationX();

		re.getLocationY();

		re.getName();

		re.getToolTipText();

		re.getWidth();

		re.isEnabled();

		re.isTransparent();

		re.isVisible();

		re.setBgcolor(null);

		re.setEnabled(false);

		re.setFgcolor(null);

		re.setFont(null);

		re.setLocation(0, 0);

		re.setSize(0, 0);

		re.setToolTipText(null);

		re.setTransparent(false);

		re.setVisible(false);
	}
}
