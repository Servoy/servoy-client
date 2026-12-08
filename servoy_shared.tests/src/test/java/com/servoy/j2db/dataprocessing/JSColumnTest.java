package com.servoy.j2db.dataprocessing;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.servoy.base.persistence.IBaseColumn;

class JSColumnTest
{
	@Test
	@DisplayName("vector, json and jsonb constants equal the IBaseColumn flags")
	void vectorJsonJsonbConstantsMatchIBaseColumn()
	{
		assertAll(
			() -> assertEquals(IBaseColumn.VECTOR_COLUMN, JSColumn.VECTOR_COLUMN, "VECTOR_COLUMN must match IBaseColumn"),
			() -> assertEquals(IBaseColumn.JSON_COLUMN, JSColumn.JSON_COLUMN, "JSON_COLUMN must match IBaseColumn"),
			() -> assertEquals(IBaseColumn.JSONB_COLUMN, JSColumn.JSONB_COLUMN, "JSONB_COLUMN must match IBaseColumn"));
	}

	@Test
	@DisplayName("vector, json and jsonb constants are single, distinct bits")
	void vectorJsonJsonbConstantsAreDistinctSingleBits()
	{
		int[] flags = { JSColumn.VECTOR_COLUMN, JSColumn.JSON_COLUMN, JSColumn.JSONB_COLUMN };
		for (int i = 0; i < flags.length; i++)
		{
			assertTrue(flags[i] > 0 && Integer.bitCount(flags[i]) == 1, "flag " + flags[i] + " must be a single bit");
			for (int j = i + 1; j < flags.length; j++)
			{
				assertNotEquals(flags[i], flags[j], "flags must be distinct");
			}
		}
	}

	@Test
	@DisplayName("vector, json and jsonb constants do not overlap other exposed column flags")
	void newFlagsDoNotOverlapExistingFlags()
	{
		int[] newFlags = { JSColumn.VECTOR_COLUMN, JSColumn.JSON_COLUMN, JSColumn.JSONB_COLUMN };
		int[] existing = { JSColumn.PK_COLUMN, JSColumn.ROWID_COLUMN, JSColumn.UUID_COLUMN, JSColumn.EXCLUDED_COLUMN, JSColumn.TENANT_COLUMN,
			JSColumn.NATIVE_COLUMN, JSColumn.NO_DATA_LOG_COLUMN };
		for (int newFlag : newFlags)
		{
			for (int old : existing)
			{
				assertEquals(0, newFlag & old, "flag " + newFlag + " overlaps existing flag " + old);
			}
		}
	}
}
