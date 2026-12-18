/*
 This file belongs to the Servoy development and deployment environment, Copyright (C) 1997-2018 Servoy BV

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

package com.servoy.j2db.server.ngclient;

import java.awt.Dimension;
import java.awt.Point;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.lang.reflect.Method;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.json.JSONWriter;
import org.sablo.Container;
import org.sablo.websocket.TypedData;
import org.sablo.websocket.utils.JSONUtils.FullValueToJSONConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.inet.lib.less.CompressCssFormatter;
import com.inet.lib.less.CssFormatter;
import com.inet.lib.less.Formattable;
import com.inet.lib.less.Less;
import com.inet.lib.less.LessParser;
import com.inet.lib.less.ReaderFactory;
import com.inet.lib.less.Rule;
import com.servoy.base.persistence.constants.IContentSpecConstantsBase;
import com.servoy.j2db.FlattenedSolution;
import com.servoy.j2db.persistence.BaseComponent;
import com.servoy.j2db.persistence.CSSPosition;
import com.servoy.j2db.persistence.CSSPositionUtils;
import com.servoy.j2db.persistence.FlattenedForm;
import com.servoy.j2db.persistence.Form;
import com.servoy.j2db.persistence.IAnchorConstants;
import com.servoy.j2db.persistence.IContentSpecConstants;
import com.servoy.j2db.persistence.IFormElement;
import com.servoy.j2db.persistence.IPersist;
import com.servoy.j2db.persistence.IRepository;
import com.servoy.j2db.persistence.ISupportCSSPosition;
import com.servoy.j2db.persistence.ISupportScrollbars;
import com.servoy.j2db.persistence.LayoutContainer;
import com.servoy.j2db.persistence.Part;
import com.servoy.j2db.persistence.PositionComparator;
import com.servoy.j2db.server.headlessclient.dataui.AbstractFormLayoutProvider;
import com.servoy.j2db.server.ngclient.INGClientWindow.IFormHTMLAndJSGenerator;
import com.servoy.j2db.server.ngclient.less.ServoyLessReaderFactory;
import com.servoy.j2db.server.ngclient.template.FormTemplateObjectWrapper;
import com.servoy.j2db.server.ngclient.template.FormWrapper;
import com.servoy.j2db.server.ngclient.template.PartWrapper;
import com.servoy.j2db.util.PersistHelper;
import com.servoy.j2db.util.Utils;

/**
 * @author jcompagner
 * @since 2021.03
 */
public class AngularFormGenerator implements IFormHTMLAndJSGenerator
{
	private static final Logger LOG = LoggerFactory.getLogger("FormOutputGenerator"); //$NON-NLS-1$
	private static final Method RULE_GET_SELECTORS = getRuleMethod("getSelectors"); //$NON-NLS-1$
	private static final Method RULE_GET_SUBRULES = getRuleMethod("getSubrules"); //$NON-NLS-1$

	private final NGClient client;
	private final Form form;
	private final String realFormName;
	private final FlattenedSolution flattenedSolution;
	private final boolean isDesigner;
	private final boolean isFormTemplate;
	private final boolean isSampleData;
	private final LayoutContainer zoomedInContainer;

	public AngularFormGenerator(NGClient client, Form form, String realFormName, boolean isDesigner)
	{
		this.client = client;
		this.form = form;
		this.realFormName = realFormName;
		this.flattenedSolution = null;
		this.isDesigner = isDesigner;
		this.isFormTemplate = false;
		this.isSampleData = false;
		this.zoomedInContainer = null;
	}

	public AngularFormGenerator(FlattenedSolution fs, Form form, String realFormName, boolean isDesigner, LayoutContainer zoomedInContainer)
	{
		this(fs, form, realFormName, isDesigner, false, zoomedInContainer);
	}

	/**
	 * Headless form-template generation variant (SVY-21460): same as the designer/client generation but with an explicit
	 * form-template mode that opens only the custom-array / custom-object template-value emission (see
	 * {@link FormElement#isFormTemplate()}), WITHOUT turning on any other designer behaviour. Pass {@code isDesigner=false}
	 * and {@code formTemplate=true} to get a non-designer render that still includes custom-type typed properties.
	 */
	public AngularFormGenerator(FlattenedSolution fs, Form form, String realFormName, boolean isDesigner, boolean formTemplate,
		LayoutContainer zoomedInContainer)
	{
		this(fs, form, realFormName, isDesigner, formTemplate, false, zoomedInContainer);
	}

