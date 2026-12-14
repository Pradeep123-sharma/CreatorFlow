package com.autodm.controller;

import com.autodm.dto.AutomationRuleResponse;
import com.autodm.dto.CreateAutomationRuleRequest;
import com.autodm.dto.UpdateAutomationRuleRequest;
import com.autodm.dto.UpdateAutomationRuleStatusRequest;

import com.autodm.service.AutomationRuleService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.*;

import java.security.Principal;

import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/automation/rules")
@RequiredArgsConstructor
public class AutomationRuleController {

    private final AutomationRuleService ruleService;

    private static final Set<String> NOT_FOUND_MESSAGES =
            Set.of(
                    "Automation rule not found",
                    "Instagram account not found"
            );


    @PostMapping
    public ResponseEntity<AutomationRuleResponse> createRule(

            Principal principal,

            @RequestBody CreateAutomationRuleRequest request

    ) {

        AutomationRuleResponse response =
                ruleService.createRule(
                        principal.getName(),
                        request
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(response);
    }


    @GetMapping
    public ResponseEntity<List<AutomationRuleResponse>> getRules(

            Principal principal

    ) {

        return ResponseEntity.ok()

                .cacheControl(CacheControl.noStore())

                .body(
                        ruleService.getRules(
                                principal.getName()
                        )
                );
    }


    @GetMapping("/account/{accountId}")
    public ResponseEntity<List<AutomationRuleResponse>>
    getAccountRules(

            Principal principal,

            @PathVariable("accountId") Long accountId

    ) {

        return ResponseEntity.ok()

                .cacheControl(CacheControl.noStore())

                .body(
                        ruleService.getAccountRules(
                                principal.getName(),
                                accountId
                        )
                );
    }


    @GetMapping("/{ruleId}")
    public ResponseEntity<AutomationRuleResponse> getRule(

            Principal principal,

            @PathVariable("ruleId") Long ruleId

    ) {

        return ResponseEntity.ok()

                .cacheControl(CacheControl.noStore())

                .body(
                        ruleService.getRule(
                                principal.getName(),
                                ruleId
                        )
                );
    }


    @PutMapping("/{ruleId}")
    public ResponseEntity<AutomationRuleResponse> updateRule(

            Principal principal,

            @PathVariable("ruleId") Long ruleId,

            @RequestBody UpdateAutomationRuleRequest request

    ) {

        return ResponseEntity.ok()

                .cacheControl(CacheControl.noStore())

                .body(
                        ruleService.updateRule(
                                principal.getName(),
                                ruleId,
                                request
                        )
                );
    }


    @PatchMapping("/{ruleId}/active")
    public ResponseEntity<AutomationRuleResponse> setRuleActive(

            Principal principal,

            @PathVariable("ruleId") Long ruleId,

            @RequestBody
            UpdateAutomationRuleStatusRequest request

    ) {

        if (request == null || request.active() == null) {

            throw new IllegalArgumentException(
                    "Active status is required"
            );
        }

        return ResponseEntity.ok()

                .cacheControl(CacheControl.noStore())

                .body(
                        ruleService.setRuleActive(
                                principal.getName(),
                                ruleId,
                                request.active()
                        )
                );
    }


    @DeleteMapping("/{ruleId}")
    public ResponseEntity<Void> deleteRule(

            Principal principal,

            @PathVariable("ruleId") Long ruleId

    ) {

        ruleService.deleteRule(
                principal.getName(),
                ruleId
        );

        return ResponseEntity.noContent()

                .cacheControl(CacheControl.noStore())

                .build();
    }


    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>>
    handleIllegalArgumentException(

            IllegalArgumentException exception

    ) {

        String message = exception.getMessage();

        if (message == null || message.isBlank()) {

            message = "Invalid automation request";
        }

        HttpStatus status;

        if (NOT_FOUND_MESSAGES.contains(message)) {

            status = HttpStatus.NOT_FOUND;

        } else if (
                "User not found".equals(message)
                        || "Authenticated user is required".equals(message)
        ) {

            status = HttpStatus.UNAUTHORIZED;

        } else {

            status = HttpStatus.BAD_REQUEST;
        }

        return ResponseEntity

                .status(status)

                .cacheControl(CacheControl.noStore())

                .body(
                        Map.of("message", message)
                );
    }
}
