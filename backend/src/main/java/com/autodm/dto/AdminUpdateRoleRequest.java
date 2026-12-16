package com.autodm.dto;

import com.autodm.entity.UserRole;
import jakarta.validation.constraints.NotNull;

public record AdminUpdateRoleRequest(
        @NotNull(message = "Role is required")
        UserRole role
) {
}
