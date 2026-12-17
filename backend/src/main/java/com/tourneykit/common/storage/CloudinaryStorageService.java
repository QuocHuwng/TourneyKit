package com.tourneykit.common.storage;

import com.fasterxml.jackson.databind.JsonNode;
import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Map;
import java.util.TreeMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class CloudinaryStorageService {

    private static final String UPLOAD_URL_TEMPLATE = "https://api.cloudinary.com/v1_1/%s/image/upload";

    private final CloudinaryProperties properties;

    public boolean isConfigured() {
        return properties.isConfigured();
    }

    /**
     * Uploads an image to Cloudinary using signed REST upload API and returns the HTTPS secure_url.
     */
    public String uploadImage(byte[] bytes, String originalFileName, String contentType,
                              String subFolder, String publicId) {
        CloudinaryProperties.ResolvedCredentials creds = properties.resolve();
        if (!creds.isComplete()) {
            throw new AppException(ErrorCode.INTERNAL_ERROR,
                    "Cloudinary chưa được cấu hình (thiếu CLOUDINARY_CLOUD_NAME / API_KEY / API_SECRET)");
        }

        long timestamp = Instant.now().getEpochSecond();
        String fullFolder = buildFolder(creds.folder(), subFolder);

        // Cloudinary signed upload requires params sorted alphabetically (excluding file, api_key, resource_type)
        TreeMap<String, String> paramsToSign = new TreeMap<>();
        if (!fullFolder.isEmpty()) {
            paramsToSign.put("folder", fullFolder);
        }
        paramsToSign.put("overwrite", "true");
        if (publicId != null && !publicId.isBlank()) {
            paramsToSign.put("public_id", publicId.trim());
        }
        paramsToSign.put("timestamp", String.valueOf(timestamp));

        String signature = computeSignature(paramsToSign, creds.apiSecret());

        String safeFileName = (originalFileName == null || originalFileName.isBlank())
                ? "upload.jpg"
                : originalFileName;
        ByteArrayResource fileResource = new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return safeFileName;
            }
        };
        MediaType fileMediaType = MediaType.APPLICATION_OCTET_STREAM;
        if (contentType != null && !contentType.isBlank()) {
            try {
                fileMediaType = MediaType.parseMediaType(contentType);
            } catch (IllegalArgumentException ignored) {
                fileMediaType = MediaType.APPLICATION_OCTET_STREAM;
            }
        }
        HttpHeaders fileHeaders = new HttpHeaders();
        fileHeaders.setContentType(fileMediaType);

        MultiValueMap<String, Object> multipartBody = new LinkedMultiValueMap<>();
        multipartBody.add("file", new HttpEntity<>(fileResource, fileHeaders));
        multipartBody.add("api_key", creds.apiKey());
        multipartBody.add("timestamp", String.valueOf(timestamp));
        multipartBody.add("overwrite", "true");
        if (!fullFolder.isEmpty()) {
            multipartBody.add("folder", fullFolder);
        }
        if (publicId != null && !publicId.isBlank()) {
            multipartBody.add("public_id", publicId.trim());
        }
        multipartBody.add("signature", signature);
        String endpoint = String.format(UPLOAD_URL_TEMPLATE, creds.cloudName());

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(20_000);
        RestClient client = RestClient.builder().requestFactory(factory).build();

        try {
            JsonNode response = client.post()
                    .uri(endpoint)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(multipartBody)
                    .retrieve()
                    .body(JsonNode.class);

            if (response == null || !response.hasNonNull("secure_url")) {
                throw new AppException(ErrorCode.INTERNAL_ERROR,
                        "Cloudinary không trả về đường dẫn ảnh hợp lệ");
            }
            return response.get("secure_url").asText();
        } catch (RestClientResponseException ex) {
            log.warn("Cloudinary upload failed with HTTP {}: {}", ex.getStatusCode().value(), ex.getResponseBodyAsString());
            throw new AppException(ErrorCode.INTERNAL_ERROR,
                    "Không thể tải ảnh lên Cloudinary (HTTP " + ex.getStatusCode().value()
                            + "). Vui lòng kiểm tra lại API Key / Secret.");
        } catch (AppException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Cloudinary upload error: {}", ex.getMessage());
            throw new AppException(ErrorCode.INTERNAL_ERROR,
                    "Lỗi kết nối khi tải ảnh lên Cloudinary. Vui lòng thử lại.");
        }
    }

    static String computeSignature(TreeMap<String, String> sortedParams, String apiSecret) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : sortedParams.entrySet()) {
            if (sb.length() > 0) {
                sb.append('&');
            }
            sb.append(entry.getKey()).append('=').append(entry.getValue());
        }
        sb.append(apiSecret);

        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] digest = md.digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-1 algorithm unavailable", e);
        }
    }

    private static String buildFolder(String baseFolder, String subFolder) {
        String base = baseFolder == null ? "" : baseFolder.trim().replaceAll("^/+|/+$", "");
        String sub = subFolder == null ? "" : subFolder.trim().replaceAll("^/+|/+$", "");
        if (base.isEmpty()) return sub;
        if (sub.isEmpty()) return base;
        return base + "/" + sub;
    }
}
