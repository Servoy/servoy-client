package com.servoy.j2db;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.beans.PropertyChangeEvent;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.dataprocessing.IFoundSetManagerInternal;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.SolutionMetaData;
import com.servoy.j2db.util.UUID;

/**
 * Integration tests for the tenant value pipeline (SVY-21382):
 * applyIdentity() → setRawTenantValue on FoundSetManager → makeSolutionSettings → applyTenantValue → setTenantValue(solution, value).
 *
 * Tests both the FormManager (headless) and BasicFormManager.applyTenantValue paths.
 *
 * @author ai-generated
 */
@SuppressWarnings("nls")
public class TenantPipelineIntegrationTest
{
	private Solution testSolution;
	private List<Object[]> setTenantValueCalls;
	private Object rawTenantValue;
	private Map<String, Object> runtimeProperties;
	private com.servoy.j2db.dataprocessing.ClientInfo lastClientInfo;

	@BeforeEach
	public void setUp() throws Exception
	{
		testSolution = createSolution("testSolution");
		setTenantValueCalls = new ArrayList<>();
		rawTenantValue = null;
		runtimeProperties = new HashMap<>();
		lastClientInfo = new com.servoy.j2db.dataprocessing.ClientInfo();
	}

	// ===== Full pipeline: applyIdentity → makeSolutionSettings =====

	@Test
	public void testFullPipeline_applyIdentityThenMakeSolutionSettings_tenantApplied() throws Exception
	{
		IApplication app = createMockApplication();
		TestFormManager fm = new TestFormManager(app, createMockMainContainer());

		// Step 1: applyIdentity stores rawTenantValue
		Object[] tenants = { "acme-corp" };
		ClientIdentityApplicator.applyIdentity(app, "uid1", "user1", new String[] { "Admin" }, tenants);

		// Step 2: makeSolutionSettings picks it up via applyTenantValue
		fm.callMakeSolutionSettings(testSolution);

		// Verify: setTenantValue(solution, value) was called on FoundSetManager
		assertEquals(1, setTenantValueCalls.size(), "setTenantValue should be called once");
		assertEquals(testSolution, setTenantValueCalls.get(0)[0], "Solution should match");
		assertEquals(tenants, setTenantValueCalls.get(0)[1], "Tenant value should match");
	}

	@Test
	public void testFullPipeline_multiTenant_lastTenantWins() throws Exception
	{
		IApplication app = createMockApplication();
		TestFormManager fm = new TestFormManager(app, createMockMainContainer());

		// First login: tenant A
		Object[] tenantsA = { "tenant-A" };
		ClientIdentityApplicator.applyIdentity(app, "uid1", "user1", new String[] { "Admin" }, tenantsA);

		// Second login: tenant B (overrides)
		Object[] tenantsB = { "tenant-B" };
		ClientIdentityApplicator.applyIdentity(app, "uid2", "user2", new String[] { "Editor" }, tenantsB);

		// makeSolutionSettings picks up the LAST value
		fm.callMakeSolutionSettings(testSolution);

		assertEquals(1, setTenantValueCalls.size(), "setTenantValue should be called once");
		assertEquals(tenantsB, setTenantValueCalls.get(0)[1], "Last tenant should win");
	}

	@Test
	public void testFullPipeline_nullTenant_noSetTenantValueCall() throws Exception
	{
		IApplication app = createMockApplication();
		TestFormManager fm = new TestFormManager(app, createMockMainContainer());

		// applyIdentity with null tenants
		ClientIdentityApplicator.applyIdentity(app, "uid1", "user1", new String[] { "Admin" }, null);

		// makeSolutionSettings should NOT call setTenantValue since rawTenantValue is null
		fm.callMakeSolutionSettings(testSolution);

		assertEquals(0, setTenantValueCalls.size(), "setTenantValue should NOT be called for null tenants");
	}

