package com.autodm.dto;

import com.autodm.enums.DmCardButtonType;

public record DmCardButtonRequest(
        DmCardButtonType buttonType,
        String title,
        String url,
        String payload,
        Integer position
) {
}
