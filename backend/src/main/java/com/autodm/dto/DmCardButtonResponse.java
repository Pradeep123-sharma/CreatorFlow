package com.autodm.dto;

import com.autodm.enums.DmCardButtonType;

public record DmCardButtonResponse(
        Long id,
        DmCardButtonType buttonType,
        String title,
        String url,
        String payload,
        int position
) {
}
