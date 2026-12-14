package com.autodm.dto;

import com.autodm.enums.DmCardTemplateType;

import java.util.List;

public record DmCardResponse(
        Long id,
        DmCardTemplateType templateType,
        String title,
        String subtitle,
        String imageUrl,
        String defaultActionUrl,
        boolean active,
        List<DmCardButtonResponse> buttons
) {
}
