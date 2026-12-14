# SVY-21959 Coverage baseline (Phase 0)

Source: Jenkins `master/servoy-client` build 196 (SUCCESS), artifact `servoy_ngclient/target/site/jacoco/jacoco.xml`. Inner classes are merged into their top-level class.

## Baseline check

| | Ticket | Measured |
|---|---|---|
| Lines | 38.4% (8,448 of 21,981) | 38.5% (8,473 of 21,981; report-level counter) |
| Branches | 28.1% | 28.1% (4,038 of 14,364) |

The ticket figures are confirmed (covered lines 8,473 vs 8,448, same 21,981 total). Lines needed for 70%: 6,914 more covered lines. The per-class and per-package tables below sum to slightly more (8,524 of 22,095) because the report-level counter is the reference; the difference is small and does not change the ranking.

## Per package

| Package | Lines cov | Lines missed | Line % | Branch cov | Branch missed | Branch % |
|---|---:|---:|---:|---:|---:|---:|
| server/ngclient | 2434 | 5229 | 31.8 | 1114 | 3642 | 23.4 |
| server/ngclient/property/types | 1796 | 3426 | 34.4 | 830 | 2701 | 23.5 |
| server/ngclient/property | 1613 | 1764 | 47.8 | 855 | 1471 | 36.8 |
| server/ngclient/component | 648 | 1127 | 36.5 | 368 | 1085 | 25.3 |
| server/ngclient/template | 519 | 776 | 40.1 | 222 | 673 | 24.8 |
| server/ngclient/scripting | 16 | 536 | 2.9 | 1 | 285 | 0.3 |
| server/ngclient/auth | 1189 | 259 | 82.1 | 487 | 204 | 70.5 |
| server/ngclient/utils | 111 | 157 | 41.4 | 36 | 106 | 25.4 |
| server/ngclient/less | 22 | 109 | 16.8 | 8 | 42 | 16.0 |
| server/ngclient/eventthread | 6 | 108 | 5.3 | 2 | 62 | 3.1 |
| server/ngclient/endpoint | 19 | 65 | 22.6 | 4 | 26 | 13.3 |
| server/ngclient/less/resources | 151 | 15 | 91.0 | 111 | 29 | 79.3 |

## Per class (top-level, inner classes merged), grouped by package, sorted by missed lines

### server/ngclient

