package com.servoy.j2db.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mozilla.javascript.Function;
import org.sablo.specification.PropertyDescription;
import org.sablo.specification.SpecProviderState;
import org.sablo.specification.WebComponentSpecProvider;
import org.sablo.specification.WebObjectSpecification;

import com.servoy.j2db.ClientState;
import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.IBasicFormManager;
import com.servoy.j2db.IEventsManager;
import com.servoy.j2db.IFormController;
import com.servoy.j2db.component.ComponentFactory;
import com.servoy.j2db.dataprocessing.FoundSetManager;
import com.servoy.j2db.dataprocessing.IFoundSetInternal;
import com.servoy.j2db.dataprocessing.RowManager;
import com.servoy.j2db.persistence.Field;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IPersist;
import com.servoy.j2db.persistence.IPersistVisitor;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.Menu;
import com.servoy.j2db.persistence.Relation;
import com.servoy.j2db.persistence.ScriptCalculation;
import com.servoy.j2db.persistence.ScriptMethod;
import com.servoy.j2db.persistence.ScriptVariable;
import com.servoy.j2db.persistence.Solution;
import com.servoy.j2db.persistence.Tab;
import com.servoy.j2db.persistence.TableNode;
import com.servoy.j2db.persistence.ValueList;
import com.servoy.j2db.persistence.WebComponent;
import com.servoy.j2db.scripting.FormScope;
import com.servoy.j2db.scripting.GlobalScope;
import com.servoy.j2db.scripting.ScopesScope;
import com.servoy.j2db.server.ngclient.INGClientWebsocketSession;
import com.servoy.j2db.server.ngclient.INGFormManager;
import com.servoy.j2db.server.ngclient.NGClient;
import com.servoy.j2db.server.ngclient.NGRuntimeWindowManager;
import com.servoy.j2db.server.ngclient.WebFormUI;
import com.servoy.j2db.server.ngclient.component.WebFormController;
import com.servoy.j2db.server.ngclient.eventthread.NGClientWebsocketSessionWindows;
import com.servoy.j2db.server.ngclient.property.types.MenuPropertyType;
import com.servoy.j2db.server.ngclient.property.types.RelationPropertyType;
import com.servoy.j2db.server.ngclient.property.types.ValueListPropertyType;
import com.servoy.j2db.util.UUID;

class DebugUtilsReloadTest {
	private ClientState client;
	private FlattenedSolution flattenedSolution;
	private IBasicFormManager formManager;
	private RemoteDebugScriptEngine engine;
	private ScopesScope scopesScope;
	private IEventsManager eventsManager;
	private FoundSetManager foundSetManager;
	private MockedStatic<WebComponentSpecProvider> specProvider;
	private SpecProviderState specProviderState;

	@BeforeEach
	void setUp() {
		client = mock(ClientState.class);
		flattenedSolution = mock(FlattenedSolution.class);
		formManager = mock(IBasicFormManager.class,
				withSettings().extraInterfaces(DebugUtils.DebugUpdateFormSupport.class));
		engine = mock(RemoteDebugScriptEngine.class);
		scopesScope = mock(ScopesScope.class);
		eventsManager = mock(IEventsManager.class);
		foundSetManager = mock(FoundSetManager.class);
		when(client.getFlattenedSolution()).thenReturn(flattenedSolution);
		doReturn(formManager).when(client).getFormManager();
		when(client.getScriptEngine()).thenReturn(engine);
		when(engine.getScopesScope()).thenReturn(scopesScope);
		when(client.getEventsManager()).thenReturn(eventsManager);
		doReturn(foundSetManager).when(client).getFoundSetManager();
		specProviderState = mock(SpecProviderState.class);
		specProvider = mockStatic(WebComponentSpecProvider.class);
		specProvider.when(WebComponentSpecProvider::getSpecProviderState).thenReturn(specProviderState);
	}

	@AfterEach
	void tearDown() {
		specProvider.close();
	}

	private Set<IFormController>[] run(IPersist... changes) {
		List<IPersist> list = new ArrayList<>(List.of(changes));
		return DebugUtils.getScopesAndFormsToReload(client, list);
	}

	private static IFormController controller(Form form, String dataSource) {
		IFormController controller = mock(IFormController.class);
		when(controller.getForm()).thenReturn(form);
		when(controller.getDataSource()).thenReturn(dataSource);
		return controller;
	}

