package com.jobmatch.application;

import com.jobmatch.application.ApplicationDtos.ApplicationRequest;
import com.jobmatch.application.ApplicationDtos.ApplicationView;
import com.jobmatch.application.ApplicationDtos.Stats;
import com.jobmatch.application.ApplicationDtos.StatusRequest;
import com.jobmatch.auth.TokenService;
import com.jobmatch.events.EventService;
import com.jobmatch.events.EventType;
import io.swagger.v3.oas.annotations.Operation;
import com.jobmatch.auth.TokenService;
import com.jobmatch.events.EventService;
import com.jobmatch.events.EventType;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/applications")
@Tag(name = "Applications", description = "Track job applications and their status")
public class ApplicationController {

    private final ApplicationService service;
    private final EventService events;

    public ApplicationController(ApplicationService service, EventService events) {
        this.service = service;
        this.events = events;
    }

    @PostMapping
    @Operation(summary = "Create an application (status defaults to APPLIED)")
    public ResponseEntity<ApplicationView> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ApplicationRequest req) {
        long userId = TokenService.userId(jwt);
        ApplicationView v = service.create(userId, req);
        events.record(EventType.APPLICATION_CREATED, userId, v.analysisId() == null ? null : "from-analysis");
        return ResponseEntity.created(URI.create("/api/applications/" + v.id())).body(v);
    }

    @GetMapping
    @Operation(summary = "List applications, optionally filtered by status")
    public List<ApplicationView> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) ApplicationStatus status) {
        return service.list(TokenService.userId(jwt), status);
    }

    @GetMapping("/stats")
    @Operation(summary = "Count of applications per status")
    public Stats stats(@AuthenticationPrincipal Jwt jwt) {
        return service.stats(TokenService.userId(jwt));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one application with its status history")
    public ApplicationView get(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return service.get(TokenService.userId(jwt), id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update company, role, link, notes and linked analysis (status is changed via PATCH)")
    public ApplicationView update(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                                  @Valid @RequestBody ApplicationRequest req) {
        return service.update(TokenService.userId(jwt), id, req);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Move to a new status; the change is added to the history")
    public ApplicationView changeStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                                        @Valid @RequestBody StatusRequest req) {
        long userId = TokenService.userId(jwt);
        ApplicationView v = service.changeStatus(userId, id, req.status(), req.note());
        events.record(EventType.STATUS_CHANGED, userId, req.status().name());
        return v;
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        service.delete(TokenService.userId(jwt), id);
        return ResponseEntity.noContent().build();
    }
}
