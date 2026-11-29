/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2013 Servoy BV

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

package com.servoy.j2db.scripting;

import java.util.Date;

import org.mozilla.javascript.Context;
import org.mozilla.javascript.ContextFactory;
import org.mozilla.javascript.Scriptable;

import com.servoy.j2db.util.UUID;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * @author obuligan
 *
 * DO NOT CHANGE THE ORDER OF THE METHODS , some problems were only found with a specific order of the methods
 */
public class OverloadedFunctionsTest
{

	@Test
	public void testOverloadedMethodCalling() throws Exception
	{
		Context cx = ContextFactory.getGlobal().enterContext();
		try
		{
			Scriptable scope = cx.initStandardObjects();
			scope.put("dummyJSApplication", scope, new DummyJSApplication());

			String script = "dummyJSApplication.js_executeProgram('string');";
			Object ret = cx.evaluateString(scope, script, "ExecuteProgram", 1, null);
			assertEquals(6, ((Integer)ret).intValue());

			script = "dummyJSApplication.js_executeProgram('string',['str','str']);";
			ret = cx.evaluateString(scope, script, "ExecuteProgram", 1, null);
			assertEquals(5, ((Integer)ret).intValue());

			script = "dummyJSApplication.js_executeProgram('string',['str','str'],['str','str'] );";
			ret = cx.evaluateString(scope, script, "ExecuteProgram", 1, null);
			assertEquals(4, ((Integer)ret).intValue());

			script = "dummyJSApplication.js_executeProgram('string',['str','str'],['str','str'],'str');";
			ret = cx.evaluateString(scope, script, "ExecuteProgram", 1, null);
			assertEquals(3, ((Integer)ret).intValue());

			script = "dummyJSApplication.js_executeProgram('string','str','str');";
			ret = cx.evaluateString(scope, script, "ExecuteProgram", 1, null);
			assertEquals(2, ((Integer)ret).intValue());

			/*****************************************************/
			// 	executeProgramInBackground
			/*****************************************************/
			script = "dummyJSApplication.js_executeProgramInBackground('string');";
			ret = cx.evaluateString(scope, script, "ExecuteProgramInBackground", 1, null);
			assertEquals(10, ((Integer)ret).intValue());

			script = "dummyJSApplication.js_executeProgramInBackground('string',['str','str']);";
			ret = cx.evaluateString(scope, script, "TestScript", 1, null);
			assertEquals(9, ((Integer)ret).intValue());


			script = "dummyJSApplication.js_executeProgramInBackground('string',['str','str'],['str','str'] );";
			ret = cx.evaluateString(scope, script, "ExecuteProgramInBackground", 1, null);
			assertEquals(8, ((Integer)ret).intValue());

			script = "dummyJSApplication.js_executeProgramInBackground('string',['str','str'],['str','str'],'str');";
			ret = cx.evaluateString(scope, script, "ExecuteProgramInBackground", 1, null);
			assertEquals(7, ((Integer)ret).intValue());

			script = "dummyJSApplication.js_executeProgramInBackground('string','str','str');";
			ret = cx.evaluateString(scope, script, "ExecuteProgramInBackground", 1, null);
			assertEquals(1, ((Integer)ret).intValue());

			/*****************************************************/
			// 	FoundSet Load records test
			/*****************************************************/
			scope.put("dummyFoundSet", scope, new DummyFoundSet());
			scope.put("fs", scope, new DummyFoundSet());
			scope.put("ds", scope, new DummyDataSet());
			scope.put("obj", scope, new Object());
			scope.put("objarr", scope, new Object[2]);
			scope.put("i", scope, Integer.valueOf(1));
			scope.put("uuid", scope, UUID.randomUUID());

			script = "dummyFoundSet.js_loadRecords();";
			ret = cx.evaluateString(scope, script, "loadRecords", 1, null);
			assertEquals(1, ((Integer)ret).intValue());

			script = "dummyFoundSet.js_loadRecords(ds);";
			ret = cx.evaluateString(scope, script, "loadRecords", 1, null);
			assertEquals(2, ((Integer)ret).intValue());

			script = "dummyFoundSet.js_loadRecords(ds,obj);";
			ret = cx.evaluateString(scope, script, "loadRecords", 1, null);
			assertEquals(3, ((Integer)ret).intValue());

			script = "dummyFoundSet.js_loadRecords(fs);";
			ret = cx.evaluateString(scope, script, "loadRecords", 1, null);
			assertEquals(4, ((Integer)ret).intValue());

			script = "dummyFoundSet.js_loadRecords(fs,obj);";
			ret = cx.evaluateString(scope, script, "loadRecords", 1, null);
			assertEquals(5, ((Integer)ret).intValue());

			script = "dummyFoundSet.js_loadRecords('aaa',objarr);";
			ret = cx.evaluateString(scope, script, "loadRecords", 1, null);
			assertEquals(6, ((Integer)ret).intValue());

			script = "dummyFoundSet.js_loadRecords('aaa');";
			ret = cx.evaluateString(scope, script, "loadRecords", 1, null);
			assertEquals(7, ((Integer)ret).intValue());

			script = "dummyFoundSet.js_loadRecords(i);";
			ret = cx.evaluateString(scope, script, "loadRecords", 1, null);
			assertEquals(8, ((Integer)ret).intValue());

			script = "dummyFoundSet.js_loadRecords(i,obj);";
			ret = cx.evaluateString(scope, script, "loadRecords", 1, null);
			assertEquals(9, ((Integer)ret).intValue());

			script = "dummyFoundSet.js_loadRecords(uuid);";
			ret = cx.evaluateString(scope, script, "loadRecords", 1, null);
			assertEquals(10, ((Integer)ret).intValue());

			script = "dummyFoundSet.js_loadRecords(uuid,obj);";
			ret = cx.evaluateString(scope, script, "loadRecords", 1, null);
			assertEquals(11, ((Integer)ret).intValue());

			script = "dummyFoundSet.js_loadRecords('1','2','3');"; //varargs
			ret = cx.evaluateString(scope, script, "loadRecords", 1, null);
			assertEquals(12, ((Integer)ret).intValue());

			// js_addFoundSetFilterParam
			script = "dummyFoundSet.js_addFoundSetFilterParam('s','s',obj);";
			ret = cx.evaluateString(scope, script, "loadRecords", 1, null);
			assertEquals(13, ((Integer)ret).intValue());

			script = "dummyFoundSet.js_addFoundSetFilterParam('s','s',obj,'s');";
			ret = cx.evaluateString(scope, script, "loadRecords", 1, null);
			assertEquals(14, ((Integer)ret).intValue());

			/*****************************************************/
			// 	Mail Mail Plugin calls
			/*****************************************************/

			scope.put("dummyMailProvider", scope, new DummyMailProvider());
			scope.put("attachment1", scope, new DummyAttachment());
			scope.put("attachment2", scope, new DummyAttachment());
			scope.put("attachementArr", scope, new DummyAttachment[2]);
			//create properties var and msgtext;
			StringBuilder str = new StringBuilder();
			str.append("this.properties = new Array();");
			str.append("properties[0] = 'mail.smtp.host=myserver.com';");
			str.append("this.msgText ='aaaa'");
			cx.evaluateString(scope, str.toString(), "MailPlugin", 1, null);

			script = "dummyMailProvider.js_sendMail('to_someone@example.com,to_someone_else@example.net', 'John Cobb <from_me@example.com>', 'subject', msgText,null,'bcc1@example.com,bcc2@example.com',[attachment1,attachment2]);";
			ret = cx.evaluateString(scope, script, "MailPlugin", 1, null);
			assertEquals(1, ((Integer)ret).intValue());

			script = "dummyMailProvider.js_sendMail('to_someone@example.com,to_someone_else@example.net', 'John Cobb <from_me@example.com>', 'subject', msgText,null,'unnamed@example.com',[attachment1,attachment2],properties);";
			ret = cx.evaluateString(scope, script, "MailPlugin", 1, null);
			assertEquals(2, ((Integer)ret).intValue());

			script = "dummyMailProvider.js_sendMail('to_someone@example.com,to_someone_else@example.net', 'John Cobb <from_me@example.com>', 'subject', msgText,null,'unnamed@example.com',[attachment1,attachment2],'host');";
			ret = cx.evaluateString(scope, script, "MailPlugin", 1, null);
			assertEquals(3, ((Integer)ret).intValue());

			script = "dummyMailProvider.js_sendMail('to_someone@example.com,to_someone_else@example.net', 'John Cobb <from_me@example.com>', 'subject', msgText,null,'bcc1@example.com,bcc2@example.com',attachment1);";
			ret = cx.evaluateString(scope, script, "MailPlugin", 1, null);
			assertEquals(4, ((Integer)ret).intValue());

			script = "dummyMailProvider.js_sendMail('to_someone@example.com,to_someone_else@example.net', 'John Cobb <from_me@example.com>', 'subject', msgText,null,'unnamed@example.com',attachment1,properties);";
			ret = cx.evaluateString(scope, script, "MailPlugin", 1, null);
			assertEquals(5, ((Integer)ret).intValue());

			script = "dummyMailProvider.js_sendMail('to_someone@example.com,to_someone_else@example.net', 'John Cobb <from_me@example.com>', 'subject', msgText,null,'unnamed@example.com',attachment1,'host');";
			ret = cx.evaluateString(scope, script, "MailPlugin", 1, null);
			assertEquals(6, ((Integer)ret).intValue());

			//case SVY-2264 New registration for download link issue on test server
			scope.put("subject2264", scope, "subject");
			Object[] objArr = new Object[2];
			objArr[0] = "first";
			objArr[1] = "second";

			scope.put("objArr2264", scope, objArr);
			script = "dummyMailProvider.js_sendMail('to','from', subject2264, 'content', null, null, [], objArr2264);";
			ret = cx.evaluateString(scope, script, "MailPlugin", 1, null);
			assertEquals(2, ((Integer)ret).intValue());


			/// test receive mail
			script = "dummyMailProvider.js_receiveMail('mylogin', 'secretpass',  true);";
			ret = cx.evaluateString(scope, script, "MailPlugin", 1, null);
			assertEquals(8, ((Integer)ret).intValue());

			script = "dummyMailProvider.js_receiveMail('mylogin', 'secretpass',  true,  0);";
			ret = cx.evaluateString(scope, script, "MailPlugin", 1, null);
			assertEquals(9, ((Integer)ret).intValue());

			script = "dummyMailProvider.js_receiveMail('mylogin', 'secretpass',  true,  0,  new Date());";
			ret = cx.evaluateString(scope, script, "MailPlugin", 1, null);
			assertEquals(10, ((Integer)ret).intValue());

			script = "dummyMailProvider.js_receiveMail('mylogin', 'secretpass',  true,  1,  null, 'host');";
			ret = cx.evaluateString(scope, script, "MailPlugin", 1, null);
			assertEquals(11, ((Integer)ret).intValue());

			script = "dummyMailProvider.js_receiveMail('mylogin', 'secretpass',  true,  1,  null, properties);";
			ret = cx.evaluateString(scope, script, "MailPlugin", 1, null);
			assertEquals(12, ((Integer)ret).intValue());

			/// test wicket add(T...)
			script = "var wicketComponent =  new Packages.com.servoy.j2db.scripting.OverloadedFunctionsTest.DummyFormComponent();" +
				"var contributor = new Packages.com.servoy.j2db.scripting.OverloadedFunctionsTest.DummyHeaderContributer();\n" +
				"wicketComponent.add(contributor)";
			ret = cx.evaluateString(scope, script, "WicketComponentAdd", 1, null);
			assertEquals(1, ((Integer)ret).intValue());
		}
		finally
		{
			Context.exit();
		}
	}