	/**
	 * Sample-data form-template generation variant (SVY-21610): as the form-template variant above, but additionally asks
	 * the property types to write synthetic, deterministic sample values (a dataprovider value,
	 * {@link SampleDataProvider#SAMPLE_ROW_COUNT} foundset rows) so the stateless render shows data instead of empty
	 * component chrome.
	 *
	 * @throws IllegalArgumentException when {@code sampleData} is requested without {@code formTemplate}: sample data is
	 *             only ever produced by the form-template render, never by the designer or a real client.
	 */
	public AngularFormGenerator(FlattenedSolution fs, Form form, String realFormName, boolean isDesigner, boolean formTemplate, boolean sampleData,
		LayoutContainer zoomedInContainer)
	{
		if (sampleData && !formTemplate)
		{
			throw new IllegalArgumentException("sampleData requires formTemplate mode (SVY-21610)");
		}
		this.flattenedSolution = fs;
		this.form = form;
		this.realFormName = realFormName;
		this.client = null;
		this.isDesigner = isDesigner;
		this.isFormTemplate = formTemplate;
		this.isSampleData = sampleData;
		this.zoomedInContainer = zoomedInContainer;
	}

	@SuppressWarnings("nls")
	@Override
	public String generateHTMLTemplate()
	{
		return "";
	}

	@Override
	public String generateJS() throws IOException
	{
		return generateJS(getAContext());
	}

