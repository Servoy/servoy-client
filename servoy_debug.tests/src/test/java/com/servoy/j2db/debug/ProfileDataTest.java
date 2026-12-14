package com.servoy.j2db.debug;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Point;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mozilla.javascript.Undefined;
import org.mozilla.javascript.Wrapper;

import com.servoy.j2db.scripting.JSEvent;

class ProfileDataTest
{
	private static ProfileData simple(String name, long time, Object[] args, String source)
	{
		return new ProfileData(name, time, args, source, null, false, null, null);
	}

	@Test
	void calculationSuffixIsStrippedInCalculationsSource()
	{
		ProfileData pd = simple("calc_", 5, null, "orders_calculations.js");
		assertEquals("calc", pd.getMethodName());
		assertTrue(pd.isCalculation());
	}

	@Test
	void underscoreNameInOtherSourceIsKept()
	{
		ProfileData pd = simple("calc_", 5, null, "orders.js");
		assertEquals("calc_", pd.getMethodName());
		assertFalse(pd.isCalculation());
	}

	@Test
	void nullFunctionNameBecomesEval()
	{
		assertEquals("<eval>", simple(null, 5, null, "x.js").getMethodName());
	}

	@Test
	void lineNumbersAreSorted()
	{
		ProfileData pd = new ProfileData("f", 1, null, "x.js", "p#1", true, new int[] { 9, 2, 5 }, null);
		assertArrayEquals(new int[] { 2, 5, 9 }, pd.getLineNumbers());
		assertTrue(pd.isInnerFunction());
		assertEquals("p#1", pd.getParentSourceCall());
		assertEquals("x.js", pd.getSourceName());
	}

	@Test
	void nullArgsGiveEmptyArgsString()
	{
		assertEquals("[]", simple("f", 1, null, "x.js").getArgs());
	}

	@Test
	void argsAreConvertedToStrings()
	{
		Wrapper wrapped = () -> "unwrapped";
		ProfileData pd = simple("f", 1, new Object[] { 12, null, Undefined.instance, wrapped }, "x.js");
		assertEquals("[12, null, undefined, unwrapped]", pd.getArgs());
	}

	@Test
	void jsEventArgIsSummarized()
	{
		JSEvent event = new JSEvent();
		event.setType("onAction");
		event.setFormName("frm");
		event.setElementName("btn");
		event.setModifiers(4);
		event.setLocation(new Point(7, 8));
		ProfileData pd = simple("f", 1, new Object[] { event }, "x.js");
		assertEquals("[JSEvent[type=onAction,form=frm,element=btn,modifiers=4,x=7,y=8]]", pd.getArgs());
	}

	@Test
	void jsEventWithoutOptionalPartsOnlyShowsType()
	{
		JSEvent event = new JSEvent();
		event.setType("onShow");
		ProfileData pd = simple("f", 1, new Object[] { event }, "x.js");
		assertEquals("[JSEvent[type=onShow]]", pd.getArgs());
	}

	@Test
	void jsEventWithOnlyFormElementAndPositionUsesCommas()
	{
		JSEvent event = new JSEvent();
		event.setType((String)null);
		event.setElementName("btn");
		event.setLocation(new Point(0, 3));
		ProfileData pd = simple("f", 1, new Object[] { event }, "x.js");
		assertEquals("[JSEvent[element=btn,y=3]]", pd.getArgs());
	}

	@Test
	void ownTimeSubtractsChildrenAndParentIsSet()
	{
		ProfileData parent = simple("p", 100, null, "x.js");
		ProfileData c1 = simple("c1", 30, null, "x.js");
		ProfileData c2 = simple("c2", 20, null, "x.js");
		parent.addChild(c1);
		parent.addChild(c2);
		assertEquals(50, parent.getOwnTime());
		assertEquals(100, parent.getTime());
		assertSame(parent, c1.getParent());
		assertNull(parent.getParent());
		assertArrayEquals(new ProfileData[] { c1, c2 }, parent.getChildren());
	}

	@Test
	void dataQueryTimesAreSummedOverChildren()
	{
		List<DataCallProfileData> parentCalls = List.of(new DataCallProfileData("Query", "ds", null, 0, 10, "q", null, 1),
			new DataCallProfileData("Query", "ds", null, 0, 5, "q", null, 1));
		List<DataCallProfileData> childCalls = List.of(new DataCallProfileData("Query", "ds", null, 0, 7, "q", null, 1));
		ProfileData parent = new ProfileData("p", 100, null, "x.js", null, false, null, parentCalls);
		ProfileData child = new ProfileData("c", 10, null, "x.js", null, false, null, childCalls);
		parent.addChild(child);
		assertEquals(15, parent.getDataQueriesTime());
		assertEquals(22, parent.getTotalDataQueriesTime());
		assertEquals(0, simple("n", 1, null, "x.js").getDataQueriesTime());
		assertSame(parentCalls, parent.getDataCallProfileDatas());
	}

	@Test
	void toXmlNestsDataCallsAndChildren()
	{
		DataCallProfileData call = new DataCallProfileData("Query", "ds", null, 0, 4, "q", "a", 1);
		ProfileData parent = new ProfileData("p", 10, new Object[] { 1 }, "x.js", "y.js#3", false, null, List.of(call));
		parent.addChild(simple("c", 2, null, "x.js"));
		StringBuilder sb = new StringBuilder();
		parent.toXML(sb);
		String xml = sb.toString();
		assertTrue(xml.startsWith("<profiledata methodname=\"p\" innerfuction=\"false\" owntime=\"8\" totaltime=\"10\" args=\"[1]\" source=\"x.js\" callposition=\"y.js#3\">"), xml);
		assertTrue(xml.contains("\n\t<sqlprofiledata name=\"Query\""), xml);
		assertTrue(xml.contains("\n\t<profiledata methodname=\"c\""), xml);
		assertTrue(xml.endsWith("\n</profiledata>\n"), xml);
	}

	@Test
	void toXmlIndentsRelativeToCurrentLine()
	{
		ProfileData pd = simple("p", 1, null, "x.js");
		pd.addChild(simple("c", 1, null, "x.js"));
		StringBuilder sb = new StringBuilder("head\n  ");
		pd.toXML(sb);
		assertTrue(sb.toString().contains("\n  \t<profiledata methodname=\"c\""), sb.toString());
		assertFalse(sb.toString().contains("callposition"));
	}
}