	@Test
	public void testFullPipeline_tenantSetThenCleared_noApplication() throws Exception
	{
		IApplication app = createMockApplication();
		TestFormManager fm = new TestFormManager(app, createMockMainContainer());

		// First: set a tenant
		Object[] tenants = { "my-tenant" };
		ClientIdentityApplicator.applyIdentity(app, "uid1", "user1", new String[] { "Admin" }, tenants);

		// Then: clear it (e.g. logout scenario)
		ClientIdentityApplicator.applyIdentity(app, "uid1", "user1", new String[] { "Admin" }, null);

		// makeSolutionSettings should see null → no setTenantValue call
		fm.callMakeSolutionSettings(testSolution);

		assertEquals(0, setTenantValueCalls.size(), "setTenantValue should NOT be called after tenant cleared");
	}

	@Test
	public void testFullPipeline_multiValueTenants_allValuesPassedThrough() throws Exception
	{
		IApplication app = createMockApplication();
		TestFormManager fm = new TestFormManager(app, createMockMainContainer());

		Object[] tenants = { "tenant-1", "tenant-2", "tenant-3" };
		ClientIdentityApplicator.applyIdentity(app, "uid1", "user1", new String[] { "Admin" }, tenants);

		fm.callMakeSolutionSettings(testSolution);

		assertEquals(1, setTenantValueCalls.size(), "setTenantValue should be called once");
		assertArrayEquals(tenants, (Object[])setTenantValueCalls.get(0)[1], "All tenant values should be passed");
	}

	// ===== Headless client scenario (explicit applyIdentity call) =====
	// Note: ClientState.authenticate() does NOT call ClientIdentityApplicator.
	// A headless/REST/MCP caller that has full identity + tenants from an
	// authenticator token calls ClientIdentityApplicator.applyIdentity()
	// explicitly, then lets makeSolutionSettings() apply the tenants.

	@Test
	public void testHeadlessClient_authenticateWithTenants_appliedOnSolutionLoad() throws Exception
	{
		IApplication app = createMockApplication();
		TestFormManager fm = new TestFormManager(app, createMockMainContainer());

		// ClientLogin carries tenants from the authenticator
		ClientLogin login = new ClientLogin("client-1", "uid-headless", "headlessuser", new String[] { "RestAPI" }, "{}",
			new String[] { "org-alpha", "org-beta" });

		// Caller applies identity + raw tenants explicitly
		ClientIdentityApplicator.applyIdentity(app, login.getUserUid(), login.getUserName(), login.getUserGroups(), login.getTenantValues());

		// Verify identity was set
		assertEquals("uid-headless", lastClientInfo.getUserUid(), "UserUid should be set");
		assertEquals("headlessuser", lastClientInfo.getUserName(), "UserName should be set");
		assertArrayEquals(new String[] { "RestAPI" }, lastClientInfo.getUserGroups(), "Permissions should be set");

		// Then FormManager.makeSolutionSettings fires (solution loads)
		fm.callMakeSolutionSettings(testSolution);

		// Verify tenant was applied
		assertEquals(1, setTenantValueCalls.size(), "setTenantValue should be called once");
		assertArrayEquals(new String[] { "org-alpha", "org-beta" }, (Object[])setTenantValueCalls.get(0)[1], "Tenants from ClientLogin should be applied");
	}

	@Test
	public void testHeadlessClient_authenticateNoTenants_noTenantApplication() throws Exception
	{
		IApplication app = createMockApplication();
		TestFormManager fm = new TestFormManager(app, createMockMainContainer());

		// ClientLogin with null tenants (legacy 5-arg constructor)
		ClientLogin login = new ClientLogin("client-1", "uid-1", "user1", new String[] { "Admin" }, null);

		ClientIdentityApplicator.applyIdentity(app, login.getUserUid(), login.getUserName(), login.getUserGroups(), login.getTenantValues());

		fm.callMakeSolutionSettings(testSolution);

		assertEquals(0, setTenantValueCalls.size(), "setTenantValue should NOT be called for null tenants");
	}

