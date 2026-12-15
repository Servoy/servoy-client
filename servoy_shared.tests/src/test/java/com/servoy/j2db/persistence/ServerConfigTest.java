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

package com.servoy.j2db.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * {@link ServerConfig}: the builder and its copies, equality over every
 * setting, ordering by name, the driver checks and the text forms of a
 * configuration and its connection validation type.
 */
@SuppressWarnings("nls")
class ServerConfigTest {
	private static ServerConfig.Builder full() {
		return new ServerConfig.Builder().setServerName("crm").setUserName("sa").setPassword("secret")
				.setServerUrl("jdbc:postgresql://db:5432/crm").setConnectionProperties(Map.of("ssl", "true"))
				.setDriver("org.postgresql.Driver").setCatalog("cat").setSchema("public").setMaxActive(10).setMaxIdle(5)
				.setMaxPreparedStatementsIdle(50).setConnectionValidationType(ServerConfig.CONNECTION_QUERY_VALIDATION)
				.setValidationQuery("select 1").setDataModelCloneFrom("other").setEnabled(true).setSkipSysTables(true)
				.setQueryProcedures(false).setPrefixTables(true).setIdleTimeout(30)
				.setSelectINValueCountLimit(Integer.valueOf(1000)).setDialectClass("my.Dialect")
				.setQuoteList(List.of("user")).setClientOnlyConnections(true).setInitializationString("set x=1")
				.setSortingNullprecedence(SortingNullprecedence.ascNullsFirst);
	}

	@Test
	void theBuilderKeepsEverySettingAndACopyIsEqual() {
		ServerConfig config = full().build();
		assertEquals("crm", config.getServerName());
		assertEquals("sa", config.getUserName());
		assertEquals("select 1", config.getValidationQuery());
		assertTrue(config.isClientOnlyConnections());
		assertTrue(config.isEnabled());
		assertTrue(config.getPrefixTables(), "not swapped with queryProcedures");
		assertFalse(config.getQueryProcedures());
		assertEquals(SortingNullprecedence.ascNullsFirst, config.getSortingNullprecedence());

		ServerConfig copy = new ServerConfig.Builder(config).build();
		assertTrue(copy.getPrefixTables());
		assertFalse(copy.getQueryProcedures());
		assertEquals(SortingNullprecedence.ascNullsFirst, copy.getSortingNullprecedence());
		assertEquals(config, copy);
		assertEquals(config.hashCode(), copy.hashCode());
		assertEquals(config, config);
		assertNotEquals(config, null);
		assertNotEquals(config, "crm");
	}

	/**
	 * Only the connection settings (and prefixTables) are compared;
	 * queryProcedures, selectINValueCountLimit, quoteList, clientOnlyConnections,
	 * initializationString and sortingNullprecedence are not part of equals and
	 * hashCode.
	 */
	@Test
	void theConnectionSettingsTakePartInEquality() {
		ServerConfig config = full().build();
		List<ServerConfig> changed = List.of( //
				full().setServerName("other").build(), full().setUserName("u").build(), full().setPassword("p").build(),
				full().setServerUrl("jdbc:x").build(), full().setConnectionProperties(Map.of()).build(),
				full().setDriver("d").build(), full().setCatalog("c").build(), full().setSchema("s").build(),
				full().setMaxActive(1).build(), full().setMaxIdle(1).build(),
				full().setMaxPreparedStatementsIdle(1).build(),
				full().setConnectionValidationType(ServerConfig.CONNECTION_DRIVER_VALIDATION).build(),
				full().setValidationQuery("select 2").build(), full().setDataModelCloneFrom(null).build(),
				full().setEnabled(false).build(), full().setSkipSysTables(false).build(),
				full().setPrefixTables(false).build(), full().setIdleTimeout(1).build(),
				full().setDialectClass(null).build());
		for (ServerConfig other : changed) {
			assertNotEquals(config, other, other.toString());
			assertNotEquals(other, config, "symmetric: " + other);
		}
		ServerConfig minimal = new ServerConfig.Builder().setServerName("crm").setServerUrl("jdbc:x").setDriver("d")
				.build();
		assertEquals(minimal, new ServerConfig.Builder(minimal).build(), "null settings are equal");
		assertEquals(minimal.hashCode(), new ServerConfig.Builder(minimal).build().hashCode());
	}

