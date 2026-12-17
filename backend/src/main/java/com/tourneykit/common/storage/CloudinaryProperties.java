package com.tourneykit.common.storage;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.net.URI;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.cloudinary")
public class CloudinaryProperties {

    /**
     * Optional single connection URL from Cloudinary Dashboard:
     * cloudinary://<api_key>:<api_secret>@<cloud_name>
     */
    private String url = "";

    private String cloudName = "";
    private String apiKey = "";
    private String apiSecret = "";
    private String folder = "tourneykit";

    public ResolvedCredentials resolve() {
        String cn = trimToEmpty(cloudName);
        String key = trimToEmpty(apiKey);
        String secret = trimToEmpty(apiSecret);

        String rawUrl = trimToEmpty(url);
        if (!rawUrl.isEmpty() && rawUrl.startsWith("cloudinary://")) {
            try {
                URI uri = URI.create(rawUrl);
                String userInfo = uri.getUserInfo();
                if (userInfo != null && userInfo.contains(":")) {
                    int sep = userInfo.indexOf(':');
                    if (key.isEmpty()) key = userInfo.substring(0, sep);
                    if (secret.isEmpty()) secret = userInfo.substring(sep + 1);
                }
                if (cn.isEmpty() && uri.getHost() != null) {
                    cn = uri.getHost();
                }
            } catch (IllegalArgumentException ignored) {
                // Invalid URL format -> fall back to individual fields
            }
        }

        return new ResolvedCredentials(cn, key, secret, trimToEmpty(folder));
    }

    public boolean isConfigured() {
        return resolve().isComplete();
    }

    private static String trimToEmpty(String s) {
        return s == null ? "" : s.trim();
    }

    public record ResolvedCredentials(String cloudName, String apiKey, String apiSecret, String folder) {
        public boolean isComplete() {
            return !cloudName.isEmpty() && !apiKey.isEmpty() && !apiSecret.isEmpty();
        }
    }
}
