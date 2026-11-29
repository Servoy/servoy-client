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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

import com.servoy.j2db.util.CryptUtils;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * @author jcompagner
 */
public class CryptUtilsTest
{
	private static final String PASSWORD = "my-solution-password";
	private static final String PLAINTEXT = "This is the solution content to protect.";

	@Test
	public void testNewFormatRoundTrip() throws Exception
	{
		byte[] plain = PLAINTEXT.getBytes(StandardCharsets.UTF_8);
		ByteArrayOutputStream encrypted = new ByteArrayOutputStream();
		CryptUtils.fileEncryption(new ByteArrayInputStream(plain), encrypted, PASSWORD);

		File tmp = writeToTempFile(encrypted.toByteArray());
		File decrypted = CryptUtils.fileDecryption(tmp, PASSWORD);
		assertNotNull(decrypted);

		byte[] result = java.nio.file.Files.readAllBytes(decrypted.toPath());
		assertEquals(PLAINTEXT, new String(result, StandardCharsets.UTF_8));
	}

	@Test
	public void testNewFormatSameInputProducesDifferentCiphertexts() throws Exception
	{
		byte[] plain = PLAINTEXT.getBytes(StandardCharsets.UTF_8);

		ByteArrayOutputStream out1 = new ByteArrayOutputStream();
		ByteArrayOutputStream out2 = new ByteArrayOutputStream();
		CryptUtils.fileEncryption(new ByteArrayInputStream(plain), out1, PASSWORD);
		CryptUtils.fileEncryption(new ByteArrayInputStream(plain), out2, PASSWORD);

		assertFalse(java.util.Arrays.equals(out1.toByteArray(), out2.toByteArray()),
			"Each encryption call must produce a unique ciphertext (fresh salt+IV)");
	}

	@Test
	public void testWrongPasswordFailsDecryption() throws Exception
	{
		byte[] plain = PLAINTEXT.getBytes(StandardCharsets.UTF_8);
		ByteArrayOutputStream encrypted = new ByteArrayOutputStream();
		CryptUtils.fileEncryption(new ByteArrayInputStream(plain), encrypted, PASSWORD);

		File tmp = writeToTempFile(encrypted.toByteArray());
		File decrypted = CryptUtils.fileDecryption(tmp, "wrong-password");
		// fileDecryption returns null on error (GCM auth tag mismatch)
		assertNull(decrypted);
	}

	@Test
	public void testLegacyFormatBackwardCompatibility() throws Exception
	{
		// Encrypt using the old MD5+AES-ECB path (createCipher) and verify
		// that fileDecryption still decrypts it correctly via the legacy fallback.
		byte[] plain = PLAINTEXT.getBytes(StandardCharsets.UTF_8);
		javax.crypto.Cipher cipher = CryptUtils.createCipher(PASSWORD, javax.crypto.Cipher.ENCRYPT_MODE);
		byte[] legacyCiphertext = cipher.doFinal(plain);

		File tmp = writeToTempFile(legacyCiphertext);
		File decrypted = CryptUtils.fileDecryption(tmp, PASSWORD);
		assertNotNull(decrypted, "Legacy-format file must still decrypt successfully");

		byte[] result = java.nio.file.Files.readAllBytes(decrypted.toPath());
		assertEquals(PLAINTEXT, new String(result, StandardCharsets.UTF_8));
	}

	@Test
	public void testEmptyContentRoundTrip() throws Exception
	{
		ByteArrayOutputStream encrypted = new ByteArrayOutputStream();
		CryptUtils.fileEncryption(new ByteArrayInputStream(new byte[0]), encrypted, PASSWORD);

		File tmp = writeToTempFile(encrypted.toByteArray());
		File decrypted = CryptUtils.fileDecryption(tmp, PASSWORD);
		assertNotNull(decrypted);
		assertEquals(0, decrypted.length());
	}

	@Test
	public void testNewEncryptingStreamRoundTrip() throws Exception
	{
		// Mirrors the caller pattern:  try (OutputStream cos = CryptUtils.newEncryptingStream(dest, pwd)) { cos.write(...); }
		ByteArrayOutputStream dest = new ByteArrayOutputStream();
		try (java.io.OutputStream cos = CryptUtils.newEncryptingStream(dest, PASSWORD))
		{
			cos.write(PLAINTEXT.getBytes(StandardCharsets.UTF_8));
		}

		File tmp = writeToTempFile(dest.toByteArray());
		File decrypted = CryptUtils.fileDecryption(tmp, PASSWORD);
		assertNotNull(decrypted);
		assertEquals(PLAINTEXT, new String(java.nio.file.Files.readAllBytes(decrypted.toPath()), StandardCharsets.UTF_8));
	}

	@Test
	public void testNewEncryptingStreamProducesUniqueOutput() throws Exception
	{
		ByteArrayOutputStream dest1 = new ByteArrayOutputStream();
		ByteArrayOutputStream dest2 = new ByteArrayOutputStream();
		try (java.io.OutputStream cos = CryptUtils.newEncryptingStream(dest1, PASSWORD))
		{
			cos.write(PLAINTEXT.getBytes(StandardCharsets.UTF_8));
		}
		try (java.io.OutputStream cos = CryptUtils.newEncryptingStream(dest2, PASSWORD))
		{
			cos.write(PLAINTEXT.getBytes(StandardCharsets.UTF_8));
		}
		assertFalse(java.util.Arrays.equals(dest1.toByteArray(), dest2.toByteArray()),
			"Each newEncryptingStream call must produce unique output (fresh salt+IV)");
	}

	private static File writeToTempFile(byte[] data) throws Exception
	{
		File tmp = File.createTempFile("cryptutils-test", ".bin");
		tmp.deleteOnExit();
		try (FileOutputStream fos = new FileOutputStream(tmp))
		{
			fos.write(data);
		}
		return tmp;
	}
}