| Class | Lines cov | Lines missed | Line % | Branch cov | Branch missed |
|---|---:|---:|---:|---:|---:|
| NGClient | 145 | 608 | 19.3 | 47 | 361 |
| DataAdapterList | 360 | 431 | 45.5 | 229 | 351 |
| ChildrenJSONGenerator | 5 | 353 | 1.4 | 0 | 276 |
| NGClientEntryFilter | 53 | 329 | 13.9 | 6 | 190 |
| AngularFormGenerator | 29 | 305 | 8.7 | 19 | 189 |
| MediaResourcesServlet | 0 | 294 | 0.0 | 0 | 151 |
| NGRuntimeWindow | 102 | 278 | 26.8 | 34 | 139 |
| WebFormUI | 178 | 228 | 43.8 | 74 | 146 |
| FormElementHelper | 278 | 220 | 55.8 | 125 | 231 |
| NGFormServiceHandler | 115 | 180 | 39.0 | 69 | 147 |
| AngularIndexPageWriter | 58 | 178 | 24.6 | 16 | 130 |
| NGClientWebsocketSession | 112 | 163 | 40.7 | 27 | 147 |
| FormElement | 189 | 151 | 55.6 | 118 | 176 |
| NGFoundSetManager | 4 | 149 | 2.6 | 0 | 90 |
| NGFormManager | 194 | 138 | 58.4 | 83 | 155 |
| AbstractMediaResourceServlet | 0 | 106 | 0.0 | 0 | 62 |
| TusServlet | 0 | 101 | 0.0 | 0 | 20 |
| HTMLTagsConverter | 0 | 92 | 0.0 | 0 | 61 |
| NGClientWindow | 106 | 86 | 55.2 | 60 | 94 |
| AngularIndexPageFilter | 0 | 86 | 0.0 | 0 | 70 |
| PersistBasedFormElementImpl | 84 | 83 | 50.3 | 37 | 48 |
| NGRuntimeWindowManager | 43 | 68 | 38.7 | 20 | 77 |
| WebFormComponent | 100 | 66 | 60.2 | 45 | 77 |
| SelectNGSolutionFilter | 0 | 58 | 0.0 | 0 | 32 |
| ClientDesignService | 3 | 54 | 5.3 | 0 | 41 |
| DefaultNavigatorWebComponent | 0 | 49 | 0.0 | 0 | 18 |
| ComponentsModuleGenerator | 0 | 42 | 0.0 | 0 | 18 |
| ColumnBasedValueList | 0 | 38 | 0.0 | 0 | 6 |
| I18NService | 3 | 33 | 8.3 | 0 | 10 |
| NGLocalesFilter | 0 | 29 | 0.0 | 0 | 20 |
| MessageLogger | 2 | 29 | 6.5 | 0 | 8 |
| Rfc5987Util | 0 | 26 | 0.0 | 0 | 8 |
| ClientFunctionsServlet | 0 | 25 | 0.0 | 0 | 8 |
| ServoyClientService | 10 | 24 | 29.4 | 3 | 11 |
| FormElementExtension | 5 | 20 | 20.0 | 0 | 10 |
| StatelessLoginHandler | 89 | 20 | 81.7 | 48 | 20 |
| NGClientPluginAccessProvider | 3 | 17 | 15.0 | 0 | 8 |
| ComponentFactory | 65 | 15 | 81.2 | 38 | 16 |
| ServoyDataConverterContext | 15 | 13 | 53.6 | 0 | 0 |
| NGCachingFilter | 0 | 13 | 0.0 | 0 | 8 |
| MessageRecorder | 0 | 12 | 0.0 | 0 | 2 |
| FormHTMLAndJSGenerator | 22 | 4 | 84.6 | 4 | 4 |
| ComponentContext | 0 | 4 | 0.0 | 0 | 0 |
| NGConsoleLoggerServiceHandler | 2 | 4 | 33.3 | 0 | 2 |
| INGFormElement | 0 | 2 | 0.0 | 0 | 0 |
| IFormElementCache | 0 | 2 | 0.0 | 0 | 0 |
| WebsocketSessionFactory | 0 | 2 | 0.0 | 0 | 0 |
| IWebFormController | 0 | 1 | 0.0 | 0 | 0 |
| IServoyDataConverterContext | 0 | 0 | n/a | 0 | 0 |
| INGFormManager | 0 | 0 | n/a | 0 | 0 |
| INGClientWindow | 0 | 0 | n/a | 0 | 0 |
| INGClientWebsocketSession | 0 | 0 | n/a | 0 | 0 |
| INGApplication | 0 | 0 | n/a | 0 | 0 |
| IMessagesRecorder | 0 | 0 | n/a | 0 | 0 |
| IDataAdapterList | 0 | 0 | n/a | 0 | 0 |
| IContextProvider | 0 | 0 | n/a | 0 | 0 |
| FormElementContext | 21 | 0 | 100.0 | 6 | 2 |
| DefaultNavigator | 7 | 0 | 100.0 | 0 | 0 |
| DefaultComponentPropertiesProvider | 32 | 0 | 100.0 | 6 | 2 |
| IWebFormUI | 0 | 0 | n/a | 0 | 0 |

### server/ngclient/property/types

