package com.cosxai.legalcase.controller.extension;

import com.cosxai.legalcase.dto.extension.ActiveVersionResponse;
import com.cosxai.legalcase.dto.extension.ExtensionDetail;
import com.cosxai.legalcase.dto.extension.ExtensionListResponse;
import com.cosxai.legalcase.dto.extension.ExtensionUpdateRequest;
import com.cosxai.legalcase.dto.extension.ExtensionVersionCreateRequest;
import com.cosxai.legalcase.dto.extension.ExtensionVersionResponse;
import com.cosxai.legalcase.dto.extension.ExtensionVersionUpdateRequest;
import com.cosxai.legalcase.dto.extension.ExtensionWebhookPayload;
import com.cosxai.legalcase.service.extension.ExtensionManagementService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Slf4j
@RestController
@Tag(name = "Extensions", description = "Wrap be-core-intelligence extension APIs with Spring Security enforcement")
@RequestMapping("/extensions")
@RequiredArgsConstructor
public class ExtensionController {

    private final ExtensionManagementService extensionService;

    @GetMapping
    public ExtensionListResponse listExtensions(@RequestParam(name = "page", defaultValue = "1") Integer page,
            @RequestParam(name = "pageSize", required = false) Integer pageSizeCamel,
            @RequestParam(name = "page_size", required = false) Integer pageSizeSnake,
            @RequestParam(name = "includeDisabled", required = false) Boolean includeDisabledCamel,
            @RequestParam(name = "include_disabled", required = false) Boolean includeDisabledSnake) {

        int resolvedPageSize = pageSizeCamel != null ? pageSizeCamel : (pageSizeSnake != null ? pageSizeSnake : 20);
        boolean includeDisabled = Boolean.TRUE
            .equals(includeDisabledCamel != null ? includeDisabledCamel : includeDisabledSnake);

        int normalizedPage = Math.max(page, 1);
        int normalizedPageSize = Math.max(1, Math.min(resolvedPageSize, 100));

        log.debug("Listing extensions page={}, pageSize={}, includeDisabled={}", normalizedPage, normalizedPageSize,
                includeDisabled);
        return extensionService.listExtensions(normalizedPage, normalizedPageSize, includeDisabled);
    }

    @GetMapping("/{extensionId}")
    public ExtensionDetail getExtension(@PathVariable String extensionId) {
        log.debug("Fetching extension {}", extensionId);
        return extensionService.getExtension(extensionId);
    }

    @PutMapping("/{extensionId}")
    public ExtensionDetail updateExtension(@PathVariable String extensionId,
            @RequestBody ExtensionUpdateRequest request) {
        log.info("Updating extension {}", extensionId);
        return extensionService.updateExtension(extensionId, request);
    }

    @DeleteMapping("/{extensionId}")
    public ExtensionDetail deleteExtension(@PathVariable String extensionId) {
        log.warn("Deleting extension {}", extensionId);
        return extensionService.deleteExtension(extensionId);
    }

    @PostMapping("/{extensionId}/versions")
    public ResponseEntity<ExtensionVersionResponse> createVersion(@PathVariable String extensionId,
            @RequestBody ExtensionVersionCreateRequest request) {
        log.info("Creating new version {} for extension {}", request.getVersion(), extensionId);
        ExtensionVersionResponse response = extensionService.createVersion(extensionId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{extensionId}/versions")
    public List<ExtensionVersionResponse> listVersions(@PathVariable String extensionId) {
        log.debug("Listing versions for extension {}", extensionId);
        return extensionService.listVersions(extensionId);
    }

    @GetMapping("/type/{extensionType}/versions")
    public List<ExtensionVersionResponse> listVersionsByType(@PathVariable String extensionType) {
        log.debug("Listing versions for extension type {}", extensionType);
        return extensionService.listVersionsByType(extensionType);
    }

    @GetMapping("/{extensionId}/versions/{versionId}")
    public ExtensionVersionResponse getVersion(@PathVariable String extensionId, @PathVariable String versionId) {
        log.debug("Fetching version {} for extension {}", versionId, extensionId);
        return extensionService.getVersion(extensionId, versionId);
    }

    @PutMapping("/{extensionId}/versions/{versionId}")
    public ExtensionVersionResponse updateVersion(@PathVariable String extensionId, @PathVariable String versionId,
            @RequestBody ExtensionVersionUpdateRequest request) {
        log.info("Updating version {} for extension {}", versionId, extensionId);
        return extensionService.updateVersion(extensionId, versionId, request);
    }

    @DeleteMapping("/{extensionId}/versions/{versionId}")
    public ResponseEntity<Void> deleteVersion(@PathVariable String extensionId, @PathVariable String versionId) {
        log.warn("Deleting version {} for extension {}", versionId, extensionId);
        extensionService.deleteVersion(extensionId, versionId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{extensionId}/versions/{versionId}/activate")
    public ExtensionDetail activateVersion(@PathVariable String extensionId, @PathVariable String versionId) {
        log.info("Activating version {} for extension {}", versionId, extensionId);
        return extensionService.activateVersion(extensionId, versionId);
    }

    @GetMapping("/{extensionId}/active-version")
    public ActiveVersionResponse getActiveVersion(@PathVariable String extensionId) {
        log.debug("Getting active version for extension {}", extensionId);
        return extensionService.getActiveVersion(extensionId);
    }

    @PostMapping("/webhook")
    public ExtensionVersionResponse handleGithubWebhook(@RequestBody ExtensionWebhookPayload payload) {
        log.info("Processing GitHub webhook for extensionType={}, version={}", payload.getExtensionType(),
                payload.getVersion());
        return extensionService.handleGithubWebhook(payload);
    }

}
