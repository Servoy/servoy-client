package com.servoy.j2db.debug;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.servoy.j2db.dataprocessing.IClientHost;
import com.servoy.j2db.plugins.IPluginManagerInternal;
import com.servoy.j2db.server.shared.IApplicationServer;
import com.servoy.j2db.server.shared.IApplicationServerSingleton;
import com.servoy.j2db.server.shared.IClientManager;

/**
 * Helper (no tests): the application server and its singleton as mocks, so that a client can be constructed without a running server. The test
 * overrides getApplicationServerSingleton() and lookupApplicationServer() of the client to hand these out.
 */
final class ApplicationServerMocks {
	final IApplicationServerSingleton singleton = mock(IApplicationServerSingleton.class);
	final IApplicationServer server;

	ApplicationServerMocks(IApplicationServer applicationServer) throws Exception {
		this.server = applicationServer;
		IClientHost host = mock(IClientHost.class);
		when(applicationServer.getClientHost()).thenReturn(host);
		when(host.register(any(), any()))
				.thenReturn(new Object[] { "client-1", Integer.valueOf(IClientManager.REGISTER_OK) });
		IPluginManagerInternal pluginManager = mock(IPluginManagerInternal.class);
		when(pluginManager.createEfficientCopy(any())).thenReturn(pluginManager);
		when(singleton.getPluginManager()).thenReturn(pluginManager);
	}
}