| Class | Lines cov | Lines missed | Line % | Branch cov | Branch missed |
|---|---:|---:|---:|---:|---:|
| DataproviderTypeSabloValue | 241 | 280 | 46.3 | 166 | 296 |
| ValueListTypeSabloValue | 190 | 257 | 42.5 | 88 | 280 |
| BorderPropertyType | 5 | 243 | 2.0 | 1 | 107 |
| FormComponentPropertyType | 47 | 196 | 19.3 | 27 | 135 |
| MenuTypeSabloValue | 0 | 184 | 0.0 | 0 | 114 |
| ServoyFunctionPropertyType | 1 | 135 | 0.7 | 0 | 106 |
| ValueListPropertyType | 75 | 118 | 38.9 | 41 | 113 |
| FormComponentSabloValue | 0 | 111 | 0.0 | 0 | 50 |
| FormatTypeSabloValue | 96 | 106 | 47.5 | 48 | 118 |
| MenuPropertyType | 6 | 100 | 5.7 | 0 | 72 |
| NGCustomJSONArrayType | 48 | 98 | 32.9 | 36 | 80 |
| CSSPositionPropertyType | 10 | 91 | 9.9 | 4 | 84 |
| NGCustomJSONObjectType | 81 | 89 | 47.6 | 51 | 77 |
| MapPropertyType | 95 | 86 | 52.5 | 44 | 62 |
| MediaPropertyType | 5 | 84 | 5.6 | 1 | 73 |
| FormPropertyType | 25 | 71 | 26.0 | 9 | 65 |
| DatasetPropertyType | 3 | 63 | 4.5 | 0 | 44 |
| TagStringPropertyType | 58 | 63 | 47.9 | 39 | 93 |
| MediaDataproviderPropertyType | 3 | 55 | 5.2 | 0 | 26 |
| SampleDataProvider | 10 | 54 | 15.6 | 6 | 55 |
| UpdateableCSSPosition | 0 | 52 | 0.0 | 0 | 2 |
| FormatPropertyType | 88 | 48 | 64.7 | 41 | 49 |
| NGConversions | 56 | 46 | 54.9 | 37 | 41 |
| RecordPropertyType | 6 | 46 | 11.5 | 0 | 34 |
| TagStringTypeSabloValue | 0 | 41 | 0.0 | 0 | 18 |
| JSEventType | 41 | 36 | 53.2 | 24 | 50 |
| TitleStringPropertyType | 3 | 34 | 8.1 | 0 | 24 |
| FindModeSabloValue | 15 | 32 | 31.9 | 3 | 23 |
| NGFontPropertyType | 3 | 32 | 8.6 | 1 | 21 |
| LabelForPropertyType | 4 | 30 | 11.8 | 0 | 28 |
| NGPointPropertyType | 2 | 30 | 6.2 | 0 | 16 |
| FoundsetReferencePropertyType | 4 | 30 | 11.8 | 0 | 14 |
| NGDimensionPropertyType | 5 | 27 | 15.6 | 1 | 15 |
| FormScopePropertyType | 3 | 24 | 11.1 | 0 | 18 |
| VariantPropertyType | 3 | 23 | 11.5 | 0 | 22 |
| NGVisibleSabloValue | 0 | 22 | 0.0 | 0 | 10 |
| ClientFunctionPropertyType | 3 | 22 | 12.0 | 0 | 10 |
| RuntimeComponentPropertyType | 3 | 21 | 12.5 | 0 | 14 |
| JSDNDEventType | 6 | 18 | 25.0 | 0 | 8 |
| NGStyleClassPropertyType | 12 | 16 | 42.9 | 4 | 14 |
| RelationPropertyType | 12 | 16 | 42.9 | 2 | 16 |
| ServoyAttributesPropertyType | 4 | 16 | 20.0 | 0 | 24 |
| MenuItemPropertyType | 4 | 16 | 20.0 | 0 | 10 |
| ByteArrayResourcePropertyType | 4 | 16 | 20.0 | 0 | 6 |
| NGEnabledSabloValue | 28 | 14 | 66.7 | 21 | 11 |
| ValuelistConfigPropertyType | 4 | 14 | 22.2 | 0 | 6 |
| RowReferencePropertyType | 3 | 14 | 17.6 | 0 | 10 |
| ReferencePropertyType | 36 | 13 | 73.5 | 13 | 15 |
| NGInsetsPropertyType | 3 | 12 | 20.0 | 1 | 7 |
| FoundsetReferencePropertyTypeOld | 4 | 12 | 25.0 | 0 | 2 |
| DataproviderPropertyType | 63 | 12 | 84.0 | 38 | 26 |
| FindModePropertyType | 17 | 12 | 58.6 | 4 | 2 |
| JSNativeJavaObjectType | 4 | 12 | 25.0 | 0 | 6 |
| NGVisiblePropertyType | 2 | 11 | 15.4 | 0 | 4 |
| IDataLinkedType | 7 | 11 | 38.9 | 0 | 12 |
| ValuelistConfigTypeSabloValue | 0 | 10 | 0.0 | 0 | 0 |
| NGColorPropertyType | 6 | 9 | 40.0 | 3 | 5 |
| NGDatePropertyType | 42 | 8 | 84.0 | 21 | 7 |
| ModifiablePropertyType | 3 | 7 | 30.0 | 0 | 0 |
| NGUUIDPropertyType | 6 | 6 | 50.0 | 0 | 4 |
| FunctionRefType | 15 | 6 | 71.4 | 1 | 3 |
| DynamicClientFunctionPropertyType | 15 | 6 | 71.4 | 2 | 2 |
| DatasetConfig | 0 | 6 | 0.0 | 0 | 0 |
| I18NTagStringTypeSabloValue | 0 | 6 | 0.0 | 0 | 0 |
| NGEnabledPropertyType | 7 | 5 | 58.3 | 2 | 2 |
| BasicTagStringTypeSabloValue | 10 | 5 | 66.7 | 2 | 0 |
| ReadonlyPropertyType | 18 | 5 | 78.3 | 6 | 8 |
| ReadonlySabloValue | 48 | 4 | 92.3 | 20 | 8 |
| ServoyStringPropertyType | 18 | 4 | 81.8 | 11 | 7 |
| HTMLStringPropertyType | 8 | 4 | 66.7 | 2 | 2 |
| TitleStringConfig | 0 | 4 | 0.0 | 0 | 0 |
| NGObjectPropertyType | 4 | 3 | 57.1 | 2 | 4 |
| ValueListTypeChangeMonitor | 9 | 3 | 75.0 | 3 | 7 |
| JSUploadPropertyType | 4 | 3 | 57.1 | 0 | 2 |
| BasicI18NTagStringTypeSabloValue | 3 | 3 | 50.0 | 0 | 0 |
| DbIdentPropertyType | 4 | 2 | 66.7 | 0 | 0 |
| PropertyPath | 14 | 1 | 93.3 | 1 | 1 |
| FindModeConfig | 4 | 1 | 80.0 | 0 | 0 |
| ChangeAwareMapWithPrototype | 4 | 0 | 100.0 | 0 | 0 |
| Types | 76 | 0 | 100.0 | 2 | 0 |
| UUIDReferencePropertyType | 2 | 0 | 100.0 | 0 | 0 |
| ReadonlyConfig | 5 | 0 | 100.0 | 0 | 0 |
| NGTabSeqPropertyType | 5 | 0 | 100.0 | 1 | 1 |
| IDesignMapValueConverter | 0 | 0 | n/a | 0 | 0 |
| IFindModeAwareType | 0 | 0 | n/a | 0 | 0 |
| II18NPropertyType | 0 | 0 | n/a | 0 | 0 |
| II18NValue | 0 | 0 | n/a | 0 | 0 |
| IRhinoPrototypeProvider | 0 | 0 | n/a | 0 | 0 |
| ISupportTemplateValue | 0 | 0 | n/a | 0 | 0 |
| ITemplateValueUpdaterType | 0 | 0 | n/a | 0 | 0 |
| IWrapperDataLinkedType | 0 | 0 | n/a | 0 | 0 |
| MediaOptionsPropertyType | 4 | 0 | 100.0 | 0 | 0 |
| TagStringConfig | 8 | 0 | 100.0 | 0 | 0 |
| JSONPropertyType | 3 | 0 | 100.0 | 0 | 0 |