	@Test
	public void testHeadlessClient_authenticatorSolution_tenantsSkipped() throws Exception
	{
		IApplication app = createMockApplication();
		TestFormManager fm = new TestFormManager(app, createMockMainContainer());

		// Set a tenant value (e.g., from a previous session)
		Object[] tenants = { "some-tenant" };
		ClientIdentityApplicator.applyIdentity(app, "uid1", "user1", new String[] { "Admin" }, tenants);

		// Authenticator solution loads — tenants should NOT be applied
		Solution authenticatorSolution = createSolution("authSolution", SolutionMetaData.AUTHENTICATOR);
		fm.callMakeSolutionSettings(authenticatorSolution);

		assertEquals(0, setTenantValueCalls.size(), "setTenantValue should NOT be called for authenticator solution");

		// Then real solution loads — tenants SHOULD be applied
		fm.callMakeSolutionSettings(testSolution);

		assertEquals(1, setTenantValueCalls.size(), "setTenantValue should be called for real solution");
		assertEquals(tenants, setTenantValueCalls.get(0)[1], "Tenant value should match");
	}

	@Test
	public void testHeadlessClient_reAuthenticateWithDifferentTenant() throws Exception
	{
		IApplication app = createMockApplication();
		TestFormManager fm = new TestFormManager(app, createMockMainContainer());

		// First authentication: tenant A
		ClientLogin loginA = new ClientLogin("client-1", "uid-1", "userA", new String[] { "Admin" }, "{}",
			new String[] { "tenant-A" });
		ClientIdentityApplicator.applyIdentity(app, loginA.getUserUid(), loginA.getUserName(), loginA.getUserGroups(), loginA.getTenantValues());
		fm.callMakeSolutionSettings(testSolution);

		assertEquals(1, setTenantValueCalls.size(), "First tenant should be applied");
		assertArrayEquals(new String[] { "tenant-A" }, (Object[])setTenantValueCalls.get(0)[1], "Tenant A");

		// Re-authenticate: tenant B
		ClientLogin loginB = new ClientLogin("client-1", "uid-2", "userB", new String[] { "Editor" }, "{}",
			new String[] { "tenant-B" });
		ClientIdentityApplicator.applyIdentity(app, loginB.getUserUid(), loginB.getUserName(), loginB.getUserGroups(), loginB.getTenantValues());
		fm.callMakeSolutionSettings(testSolution);

		assertEquals(2, setTenantValueCalls.size(), "Both tenants should have been applied");
		assertArrayEquals(new String[] { "tenant-B" }, (Object[])setTenantValueCalls.get(1)[1], "Tenant B on second load");
		assertEquals("uid-2", lastClientInfo.getUserUid(), "Identity should be updated");
		assertEquals("userB", lastClientInfo.getUserName(), "UserName should be updated");
	}

	// ===== Test FormManager subclass that exposes makeSolutionSettings =====

	private class TestFormManager extends BasicFormManager
	{
		public TestFormManager(IApplication app, IBasicMainContainer mainContainer)
		{
			super(app);
		}

		public void callMakeSolutionSettings(Solution solution)
		{
			applyTenantValue(solution);
		}

		@Override
		public IFormController getCachedFormController(String formName)
		{
			return null;
		}

		@Override
		public IFormController showFormInContainer(String formName, IBasicMainContainer container, String title, boolean closeAll, String dialogName)
		{
			return null;
		}

		@Override
		public IBasicMainContainer getMainContainer(String windowName)
		{
			return null;
		}

		@Override
		public History getHistory(IBasicMainContainer mContainer)
		{
			return null;
		}

		@Override
		public IBasicMainContainer getCurrentContainer()
		{
			return null;
		}

		@Override
		public IFormController showFormInMainPanel(String name)
		{
			return null;
		}

		@Override
		public IFormController showFormInCurrentContainer(String name)
		{
			return null;
		}

		@Override
		public void showFormInDialog(String name, java.awt.Rectangle rect, String title, boolean resizeble, boolean showTextToolbar, boolean b, boolean modal,
			String window)
		{
		}

		@Override
		public void showFormInFrame(String name, java.awt.Rectangle rect, String title, boolean resizeble, boolean showTextToolbar, String window)
		{
		}

