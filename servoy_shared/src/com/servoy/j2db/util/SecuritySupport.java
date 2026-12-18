/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2010 Servoy BV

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
package com.servoy.j2db.util;

import java.io.InputStream;
import java.security.Key;
import java.security.KeyStore;
import java.util.Enumeration;

import javax.crypto.Cipher;
import javax.crypto.spec.DESedeKeySpec;
import javax.crypto.spec.SecretKeySpec;

import org.apache.commons.codec.binary.Base64;

public class SecuritySupport
{
	private static KeyStore passwordKeyStore;
	private static SecretKeySpec keySpec;

	public static Key getCryptKey() throws Exception
	{
		if (passwordKeyStore == null)
		{
			InputStream is = null;
			try
			{
				// this is not meant to be secure, its just a obscurity, its known that stuff
				// encrypted by this is just for prying eyes, not meant for absolute security
				is = SecuritySupport.class.getResourceAsStream("background.gif");
				passwordKeyStore = KeyStore.getInstance("JKS");
				passwordKeyStore.load(is, "passphrase".toCharArray());
				Enumeration e = passwordKeyStore.aliases();
				while (e.hasMoreElements())
				{
					String alias = (String)e.nextElement();
					if (passwordKeyStore.isKeyEntry(alias))
					{
						keySpec = new SecretKeySpec(new DESedeKeySpec(passwordKeyStore.getKey(alias, "passphrase".toCharArray()).getEncoded()).getKey(),
							"DESede");
						break;
					}
				}
			}
			finally
			{
				Utils.closeInputStream(is);
			}
		}

		return keySpec;
	}

	@SuppressWarnings("nls")
	public static String encrypt(String value) throws Exception
	{
		if (value == null) return value;
		Cipher cipher = Cipher.getInstance("DESede");
		cipher.init(Cipher.ENCRYPT_MODE, SecuritySupport.getCryptKey());
		return Utils.encodeBASE64(cipher.doFinal(value.getBytes()));
	}

	@SuppressWarnings("nls")
	public static String decrypt(String value) throws Exception
	{
		if (value == null) return value;
		Cipher cipher = Cipher.getInstance("DESede");
		cipher.init(Cipher.DECRYPT_MODE, SecuritySupport.getCryptKey());
		return new String(cipher.doFinal(Utils.decodeBASE64(value)));
	}

	@SuppressWarnings("nls")
	public static String encryptUrlSafe(String value) throws Exception
	{
		if (value == null) return value;
		Cipher cipher = Cipher.getInstance("DESede");
		cipher.init(Cipher.ENCRYPT_MODE, SecuritySupport.getCryptKey());
		return Base64.encodeBase64URLSafeString(cipher.doFinal(value.getBytes()));
	}

	public static void clearCryptKey()
	{
		passwordKeyStore = null;
		keySpec = null;
	}
}