### server/ngclient/property

| Class | Lines cov | Lines missed | Line % | Branch cov | Branch missed |
|---|---:|---:|---:|---:|---:|
| ComponentTypeSabloValue | 0 | 480 | 0.0 | 0 | 330 |
| FoundsetTreeTypeSabloValue | 0 | 407 | 0.0 | 0 | 292 |
| FoundsetTypeSabloValue | 375 | 220 | 63.0 | 238 | 214 |
| ComponentPropertyType | 12 | 125 | 8.8 | 2 | 82 |
| FoundsetLinkedTypeSabloValue | 231 | 122 | 65.4 | 93 | 109 |
| FoundsetPropertyType | 88 | 89 | 49.7 | 31 | 85 |
| FoundsetTreePropertyType | 3 | 64 | 4.5 | 0 | 52 |
| FoundsetTypeViewport | 115 | 44 | 72.3 | 62 | 58 |
| FoundsetTypeChangeMonitor | 213 | 43 | 83.2 | 148 | 80 |
| FoundsetLinkedPropertyType | 62 | 36 | 63.3 | 33 | 41 |
| FoundsetDataAdapterList | 56 | 31 | 64.4 | 38 | 46 |
| ComponentViewportRowDataProvider | 0 | 31 | 0.0 | 0 | 10 |
| ComponentTypeFormElementValue | 0 | 15 | 0.0 | 0 | 10 |
| NGComponentDALContext | 12 | 11 | 52.2 | 7 | 1 |
| ComponentTypeViewportDataChangeMonitor | 0 | 9 | 0.0 | 0 | 6 |
| ChainedRelatedFoundsetSelectionMonitor | 18 | 8 | 69.2 | 4 | 4 |
| FoundsetPropertySelectionListener | 13 | 5 | 72.2 | 6 | 2 |
| ValueListConfig | 15 | 5 | 75.0 | 1 | 1 |
| ViewportClientSideTypes | 118 | 4 | 96.7 | 71 | 13 |
| ViewportDataChangeMonitor | 41 | 3 | 93.2 | 24 | 8 |
| FoundsetTypeRowDataProvider | 14 | 3 | 82.4 | 4 | 4 |
| RecordBasedProperties | 68 | 2 | 97.1 | 30 | 4 |
| FoundsetPropertyTypeConfig | 31 | 2 | 93.9 | 28 | 4 |
| FoundsetTypeViewportDataChangeMonitor | 12 | 1 | 92.3 | 9 | 5 |
| ViewportRowDataProvider | 26 | 1 | 96.3 | 11 | 3 |
| FoundsetLinkedValueChangeHandler | 23 | 1 | 95.8 | 9 | 5 |
| DataproviderConfig | 15 | 1 | 93.8 | 0 | 0 |
| ViewportOperation | 4 | 1 | 80.0 | 0 | 0 |
| FoundsetLinkedViewportRowDataProvider | 19 | 0 | 100.0 | 4 | 2 |
| ICanBeLinkedToFoundset | 0 | 0 | n/a | 0 | 0 |
| IDataLinkedPropertyRegistrationListener | 0 | 0 | n/a | 0 | 0 |
| IDataLinkedPropertyValue | 0 | 0 | n/a | 0 | 0 |
| IFindModeAwarePropertyValue | 0 | 0 | n/a | 0 | 0 |
| IHasUnderlyingState | 0 | 0 | n/a | 0 | 0 |
| INGWebObjectContext | 0 | 0 | n/a | 0 | 0 |
| FoundsetLinkedTypeViewportDataChangeMonitor | 6 | 0 | 100.0 | 2 | 0 |
| FoundsetLinkedConfig | 9 | 0 | 100.0 | 0 | 0 |
| FoundsetInitialPageSizePropertyType | 5 | 0 | 100.0 | 0 | 0 |
| ComponentTypeConfig | 3 | 0 | 100.0 | 0 | 0 |
| BrowserFunction | 6 | 0 | 100.0 | 0 | 0 |

