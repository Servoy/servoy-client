package com.servoy.j2db.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * @author acostescu
 */
public class TextUtilsTest
{
	@Test
	public void testDocCommentStrippingOneLine()
	{
		assertEquals("Some comment.<br/> Some other comment", TextUtils.stripCommentStartMiddleAndEndChars("/**Some comment.<br/> Some other comment*/"));
		assertEquals("Some comment.<br/> Some other comment", TextUtils.stripCommentStartMiddleAndEndChars("/** Some comment.<br/> Some other comment */"));
		assertEquals("Some comment.<br/> Some other comment",
			TextUtils.stripCommentStartMiddleAndEndChars(" \t\n /** Some comment.<br/> Some other comment */"));
		assertEquals("Some comment.<br/> Some other comment",
			TextUtils.stripCommentStartMiddleAndEndChars("/**    Some comment.<br/> Some other comment   */"));
		assertEquals("Some comment./*<br/> Some /**other *comment",
			TextUtils.stripCommentStartMiddleAndEndChars("/**    Some comment./*<br/> Some /**other *comment   */"));
	}

	@Test
	public void testDocCommentStrippingMultiLine()
	{
		assertEquals("Some comment.<br/>\nSome other comment...",
			TextUtils.stripCommentStartMiddleAndEndChars("/**\n" + "Some comment.<br/>\n" + "Some other comment...\n" + "*/"));
		assertEquals("Some comment.<br/>\nSome other comment...",
			TextUtils.stripCommentStartMiddleAndEndChars("  /**\n" + "   * Some comment.<br/>\n" + "   * Some other comment...\n" + "  */"));
		assertEquals("Some comment.<br/>\n  - one\n  - two",
			TextUtils.stripCommentStartMiddleAndEndChars(" \t /**\n" + "   * Some comment.<br/>\n" + "   *   - one\n" + "   *   - two\n" + "  \t\n*/"));
		assertEquals("Some comment.<br/>\n  - one\n  - two",
			TextUtils.stripCommentStartMiddleAndEndChars("  /** \t   Some comment.<br/>\n" + "   *   - one\n" + "   *   - two  */"));
		assertEquals("Some comment.<br/>\n  - one\n  - two",
			TextUtils.stripCommentStartMiddleAndEndChars("  /** \t   Some comment.<br/>\n" + "   *   - one\n" + "   *   - two*/"));
	}

	@Test
	public void testNonDocCommentStrippingOneLine()
	{
		assertEquals("Some comment.<br/> Some other comment", TextUtils.stripCommentStartMiddleAndEndChars("/*Some comment.<br/> Some other comment*/"));
		assertEquals("Some comment.<br/> Some other comment", TextUtils.stripCommentStartMiddleAndEndChars("/* Some comment.<br/> Some other comment */"));
		assertEquals("Some comment.<br/> Some other comment",
			TextUtils.stripCommentStartMiddleAndEndChars(" \t\n /* Some comment.<br/> Some other comment */"));
		assertEquals("Some comment.<br/> Some other comment", TextUtils.stripCommentStartMiddleAndEndChars("/*    Some comment.<br/> Some other comment   */"));
		assertEquals("Some comment./*<br/> Some /**other *comment",
			TextUtils.stripCommentStartMiddleAndEndChars("/*    Some comment./*<br/> Some /**other *comment   */"));
	}

	@Test
	public void testNonDocCommentStrippingMultiLine()
	{
		assertEquals("Some comment.<br/>\nSome other comment...",
			TextUtils.stripCommentStartMiddleAndEndChars("/*\n" + "Some comment.<br/>\n" + "Some other comment...\n" + "*/"));
		assertEquals("Some comment.<br/>\nSome other comment...",
			TextUtils.stripCommentStartMiddleAndEndChars("  /*\n" + "   * Some comment.<br/>\n" + "   * Some other comment...\n" + "  */"));
		assertEquals("Some comment.<br/>\n  - one\n  - two",
			TextUtils.stripCommentStartMiddleAndEndChars(" \t /*\n" + "   * Some comment.<br/>\n" + "   *   - one\n" + "   *   - two\n" + "  \t\n*/"));
		assertEquals("Some comment.<br/>\n  - one\n  - two",
			TextUtils.stripCommentStartMiddleAndEndChars("  /* \t   Some comment.<br/>\n" + "   *   - one\n" + "   *   - two  */"));
		assertEquals("Some comment.<br/>\n  - one\n  - two",
			TextUtils.stripCommentStartMiddleAndEndChars("  /* \t   Some comment.<br/>\n" + "   *   - one\n" + "   *   - two*/"));
	}

	@Test
	public void testRealDocCommentsStrippingMultiLine()
	{
		assertEquals(
			"var query = datasources.db.example_data.person.createSelect();\n/** @type {QBJoin<db:/example_data/person>} */\nvar join1 = query.joins.add('db:/example_data/person')",
			TextUtils.stripCommentStartMiddleAndEndChars(
				"var query = datasources.db.example_data.person.createSelect();\n/** @type {QBJoin<db:/example_data/person>} */\nvar join1 = query.joins.add('db:/example_data/person')"));
	}

}
