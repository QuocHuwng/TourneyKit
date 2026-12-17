package com.tourneykit.modules.auth.controller;

import com.tourneykit.modules.auth.service.AuthService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/avatars")
public class PublicAvatarController {

    private static final Pattern SAFE_FILENAME = Pattern.compile("^[a-zA-Z0-9._-]+$");

    @GetMapping("/{fileName}")
    public ResponseEntity<Resource> getAvatar(@PathVariable String fileName) throws IOException {
        if (fileName == null || !SAFE_FILENAME.matcher(fileName).matches()) {
            return ResponseEntity.badRequest().build();
        }
        Path file = AuthService.AVATAR_DIR.resolve(fileName).normalize();
        if (!file.startsWith(AuthService.AVATAR_DIR) || !Files.exists(file) || !Files.isRegularFile(file)) {
            return ResponseEntity.notFound().build();
        }
        String probe = Files.probeContentType(file);
        MediaType mediaType = probe != null ? MediaType.parseMediaType(probe) : MediaType.IMAGE_JPEG;
        Resource resource = new UrlResource(file.toUri());
        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.noCache())
                .body(resource);
    }
}
