package com.autodm.dto;

import java.util.List;

public record InstagramStatusResponse(
        boolean connected,
        List<InstagramAccountResponse> accounts
) {
}