	@SuppressWarnings("unused")
	public static class DummyJSApplication
	{
		public int js_executeProgramInBackground(String... vargs)
		{
			return 1;
		}

		public int js_executeProgram(String... vargs)
		{
			return 2;
		}

		public int js_executeProgram(String a, String[] b, String[] c, String d)
		{
			return 3;
		}

		public int js_executeProgram(String a, String[] b, String[] c)
		{
			return 4;
		}

		public int js_executeProgram(String a, String[] b)
		{
			return 5;
		}

		public int js_executeProgram(String a)
		{
			return 6;
		}

		public int js_executeProgramInBackground(String a, String[] b, String[] c, String d)
		{
			return 7;
		}

		public int js_executeProgramInBackground(String a, String[] b, String[] c)
		{
			return 8;
		}

		public int js_executeProgramInBackground(String a, String[] b)
		{
			return 9;
		}

		public int js_executeProgramInBackground(String a)
		{
			return 10;
		}

	}

// foundset test classes
	public static class DummyFoundSet
	{
		public int js_loadRecords()
		{
			return 1;
		}

		public int js_loadRecords(DummyDataSet a)
		{
			return 2;
		}

		public int js_loadRecords(DummyDataSet a, Object b)
		{
			return 3;
		}

		public int js_loadRecords(DummyFoundSet a)
		{
			return 4;
		}

