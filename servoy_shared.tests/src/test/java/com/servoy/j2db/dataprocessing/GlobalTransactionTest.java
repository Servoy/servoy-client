/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2026 Servoy BV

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

package com.servoy.j2db.dataprocessing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.persistence.ITransactable;

/**
 * A {@link GlobalTransaction}: one database transaction per server, started on
 * first use; commit and rollback end all of them and tell the transaction end
 * listeners once; a commit that fails is rolled back.
 */
@SuppressWarnings("nls")
class GlobalTransactionTest {
	private IDataServer dataServer;
	private GlobalTransaction transaction;
	private final List<String> ended = new ArrayList<>();

	@BeforeEach
	void setUp() throws Exception {
		dataServer = mock(IDataServer.class);
		when(dataServer.startTransaction("client", "crm")).thenReturn("tid-crm");
		when(dataServer.startTransaction("client", "sales")).thenReturn("tid-sales");
		transaction = new GlobalTransaction(dataServer, "client");
	}

	private ITransactable listener(String name) {
		return new ITransactable() {
			public void processPostCommit() {
				ended.add(name + " committed");
			}

			public void processPostRollBack() {
				ended.add(name + " rolled back");
			}
		};
	}

	@Test
	void eachServerGetsOneTransaction() throws Exception {
		assertEquals("tid-crm", transaction.getTransactionID("crm"));
		assertEquals("tid-crm", transaction.getTransactionID("crm"));
		assertEquals("tid-sales", transaction.getTransactionID("sales"));
		verify(dataServer, times(1)).startTransaction("client", "crm");
	}

	@Test
	void aCommitEndsAllTransactionsAndTellsTheListeners() throws Exception {
		transaction.getTransactionID("crm");
		transaction.getTransactionID("sales");
		ITransactable first = listener("first");
		transaction.addTransactionEndListener(first);
		transaction.addTransactionEndListener(first);
		transaction.addTransactionEndListener(listener("second"));

		assertNull(transaction.commit(true), "nothing to refresh");
		verify(dataServer).endTransactions(eq("client"), any(String[].class), eq(true));
		assertEquals(List.of("first committed", "second committed"), ended, "each listener once");
	}

	@Test
	void aRemovedListenerIsNotTold() throws Exception {
		ITransactable removed = listener("removed");
		transaction.addTransactionEndListener(removed);
		transaction.removeTransactionEndListener(removed);
		transaction.rollback(false, true);
		assertTrue(ended.isEmpty());
		verify(dataServer).endTransactions(eq("client"), any(String[].class), eq(false));
	}

	@Test
	void aFailedCommitIsRolledBack() throws Exception
	{
		transaction.getTransactionID("crm");
		transaction.addTransactionEndListener(listener("only"));
		doThrow(new RuntimeException("db down")).when(dataServer).endTransactions(eq("client"), any(String[].class), eq(true));

		assertEquals(List.of(), List.copyOf(transaction.commit(true)), "no records to read again");
		assertEquals(List.of("only rolled back"), ended);
	}
}
