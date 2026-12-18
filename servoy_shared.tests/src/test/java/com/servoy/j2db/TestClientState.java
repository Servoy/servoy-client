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

import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ScheduledExecutorService;

import com.servoy.j2db.persistence.SolutionMetaData;
import com.servoy.j2db.scripting.IExecutingEnviroment;
import com.servoy.j2db.scripting.StartupArguments;

/**
 * A {@link ClientState} without user interface and without server connection,
 * for tests: it keeps what the base class asked it to do (the solution to load,
 * the solution selection, saved settings, errors) and runs invokeLater at once.
 */
@SuppressWarnings("nls")
public class TestClientState extends ClientState {
	public final List<String> calls = new ArrayList<>();
	public final List<String> errors = new ArrayList<>();
	public SolutionMetaData selection;
	private Locale locale = Locale.ENGLISH;
	private TimeZone timeZone = TimeZone.getTimeZone("UTC");

	@Override
	public void reportError(String msg, Object detail) {
		errors.add(msg);
		super.reportError(msg, detail);
	}

	@Override
	public void reportInfo(String msg) {
		calls.add("info " + msg);
	}

	@Override
	public Locale getLocale() {
		return locale;
	}

	@Override
	public TimeZone getTimeZone() {
		return timeZone;
	}

	@Override
	public void setLocale(Locale locale) {
		this.locale = locale;
	}

	@Override
	public void setTimeZone(TimeZone timeZone) {
		this.timeZone = timeZone;
	}

	@Override
	public boolean isEventDispatchThread() {
		return true;
	}

	@Override
	public void invokeAndWait(Runnable r) {
		r.run();
	}

	@Override
	public String getI18NMessage(String i18nKey) {
		return i18nKey;
	}

	@Override
	public String getI18NMessage(String i18nKey, String language, String country) {
		return i18nKey;
	}

	@Override
	public String getI18NMessage(String i18nKey, Object[] array) {
		return i18nKey;
	}

	@Override
	public String getI18NMessage(String i18nKey, Object[] array, String language, String country) {
		return i18nKey;
	}

	@Override
	public String getI18NMessageIfPrefixed(String i18nKey) {
		return i18nKey;
	}

	@Override
	public void setI18NMessage(String i18nKey, String value) {
	}

	@Override
	protected boolean startApplicationServerConnection() {
		return true;
	}

	@Override
	protected void bindUserClient() {
		calls.add("bind");
	}

	@Override
	protected void loadSolution(SolutionMetaData solutionMeta) {
		calls.add("load " + solutionMeta.getName());
	}

	@Override
	protected SolutionMetaData showSolutionSelection(SolutionMetaData[] solutions) {
		calls.add("select from " + solutions.length);
		return selection;
	}

	@Override
	protected void unBindUserClient() {
		calls.add("unbind");
	}

	@Override
	protected IExecutingEnviroment createScriptEngine() {
		return null;
	}

	@Override
	protected IModeManager createModeManager() {
		return null;
	}

	@Override
	protected IBasicFormManager createFormManager() {
		return null;
	}

	@Override
	protected void createFoundSetManager() {
	}

	@Override
	public ScheduledExecutorService getScheduledExecutor() {
		return null;
	}

	@Override
	public URL getServerURL() {
		return null;
	}

	@Override
	protected void saveSettings() {
		calls.add("save settings");
	}

	@Override
	protected void checkForActiveTransactions(boolean force) {
	}

	@Override
	public boolean saveSolution() {
		return true;
	}

	@Override
	protected void createPluginManager() {
	}

	@Override
	public void refreshI18NMessages(boolean clearCustomMessages) {
	}

	@Override
	protected void showDefaultLogin() {
	}

	@Override
	public void activateSolutionMethod(String globalMethodName, StartupArguments argumentsScope) {
	}

	@Override
	public void blockGUI(String reason) {
	}

	@Override
	public void releaseGUI() {
	}

	@Override
	protected void doInvokeLater(Runnable r) {
		r.run();
	}
}