	@SuppressWarnings("nls")
	public String generateJS(ServoyDataConverterContext servoyDataConverterContext) throws IOException
	{
		IWebFormController cachedFormController = client != null ? client.getFormManager().getCachedFormController(realFormName) : null;

		FormTemplateObjectWrapper formTemplate = new FormTemplateObjectWrapper(servoyDataConverterContext, true, false, false);
		FormWrapper formWrapper = formTemplate.getFormWrapper(form);

		// for this form it is really just some json.
		StringWriter stringWriter = new StringWriter();
		final JSONWriter writer = new JSONWriter(stringWriter);
		writer.object();
		writer.key(realFormName);
		writer.object();
		writer.key("responsive");
		writer.value(form.isResponsiveLayout());
		List<Form> allForms = null;
		if (form instanceof FlattenedForm ff)
		{
			allForms = ff.getAllForms();
			Collections.reverse(allForms);
		}
		else
		{
			allForms = List.of(form);
		}
		writer.key("formCss");
		writer.object();
		for (Form frm : allForms)
		{
			if (frm.getFormCss() != null)
			{
				try
				{
					String parsed = parseLess(frm.getFormCss(), frm.getName(), servoyDataConverterContext.getSolution());

					writer.key(frm.getName());
					writer.value(parsed);
				}
				catch (Exception e)
				{
					LOG.atError().setCause(e).log("The form {} has less/css which can't be parsed, message: {}", frm.getName(), e.getMessage());
				}
			}
		}
		writer.endObject();


		writer.key("size");
		writer.object();
		writer.key("width");
		writer.value(form.getWidth());
		writer.key("height");
		writer.value(form.getSize().getHeight());
		writer.endObject();
		writer.key("children");
		// write the default form value object.
		writer.array();
		writer.object();
		writer.key("name");
		writer.value("");
		writer.key("model");
		writer.object();
		Map<String, Object> containerProperties = null;
		if (cachedFormController != null && cachedFormController.getFormUI() instanceof Container)
		{
			// write the properties of the formUI itself using an already present form controller
			Container con = (Container)cachedFormController.getFormUI();
			TypedData<Map<String, Object>> typedProperties = con.getProperties();
			con.clearChanges();
			con.writeProperties(FullValueToJSONConverter.INSTANCE, null, writer, typedProperties);
			containerProperties = typedProperties.content;
		}
		final Map<String, Object> finalContainerProperties = containerProperties;
		if (formWrapper != null)
		{
			// write the remaining (not already written) properties of the form using FormWrapper
			Map<String, Object> properties = formWrapper.getProperties();
			Object styleclass = properties.get(IContentSpecConstants.PROPERTY_STYLECLASS);
			if (form.isResponsiveLayout())
			{
				if (styleclass == null) styleclass = "";
				int scrollBars = form.getScrollbars();
				String overflowX = "svy-overflowx-auto"; //$NON-NLS-1$
				if (!isDesigner)
				{
					if ((scrollBars & ISupportScrollbars.HORIZONTAL_SCROLLBAR_NEVER) == ISupportScrollbars.HORIZONTAL_SCROLLBAR_NEVER)
						overflowX = "svy-overflowx-hidden"; //$NON-NLS-1$
					else if ((scrollBars & ISupportScrollbars.HORIZONTAL_SCROLLBAR_ALWAYS) == ISupportScrollbars.HORIZONTAL_SCROLLBAR_ALWAYS)
						overflowX = "svy-overflowx-scroll"; //$NON-NLS-1$
				}
				styleclass += " " + overflowX;
				String overflowY = "svy-overflowy-auto"; //$NON-NLS-1$
				if (!isDesigner)
				{
					if ((scrollBars & ISupportScrollbars.VERTICAL_SCROLLBAR_NEVER) == ISupportScrollbars.VERTICAL_SCROLLBAR_NEVER)
						overflowY = "svy-overflowy-hidden"; //$NON-NLS-1$
					else if ((scrollBars & ISupportScrollbars.VERTICAL_SCROLLBAR_ALWAYS) == ISupportScrollbars.VERTICAL_SCROLLBAR_ALWAYS)
						overflowY = "svy-overflowy-scroll"; //$NON-NLS-1$
				}
				styleclass += " " + overflowY;
				properties.put(IContentSpecConstants.PROPERTY_STYLECLASS, styleclass);
			}

			properties.forEach((key, value) -> {
				if (finalContainerProperties == null || !finalContainerProperties.containsKey(key))
				{
					writer.key(key);
					if (value instanceof Integer || value instanceof Long)
					{
						writer.value(((Number)value).longValue());
					}
					else if (value instanceof Float || value instanceof Double)
					{
						writer.value(((Number)value).doubleValue());
					}
					else if (value instanceof Boolean)
					{
						writer.value(((Boolean)value).booleanValue());
					}
					else if (value instanceof Dimension)
					{
						writer.object();
						writer.key("width");
						writer.value(((Dimension)value).getWidth());
						writer.key("height");
						writer.value(((Dimension)value).getHeight());
						writer.endObject();
					}
					else if (value instanceof Point)
					{
						writer.object();
						writer.key("x");
						writer.value(((Point)value).getX());
						writer.key("y");
						writer.value(((Point)value).getY());
						writer.endObject();
					}
					else
					{
						writer.value(value);
					}
				}
			});
		}
		writer.endObject();
		writer.endObject();
		if (form.isResponsiveLayout())
		{
			// write form contents (layout / components)
			if (zoomedInContainer != null)
			{
				PersistHelper.getFlattenedPersist(flattenedSolution, form, zoomedInContainer).acceptVisitor(new ChildrenJSONGenerator(writer,
					servoyDataConverterContext, form, null,
					null, form, true, isDesigner, isFormTemplate, isSampleData), PositionComparator.RESPONSIVE_PERSIST_COMPARATOR);
			}
			else
			{
				form.acceptVisitor(new ChildrenJSONGenerator(writer,
					servoyDataConverterContext, form, null,
					null, form, true, isDesigner, isFormTemplate, isSampleData), PositionComparator.RESPONSIVE_PERSIST_COMPARATOR);
			}

		}
		else
		{
			// write form contents (part / components)
			Iterator<Part> it = form.getParts();
			while (it.hasNext())
			{
				Part part = it.next();
				if (!Part.rendersOnlyInPrint(part.getPartType()))
				{
					writer.object();
					writer.key("part");
					writer.value(true);
					writer.key("name");
					writer.value(PartWrapper.getName(part));
					writer.key("classes");
					writer.array();
					writer.value("svy-" + PartWrapper.getName(part));
					if (part.getStyleClass() != null)
					{
						writer.value(part.getStyleClass());
					}
					writer.endArray();
					writer.key("layout");
					writer.object();
					writer.key("position");
					writer.value("absolute");
					writer.key("left");
					writer.value("0px");
					writer.key("right");
					writer.value("0px");
					int top = form.getPartStartYPos(part.getUUID().toString());
					if (part.getPartType() <= Part.BODY)
					{
						writer.key("top");
						writer.value(top + "px");
					}
					if (part.getPartType() >= Part.BODY)
					{
						writer.key("bottom");
						writer.value(form.getSize().height - part.getHeight() + "px");
					}
					if (part.getPartType() != Part.BODY)
					{
						writer.key("height");
						writer.value((part.getHeight() - top) + "px");
					}
					if (part.getBackground() != null && !form.getTransparent())
					{
						writer.key("background-color");
						writer.value(PersistHelper.createColorString(part.getBackground()));
					}
					if (part.getPartType() == Part.BODY)
					{
						writer.key("overflow-x");
						writer.value(AbstractFormLayoutProvider.getCSSScrolling(form.getScrollbars(), true));
						writer.key("overflow-y");
						writer.value(AbstractFormLayoutProvider.getCSSScrolling(form.getScrollbars(), false));
					}
					else
					{
						writer.key("overflow");
						writer.value("hidden"); //$NON-NLS-1$
					}
					writer.endObject();
					writer.key("children");
					// write the default form value object.
					writer.array();

					form.acceptVisitor(new ChildrenJSONGenerator(writer,
						servoyDataConverterContext, form,
						null,
						part, form, true, isDesigner, isFormTemplate, isSampleData), ChildrenJSONGenerator.FORM_INDEX_WITH_HIERARCHY_COMPARATOR);
					writer.endArray();
					writer.endObject();
				}
			}
		}
		writer.endArray();
		writer.endObject();
		writer.endObject();

		String string = stringWriter.toString();

//		System.err.println(string);
		return string;
	}