### server/ngclient/component

| Class | Lines cov | Lines missed | Line % | Branch cov | Branch missed |
|---|---:|---:|---:|---:|---:|
| RuntimeWebComponent | 77 | 253 | 23.3 | 49 | 257 |
| WebFormController | 134 | 238 | 36.0 | 81 | 183 |
| RuntimeLegacyComponent | 138 | 229 | 37.6 | 83 | 315 |
| RuntimeWebGroup | 0 | 195 | 0.0 | 0 | 118 |
| EventExecutor | 47 | 116 | 28.8 | 21 | 106 |
| RhinoMapOrArrayWrapper | 79 | 74 | 51.6 | 50 | 66 |
| RhinoConversion | 173 | 22 | 88.7 | 84 | 40 |

### server/ngclient/template

| Class | Lines cov | Lines missed | Line % | Branch cov | Branch missed |
|---|---:|---:|---:|---:|---:|
| FormLayoutGenerator | 125 | 187 | 40.1 | 62 | 146 |
| FormLayoutStructureGenerator | 0 | 185 | 0.0 | 0 | 146 |
| TextualStyle | 33 | 104 | 24.1 | 14 | 94 |
| AbstractFormLayoutProvider | 51 | 53 | 49.0 | 23 | 37 |
| DefaultCSSBoundsHandler | 0 | 43 | 0.0 | 0 | 54 |
| FormTemplateGenerator | 45 | 38 | 54.2 | 25 | 44 |
| FormWrapper | 156 | 37 | 80.8 | 57 | 61 |
| TextualCSS | 0 | 36 | 0.0 | 0 | 16 |
| AnchoredFormLayoutProvider | 13 | 35 | 27.1 | 4 | 24 |
| PartWrapper | 56 | 21 | 72.7 | 15 | 21 |
| FormTemplateObjectWrapper | 40 | 19 | 67.8 | 22 | 28 |
| JSTemplateGenerator | 0 | 18 | 0.0 | 0 | 2 |
| ICSSBoundsHandler | 0 | 0 | n/a | 0 | 0 |
| IFormLayoutProvider | 0 | 0 | n/a | 0 | 0 |