	@Test
	void copiesWithAnotherNameOrEnabledStateOnlyWhenTheyDiffer() {
		ServerConfig config = full().build();
		assertSame(config, config.getNamedCopy("crm"));
		ServerConfig renamed = config.getNamedCopy("crm_copy");
		assertTrue(renamed.getPrefixTables(), "a copy keeps the flags");
		assertFalse(renamed.getQueryProcedures());
		assertEquals(SortingNullprecedence.ascNullsFirst, renamed.getSortingNullprecedence());
		assertEquals("crm_copy", renamed.getServerName());
		assertEquals(config.getServerUrl(), renamed.getServerUrl());
		assertSame(config, config.getEnabledCopy(true));
		assertFalse(config.getEnabledCopy(false).isEnabled());
		assertTrue(config.getEnabledCopy(false).getPrefixTables());
		assertEquals(SortingNullprecedence.ascNullsFirst, config.getEnabledCopy(false).getSortingNullprecedence());
	}

	@Test
	void configsAreOrderedByServerName() {
		ServerConfig a = new ServerConfig.Builder().setServerName("a").setServerUrl("u").setDriver("d").build();
		ServerConfig b = new ServerConfig.Builder().setServerName("b").setServerUrl("u").setDriver("d").build();
		assertTrue(a.compareTo(b) < 0);
		assertTrue(b.compareTo(a) > 0);
		assertEquals(-1, a.compareTo(null));
	}

	@Test
	void theDriverIsRecognizedFromItsClassOrUrl() {
		ServerConfig postgres = full().build();
		assertTrue(postgres.isPostgresDriver());
		assertFalse(postgres.isOracleDriver());
		assertTrue(full().setDriver("oracle.jdbc.OracleDriver").build().isOracleDriver());
		assertTrue(full().setServerUrl("jdbc:sybase:Tds:host").build().isSybaseDriver());
		assertTrue(full().setServerUrl("jdbc:odbc:dsn").build().isODBCDriver());
		assertTrue(full().setDriver("com.hxtt.sql.dbf.DBFDriver").build().isHxttDBFDriver());
		assertFalse(postgres.isRepositoryServer());
		assertTrue(full().setServerName(IServer.REPOSITORY_SERVER).build().isRepositoryServer());
	}

	@Test
	void theTextFormsShowTheSettingsAndTheValidationType() {
		String text = full().build().toString();
		assertTrue(
				text.startsWith("ServerConfig [serverName=crm, userName=sa, serverUrl=jdbc:postgresql://db:5432/crm"),
				text);
		assertTrue(text.contains("validationQuery=select 1"), text);
		assertFalse(text.contains("secret"), "the password is not shown: " + text);

		assertEquals("exception validation",
				ServerConfig.getConnectionValidationTypeAsString(ServerConfig.CONNECTION_EXCEPTION_VALIDATION));
		assertEquals("meta data validation",
				ServerConfig.getConnectionValidationTypeAsString(ServerConfig.CONNECTION_METADATA_VALIDATION));
		assertEquals("query validation",
				ServerConfig.getConnectionValidationTypeAsString(ServerConfig.CONNECTION_QUERY_VALIDATION));
		assertEquals("driver based validation",
				ServerConfig.getConnectionValidationTypeAsString(ServerConfig.CONNECTION_DRIVER_VALIDATION));
		assertNull(ServerConfig.getConnectionValidationTypeAsString(99));
	}

	@Test
	void theTemplatesStartWithTheEmptyOneAndEachHasAConfig() {
		assertEquals(ServerConfig.EMPTY_TEMPLATE_NAME, ServerConfig.TEMPLATES.keySet().iterator().next());
		assertTrue(ServerConfig.TEMPLATES.containsKey(ServerConfig.POSTGRESQL_TEMPLATE_NAME));
		ServerConfig.TEMPLATES.forEach((name, template) -> assertTrue(template.getTemplate() != null, name));
	}
}
