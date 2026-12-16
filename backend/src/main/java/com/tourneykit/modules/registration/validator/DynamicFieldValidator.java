package com.tourneykit.modules.registration.validator;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.modules.registration.entity.TournamentRegistrationField;
import com.tourneykit.modules.sport.entity.FieldDataType;
import com.tourneykit.modules.sport.service.SportCatalogService;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Layer 1 Validator: validates dynamic custom field values against the tournament's
 * active field configuration (required, dataType, options, min/max/maxLength/regex).
 */
@Component
@RequiredArgsConstructor
public class DynamicFieldValidator {

    private final SportCatalogService sportCatalogService;

    public Map<String, Object> validateAndSanitize(
            List<TournamentRegistrationField> fields,
            Map<String, Object> rawValues,
            String contextLabel) {

        Map<String, Object> input = rawValues != null ? rawValues : Map.of();
        Map<String, Object> sanitized = new LinkedHashMap<>();

        for (TournamentRegistrationField field : fields) {
            if (!field.isEnabled() || field.isArchived()) {
                continue;
            }
            Object raw = input.get(field.getFieldKey());
            boolean isEmpty = isEmptyValue(raw);

            if (isEmpty) {
                if (field.isRequired()) {
                    throw new AppException(ErrorCode.BAD_REQUEST,
                            contextLabel + ": Thiếu trường bắt buộc '" + field.getLabel() + "' (" + field.getFieldKey() + ")");
                }
                continue;
            }

            Map<String, Object> rules = sportCatalogService.parseJsonMap(field.getValidationRulesJson());
            List<String> options = sportCatalogService.parseStringList(field.getOptionsJson());
            Object validatedValue = validateByType(field, raw, options, rules, contextLabel);
            sanitized.put(field.getFieldKey(), validatedValue);
        }

        return sanitized;
    }

    private Object validateByType(
            TournamentRegistrationField field,
            Object raw,
            List<String> options,
            Map<String, Object> rules,
            String contextLabel) {

        FieldDataType type = field.getDataType();
        String label = contextLabel + " - '" + field.getLabel() + "'";

        return switch (type) {
            case TEXT -> validateText(raw, rules, label);
            case NUMBER -> validateNumber(raw, rules, label);
            case SELECT, RADIO -> validateSingleChoice(raw, options, label);
            case MULTI_SELECT -> validateMultiChoice(raw, options, label);
            case DATE -> validateDate(raw, label);
            case BOOLEAN -> validateBoolean(raw, label);
        };
    }

    private String validateText(Object raw, Map<String, Object> rules, String label) {
        String text = String.valueOf(raw).trim();
        Number maxLen = asNumber(rules.get("maxLength"));
        if (maxLen != null && text.length() > maxLen.intValue()) {
            throw new AppException(ErrorCode.BAD_REQUEST, label + " vượt quá độ dài tối đa " + maxLen.intValue() + " ký tự");
        }
        Number minLen = asNumber(rules.get("minLength"));
        if (minLen != null && text.length() < minLen.intValue()) {
            throw new AppException(ErrorCode.BAD_REQUEST, label + " phải có ít nhất " + minLen.intValue() + " ký tự");
        }
        Object regex = rules.get("regex");
        if (regex instanceof String pattern && !pattern.isBlank() && !Pattern.matches(pattern, text)) {
            throw new AppException(ErrorCode.BAD_REQUEST, label + " không đúng định dạng quy định");
        }
        return text;
    }

    private Number validateNumber(Object raw, Map<String, Object> rules, String label) {
        double value;
        if (raw instanceof Number n) {
            value = n.doubleValue();
        } else {
            try {
                value = Double.parseDouble(String.valueOf(raw).trim());
            } catch (NumberFormatException ex) {
                throw new AppException(ErrorCode.BAD_REQUEST, label + " phải là giá trị số hợp lệ");
            }
        }
        Number min = asNumber(rules.get("min"));
        if (min != null && value < min.doubleValue()) {
            throw new AppException(ErrorCode.BAD_REQUEST, label + " phải lớn hơn hoặc bằng " + formatNum(min));
        }
        Number max = asNumber(rules.get("max"));
        if (max != null && value > max.doubleValue()) {
            throw new AppException(ErrorCode.BAD_REQUEST, label + " phải nhỏ hơn hoặc bằng " + formatNum(max));
        }
        if (value == Math.rint(value)) {
            return (long) value;
        }
        return value;
    }

    private String validateSingleChoice(Object raw, List<String> options, String label) {
        String val = String.valueOf(raw).trim();
        if (!options.isEmpty() && !options.contains(val)) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    label + " có giá trị không hợp lệ '" + val + "'. Cho phép: " + options);
        }
        return val;
    }

    private List<String> validateMultiChoice(Object raw, List<String> options, String label) {
        if (!(raw instanceof Collection<?> col)) {
            throw new AppException(ErrorCode.BAD_REQUEST, label + " phải là danh sách lựa chọn");
        }
        List<String> result = new ArrayList<>();
        for (Object item : col) {
            String val = String.valueOf(item).trim();
            if (!options.isEmpty() && !options.contains(val)) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        label + " chứa lựa chọn không hợp lệ '" + val + "'");
            }
            if (!result.contains(val)) {
                result.add(val);
            }
        }
        return result;
    }

    private String validateDate(Object raw, String label) {
        String val = String.valueOf(raw).trim();
        try {
            LocalDate.parse(val);
            return val;
        } catch (DateTimeParseException ex) {
            throw new AppException(ErrorCode.BAD_REQUEST, label + " phải có định dạng ngày YYYY-MM-DD");
        }
    }

    private Boolean validateBoolean(Object raw, String label) {
        if (raw instanceof Boolean b) return b;
        String str = String.valueOf(raw).trim().toLowerCase();
        if ("true".equals(str)) return Boolean.TRUE;
        if ("false".equals(str)) return Boolean.FALSE;
        throw new AppException(ErrorCode.BAD_REQUEST, label + " phải là true hoặc false");
    }

    private boolean isEmptyValue(Object raw) {
        if (raw == null) return true;
        if (raw instanceof String s) return s.isBlank();
        if (raw instanceof Collection<?> c) return c.isEmpty();
        return false;
    }

    private Number asNumber(Object obj) {
        if (obj instanceof Number n) return n;
        if (obj instanceof String s && !s.isBlank()) {
            try {
                return Double.parseDouble(s.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private String formatNum(Number n) {
        double d = n.doubleValue();
        return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
    }
}