### server/ngclient/scripting

| Class | Lines cov | Lines missed | Line % | Branch cov | Branch missed |
|---|---:|---:|---:|---:|---:|
| ServoyApiObject | 0 | 181 | 0.0 | 0 | 110 |
| WebServiceScriptable | 10 | 159 | 5.9 | 1 | 75 |
| ContainersScope | 0 | 64 | 0.0 | 0 | 26 |
| ContainerScope | 0 | 46 | 0.0 | 0 | 26 |
| WebBaseFunction | 3 | 36 | 7.7 | 0 | 22 |
| WebServiceFunction | 0 | 24 | 0.0 | 0 | 14 |
| ConsoleObject | 0 | 21 | 0.0 | 0 | 10 |
| WebComponentFunction | 3 | 5 | 37.5 | 0 | 2 |

### server/ngclient/auth

| Class | Lines cov | Lines missed | Line % | Branch cov | Branch missed |
|---|---:|---:|---:|---:|---:|
| CloudStatelessAccessManager | 320 | 66 | 82.9 | 135 | 51 |
| OAuthHandler | 231 | 60 | 79.4 | 80 | 46 |
| JWTValidator | 29 | 40 | 42.0 | 11 | 20 |
| OAuthUtils | 133 | 33 | 80.1 | 56 | 37 |
| OktaApi | 0 | 12 | 0.0 | 0 | 2 |
| AppleIDApi | 0 | 10 | 0.0 | 0 | 0 |
| SvyID | 14 | 8 | 63.6 | 3 | 3 |
| AuthenticatorManager | 91 | 7 | 92.9 | 41 | 9 |
| StatelessLoginUtils | 26 | 6 | 81.2 | 11 | 5 |
| AppleIDService | 0 | 5 | 0.0 | 0 | 0 |
| HTMLWriter | 29 | 3 | 90.6 | 13 | 3 |
| I18NTagResolver | 9 | 3 | 75.0 | 3 | 1 |
| AuthenticatorManagerCreator | 5 | 2 | 71.4 | 4 | 1 |
| QuerySanitizer | 46 | 1 | 97.9 | 43 | 13 |
| OAuthPropertyResolver | 29 | 1 | 96.7 | 21 | 3 |
| CloudResponseHandler | 12 | 1 | 92.3 | 2 | 2 |
| AbstractAuthenticatorManager | 123 | 1 | 99.2 | 38 | 6 |
| IAuthenticatorManager | 1 | 0 | 100.0 | 0 | 0 |
| ITokenRevocable | 0 | 0 | n/a | 0 | 0 |
| DefaultLoginManager | 27 | 0 | 100.0 | 14 | 0 |
| LoginResult | 35 | 0 | 100.0 | 0 | 0 |
| SvyTokenBuilder | 29 | 0 | 100.0 | 12 | 2 |

