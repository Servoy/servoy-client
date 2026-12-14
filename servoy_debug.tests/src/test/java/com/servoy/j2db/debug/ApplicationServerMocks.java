package com.servoy.j2db.debug;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import org.mockito.MockedStatic;

import com.servoy.j2db.dataprocessing.IClientHost;
import com.servoy.j2db.plugins.IPluginManagerInternal;
import com.servoy.j2db.server.shared.ApplicationServerRegistry;
import com.servoy.j2db.server.shared.IApplicationServer;
import com.servoy.j2db.server.shared.IApplicationServerSingleton;
import com.servoy.j2db.server.shared.IClientManager;

/**
 * Helper (no tests): replaces the application server registry by mocks so that
 * a client can be constructed without a running server.
 * The returned static mock must be closed by the caller, on the thread that
 * opened it.
 */
final class ApplicationServerMocks {
	private ApplicationServerMocks() {
	}

	static MockedStatic<ApplicationServerRegistry> open(IApplicationServer applicationServer) throws Exception {
		IApplicationServerSingleton server = mock(IApplicationServerSingleton.class);
		IClientHost host = mock(IClientHost.class);
		when(applicationServer.getClientHost()).thenReturn(host);
		when(host.register(any(), any()))
				.thenReturn(new Object[] { "client-1", Integer.valueOf(IClientManager.REGISTER_OK) });
		IPluginManagerInternal pluginManager = mock(IPluginManagerInternal.class);
		when(pluginManager.createEfficientCopy(any())).thenReturn(pluginManager);
		when(server.getPluginManager()).thenReturn(pluginManager);
		MockedStatic<ApplicationServerRegistry> registry = mockStatic(ApplicationServerRegistry.class);
		registry.when(ApplicationServerRegistry::get).thenReturn(server);
		registry.when(() -> ApplicationServerRegistry.getService(IApplicationServer.class))
				.thenReturn(applicationServer);
		return registry;
	}
}
