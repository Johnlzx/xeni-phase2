package com.cosxai.legalcase.service.extension;

import com.cosxai.legalcase.client.extension.ExtensionManagementClient;
import com.cosxai.legalcase.dto.extension.ActiveVersionResponse;
import com.cosxai.legalcase.dto.extension.ExtensionDetail;
import com.cosxai.legalcase.dto.extension.ExtensionListResponse;
import com.cosxai.legalcase.dto.extension.ExtensionUpdateRequest;
import com.cosxai.legalcase.dto.extension.ExtensionVersionCreateRequest;
import com.cosxai.legalcase.dto.extension.ExtensionVersionResponse;
import com.cosxai.legalcase.dto.extension.ExtensionVersionUpdateRequest;
import com.cosxai.legalcase.dto.extension.ExtensionWebhookPayload;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
public class ExtensionManagementService {

    private final ExtensionManagementClient client;

    public ExtensionListResponse listExtensions(int page, int pageSize, boolean includeDisabled) {
        return execute(() -> client.listExtensions(page, pageSize, includeDisabled));
    }

    public ExtensionDetail getExtension(String extensionId) {
        return execute(() -> client.getExtension(extensionId));
    }

    public ExtensionDetail updateExtension(String extensionId, ExtensionUpdateRequest request) {
        return execute(() -> client.updateExtension(extensionId, request));
    }

    public ExtensionDetail deleteExtension(String extensionId) {
        return execute(() -> client.deleteExtension(extensionId));
    }

    public ExtensionVersionResponse createVersion(String extensionId, ExtensionVersionCreateRequest request) {
        return execute(() -> client.createVersion(extensionId, request));
    }

    public List<ExtensionVersionResponse> listVersions(String extensionId) {
        return execute(() -> client.listVersions(extensionId));
    }

    public List<ExtensionVersionResponse> listVersionsByType(String extensionType) {
        return execute(() -> client.listVersionsByType(extensionType));
    }

    public ExtensionVersionResponse getVersion(String extensionId, String versionId) {
        return execute(() -> client.getVersion(extensionId, versionId));
    }

    public ExtensionVersionResponse updateVersion(String extensionId, String versionId,
            ExtensionVersionUpdateRequest request) {
        return execute(() -> client.updateVersion(extensionId, versionId, request));
    }

    public void deleteVersion(String extensionId, String versionId) {
        run(() -> client.deleteVersion(extensionId, versionId));
    }

    public ExtensionDetail activateVersion(String extensionId, String versionId) {
        return execute(() -> client.activateVersion(extensionId, versionId));
    }

    public ActiveVersionResponse getActiveVersion(String extensionId) {
        return execute(() -> client.getActiveVersion(extensionId));
    }

    public ExtensionVersionResponse handleGithubWebhook(ExtensionWebhookPayload payload) {
        return execute(() -> client.handleGithubWebhook(payload));
    }

    private <T> T execute(Supplier<T> supplier) {
        try {
            return supplier.get();
        }
        catch (FeignException exception) {
            throw translate(exception);
        }
    }

    private void run(Runnable runnable) {
        try {
            runnable.run();
        }
        catch (FeignException exception) {
            throw translate(exception);
        }
    }

    private ResponseStatusException translate(FeignException exception) {
        HttpStatus status = HttpStatus.resolve(exception.status());
        if (status == null) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }

        String message = exception.contentUTF8();
        if (message == null || message.isBlank()) {
            message = exception.getMessage();
        }

        return new ResponseStatusException(status, message, exception);
    }

}