		public int js_loadRecords(DummyFoundSet a, Object b)
		{
			return 5;
		}

		public int js_loadRecords(String a, Object[] b)
		{
			return 6;
		}

		public int js_loadRecords(String a)
		{
			return 7;
		}

		public int js_loadRecords(Number a)
		{
			return 8;
		}

		public int js_loadRecords(Number a, Object b)
		{
			return 9;
		}

		public int js_loadRecords(UUID a)
		{
			return 10;
		}

		public int js_loadRecords(UUID a, Object b)
		{
			return 11;
		}

		public int js_loadRecords(Object[] a)
		{
			return 12;
		}

		public int js_addFoundSetFilterParam(String a, String b, Object c)
		{
			return 13;
		}

		public int js_addFoundSetFilterParam(String a, String b, Object c, String d)
		{
			return 14;
		}

	}

	public static class DummyDataSet
	{

	}
	public static class DummyAttachment
	{

	}

// wicket add behavior from javascript problem classes
	public static interface IDummyHeaderContributor
	{

		public int renderHead();
	}

	public static interface IDummyBehavior
	{

	}

	public static interface IDummyValidator<T>
	{

	}
	public static class DummyHeaderContributer implements IDummyBehavior, IDummyHeaderContributor
	{

		public int renderHead()
		{
			return -1;
		}

	}
	public static class DummyFormComponent<T>
	{

