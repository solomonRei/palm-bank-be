package com.palm.alert.web;

import com.palm.alert.model.AlertStatus;
import com.palm.alert.model.AlertType;
import com.palm.alert.model.Severity;
import com.palm.alert.service.AlertQueryService;
import com.palm.alert.service.AlertStreamBroadcaster;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@Tag(name = "Alerts", description = "Alerts raised from domain events and their deliveries")
@RestController
@RequestMapping("/api/alerts")
@RequiredArgsConstructor
public class AlertController {

    private final AlertQueryService queries;
    private final AlertStreamBroadcaster broadcaster;

    public record AcknowledgeRequest(@NotBlank String acknowledgedBy) {
    }

    @Operation(summary = "List alerts, newest first")
    @GetMapping
    public List<AlertView> list(@RequestParam(required = false) Long accountId,
                                @RequestParam(required = false) AlertType type,
                                @RequestParam(required = false) AlertStatus status,
                                @RequestParam(required = false) Severity severity) {
        return queries.list(accountId, type, status, severity);
    }

    @Operation(summary = "One alert with its deliveries")
    @GetMapping("/{id}")
    public AlertView get(@PathVariable Long id) {
        return queries.get(id);
    }

    @Operation(summary = "Acknowledge an open alert")
    @PostMapping("/{id}/acknowledge")
    public AlertView acknowledge(@PathVariable Long id, @Valid @RequestBody AcknowledgeRequest request) {
        return queries.acknowledge(id, request.acknowledgedBy());
    }

    @Operation(summary = "Counts by type, status and severity")
    @GetMapping("/summary")
    public AlertQueryService.Summary summary() {
        return queries.summary();
    }

    @Operation(summary = "Server-sent events: one 'alert' event per new alert")
    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream() {
        return broadcaster.subscribe();
    }
}
