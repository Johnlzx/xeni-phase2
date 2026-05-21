package com.cosxai.legalcase.client.extension;

import com.cosxai.legalcase.dto.extension.ActiveVersionResponse;
import com.cosxai.legalcase.dto.extension.ExtensionDetail;
import com.cosxai.legalcase.dto.extension.ExtensionListResponse;
import com.cosxai.legalcase.dto.extension.ExtensionUpdateRequest;
import com.cosxai.legalcase.dto.extension.ExtensionVersionCreateRequest;
import com.cosxai.legalcase.dto.extension.ExtensionVersionResponse;
import com.cosxai.legalcase.dto.extension.ExtensionVersionUpdateRequest;
import com.cosxai.legalcase.dto.extension.ExtensionWebhookPayload;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(name = "be-core-intelligence", contextId = "extensionManagementClient", path = "/extensions")
public interface ExtensionManagementClient {

    @GetMapping
    ExtensionListResponse listExtensions(@RequestParam("page") Integer page,
            @RequestParam("page_size") Integer pageSize, @RequestParam("include_disabled") Boolean includeDisabled);

    @GetMapping("/{extensionId}")
    ExtensionDetail getExtension(@PathVariable("extensionId") String extensionId);

    @PutMapping("/{extensionId}")
    ExtensionDetail updateExtension(@PathVariable("extensionId") String extensionId,
            @RequestBody ExtensionUpdateRequest request);

    @DeleteMapping("/{extensionId}")
    ExtensionDetail deleteExtension(@PathVariable("extensionId") String extensionId);

    @PostMapping("/{extensionId}/versions")
    ExtensionVersionResponse createVersion(@PathVariable("extensionId") String extensionId,
            @RequestBody ExtensionVersionCreateRequest request);

    @GetMapping("/{extensionId}/versions")
    List<ExtensionVersionResponse> listVersions(@PathVariable("extensionId") String extensionId);

    @GetMapping("/type/{extensionType}/versions")
    List<ExtensionVersionResponse> listVersionsByType(@PathVariable("extensionType") String extensionType);

    @GetMapping("/{extensionId}/versions/{versionId}")
    ExtensionVersionResponse getVersion(@PathVariable("extensionId") String extensionId,
            @PathVariable("versionId") String versionId);

    @PutMapping("/{extensionId}/versions/{versionId}")
    ExtensionVersionResponse updateVersion(@PathVariable("extensionId") String extensionId,
            @PathVariable("versionId") String versionId, @RequestBody ExtensionVersionUpdateRequest request);

    @DeleteMapping("/{extensionId}/versions/{versionId}")
    void deleteVersion(@PathVariable("extensionId") String extensionId, @PathVariable("versionId") String versionId);

    @PostMapping("/{extensionId}/versions/{versionId}/activate")
    ExtensionDetail activateVersion(@PathVariable("extensionId") String extensionId,
            @PathVariable("versionId") String versionId);

    @GetMapping("/{extensionId}/active-version")
    ActiveVersionResponse getActiveVersion(@PathVariable("extensionId") String extensionId);

    @PostMapping("/webhook/github")
    ExtensionVersionResponse handleGithubWebhook(@RequestBody ExtensionWebhookPayload payload);

}
