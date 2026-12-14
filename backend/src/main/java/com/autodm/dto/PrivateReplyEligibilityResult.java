
package com.autodm.dto;

public record PrivateReplyEligibilityResult(

        boolean eligible,

        String reason

) {

    public static PrivateReplyEligibilityResult allowed() {

        return new PrivateReplyEligibilityResult(
                true,
                "ELIGIBLE"
        );
    }

    public static PrivateReplyEligibilityResult rejected(
            String reason
    ) {

        return new PrivateReplyEligibilityResult(
                false,
                reason
        );
    }
}
