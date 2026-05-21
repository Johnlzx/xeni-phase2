package com.cosxai.legalcase.util.expression;

import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Handles template substitution in array values using Handlebars-like syntax.
 *
 * <p>
 * Supported patterns:
 * <ul>
 * <li>substituteTemplate(arrayField, templateVar=path.to.value) - substitutes
 * {{templateVar}} in array values</li>
 * <li>substituteTemplate(arrayField, templateVar=path1+' '+path2) - concatenates multiple
 * paths with literals</li>
 * <li>substituteTemplate(arrayField, var1=path1, var2=path2) - multiple template
 * variables</li>
 * </ul>
 *
 * <p>
 * Example: substituteTemplate(selectedIncomeTypes,
 * sponsorFullName=sponsor.name.givenName+' '+sponsor.name.familyName) Replaces
 * "{{sponsorFullName}}'s employment" with "John Smith's employment"
 *
 * <p>
 * Example with multiple variables: substituteTemplate(applicantSelection,
 * sponsorFullName=sponsor.name.givenName+' '+sponsor.name.familyName,
 * applicantFullName=personalDetails.givenName+' '+personalDetails.familyName)
 */
@Slf4j
public class TemplateSubstitutionHandler implements ExpressionHandler {

    private static final Pattern SUBSTITUTE_TEMPLATE_PATTERN = Pattern
        .compile("substituteTemplate\\s*\\(\\s*([\\w.]+)\\s*,\\s*(.+)\\s*\\)");

    private static final Pattern TEMPLATE_VAR_PATTERN = Pattern.compile("\\{\\{([\\w]+)}}");

    @Override
    public boolean canHandle(String expression) {
        if (expression == null || expression.isBlank()) {
            return false;
        }
        return SUBSTITUTE_TEMPLATE_PATTERN.matcher(expression.trim()).matches();
    }

    @Override
    public Object evaluate(String expression, Map<String, Object> currentData, Map<String, Object> rootData) {
        Matcher matcher = SUBSTITUTE_TEMPLATE_PATTERN.matcher(expression.trim());
        if (!matcher.matches()) {
            log.debug("Expression '{}' does not match substituteTemplate() pattern", expression);
            return null;
        }

        String fieldPath = matcher.group(1);
        String templateDefinition = matcher.group(2);

        // Get the field value from profile data
        Object fieldValue = DataAccessHelper.getNestedValue(fieldPath, currentData, rootData);
        if (fieldValue == null) {
            log.debug("Field '{}' not found, returning null", fieldPath);
            return null;
        }

        // Parse template variable definition and resolve values
        Map<String, String> templateVars = parseTemplateDefinition(templateDefinition, currentData, rootData);

        // Handle both array and string types
        if (fieldValue instanceof List) {
            // Array: substitute templates in each element
            List<String> result = new ArrayList<>();
            for (Object item : (List<?>) fieldValue) {
                if (item instanceof String stringValue) {
                    String substituted = substituteTemplateVars(stringValue, templateVars);
                    result.add(substituted);
                }
                else if (item != null) {
                    result.add(item.toString());
                }
            }
            log.debug("Evaluated substituteTemplate({}): {} array items processed with vars {}", fieldPath,
                    result.size(), templateVars.keySet());
            return result;
        }
        else if (fieldValue instanceof String stringValue) {
            // String: substitute templates directly
            String result = substituteTemplateVars(stringValue, templateVars);
            log.debug("Evaluated substituteTemplate({}): string value processed with vars {}", fieldPath,
                    templateVars.keySet());
            return result;
        }
        else {
            log.debug("Field '{}' is not an array or string (type: {}), returning null", fieldPath,
                    fieldValue.getClass().getSimpleName());
            return null;
        }
    }

    /**
     * Parse template definition and resolve field values. Supports multiple variable
     * definitions separated by commas. Format: varName=path1+' '+path2, var2=path3 (+
     * concatenates field values and literals)
     * @param definition the template definitions (e.g.,
     * "sponsorFullName=sponsor.name.givenName+' '+sponsor.name.familyName,
     * applicantFullName=personalDetails.givenName+' '+personalDetails.familyName")
     * @param currentData the current context data
     * @param rootData the root data object
     * @return map of template variable names to resolved values
     */
    private Map<String, String> parseTemplateDefinition(String definition, Map<String, Object> currentData,
            Map<String, Object> rootData) {
        Map<String, String> vars = new HashMap<>();

        // Split by comma followed by variable name pattern (lookahead for varName=)
        // This handles: var1=path1+' '+path2, var2=path3
        String[] varDefinitions = definition.split(",\\s*(?=\\w+\\s*=)");

        for (String varDef : varDefinitions) {
            String trimmedVarDef = varDef.trim();
            if (trimmedVarDef.isEmpty()) {
                continue;
            }

            // Parse format: varName=path1+path2+...
            String[] parts = trimmedVarDef.split("=", 2);
            if (parts.length != 2) {
                log.warn("Invalid template variable definition format: {}", trimmedVarDef);
                continue;
            }

            String varName = parts[0].trim();
            String pathExpression = parts[1].trim();

            // Handle concatenation with + operator
            String[] paths = pathExpression.split("\\+");
            StringBuilder value = new StringBuilder();

            for (String path : paths) {
                String trimmedPath = path.trim();
                // Check if it's a literal string (enclosed in single or double quotes)
                if ((trimmedPath.startsWith("'") && trimmedPath.endsWith("'"))
                        || (trimmedPath.startsWith("\"") && trimmedPath.endsWith("\""))) {
                    // Extract literal value (remove quotes)
                    value.append(trimmedPath.substring(1, trimmedPath.length() - 1));
                }
                else {
                    // Resolve field path
                    Object fieldValue = DataAccessHelper.getNestedValue(trimmedPath, currentData, rootData);
                    if (fieldValue != null) {
                        value.append(fieldValue.toString());
                    }
                }
            }

            vars.put(varName, value.toString());
            log.debug("Parsed template var: {} = '{}'", varName, value);
        }

        return vars;
    }

    /**
     * Substitute template variables in a string value.
     * @param template the template string with {{varName}} placeholders
     * @param vars the resolved variable values
     * @return the substituted string
     */
    private String substituteTemplateVars(String template, Map<String, String> vars) {
        if (template == null) {
            return null;
        }

        String result = template;
        Matcher matcher = TEMPLATE_VAR_PATTERN.matcher(template);

        while (matcher.find()) {
            String varName = matcher.group(1);
            String replacement = vars.getOrDefault(varName, "");
            result = result.replace("{{" + varName + "}}", replacement);
        }

        return result;
    }

    @Override
    public EvaluationPhase getPhase() {
        // Template substitution runs in BOTH phases:
        // - DUMMY_DATA: fill in placeholder values during schema initialization
        // - DATA_MERGE: replace any remaining placeholders after merging with real data
        return EvaluationPhase.BOTH;
    }

    @Override
    public String getDescription() {
        return "Substitutes template variables in array values: substituteTemplate(arrayField, var1=path1+' '+path2, var2=path3)";
    }

}