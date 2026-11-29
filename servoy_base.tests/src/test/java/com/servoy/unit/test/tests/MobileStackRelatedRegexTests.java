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

package com.servoy.unit.test.tests;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.servoy.base.nongwt.test.LineMapper;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class MobileStackRelatedRegexTests
{

//  Chrome:
	//[Error: function testRoundingFailure1() {
	//testRoundingFailure2();
	//}
	//at Error.JsUnitError (<anonymous>:94:13)
	//at Error.AssertionFailedError (<anonymous>:46:17)
	//at Assert_fail [as fail] (<anonymous>:690:15)
	//at http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885551609.js:842:11
	//at fffggg (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885551609.js:843:6)
	//at Object.scopes_sNS_globals_sNS_testRoundingFailure2 (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885551609.js:845:2)
	//at Object.wrapper [as testRoundingFailure2] (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/servoy_utils_1380885551609.js:26:17)
	//at Assert.TestClass0_testRoundingFailure2 [as testRoundingFailure2] (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/testSuite_generatedCode_1380885551609.js:6:76)
	//at Assert.TestCase_runTest [as runTest] (<anonymous>:804:16)
	//at Assert.TestCase_runBare [as runBare] (<anonymous>:785:14)]

//  FF: [JsUnitError@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:93
	//AssertionFailedError@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:45
	//Assert_fail@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:690
	//_ServoyInit_.scopes.globals._sv_init/scopes_sNS_globals_sNS_testRoundingFailure2/fffggg/<@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885620865.js:842
	//fffggg@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885620865.js:841
	//scopes_sNS_globals_sNS_testRoundingFailure2@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885620865.js:845
	//_ServoyUtils_.wrapFunction/wrapper@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/servoy_utils_1380885620865.js:26
	//TestClass5_testRoundingFailure2@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/testSuite_generatedCode_1380885620865.js:6
	//TestCase_runTest@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:803
	//TestCase_runBare@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:784
	//TestResult_run/OnTheFly.prototype.protect@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:383
	//TestResult_runProtected@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:406
	//TestResult_run@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:387
	//TestCase_run@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:773
	//TestSuite_runTest@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:1009
	//TestSuite_run@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:990
	//TestSuite_runTest@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:1009
	//TestSuite_run@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:990
	//TestSuite_runTest@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:1009
	//TestSuite_run@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:990
	//@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:5
	//startTestSuiteInternal@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:5
	//$startTestSuiteInternal@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/DC628101FE7803D716A876FD10AA5DC8.cache.html:33215
	//$startSuite@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/DC628101FE7803D716A876FD10AA5DC8.cache.html:33210
	//run_4@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/DC628101FE7803D716A876FD10AA5DC8.cache.html:33294
	//$runSafe@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/DC628101FE7803D716A876FD10AA5DC8.cache.html:33381
	//$onSuccess_3@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/DC628101FE7803D716A876FD10AA5DC8.cache.html:33268
	//onSuccess_6@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/DC628101FE7803D716A876FD10AA5DC8.cache.html:33282
	//onResponseReceived@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/DC628101FE7803D716A876FD10AA5DC8.cache.html:8922
	//$fireOnResponseReceived@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/DC628101FE7803D716A876FD10AA5DC8.cache.html:3881
	//onReadyStateChange@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/DC628101FE7803D716A876FD10AA5DC8.cache.html:4061
	//this$static.onreadystatechange<@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/DC628101FE7803D716A876FD10AA5DC8.cache.html:10192
	//apply@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/DC628101FE7803D716A876FD10AA5DC8.cache.html:2229
	//entry0@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/DC628101FE7803D716A876FD10AA5DC8.cache.html:2267
	//@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/DC628101FE7803D716A876FD10AA5DC8.cache.html:2252
	//]

//  IE:
	//	[AssertionFailedError: function testRoundingFailure1() {
	//testRoundingFailure2();
	//}
	//at Assert_fail (Unknown script code:692:5)
	//at Anonymous function (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885741811.js:842:4)
	//at fffggg (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885741811.js:841:4)
	//at scopes_sNS_globals_sNS_testRoundingFailure2 (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885741811.js:845:2)
	//at wrapper (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/servoy_utils_1380885741811.js:26:5)
	//at TestClass13_testRoundingFailure2 (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/testSuite_generatedCode_1380885741811.js:6:62)
	//at TestCase_runTest (Unknown script code:804:9)
	//at TestCase_runBare (Unknown script code:785:9)
	//at protect (Unknown script code:384:47)
	//at TestResult_runProtected (Unknown script code:407:9)]

//	public void testBrowserGeneratedStackLineRegex()
//	{
//		System.err.println("x: " + X.DETAILED_STACK_LINE_PARSER);
//		System.err.println("TestSuiteController: " + TestSuiteController.DETAILED_STACK_LINE_PARSER);
//		// Chrome
//		checkMatches(X.DETAILED_STACK_LINE_PARSER, "at http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885551609.js:842:11",
//			"" + 842);
//		checkMatches(X.DETAILED_STACK_LINE_PARSER,
//			"at fffggg (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885551609.js:843:6)", "" + 843);
//		checkMatches(X.DETAILED_STACK_LINE_PARSER,
//			"at Object.scopes_sNS_globals_sNS_testRoundingFailure2 (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885551609.js:845:2)",
//			"" + 845);
//
//		checkNoMatch(X.DETAILED_STACK_LINE_PARSER,
//			"at Assert.TestClass0_testRoundingFailure2 [as testRoundingFailure2] (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/testSuite_generatedCode_1380885551609.js:6:76)");
//		checkNoMatch(X.DETAILED_STACK_LINE_PARSER,
//			"at Object.wrapper [as testRoundingFailure2] (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/servoy_utils_1380885551609.js:26:17)");
//		checkNoMatch(X.DETAILED_STACK_LINE_PARSER, "at Error.JsUnitError (<anonymous>:94:13)");
//		checkNoMatch(X.DETAILED_STACK_LINE_PARSER, "Error: function testRoundingFailure1() {");
//		checkNoMatch(X.DETAILED_STACK_LINE_PARSER, "at Error.AssertionFailedError (<anonymous>:46:17)");
//		checkNoMatch(X.DETAILED_STACK_LINE_PARSER, "at Assert_fail [as fail] (<anonymous>:690:15)");
//		checkNoMatch(X.DETAILED_STACK_LINE_PARSER, "at Assert.TestCase_runTest [as runTest] (<anonymous>:804:16)");
//
//		// FF
//		checkMatches(X.DETAILED_STACK_LINE_PARSER,
//			"_ServoyInit_.scopes.globals._sv_init/scopes_sNS_globals_sNS_testRoundingFailure2/fffggg/<@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885620865.js:842",
//			"" + 842);
//		checkMatches(X.DETAILED_STACK_LINE_PARSER, "fffggg@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885620865.js:841",
//			"" + 841);
//		checkMatches(X.DETAILED_STACK_LINE_PARSER,
//			"scopes_sNS_globals_sNS_testRoundingFailure2@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885620865.js:845",
//			"" + 845);
//
//		checkNoMatch(X.DETAILED_STACK_LINE_PARSER,
//			"JsUnitError@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:93");
//		checkNoMatch(X.DETAILED_STACK_LINE_PARSER,
//			"AssertionFailedError@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:45");
//		checkNoMatch(X.DETAILED_STACK_LINE_PARSER,
//			"Assert_fail@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:690");
//		checkNoMatch(X.DETAILED_STACK_LINE_PARSER,
//			"_ServoyUtils_.wrapFunction/wrapper@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/servoy_utils_1380885620865.js:26");
//		checkNoMatch(X.DETAILED_STACK_LINE_PARSER,
//			"TestResult_runProtected@http://localhost:8080/servoy_sample_mobile_TEST/index.html?log_level=DEBUG&noinitsmc=true&bid=2&nodebug=true#page1:406");
//		checkNoMatch(X.DETAILED_STACK_LINE_PARSER,
//			"$fireOnResponseReceived@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/DC628101FE7803D716A876FD10AA5DC8.cache.html:3881");
//		checkNoMatch(X.DETAILED_STACK_LINE_PARSER, "");
//
//		// IE
//		checkMatches(X.DETAILED_STACK_LINE_PARSER,
//			"at Anonymous function (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885741811.js:842:4)", "" + 842);
//		checkMatches(X.DETAILED_STACK_LINE_PARSER,
//			"at fffggg (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885741811.js:841:4)", "" + 841);
//		checkMatches(X.DETAILED_STACK_LINE_PARSER,
//			"at scopes_sNS_globals_sNS_testRoundingFailure2 (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885741811.js:845:2)",
//			"" + 845);
//
//		checkNoMatch(X.DETAILED_STACK_LINE_PARSER, "AssertionFailedError: function testRoundingFailure1() {");
//		checkNoMatch(X.DETAILED_STACK_LINE_PARSER, "at Assert_fail (Unknown script code:692:5)");
//		checkNoMatch(X.DETAILED_STACK_LINE_PARSER, "at protect (Unknown script code:384:47)");
//		checkNoMatch(X.DETAILED_STACK_LINE_PARSER,
//			"at TestClass13_testRoundingFailure2 (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/testSuite_generatedCode_1380885741811.js:6:62)");
//	}

//	public void testBrowserGeneratedStackFunctionNameRegex()
//	{
//		// Chrome
//		checkMatches(X.DETAILED_STACK_FUNCTION_NAME_PARSER,
//			"at fffggg (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885551609.js:843:6)", null, "fffggg");
//		checkMatches(X.DETAILED_STACK_FUNCTION_NAME_PARSER,
//			"at Object.scopes_sNS_globals_sNS_testRoundingFailure2 (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885551609.js:845:2)",
//			null, "scopes_sNS_globals_sNS_testRoundingFailure2");
//
//		checkNoMatch(X.DETAILED_STACK_FUNCTION_NAME_PARSER,
//			"at http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885551609.js:842:11");
//
//		// FF
//		checkMatches(X.DETAILED_STACK_FUNCTION_NAME_PARSER,
//			"fffggg@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885620865.js:841", "fffggg");
//		checkMatches(X.DETAILED_STACK_FUNCTION_NAME_PARSER,
//			"scopes_sNS_globals_sNS_testRoundingFailure2@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885620865.js:845",
//			"scopes_sNS_globals_sNS_testRoundingFailure2");
//
//		checkNoMatch(X.DETAILED_STACK_FUNCTION_NAME_PARSER,
//			"_ServoyInit_.scopes.globals._sv_init/scopes_sNS_globals_sNS_testRoundingFailure2/fffggg/<@http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885620865.js:842");
//
//		// IE
//		checkMatches(X.DETAILED_STACK_FUNCTION_NAME_PARSER,
//			"at fffggg (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885741811.js:841:4)", null, "fffggg");
//		checkMatches(X.DETAILED_STACK_FUNCTION_NAME_PARSER,
//			"at scopes_sNS_globals_sNS_testRoundingFailure2 (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885741811.js:845:2)",
//			null, "scopes_sNS_globals_sNS_testRoundingFailure2");
//		checkMatches(X.DETAILED_STACK_FUNCTION_NAME_PARSER,
//			"at Anonymous function (http://localhost:8080/servoy_sample_mobile_TEST/mobiletestclient/solution_1380885741811.js:842:4)", null,
//			"Anonymous function");
//
//		checkNoMatch(X.DETAILED_STACK_FUNCTION_NAME_PARSER, "AssertionFailedError: function testRoundingFailure1() {");
//	}

	@Test
	public void testLineMapperRegex()
	{
		checkMatches(Y.HYBUGGER_LINE_EXTRACT_REGEX, "JsHybugger.track('http://127.0.0.1:8080/servoy_sample_mobile/forms/companies.js', 28, false);", "" + 28);

		checkNoMatch(Y.HYBUGGER_LINE_EXTRACT_REGEX,
			"JsHybugger.pushStack(this, jsHyBuggerEvalFunc, 'y', 'miiau', 'http://127.0.0.1:8080/servoy_sample_mobile/forms/companies.js', 25);");
	}

	@Test
	public void testIdeStackLineRegex()
	{
		checkMatches(Y.HYBUGGER_LINE_EXTRACT_REGEX, "JsHybugger.track('http://127.0.0.1:8080/servoy_sample_mobile/forms/companies.js', 28, false);", "" + 28);

		checkNoMatch(Y.HYBUGGER_LINE_EXTRACT_REGEX,
			"JsHybugger.pushStack(this, jsHyBuggerEvalFunc, 'y', 'miiau', 'http://127.0.0.1:8080/servoy_sample_mobile/forms/companies.js', 25);");
	}


	private void checkMatches(Pattern pattern, String string, String... captured)
	{
		Matcher m = pattern.matcher(string);
		assertTrue(m.matches());
		for (int i = 0; i < captured.length; i++)
		{
			assertEquals(captured[i], m.group(i + 1));
		}
	}

	private void checkNoMatch(Pattern pattern, String string)
	{
		Matcher m = pattern.matcher(string);
		assertFalse(m.matches());
	}

//	private static class X extends TestSuiteController
//	{
//		public static final Pattern DETAILED_STACK_LINE_PARSER = Pattern.compile(".*solution_\\d+\\.js:(\\d+).*");
//		public static final Pattern DETAILED_STACK_FUNCTION_NAME_PARSER = Pattern.compile("(?:([^/]*)\\@.*)|(?:at (?:Object\\.)?(.*) \\(.*)");
//	}

	private static class Y extends LineMapper
	{
		private static final Pattern HYBUGGER_LINE_EXTRACT_REGEX = LineMapper.HYBUGGER_LINE_EXTRACT_REGEX;
	}

// JSUnitTestRunnerUI has dependencies to eclipse target platform; this should be added in an "eclipse junit test plugin"
//	private static class Z extends JSUnitTestRunnerUI
//	{
//		public Z(JSUnitTestingEngine testingEngine, IScriptProject project)
//		{
//			super(testingEngine, project);
//		}
//
//		private static final Pattern MOBILE_STACK_FRAME_PATTERN = JSUnitTestRunnerUI.MOBILE_STACK_FRAME_PATTERN;
//	}

}