	/**
	 * @param frm
	 * @return
	 * @throws MalformedURLException
	 */
	public static String parseLess(String formCss, String formName, FlattenedSolution fs) throws Exception
	{
		LessParser parser = new LessParser();
		URL baseUrl = URI.create("http://localhost").toURL();
		ReaderFactory readerFactory = new ServoyLessReaderFactory(fs, formName + ".less");
		parser.parse(baseUrl, new StringReader(formCss), readerFactory);
		List<Formattable> rules = parser.getRules();
		Function<String, String> scoper = selector -> isAtRule(selector) ? selector
			: selector.contains(" ") ? selector.replaceFirst(" ", "[svy-" + formName + "] ") : selector + "[svy-" + formName + ']';
		rules.forEach(r -> {
			if (r instanceof Rule rule)
			{
				scopeRule(rule, scoper);
			}
		});
		CssFormatter formatter = new CompressCssFormatter();
		parser.parseLazy(formatter);
		StringBuilder builder = new StringBuilder();
		formatter.format(parser, baseUrl, readerFactory, builder, Collections.singletonMap(Less.REWRITE_URLS, "all"));
		return builder.toString();
	}

	/**
	 * SVY-21592 the form scope goes on the selectors of normal rules only. Conditional at-rules (@media, @supports, @container, @document)
	 * keep their condition and the scope goes on the rules inside them; other at-rules (@keyframes, @font-face, ...) are left as they are.
	 * jlessc does not expose the selectors and nested rules of a Rule, so they are read with reflection; when that is not possible
	 * the at-rule condition is still kept intact, only the rules inside it stay unscoped.
	 */
	private static void scopeRule(Rule rule, Function<String, String> scoper)
	{
		String[] selectors = getRuleSelectors(rule);
		if (selectors == null || selectors.length == 0 || !isAtRule(selectors[0]))
		{
			rule.rewriteSelectors(scoper);
		}
		else if (isConditionalAtRule(selectors[0]))
		{
			for (Rule subrule : getSubrules(rule))
			{
				scopeRule(subrule, scoper);
			}
		}
	}

	/**
	 * An at-rule starts with "@", but "@{name}" is a LESS interpolated selector and is scoped like any other selector.
	 */
	private static boolean isAtRule(String selector)
	{
		String trimmed = selector.trim();
		return trimmed.startsWith("@") && !trimmed.startsWith("@{");
	}

