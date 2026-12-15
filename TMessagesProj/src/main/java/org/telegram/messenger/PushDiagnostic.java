package org.telegram.messenger;

/** Temporary push diagnostics are disabled; these hooks do not collect or persist data. */
public final class PushDiagnostic {
    private PushDiagnostic() {}

    public static boolean active() {
        return false;
    }

    public static void note(String stage, String fixedStatus) {
    }
}