	private static void visitWith(Form form, IPersist... persists) {
		doAnswer(inv -> {
			IPersistVisitor visitor = inv.getArgument(0);
			for (IPersist p : persists) {
				visitor.visit(p);
			}
			return null;
		}).when(form).acceptVisitor(any());
	}

	private static WebComponent webComponent(String type, String property, Object value) {
		WebComponent wc = mock(WebComponent.class);
		when(wc.getTypeName()).thenReturn(type);
		when(wc.getProperty(property)).thenReturn(value);
		return wc;
	}

	private void specWithProperty(String type, org.sablo.specification.property.IPropertyType<?> propertyType,
			String property) {
		WebObjectSpecification spec = mock(WebObjectSpecification.class);
		PropertyDescription pd = mock(PropertyDescription.class);
		when(pd.getName()).thenReturn(property);
		doReturn(List.of(pd)).when(spec).getProperties(propertyType);
		when(specProviderState.getWebObjectSpecification(type)).thenReturn(spec);
	}

	@Test
	void formMethodReloadsScopesOfCachedControllersOfThatForm() {
		Form form = mock(Form.class);
		ScriptMethod method = mock(ScriptMethod.class);
		when(method.getParent()).thenReturn(form);
		IFormController cached = controller(form, null);
		when(formManager.getCachedFormControllers(form)).thenReturn(List.of(cached));

		Set<IFormController>[] result = run(method);

		verify(flattenedSolution).updatePersistInSolutionCopy(method);
		assertEquals(Set.of(cached), result[0]);
		assertTrue(result[1].isEmpty());
	}

	@Test
	void globalMethodIsReplacedInScopeAndCallbacksAreUpdated() {
		Solution solution = mock(Solution.class);
		ScriptMethod method = mock(ScriptMethod.class);
		when(method.getParent()).thenReturn(solution);
		when(method.getScopeName()).thenReturn("scopes.test");
		when(method.getName()).thenReturn("doIt");
		GlobalScope globalScope = mock(GlobalScope.class);
		when(scopesScope.getGlobalScope("scopes.test")).thenReturn(globalScope);
		Function oldFunction = mock(Function.class);
		Function newFunction = mock(Function.class);
		doReturn(oldFunction).when(globalScope).remove(method);
		doReturn(newFunction).when(globalScope).getFunctionByName("doIt");

		run(method);

		verify(globalScope).put(method, method);
		verify(eventsManager).updateCallbacks(oldFunction, newFunction);
	}

	@Test
	void globalMethodWithoutPreviousFunctionDoesNotUpdateCallbacks() {
		Solution solution = mock(Solution.class);
		ScriptMethod method = mock(ScriptMethod.class);
		when(method.getParent()).thenReturn(solution);
		when(method.getScopeName()).thenReturn("scopes.test");
		GlobalScope globalScope = mock(GlobalScope.class);
		when(scopesScope.getGlobalScope("scopes.test")).thenReturn(globalScope);

		run(method);

		verify(eventsManager, never()).updateCallbacks(any(), any());
	}

	@Test
	void foundsetMethodIsReloadedOnFoundSetManager() {
		TableNode tableNode = mock(TableNode.class);
		when(tableNode.getDataSource()).thenReturn("db:/srv/tbl");
		ScriptMethod method = mock(ScriptMethod.class);
		when(method.getParent()).thenReturn(tableNode);

		run(method);

		verify(foundSetManager).reloadFoundsetMethod("db:/srv/tbl", method);
	}

	@Test
	void globalVariableIsPutInGlobalScope() {
		ScriptVariable variable = mock(ScriptVariable.class);
		when(variable.getParent()).thenReturn(mock(Solution.class));
		when(variable.getScopeName()).thenReturn("globals");
		GlobalScope globalScope = mock(GlobalScope.class);
		when(scopesScope.getGlobalScope("globals")).thenReturn(globalScope);

		run(variable);

		verify(globalScope).put(variable);
	}

	@Test
	void formVariableIsPutInFormScopeOfCachedControllers() {
		Form form = mock(Form.class);
		ScriptVariable variable = mock(ScriptVariable.class);
		when(variable.getParent()).thenReturn(form);
		IFormController cached = controller(form, null);
		FormScope formScope = mock(FormScope.class);
		when(cached.getFormScope()).thenReturn(formScope);
		when(formManager.getCachedFormControllers(form)).thenReturn(List.of(cached));

		run(variable);

		verify(formScope).put(variable);
	}