### server/ngclient/utils

| Class | Lines cov | Lines missed | Line % | Branch cov | Branch missed |
|---|---:|---:|---:|---:|---:|
| MiniMap | 52 | 80 | 39.4 | 20 | 36 |
| FormComponentUtils | 0 | 47 | 0.0 | 0 | 42 |
| NGUtils | 59 | 30 | 66.3 | 16 | 28 |

### server/ngclient/less

| Class | Lines cov | Lines missed | Line % | Branch cov | Branch missed |
|---|---:|---:|---:|---:|---:|
| FlattenedSolutionLessFileManager | 0 | 37 | 0.0 | 0 | 16 |
| LessJSCompiler | 0 | 27 | 0.0 | 0 | 8 |
| LessCompiler | 0 | 23 | 0.0 | 0 | 6 |
| LessFileMananger | 11 | 10 | 52.4 | 5 | 5 |
| JLessCompiler | 4 | 6 | 40.0 | 0 | 0 |
| ServoyLessReaderFactory | 7 | 6 | 53.8 | 3 | 7 |

### server/ngclient/eventthread

| Class | Lines cov | Lines missed | Line % | Branch cov | Branch missed |
|---|---:|---:|---:|---:|---:|
| NGClientWebsocketSessionWindows | 6 | 53 | 10.2 | 2 | 42 |
| NGEvent | 0 | 30 | 0.0 | 0 | 8 |
| NGEventDispatcher | 0 | 25 | 0.0 | 0 | 12 |

### server/ngclient/endpoint

| Class | Lines cov | Lines missed | Line % | Branch cov | Branch missed |
|---|---:|---:|---:|---:|---:|
| NGClientEndpoint | 6 | 31 | 16.2 | 0 | 12 |
| RecordingEndpoint | 0 | 27 | 0.0 | 0 | 10 |
| NGClientSideWindowState | 13 | 7 | 65.0 | 4 | 4 |

### server/ngclient/less/resources

| Class | Lines cov | Lines missed | Line % | Branch cov | Branch missed |
|---|---:|---:|---:|---:|---:|
| ThemeResourceLoader | 79 | 15 | 84.0 | 46 | 12 |
| LessPropertiesPatcher | 72 | 0 | 100.0 | 65 | 17 |


## Classes that cannot (easily) be unit tested

Listed only; the JaCoCo configuration is unchanged and no exclusions are proposed. Judgement is based on class names and package, not on a code review.

- `MediaResourcesServlet`, `NGClientEntryFilter`, `AngularIndexPageWriter`: servlet or filter classes. Testable with mocked servlet request/response, but not with a running container (Phase 3).
- `NGClient`, `NGClientWebsocketSession`, `NGRuntimeWindow`, `NGFormServiceHandler`: need a full client session and websocket environment (`TestNGClient` covers part of it) (Phase 3).
- `eventthread.NGClientWebsocketSessionWindows` and the rest of `eventthread`: coupled to websocket sessions and the event-dispatch thread; needs mocks.
- `endpoint`: websocket endpoint classes bound to the container (Tomcat/Jakarta websocket API); needs mocked sessions.
- `scripting.ServoyApiObject`, `WebServiceScriptable`, `ContainerScope`, `ContainersScope`: Rhino scriptables that need an `IApplication` and a loaded solution.
- `template.FormLayoutStructureGenerator` and `AngularFormGenerator`/`ChildrenJSONGenerator`: need a loaded solution with layout containers and form elements (`AbstractSolutionTest` / `TestRepository`).
- `less.FlattenedSolutionLessFileManager`: needs a `FlattenedSolution`.

None of these needs a running Servoy Developer by itself; they need mocks or the existing test helpers.


