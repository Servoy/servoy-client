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

package com.servoy.j2db;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * @author jcompagner
 *
 */
public class SecurityHandlerTest
{
	@Test
	public void testCryptString() throws Exception
	{
		EncryptionHandler securityHandler = new EncryptionHandler();
		String crypted = securityHandler.encryptString("this is a test");
		String decrypted = securityHandler.decryptString(crypted);

		assertEquals("this is a test", decrypted);

		crypted = securityHandler.encryptScript("this is a test");
		decrypted = securityHandler.decryptScript(crypted);

		assertEquals("this is a test", decrypted);
	}

	@Test
	public void testCryptEmptyString() throws Exception
	{
		EncryptionHandler securityHandler = new EncryptionHandler();
		String crypted = securityHandler.encryptString("");

		String decrypted = securityHandler.decryptString(crypted);

		assertEquals("", decrypted);

		crypted = securityHandler.encryptScript("");

		decrypted = securityHandler.decryptScript(crypted);

		assertEquals("", decrypted);
	}

	@Test
	public void testCryptNullString() throws Exception
	{
		EncryptionHandler securityHandler = new EncryptionHandler();

		String crypted = securityHandler.encryptString(null);
		String decrypted = securityHandler.decryptString(crypted);

		assertEquals(null, decrypted);

		crypted = securityHandler.encryptScript(null);
		decrypted = securityHandler.decryptScript(crypted);

		assertEquals(null, decrypted);

	}

	@Test
	public void testCryptUrlString() throws Exception
	{
		EncryptionHandler securityHandler = new EncryptionHandler();
		String crypted = securityHandler.encryptString("http://test.com?test=test&a=1+2", true);
		String decrypted = securityHandler.decryptString(crypted);

		assertEquals("http://test.com?test=test&a=1+2", decrypted);

	}

	@Test
	public void testCryptWithOtherInstance() throws Exception
	{
		EncryptionHandler securityHandler = new EncryptionHandler();
		String crypted1 = securityHandler.encryptString("test");
		String cryptedScript1 = securityHandler.encryptScript("test");

		securityHandler = new EncryptionHandler();
		String crypted2 = securityHandler.encryptString("test");
		String cryptedScript2 = securityHandler.encryptScript("test");

		assertFalse(crypted1.equals(crypted2));

		assertFalse(cryptedScript1.equals(cryptedScript2));
	}


	@Test
	public void testCryptDecryptWithOtherInstance() throws Exception
	{
		EncryptionHandler securityHandler = new EncryptionHandler();
		String crypted = securityHandler.encryptString("test");

		securityHandler = new EncryptionHandler();
		String decrypted;
		try
		{
			decrypted = securityHandler.decryptString(crypted);
		}
		catch (Exception e)
		{
			decrypted = null;
		}
		assertFalse("test".equals(decrypted));
	}

	@Test
	public void testScriptAndStringCrypt() throws Exception
	{
		EncryptionHandler securityHandler = new EncryptionHandler();
		String cryptedString = securityHandler.encryptString("test");
		String cryptedScript = securityHandler.encryptScript("test");

		assertFalse(cryptedString.equals(cryptedScript));
	}

	@Test
	public void testScriptCryptWithStringDecrypt() throws Exception
	{
		EncryptionHandler securityHandler = new EncryptionHandler();
		String cryptedScript = securityHandler.encryptScript("test");
		String decrypted;
		try
		{
			decrypted = securityHandler.decryptString(cryptedScript);
		}
		catch (Exception e)
		{
			decrypted = null;
		}
		assertFalse("test".equals(decrypted));
	}

	@Test
	public void testStringCryptWithScriptDecrypt() throws Exception
	{
		EncryptionHandler securityHandler = new EncryptionHandler();
		String cryptedScript = securityHandler.encryptString("test");
		String decrypted;
		try
		{
			decrypted = securityHandler.decryptScript(cryptedScript);
		}
		catch (Exception e)
		{
			decrypted = null;
		}
		assertFalse("test".equals(decrypted));
	}

	@Test
	public void testSameInputProducesDifferentCiphertextsEachCall() throws Exception
	{
		EncryptionHandler securityHandler = new EncryptionHandler();
		String c1 = securityHandler.encryptString("test");
		String c2 = securityHandler.encryptString("test");
		assertFalse(c1.equals(c2), "encryptString must produce a unique ciphertext on each call (fresh IV)");

		String s1 = securityHandler.encryptScript("test");
		String s2 = securityHandler.encryptScript("test");
		assertFalse(s1.equals(s2), "encryptScript must produce a unique ciphertext on each call (fresh IV)");
	}

	@Test
	public void testSameInputUrlSafeProducesDifferentCiphertextsEachCall() throws Exception
	{
		EncryptionHandler securityHandler = new EncryptionHandler();
		String c1 = securityHandler.encryptString("http://test.com?a=1", true);
		String c2 = securityHandler.encryptString("http://test.com?a=1", true);
		assertFalse(c1.equals(c2), "encryptString (urlSafe) must produce a unique ciphertext on each call (fresh IV)");
	}
}
