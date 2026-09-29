package com.pos.listeners;

import org.testng.annotations.Test;

public class FailureEvidenceTest {
    @Test public void evidenceErrorsDoNotEscapeIntoTheTestOutcome() {
        FailureEvidence.attempt("simulated screenshot", () -> { throw new IllegalStateException("device disconnected"); });
        FailureEvidence.attempt("simulated attachment", () -> { throw new IllegalStateException("report writer failed"); });
        FailureEvidence.capture(null);
    }
}
