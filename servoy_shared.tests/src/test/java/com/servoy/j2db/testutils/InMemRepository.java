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

package com.servoy.j2db.testutils;

import java.util.Arrays;
import java.util.Collection;
import java.util.Map;
import java.util.Properties;

import com.servoy.j2db.persistence.AbstractRepository;
import com.servoy.j2db.persistence.ChangeHandler;
import com.servoy.j2db.persistence.ContentSpec;
import com.servoy.j2db.persistence.IPersist;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.IRootObject;
import com.servoy.j2db.persistence.RepositoryException;
import com.servoy.j2db.persistence.RootObjectMetaData;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.StaticContentSpecLoader;
import com.servoy.j2db.util.UUID;

/**
 * An in memory repository holding one root object, for unit tests that need real persistence objects: create them through the repository
 * ({@link #newSolution(String)}, or {@link #createRootObject(RootObjectMetaData)} for given metadata) and the solution's create-new methods, never
 * through their constructors.
 *
 * @author Servoy
 */
public class InMemRepository extends AbstractRepository
{
	/** a new empty solution in a new in memory repository, whose create-new methods work */
	public static Solution newSolution(String name) throws RepositoryException
	{
		InMemRepository repository = new InMemRepository();
		Solution solution = (Solution)repository.createNewRootObject(name, IRepository.SOLUTIONS, UUID.randomUUID());
		solution.setChangeHandler(new ChangeHandler(repository));
		return solution;
	}

	private RootObjectMetaData metaData;
	private IRootObject rootObject;

	public InMemRepository()
	{
		super(null);
	}

	@Override
	public IRootObject createNewRootObject(String name, int objectTypeId, UUID uuid) throws RepositoryException
	{
		metaData = createRootObjectMetaData(uuid, name, objectTypeId, 1, 1);
		rootObject = createRootObject(metaData);
		return rootObject;
	}

	@Override
	protected Collection<RootObjectMetaData> loadRootObjectMetaDatas()
	{
		return Arrays.asList(metaData);
	}

	@Override
	protected IRootObject loadRootObject(RootObjectMetaData romd, int releaseNumber)
	{
		return rootObject;
	}

	@Override
	protected ContentSpec loadContentSpec()
	{
		return StaticContentSpecLoader.getContentSpec();
	}

	@Override
	public void setUserProperties(int systemUserId, @SuppressWarnings("rawtypes") Map props)
	{
	}

	@Override
	public void setRootObjectActiveRelease(UUID rootObjectId, int releaseNumber)
	{
	}

	@Override
	public long[] getActiveRootObjectsLastModified(UUID[] rootObjectIds)
	{
		return null;
	}

	@Override
	public byte[] getMediaBlob(int blob_id)
	{
		return null;
	}

	@Override
	public Properties getUserProperties(int user_id)
	{
		return null;
	}

	@Override
	public void restoreObjectToCurrentRelease(IPersist persist)
	{
	}

	@Override
	public void updateRootObject(IRootObject root)
	{
	}
}