		public int add(IDummyBehavior... behaviors)
		{
			return 1;
		}

		public int add(IDummyValidator<T>... validator)
		{
			return 2;
		}
	}

//Mail provider test cases
	public static class DummyMailProvider
	{


		public int js_sendMail(String a, String b, String c, String d, String e, String f, DummyAttachment[] g)
		{
			return 1;
		}

		public int js_sendMail(String a, String b, String c, String d, String e, String f, DummyAttachment[] g, String[] h)
		{
			return 2;
		}

		public int js_sendMail(String a, String b, String c, String d, String e, String f, DummyAttachment[] g, String h)
		{
			return 3;
		}

		public int js_sendMail(String a, String b, String c, String d, String e, String f, DummyAttachment g)
		{
			return 4;
		}

		public int js_sendMail(String a, String b, String c, String d, String e, String f, DummyAttachment g, String[] h)
		{
			return 5;
		}

		public int js_sendMail(String a, String b, String c, String d, String e, String f, DummyAttachment g, String h)
		{
			return 6;
		}

		public int js_recieveMail(Object[] a) //varargs
		{
			return 7;
		}

		public int js_receiveMail(String a, String b, Boolean c)
		{
			return 8;
		}

		public int js_receiveMail(String a, String b, Boolean c, Number d)
		{
			return 9;
		}

		public int js_receiveMail(String a, String b, Boolean c, Number d, Date e)
		{
			return 10;
		}

		public int js_receiveMail(String a, String b, Boolean c, Number d, Date e, String f)
		{
			return 11;
		}

		public int js_receiveMail(String a, String b, Boolean c, Number d, Date e, String[] f)
		{
			return 12;
		}


	}


}