	@Test
	void changedFormElementReloadsControllersOfItsFormOnlyOnce() {
		Form form = mock(Form.class);
		when(form.isFormComponent()).thenReturn(Boolean.FALSE);
		IPersist element1 = mock(IPersist.class);
		IPersist element2 = mock(IPersist.class);
		when(element1.getAncestor(IRepository.FORMS)).thenReturn(form);
		when(element2.getAncestor(IRepository.FORMS)).thenReturn(form);
		IFormController cached = controller(form, null);
		when(formManager.getCachedFormControllers(form)).thenReturn(List.of(cached));

		Set<IFormController>[] result = run(element1, element2);

		assertEquals(Set.of(cached), result[1]);
		verify(formManager, org.mockito.Mockito.times(1)).getCachedFormControllers(form);
	}

	@Test
	void changedFormIsAlsoUpdatedInFormManager() {
		Form form = mock(Form.class);
		when(form.isFormComponent()).thenReturn(Boolean.FALSE);
		when(form.getAncestor(IRepository.FORMS)).thenReturn(form);

		run(form);

		verify((DebugUtils.DebugUpdateFormSupport) formManager).updateForm(form);
	}

	@Test
	void changedFormComponentWithoutReferencesReloadsNothing() {
		Form formComponent = mock(Form.class);
		when(formComponent.isFormComponent()).thenReturn(Boolean.TRUE);
		IPersist element = mock(IPersist.class);
		when(element.getAncestor(IRepository.FORMS)).thenReturn(formComponent);
		Form other = mock(Form.class);
		IFormController cached = controller(other, null);
		visitWith(other, mock(IPersist.class));
		when(formManager.getCachedFormControllers()).thenReturn(List.of(cached));

		Set<IFormController>[] result = run(element);

		assertTrue(result[1].isEmpty());
	}

	@Test
	void changedCalculationIsRecompiledAndRowCacheCleared() throws Exception {
		ScriptCalculation calculation = mock(ScriptCalculation.class);
		when(calculation.getDataProviderID()).thenReturn("calc1");
		when(engine.recompileScriptCalculation(calculation)).thenReturn(true);
		when(foundSetManager.getDataSource(any())).thenReturn("db:/srv/tbl");
		RowManager rowManager = mock(RowManager.class);
		when(foundSetManager.getRowManager("db:/srv/tbl")).thenReturn(rowManager);

		run(calculation);

		verify(rowManager).clearCalcs(null, List.of("calc1"));
		verify(foundSetManager).flushSQLSheet("db:/srv/tbl");
	}

	@Test
	void calculationThatDoesNotRecompileLeavesCachesAlone() {
		ScriptCalculation calculation = mock(ScriptCalculation.class);
		when(engine.recompileScriptCalculation(calculation)).thenReturn(false);

		run(calculation);

		verify(foundSetManager, never()).flushSQLSheet(any(String.class));
	}

	@Test
	void calculationWithPlainScriptEngineIsSkipped() {
		when(client.getScriptEngine()).thenReturn(mock(com.servoy.j2db.scripting.IExecutingEnviroment.class));

		run(mock(ScriptCalculation.class));

		verify(foundSetManager, never()).flushSQLSheet(any(String.class));
	}

	@Test
	void calculationClearFailureIsLogged() throws Exception {
		ScriptCalculation calculation = mock(ScriptCalculation.class);
		when(engine.recompileScriptCalculation(calculation)).thenReturn(true);
		when(foundSetManager.getDataSource(any())).thenThrow(new IllegalStateException("boom"));

		Set<IFormController>[] result = run(calculation);

		assertTrue(result[0].isEmpty());
	}

	@Test
	void relationReloadsFormsWithTabOnThatRelation() {
		Relation relation = mock(Relation.class);
		when(relation.getName()).thenReturn("rel");
		when(relation.getPrimaryDataSource()).thenReturn("db:/srv/orders");
		Form form = mock(Form.class);
		Tab tab = mock(Tab.class);
		when(tab.getRelationName()).thenReturn("rel");
		visitWith(form, tab);
		IFormController matching = controller(form, "db:/srv/orders");
		Form otherForm = mock(Form.class);
		IFormController otherDataSource = controller(otherForm, "db:/srv/other");
		when(formManager.getCachedFormControllers()).thenReturn(List.of(matching, otherDataSource));

		Set<IFormController>[] result = run(relation);

		verify(foundSetManager).flushSQLSheet(relation);
		assertEquals(Set.of(matching), result[1]);
		verify(otherForm, never()).acceptVisitor(any());
	}

