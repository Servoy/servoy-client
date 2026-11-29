package com.servoy.j2db.dialect.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.servoy.j2db.persistence.ServerConfig;

@DisplayName("ServerConfig.isInMemDriver")
public class ServerConfigIsInMemDriverTest
{
	private ServerConfig createConfig(String driver)
	{
		return new ServerConfig.Builder().setServerName("test").setServerUrl("jdbc:test://localhost").setDriver(driver).setUserName("sa").setPassword(
			"").build();
	}

	@ParameterizedTest
	@ValueSource(strings = { "org.hsqldb.jdbcDriver", "org.hsqldb.jdbc.JDBCDriver", "HSQLDB.someDriver" })
	void detectsHsqldbDriver(String driver)
	{
		assertTrue(createConfig(driver).isInMemDriver());
	}

	@ParameterizedTest
	@ValueSource(strings = { "org.h2.Driver", "org.h2.jdbcx.JdbcDataSource" })
	void detectsH2Driver(String driver)
	{
		assertTrue(createConfig(driver).isInMemDriver());
	}

	@ParameterizedTest
	@ValueSource(strings = { "org.postgresql.Driver", "com.mysql.cj.jdbc.Driver", "oracle.jdbc.OracleDriver" })
	void rejectsNonInMemDrivers(String driver)
	{
		assertFalse(createConfig(driver).isInMemDriver());
	}

	@Test
	void caseInsensitiveHsqldb()
	{
		assertTrue(createConfig("ORG.HSQLDB.JDBCDRIVER").isInMemDriver());
	}

	@Test
	void caseInsensitiveH2()
	{
		assertTrue(createConfig("ORG.H2.DRIVER").isInMemDriver());
	}
}
