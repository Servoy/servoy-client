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

package com.servoy.j2db.util.visitor;

import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.CoreMatchers.nullValue;
import static org.hamcrest.MatcherAssert.assertThat;

import org.junit.jupiter.api.Test;

/**
 * @author rgansevles
 */
public class ReplaceVisitorTest
{
	@Test
	public void testReplaceWithUseEquals()
	{
		ReplaceVisitor replaceVisitor = new ReplaceVisitor("org", "repl", true);

		assertThat(replaceVisitor.visit("org"), equalTo("repl"));
		assertThat(replaceVisitor.visit(new String("org")), equalTo("repl"));
	}

	@Test
	public void testReplaceWithUseSame()
	{
		ReplaceVisitor replaceVisitor = new ReplaceVisitor("org", "repl", false);

		assertThat(replaceVisitor.visit("org"), equalTo("repl"));
		assertThat(replaceVisitor.visit(new String("org")), equalTo("org"));
	}

	@Test
	public void testReplaceFromNull()
	{
		ReplaceVisitor replaceVisitor = new ReplaceVisitor(null, "repl", false);

		assertThat(replaceVisitor.visit("org"), equalTo("org"));
		assertThat(replaceVisitor.visit(null), equalTo("repl"));
	}

	@Test
	public void testReplaceWithNull()
	{
		ReplaceVisitor replaceVisitor = new ReplaceVisitor("org", null, false);

		assertThat(replaceVisitor.visit("org"), nullValue());
		assertThat(replaceVisitor.visit(new String("org")), equalTo("org"));
	}
}