	@Test
	void relationReloadsFormsWithFieldWhoseValueListUsesIt() {
		Relation relation = mock(Relation.class);
		when(relation.getName()).thenReturn("rel");
		when(relation.getPrimaryDataSource()).thenReturn("ds");
		Form form = mock(Form.class);
		Field field = mock(Field.class);
		when(field.getValuelistID()).thenReturn("vl-uuid");
		ValueList valueList = mock(ValueList.class);
		when(valueList.getRelationName()).thenReturn("rel");
		when(flattenedSolution.getValueList("vl-uuid")).thenReturn(valueList);
		visitWith(form, field);
		IFormController matching = controller(form, "ds");
		when(formManager.getCachedFormControllers()).thenReturn(List.of(matching));

		assertEquals(Set.of(matching), run(relation)[1]);
	}

	@Test
	void relationReloadsFormsWithWebComponentPropertyOnThatRelation() {
		Relation relation = mock(Relation.class);
		when(relation.getName()).thenReturn("rel");
		when(relation.getPrimaryDataSource()).thenReturn("ds");
		Form form = mock(Form.class);
		visitWith(form, webComponent("my-comp", "relationProp", "rel"));
		specWithProperty("my-comp", RelationPropertyType.INSTANCE, "relationProp");
		IFormController matching = controller(form, "ds");
		when(formManager.getCachedFormControllers()).thenReturn(List.of(matching));

		assertEquals(Set.of(matching), run(relation)[1]);
	}

	@Test
	void relationWithoutMatchingContentReloadsNothing() {
		Relation relation = mock(Relation.class);
		when(relation.getName()).thenReturn("rel");
		when(relation.getPrimaryDataSource()).thenReturn("ds");
		Form form = mock(Form.class);
		Tab tab = mock(Tab.class);
		when(tab.getRelationName()).thenReturn("another");
		visitWith(form, tab, webComponent("unknown-comp", "p", "rel"));
		IFormController cached = controller(form, "ds");
		when(formManager.getCachedFormControllers()).thenReturn(List.of(cached));

		assertTrue(run(relation)[1].isEmpty());
	}

	@Test
	void relationWithoutPrimaryDataSourceIsToleratedAndLogged() {
		Relation relation = mock(Relation.class);
		IFormController cached = controller(mock(Form.class), "ds");
		when(formManager.getCachedFormControllers()).thenReturn(List.of(cached));

		assertTrue(run(relation)[1].isEmpty());
		verify(foundSetManager).flushSQLSheet(relation);
	}

	@Test
	void valueListIsFlushedAndFormsUsingItAreReloaded() {
		UUID uuid = UUID.randomUUID();
		ValueList valueList = mock(ValueList.class);
		when(valueList.getUUID()).thenReturn(uuid);
		Form form = mock(Form.class);
		Field field = mock(Field.class);
		when(field.getValuelistID()).thenReturn(uuid.toString());
		visitWith(form, field);
		Form unrelated = mock(Form.class);
		Field otherField = mock(Field.class);
		when(otherField.getValuelistID()).thenReturn("something-else");
		visitWith(unrelated, otherField);
		IFormController using = controller(form, null);
		IFormController notUsing = controller(unrelated, null);
		when(formManager.getCachedFormControllers()).thenReturn(List.of(using, notUsing));

		try (MockedStatic<ComponentFactory> factory = mockStatic(ComponentFactory.class)) {
			Set<IFormController>[] result = run(valueList);

			factory.verify(() -> ComponentFactory.flushValueList(client, valueList));
			assertEquals(Set.of(using), result[1]);
		}
	}

	@Test
	void valueListReferencedByWebComponentReloadsForm() {
		UUID uuid = UUID.randomUUID();
		ValueList valueList = mock(ValueList.class);
		when(valueList.getUUID()).thenReturn(uuid);
		Form form = mock(Form.class);
		visitWith(form, webComponent("my-comp", "vlProp", uuid.toString()));
		specWithProperty("my-comp", ValueListPropertyType.INSTANCE, "vlProp");
		IFormController using = controller(form, null);
		when(formManager.getCachedFormControllers()).thenReturn(List.of(using));

		try (MockedStatic<ComponentFactory> factory = mockStatic(ComponentFactory.class)) {
			assertEquals(Set.of(using), run(valueList)[1]);
		}
	}

