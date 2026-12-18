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

package com.servoy.j2db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Dimension;
import java.awt.Point;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.ISolutionSecurityManager.SecurityAccessInfo;
import com.servoy.j2db.ISolutionSecurityManager.TableAndFormSecurityAccessInfo;
import com.servoy.j2db.persistence.DummyValidator;
import com.servoy.j2db.persistence.Field;
import com.servoy.j2db.persistence.FlattenedForm;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IPersist;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IServer;
import com.servoy.j2db.persistence.Portal;
import com.servoy.j2db.persistence.ServerProxy;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.testutils.InMemRepository;
import com.servoy.j2db.util.PersistIdentifier;

/**
 * More of a {@link FlattenedSolution} over a solution and its module: a
 * flattened form is made for a form of the solution or a module, and refused
 * for a form it does not have; the server proxies of the modules are combined
 * into those of the solution; the security of an element of a portal is that of
 * its portal; all objects of the solution and its modules are listed; and the
 * server of a datasource is that of its server name or the in memory server.
 */
@SuppressWarnings("nls")
class FlattenedSolutionFormsAndServersTest {
	private Solution main;
	private Solution module;
	private Form orders;
	private Form lines;
	private IServer crm;
	private IServer inMem;

	@BeforeEach
	void setUp() throws Exception {
		main = InMemRepository.newSolution("crm");
		module = InMemRepository.newSolution("common");
		main.setModulesNames("common");
		orders = main.createNewForm(DummyValidator.INSTANCE, null, "orders", null, false, new Dimension(100, 100));
		lines = module.createNewForm(DummyValidator.INSTANCE, null, "lines", null, false, new Dimension(100, 100));
		crm = mock(IServer.class);
		when(crm.getName()).thenReturn("crm");
		inMem = mock(IServer.class);
		when(inMem.getName()).thenReturn(IServer.INMEM_SERVER);
		main.getServerProxies().put("crm", new ServerProxy(crm));
		module.getServerProxies().put(IServer.INMEM_SERVER, new ServerProxy(inMem));
		module.getServerProxies().put("crm", new ServerProxy(crm));
	}

	private FlattenedSolution flattened() throws Exception {
		return new FlattenedSolution() {
			{
				setSolutionAndModules("crm", new Solution[] { main, module });
			}
		};
	}

	@Test
	void aFlattenedFormIsMadeForAFormOfTheSolutionOrAModule() throws Exception {
		FlattenedSolution flattened = flattened();
		FlattenedForm ofSolution = flattened.createFlattenedForm(orders);
		assertSame(orders, ofSolution.getForm());
		FlattenedForm ofModule = flattened.createFlattenedForm(lines);
		assertSame(lines, ofModule.getForm());
	}

	@Test
	void aFormThatIsNotInTheSolutionIsRefused() throws Exception {
		Form elsewhere = InMemRepository.newSolution("other").createNewForm(DummyValidator.INSTANCE, null, "elsewhere",
				null, false, new Dimension(10, 10));
		RuntimeException refused = assertThrows(RuntimeException.class,
				() -> flattened().createFlattenedForm(elsewhere));
		assertTrue(refused.getMessage().startsWith("Cannot find form "), refused.getMessage());
	}

	@Test
	void theServerProxiesOfTheModulesAreCombinedIntoThoseOfTheSolution() throws Exception {
		flattened();
		assertTrue(main.getServerProxies().containsKey(IServer.INMEM_SERVER), "a server only the module has is added");
		assertInstanceOf(ServerProxy.class, main.getServerProxies().get("crm"));
	}

	@Test
	void theServerOfADatasourceIsThatOfItsServerNameOrTheInMemoryServer() throws Exception {
		FlattenedSolution flattened = flattened();
		assertSame(main.getServerProxies().get("crm"), flattened.getServer("db:/crm/orders"));
		assertSame(main.getServerProxies().get(IServer.INMEM_SERVER), flattened.getServer("mem:items"));
		assertNull(flattened.getServer("not a datasource"));
	}

	@Test
	void theSecurityOfAnElementOfAPortalIsThatOfItsPortal() throws Exception {
		Portal portal = orders.createNewPortal("portal", new Point(0, 0));
		Field inPortal = portal.createNewField(new Point(0, 0));
		Field onForm = orders.createNewField(new Point(10, 10));
		FlattenedSolution flattened = flattened();
		assertEquals(-1, flattened.getFormSecurityAccess(inPortal, 0), "no security loaded");
		Map<String, Integer> forms = new HashMap<>();
		forms.put(PersistIdentifier.fromPersist(portal).toJSONString(), Integer.valueOf(IRepository.VIEWABLE));
		flattened.addSecurityAccess(new TableAndFormSecurityAccessInfo(
				new SecurityAccessInfo(new HashMap<>(), Set.of()), new SecurityAccessInfo(forms, Set.of())), false);
		assertEquals(IRepository.VIEWABLE, flattened.getFormSecurityAccess(inPortal, IRepository.IMPLICIT_FORM_ACCESS));
		assertEquals(IRepository.IMPLICIT_FORM_ACCESS,
				flattened.getFormSecurityAccess(onForm, IRepository.IMPLICIT_FORM_ACCESS),
				"not configured: the implicit access");
	}

	@Test
	void allObjectsOfTheSolutionAndItsModulesAreListed() throws Exception {
		FlattenedSolution flattened = flattened();
		List<IPersist> all = flattened.getAllObjectsAsList();
		assertTrue(all.contains(orders) && all.contains(lines), all.toString());
		assertSame(all, flattened.getAllObjectsAsList(), "cached");
		assertTrue(new FlattenedSolution().getAllObjectsAsList().isEmpty(), "no solution");
	}
}
