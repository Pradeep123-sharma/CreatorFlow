package com.autodm.enums;

import java.util.Arrays;
import java.util.Optional;

public enum PlanFeatureKey {
    MONTHLY_DM("monthly_dm", EntitlementType.INTEGER),
    INSTAGRAM_ACCOUNTS("instagram_accounts", EntitlementType.INTEGER),
    AUTOMATION_RULES("automation_rules", EntitlementType.INTEGER),
    KEYWORD_MATCHING("keyword_matching", EntitlementType.BOOLEAN),
    MEDIA_TARGETING("media_targeting", EntitlementType.BOOLEAN),
    FOLLOW_GATE("follow_gate", EntitlementType.BOOLEAN),
    REPLY_VARIANTS("reply_variants", EntitlementType.BOOLEAN),
    PUBLIC_REPLIES("public_replies", EntitlementType.BOOLEAN),
    DM_CARDS("dm_cards", EntitlementType.BOOLEAN);

    private final String key;
    private final EntitlementType type;

    PlanFeatureKey(String key, EntitlementType type) {
        this.key = key;
        this.type = type;
    }

    public String key() {
        return key;
    }

    public EntitlementType type() {
        return type;
    }

    public static Optional<PlanFeatureKey> fromKey(String key) {
        return Arrays.stream(values())
                .filter(feature -> feature.key.equals(key))
                .findFirst();
    }
}
