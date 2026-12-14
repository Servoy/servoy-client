package com.servoy.j2db.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.Serializable;
import java.lang.reflect.Proxy;
import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.servoy.j2db.IApplication;
import com.servoy.j2db.plugins.IPluginManager;

class SerializingRemoteInvocationHandlerTest
{
	public interface Service extends Remote
	{
		ArrayList<String> echo(ArrayList<String> list) throws RemoteException;

		Service self() throws RemoteException;

		void fail() throws RemoteException;
	}

	public static class ServiceImpl implements Service
	{
		ArrayList<String> received;

		@Override
		public ArrayList<String> echo(ArrayList<String> list)
		{
			received = list;
			return list;
		}

		@Override
		public Service self()
		{
			return this;
		}

		@Override
		public void fail() throws RemoteException
		{
			throw new RemoteException("failed");
		}
	}

	private IApplication application;

	@BeforeEach
	void setUp()
	{
		application = mock(IApplication.class);
		IPluginManager pluginManager = mock(IPluginManager.class);
		when(pluginManager.getClassLoader()).thenReturn(getClass().getClassLoader());
		when(application.getPluginManager()).thenReturn(pluginManager);
	}

	@Test
	void nullObjectGivesNullProxy()
	{
		assertNull(SerializingRemoteInvocationHandler.createSerializingSerializingInvocationHandler(application, (Service)null));
		assertNull(SerializingRemoteInvocationHandler.createSerializingSerializingInvocationHandler(application, null, new Class< ? >[] { Service.class }));
	}

	@Test
	void argumentsAndResultAreCopiedBySerialization() throws Exception
	{
		ServiceImpl impl = new ServiceImpl();
		Service proxy = SerializingRemoteInvocationHandler.createSerializingSerializingInvocationHandler(application, impl);
		ArrayList<String> input = new ArrayList<>(List.of("a", "b"));

		ArrayList<String> result = proxy.echo(input);

		assertEquals(input, result);
		assertNotSame(input, impl.received, "the callee must receive a copy");
		assertNotSame(impl.received, result, "the caller must receive a copy of the result");
	}

	@Test
	void remoteObjectsAreNotSerializedButPassedByReference() throws Exception
	{
		ServiceImpl impl = new ServiceImpl();
		Service proxy = SerializingRemoteInvocationHandler.createSerializingSerializingInvocationHandler(application, impl);

		assertSame(impl, proxy.self());
	}

	@Test
	void exceptionOfTargetIsRethrown()
	{
		Service proxy = SerializingRemoteInvocationHandler.createSerializingSerializingInvocationHandler(application, new ServiceImpl());
		RemoteException e = assertThrows(RemoteException.class, proxy::fail);
		assertEquals("failed", e.getMessage());
	}

	@Test
	void explicitInterfacesAreProxied()
	{
		Object proxy = SerializingRemoteInvocationHandler.createSerializingSerializingInvocationHandler(application, (Object)new ServiceImpl(),
			new Class< ? >[] { Service.class });
		assertEquals(true, proxy instanceof Service);
		assertEquals(true, Proxy.isProxyClass(proxy.getClass()));
	}

	@Test
	void serializeAndDeserializeCopiesSerializable() throws Exception
	{
		Object proxy = SerializingRemoteInvocationHandler.createSerializingSerializingInvocationHandler(application, (Object)new ServiceImpl(),
			new Class< ? >[] { Service.class });
		@SuppressWarnings("unchecked")
		SerializingRemoteInvocationHandler<Object> handler = (SerializingRemoteInvocationHandler<Object>)Proxy.getInvocationHandler(proxy);
		Serializable value = new ArrayList<>(List.of(1, 2, 3));

		Serializable copy = handler.serializeAndDeserialize(value);

		assertEquals(value, copy);
		assertNotSame(value, copy);
	}
}