	/**
	 * At-rules whose block holds style rules; those inner rules get the form scope as well, otherwise they would apply to
	 * every form.
	 */
	private static boolean isConditionalAtRule(String selector)
	{
		String atRule = selector.trim();
		return atRule.startsWith("@media") || atRule.startsWith("@supports") || atRule.startsWith("@container") || atRule.startsWith("@document") ||
			atRule.startsWith("@layer") || atRule.startsWith("@scope") || atRule.startsWith("@starting-style");
	}

	private static String[] getRuleSelectors(Rule rule)
	{
		try
		{
			return RULE_GET_SELECTORS != null ? (String[])RULE_GET_SELECTORS.invoke(rule) : null;
		}
		catch (ReflectiveOperationException e)
		{
			LOG.warn("Can't read the selectors of a less rule", e); //$NON-NLS-1$
			return null;
		}
	}

	@SuppressWarnings("unchecked")
	private static List<Rule> getSubrules(Rule rule)
	{
		try
		{
			List<Rule> subrules = RULE_GET_SUBRULES != null ? (List<Rule>)RULE_GET_SUBRULES.invoke(rule) : null;
			return subrules != null ? subrules : Collections.emptyList();
		}
		catch (ReflectiveOperationException e)
		{
			LOG.warn("Can't read the nested rules of a less rule", e); //$NON-NLS-1$
			return Collections.emptyList();
		}
	}

	private static Method getRuleMethod(String name)
	{
		try
		{
			Method method = Rule.class.getDeclaredMethod(name);
			method.setAccessible(true);
			return method;
		}
		catch (Exception e)
		{
			LOG.warn("Less Rule." + name + "() not available, @media rules in form less will not be scoped to the form", e); //$NON-NLS-1$ //$NON-NLS-2$
			return null;
		}
	}

	@SuppressWarnings("nls")
	public static void writePosition(JSONWriter writer, IPersist o, Form form, WebFormComponent webComponent, boolean isDesigner)
	{
		// support for anchored old forms, convert to css position
		if (o instanceof BaseComponent && ((BaseComponent)o).getCssPosition() == null && !form.isResponsiveLayout())
		{
			Point location = ((IFormElement)o).getLocation();
			Dimension size = ((IFormElement)o).getSize();
			if (webComponent != null)
			{
				Object runtimeValue = webComponent.getProperty(IContentSpecConstantsBase.PROPERTY_LOCATION);
				if (runtimeValue instanceof Point)
				{
					location = (Point)runtimeValue;
				}
				runtimeValue = webComponent.getProperty(IContentSpecConstantsBase.PROPERTY_SIZE);
				if (runtimeValue instanceof Dimension)
				{
					size = (Dimension)runtimeValue;
				}
			}
			if (location != null && size != null)
			{
				int anchorFlags = ((BaseComponent)o).getAnchors();
				boolean anchoredTop = (anchorFlags & IAnchorConstants.NORTH) != 0;
				boolean anchoredRight = (anchorFlags & IAnchorConstants.EAST) != 0;
				boolean anchoredBottom = (anchorFlags & IAnchorConstants.SOUTH) != 0;
				boolean anchoredLeft = (anchorFlags & IAnchorConstants.WEST) != 0;

				if (!anchoredLeft && !anchoredRight) anchoredLeft = true;
				if (!anchoredTop && !anchoredBottom) anchoredTop = true;
				writer.key("position");
				writer.object();

				if (anchoredTop)
				{
					writer.key("top");
					writer.value(location.y + "px");
				}
				if (anchoredBottom)
				{
					writer.key("bottom");
					int partHeight = form.getSize().height;
					if (!isDesigner)
					{
						// search for element's part using its design time location
						Part prt = form.getPartAt(((IFormElement)o).getLocation().y);
						if (prt != null)
						{
							int prtEnd = prt.getHeight();
							if (prtEnd > form.getSize().height) prtEnd = form.getSize().height;
							partHeight = prtEnd - form.getPartStartYPos(prt.getUUID().toString());
						}
					}
					writer.value(partHeight - location.y - size.height + "px");
				}
				if (!anchoredTop || !anchoredBottom)
				{
					writer.key("height");
					writer.value(size.height + "px");
				}
				if (anchoredLeft)
				{
					writer.key("left");
					writer.value(location.x + "px");
				}
				if (anchoredRight)
				{
					writer.key("right");
					writer.value((form.getWidth() - location.x - size.width) + "px");
				}
				if (!anchoredLeft || !anchoredRight)
				{
					writer.key("width");
					writer.value(size.width + "px");
				}
				if (anchoredTop && anchoredBottom)
				{
					writer.key("min-height");
					writer.value(size.height + "px");
				}
				if (anchoredLeft && anchoredRight)
				{
					writer.key("min-width");
					writer.value(size.width + "px");
				}

				writer.endObject();
			}
		}
	}