	@Test
	void menuIsFlushedAndFormsReferencingItAreReloaded() {
		UUID uuid = UUID.randomUUID();
		Menu menu = mock(Menu.class);
		when(menu.getUUID()).thenReturn(uuid);
		when(menu.getAncestor(IRepository.MENUS)).thenReturn(menu);
		com.servoy.j2db.MenuManager menuManager = mock(com.servoy.j2db.MenuManager.class);
		when(client.getMenuManager()).thenReturn(menuManager);
		Form form = mock(Form.class);
		visitWith(form, webComponent("my-comp", "menuProp", uuid));
		specWithProperty("my-comp", MenuPropertyType.INSTANCE, "menuProp");
		IFormController using = controller(form, null);
		when(formManager.getCachedFormControllers()).thenReturn(List.of(using));

		Set<IFormController>[] result = run(menu);

		verify(menuManager).flushMenus();
		assertEquals(Set.of(using), result[1]);
	}

	@Test
	void noChangesGiveEmptyResult() {
		Set<IFormController>[] result = run();
		assertTrue(result[0].isEmpty());
		assertTrue(result[1].isEmpty());
	}

	// ---- reloadForms ----

	private NGClient ngClient;
	private INGFormManager ngFormManager;
	private INGClientWebsocketSession session;

	private void setUpNgClient() {
		ngClient = mock(NGClient.class);
		ngFormManager = mock(INGFormManager.class);
		session = mock(INGClientWebsocketSession.class);
		when(ngClient.getFormManager()).thenReturn(ngFormManager);
		when(ngClient.getWebsocketSession()).thenReturn(session);
	}

	@Test
	void reloadFormsWithoutFormsAndNoForceDoesNothing() {
		setUpNgClient();
		try (MockedConstruction<NGClientWebsocketSessionWindows> windows = mockConstruction(
				NGClientWebsocketSessionWindows.class)) {
			DebugUtils.reloadForms(ngClient, Collections.emptyList(), false);
			DebugUtils.reloadForms(ngClient, null, false);
			assertTrue(windows.constructed().isEmpty());
		}
	}

	@Test
	void reloadFormsForcedWithoutFormsOnlySendsReload() throws Exception {
		setUpNgClient();
		org.sablo.websocket.IClientService windowService = mock(org.sablo.websocket.IClientService.class);
		when(session.getClientService(NGRuntimeWindowManager.WINDOW_SERVICE)).thenReturn(windowService);
		try (MockedConstruction<NGClientWebsocketSessionWindows> windows = mockConstruction(
				NGClientWebsocketSessionWindows.class)) {
			DebugUtils.reloadForms(ngClient, null, true);

			NGClientWebsocketSessionWindows created = windows.constructed().get(0);
			verify(created).executeAsyncServiceCall(windowService, "reload", null, null);
			verify(created).flush();
		}
	}

	@Test
	void reloadFormsReportsFlushFailure() throws Exception {
		setUpNgClient();
		IOException failure = new IOException("flush");
		try (MockedConstruction<NGClientWebsocketSessionWindows> windows = mockConstruction(
				NGClientWebsocketSessionWindows.class,
				(mock, ctx) -> doThrow(failure).when(mock).flush())) {
			DebugUtils.reloadForms(ngClient, null, true);

			verify(ngClient).reportError("error sending changes to the client", failure);
		}
	}

	@Test
	void reloadFormsReinitializesVisibleFormAndRerunsOnLoad() throws Exception {
		setUpNgClient();
		WebFormController controller = mock(WebFormController.class);
		WebFormUI formUI = mock(WebFormUI.class);
		when(controller.getFormUI()).thenReturn(formUI);
		when(controller.isFormVisible()).thenReturn(true);
		when(controller.isDestroyed()).thenReturn(false);
		when(ngFormManager.getCachedFormControllers()).thenReturn(List.of(controller));

		try (MockedConstruction<NGClientWebsocketSessionWindows> windows = mockConstruction(
				NGClientWebsocketSessionWindows.class)) {
			DebugUtils.reloadForms(ngClient, List.<IFormController>of(controller), false);

			verify(formUI).clearCachedFormElements();
			verify(controller).notifyVisible(eq(false), anyList(), eq(true));
			verify(controller).initFormUI();
			verify(controller).forceExecuteOnLoadMethod();
			verify(controller).notifyVisible(eq(true), anyList(), eq(true));
			verify(windows.constructed().get(0)).flush();
		}
	}