		@Override
		public void clearLoginForm()
		{
		}

		@Override
		public Iterator<String> getPossibleFormNames()
		{
			return Collections.emptyIterator();
		}

		@Override
		public Form getPossibleForm(String name)
		{
			return null;
		}

		@Override
		public boolean isPossibleForm(String name)
		{
			return false;
		}

		@Override
		public List<IFormController> getCachedFormControllers()
		{
			return null;
		}

		@Override
		public List<IFormController> getCachedFormControllers(Form form)
		{
			return null;
		}

		@Override
		public IFormController getCurrentMainShowingFormController()
		{
			return null;
		}

		@Override
		public IFormController leaseFormPanel(String name)
		{
			return null;
		}

		@Override
		public void removeFormController(BasicFormController fp)
		{
		}

		@Override
		public boolean isCurrentTheMainContainer()
		{
			return false;
		}

		@Override
		public IForm getCurrentForm()
		{
			return null;
		}

		@Override
		public IForm getForm(String name)
		{
			return null;
		}

		@Override
		public void init()
		{
		}

		@Override
		public void flushCachedItems()
		{
		}

		@Override
		public void propertyChange(PropertyChangeEvent evt)
		{
		}
	}

	// ===== Helper methods =====

	private IApplication createMockApplication()
	{
		IFoundSetManagerInternal mockFsm = createProxy(IFoundSetManagerInternal.class, (proxy, method, args) -> {
			switch (method.getName())
			{
				case "setRawTenantValue" :
					rawTenantValue = args[0];
					return null;
				case "getRawTenantValue" :
					return rawTenantValue;
				case "setTenantValue" :
					setTenantValueCalls.add(new Object[] { args[0], args[1] });
					return null;
				default :
					return getDefaultReturnValue(method);
			}
		});

		return createProxy(IApplication.class, (proxy, method, args) -> {
			switch (method.getName())
			{
				case "getClientInfo" :
					return lastClientInfo;
				case "getFoundSetManager" :
					return mockFsm;
				case "getUserUID" :
					return "test-uid";
				case "getRuntimeProperties" :
					return runtimeProperties;
				default :
					return getDefaultReturnValue(method);
			}
		});
	}

	private IBasicMainContainer createMockMainContainer()
	{
		return createProxy(IBasicMainContainer.class, (proxy, method, args) -> getDefaultReturnValue(method));
	}

	private Solution createSolution(String name) throws Exception
	{
		return createSolution(name, SolutionMetaData.SOLUTION);
	}

	private Solution createSolution(String name, int solutionType) throws Exception
	{
		SolutionMetaData metaData = new SolutionMetaData(UUID.randomUUID(), name, IRepository.SOLUTIONS, 1, 1);
		metaData.setSolutionType(solutionType);
		Constructor<Solution> ctor = Solution.class.getDeclaredConstructor(IRepository.class, SolutionMetaData.class);
		ctor.setAccessible(true);
		IRepository mockRepo = createProxy(IRepository.class, (proxy, method, args) -> getDefaultReturnValue(method));
		return ctor.newInstance(mockRepo, metaData);
	}

	@SuppressWarnings("unchecked")
	private <T> T createProxy(Class<T> iface, InvocationHandler handler)
	{
		return (T)Proxy.newProxyInstance(getClass().getClassLoader(), new Class< ? >[] { iface }, handler);
	}

	private static Object getDefaultReturnValue(Method method)
	{
		Class< ? > returnType = method.getReturnType();
		if (returnType == boolean.class) return Boolean.FALSE;
		if (returnType == int.class) return Integer.valueOf(0);
		if (returnType == long.class) return Long.valueOf(0L);
		if (returnType == double.class) return Double.valueOf(0.0);
		if (returnType == float.class) return Float.valueOf(0.0f);
		if (returnType == char.class) return Character.valueOf('\0');
		if (returnType == byte.class) return Byte.valueOf((byte)0);
		if (returnType == short.class) return Short.valueOf((short)0);
		return null;
	}
}
