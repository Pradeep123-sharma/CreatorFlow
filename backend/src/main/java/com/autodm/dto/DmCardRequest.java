package com.autodm.dto;

import com.autodm.enums.DmCardTemplateType;

import java.util.List;

public record DmCardRequest(
        DmCardTemplateType templateType,
        String title,
        String subtitle,
        String imageUrl,
        String defaultActionUrl,
        Boolean active,
        List<DmCardButtonRequest> buttons
) {
}