	@Test
	void reloadFormsDoesNotRunOnLoadForHiddenOrDestroyedForms() {
		setUpNgClient();
		WebFormController hidden = mock(WebFormController.class);
		when(hidden.isFormVisible()).thenReturn(false);
		WebFormController destroyed = mock(WebFormController.class);
		when(destroyed.isFormVisible()).thenReturn(true);
		when(destroyed.isDestroyed()).thenReturn(true);
		when(ngFormManager.getCachedFormControllers()).thenReturn(Collections.emptyList());

		try (MockedConstruction<NGClientWebsocketSessionWindows> windows = mockConstruction(
				NGClientWebsocketSessionWindows.class)) {
			DebugUtils.reloadForms(ngClient, List.<IFormController>of(hidden, destroyed), false);

			verify(hidden).initFormUI();
			verify(hidden, never()).forceExecuteOnLoadMethod();
			verify(hidden, never()).notifyVisible(anyBoolean(), anyList(), anyBoolean());
			verify(destroyed, never()).initFormUI();
		}
	}

	@Test
	void reloadFormsRecreatesFormWhenDataSourceChanged() throws Exception {
		setUpNgClient();
		IFormController old = mock(IFormController.class);
		IFoundSetInternal oldModel = mock(IFoundSetInternal.class);
		when(oldModel.getDataSource()).thenReturn("db:/srv/old");
		when(old.getFormModel()).thenReturn(oldModel);
		when(old.getDataSource()).thenReturn("db:/srv/new");
		when(old.getName()).thenReturn("frm");
		IFormController fresh = mock(IFormController.class);
		when(fresh.getDataSource()).thenReturn("db:/srv/new");
		when(ngFormManager.leaseFormPanel("frm")).thenReturn(fresh);
		IFoundSetInternal foundset = mock(IFoundSetInternal.class);
		com.servoy.j2db.dataprocessing.IFoundSetManagerInternal fsm = mock(
				com.servoy.j2db.dataprocessing.IFoundSetManagerInternal.class);
		when(ngClient.getFoundSetManager()).thenReturn(fsm);
		when(fsm.getSharedFoundSet("db:/srv/new")).thenReturn(foundset);
		when(ngFormManager.getCachedFormControllers()).thenReturn(Collections.emptyList());

		try (MockedConstruction<NGClientWebsocketSessionWindows> windows = mockConstruction(
				NGClientWebsocketSessionWindows.class)) {
			DebugUtils.reloadForms(ngClient, List.of(old), false);

			verify(old).destroy();
			verify(foundset).loadAllRecords();
			verify(fresh).loadRecords(foundset);
		}
	}

	@Test
	void reloadFormsSurvivesFoundSetFailure() throws Exception {
		setUpNgClient();
		IFormController old = mock(IFormController.class);
		IFoundSetInternal oldModel = mock(IFoundSetInternal.class);
		when(oldModel.getDataSource()).thenReturn("db:/srv/old");
		when(old.getFormModel()).thenReturn(oldModel);
		when(old.getDataSource()).thenReturn("db:/srv/new");
		IFormController fresh = mock(IFormController.class);
		when(fresh.getDataSource()).thenReturn("db:/srv/new");
		when(ngFormManager.leaseFormPanel(any())).thenReturn(fresh);
		com.servoy.j2db.dataprocessing.IFoundSetManagerInternal fsm = mock(
				com.servoy.j2db.dataprocessing.IFoundSetManagerInternal.class);
		when(ngClient.getFoundSetManager()).thenReturn(fsm);
		when(fsm.getSharedFoundSet(any(String.class))).thenThrow(new com.servoy.j2db.util.ServoyException(0));
		when(ngFormManager.getCachedFormControllers()).thenReturn(Collections.emptyList());

		try (MockedConstruction<NGClientWebsocketSessionWindows> windows = mockConstruction(
				NGClientWebsocketSessionWindows.class)) {
			DebugUtils.reloadForms(ngClient, List.of(old), false);

			verify(fresh, never()).loadRecords(any());
			assertFalse(windows.constructed().isEmpty());
		}
	}
}