	@SuppressWarnings("nls")
	public static void writeCSSPosition(JSONWriter writer, ISupportCSSPosition o, Form form, boolean isDesigner, CSSPosition position)
	{
		writer.key("position");
		writer.object();
		if (CSSPositionUtils.isSet(position.left))
		{
			writer.key("left").value(CSSPositionUtils.getCSSValue(position.left));
		}
		String top = position.top;
		String bottom = position.bottom;
		if (!isDesigner && !Utils.getAsBoolean(((Form)o.getAncestor(IRepository.FORMS)).isFormComponent()))
		{
			Point location = CSSPositionUtils.getLocation(o, form);
			Part prt = form.getPartAt(location.y);
			if (prt != null)
			{
				if (CSSPositionUtils.isSet(position.top))
				{
					int topStart = form.getPartStartYPos(prt.getUUID().toString());
					if (topStart > 0)
					{
						if (top.endsWith("px"))
						{
							top = top.substring(0, top.length() - 2);
						}
						int topInteger = Utils.getAsInteger(top, -1);
						if (topInteger != -1)
						{
							top = String.valueOf(topInteger - topStart);
						}
						else
						{
							top = "calc(" + top + " - " + topStart + "px)";
						}
					}
				}
				if (CSSPositionUtils.isSet(position.bottom))
				{
					int extraHeight = form.getSize().height - prt.getHeight();
					if (extraHeight > 0)
					{
						if (bottom.endsWith("px"))
						{
							bottom = bottom.substring(0, bottom.length() - 2);
						}
						int bottomInteger = Utils.getAsInteger(bottom, -1);
						if (bottomInteger != -1)
						{
							bottom = String.valueOf(bottomInteger - extraHeight);
						}
						else
						{
							bottom = "calc(" + bottom + " - " + extraHeight + "px)";
						}
					}
				}
			}
		}
		if (CSSPositionUtils.isSet(position.top))
		{
			writer.key("top").value(CSSPositionUtils.getCSSValue(top));
		}
		if (CSSPositionUtils.isSet(position.bottom))
		{
			writer.key("bottom").value(CSSPositionUtils.getCSSValue(bottom));
		}
		if (CSSPositionUtils.isSet(position.right))
		{
			writer.key("right").value(CSSPositionUtils.getCSSValue(position.right));
		}
		if (CSSPositionUtils.isSet(position.width))
		{
			if (CSSPositionUtils.isSet(position.left) && CSSPositionUtils.isSet(position.right))
			{
				writer.key("min-width").value(CSSPositionUtils.getCSSValue(position.width));
			}
			else
			{
				writer.key("width").value(CSSPositionUtils.getCSSValue(position.width));
			}
		}
		if (CSSPositionUtils.isSet(position.height))
		{
			if (CSSPositionUtils.isSet(position.top) && CSSPositionUtils.isSet(position.bottom))
			{
				writer.key("min-height").value(CSSPositionUtils.getCSSValue(position.height));
			}
			else
			{
				writer.key("height").value(CSSPositionUtils.getCSSValue(position.height));
			}
		}
		writer.endObject();
	}

	private ServoyDataConverterContext getAContext()
	{
		if (client != null)
		{
			IWebFormController cachedFormController = client.getFormManager().getCachedFormController(realFormName);
			return cachedFormController != null ? new ServoyDataConverterContext(cachedFormController)
				: new ServoyDataConverterContext(client);
		}
		return new ServoyDataConverterContext(flattenedSolution);
	}


	@Override
	public boolean waitForBackgroundFormLoad()
	{
		return false;
	}

}
