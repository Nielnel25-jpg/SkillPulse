package com.csit321g4.miljuanat.skillpulse.service;

import com.csit321g4.miljuanat.skillpulse.entity.SystemSetting;
import com.csit321g4.miljuanat.skillpulse.exception.ApiException;
import com.csit321g4.miljuanat.skillpulse.repository.SystemSettingRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class SystemSettingService {

    public static final String KEY_AT_RISK_THRESHOLD = "atRiskThreshold";
    public static final String KEY_MASTERY_THRESHOLD = "masteryThreshold";
    public static final String KEY_ALLOW_SELF_REGISTRATION = "allowSelfRegistration";

    private static final double DEFAULT_AT_RISK = 60.0;
    private static final double DEFAULT_MASTERY = 80.0;

    private final SystemSettingRepository settings;

    public SystemSettingService(SystemSettingRepository settings) {
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public Map<String, String> getAllWithDefaults() {
        Map<String, String> res = new LinkedHashMap<>();
        res.put(KEY_AT_RISK_THRESHOLD, "60");
        res.put(KEY_MASTERY_THRESHOLD, "80");
        res.put(KEY_ALLOW_SELF_REGISTRATION, "true");
        for (SystemSetting s : settings.findAll()) {
            res.put(s.getKey(), s.getValue());
        }
        return res;
    }

    public Map<String, String> updateSettings(Map<String, String> newSettings) {
        if (newSettings == null) {
            throw ApiException.badRequest("Settings payload is required");
        }
        for (Map.Entry<String, String> entry : newSettings.entrySet()) {
            String key = entry.getKey();
            String val = entry.getValue();
            if (key == null || key.isBlank()) {
                throw ApiException.badRequest("Setting key must not be blank");
            }
            if (val == null || val.isBlank()) {
                throw ApiException.badRequest("Setting value for '" + key + "' must not be blank");
            }
            String trimmedVal = val.trim();
            validateSetting(key, trimmedVal);

            SystemSetting s = settings.findById(key)
                    .orElseGet(() -> new SystemSetting(key, trimmedVal, "System configuration setting"));
            s.setValue(trimmedVal);
            settings.save(s);
        }
        return getAllWithDefaults();
    }

    @Transactional(readOnly = true)
    public double getAtRiskThreshold() {
        return settings.findById(KEY_AT_RISK_THRESHOLD)
                .map(s -> parseDoubleOrDefault(s.getValue(), DEFAULT_AT_RISK))
                .orElse(DEFAULT_AT_RISK);
    }

    @Transactional(readOnly = true)
    public double getMasteryThreshold() {
        return settings.findById(KEY_MASTERY_THRESHOLD)
                .map(s -> parseDoubleOrDefault(s.getValue(), DEFAULT_MASTERY))
                .orElse(DEFAULT_MASTERY);
    }

    @Transactional(readOnly = true)
    public boolean isSelfRegistrationAllowed() {
        return settings.findById(KEY_ALLOW_SELF_REGISTRATION)
                .map(s -> !"false".equalsIgnoreCase(s.getValue().trim()))
                .orElse(true);
    }

    private void validateSetting(String key, String value) {
        if (KEY_AT_RISK_THRESHOLD.equals(key)) {
            double num = parseNumber(key, value);
            if (num < 1 || num > 99) {
                throw ApiException.badRequest("atRiskThreshold must be between 1 and 99");
            }
        } else if (KEY_MASTERY_THRESHOLD.equals(key)) {
            double num = parseNumber(key, value);
            if (num < 1 || num > 100) {
                throw ApiException.badRequest("masteryThreshold must be between 1 and 100");
            }
        } else if (KEY_ALLOW_SELF_REGISTRATION.equals(key)) {
            if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
                throw ApiException.badRequest("allowSelfRegistration must be 'true' or 'false'");
            }
        }
    }

    private double parseNumber(String key, String value) {
        try {
            double num = Double.parseDouble(value);
            if (Double.isNaN(num) || Double.isInfinite(num)) {
                throw ApiException.badRequest(key + " must be a valid number");
            }
            return num;
        } catch (NumberFormatException e) {
            throw ApiException.badRequest(key + " must be a valid number");
        }
    }

    private double parseDoubleOrDefault(String value, double fallback) {
        try {
            return Double.parseDouble(value.trim());
        } catch (Exception e) {
            return fallback;
        }
    }
}
