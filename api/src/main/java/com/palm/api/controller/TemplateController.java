package com.palm.api.controller;

import com.palm.api.exceptionHandler.ErrorResponse;
import com.palm.api.responses.TemplateResponse;
import com.palm.api.responses.TransferResponse;
import com.palm.domain.TransferTemplateService;
import com.palm.domain.model.request.TemplateCopyRequest;
import com.palm.domain.model.request.TemplateRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/transfer-templates")
@RequiredArgsConstructor
@Tag(name = "3. Templates (Prototype)", description = "Prepared transfer templates that are copied into new requests")
public class TemplateController {

    private final TransferTemplateService templateService;

    @Operation(summary = "Create a template")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TemplateResponse create(@Valid @RequestBody TemplateRequest request) {
        return TemplateResponse.from(templateService.createTemplate(request));
    }

    @Operation(summary = "List templates")
    @GetMapping
    public List<TemplateResponse> list() {
        return templateService.getTemplates().stream().map(TemplateResponse::from).toList();
    }

    @Operation(summary = "Get a template")
    @GetMapping("/{id}")
    public TemplateResponse get(@PathVariable("id") Long id) {
        return TemplateResponse.from(templateService.getTemplate(id));
    }

    @Operation(summary = "Create a new DRAFT transfer from a copy of the template",
            description = "The template is cloned; receiver (and optionally quantity / an extra instruction) are changed "
                    + "on the clone only. The original template stays unchanged.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "New transfer request created"),
            @ApiResponse(responseCode = "404", description = "Template not found",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/{id}/copy")
    @ResponseStatus(HttpStatus.CREATED)
    public TransferResponse copy(@PathVariable("id") Long id, @Valid @RequestBody TemplateCopyRequest request) {
        return TransferResponse.from(templateService.createTransferFromTemplate(id, request));
    }
}
