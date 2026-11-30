package ke.apa.api.preauth;

/**
 * Lifecycle of a pre-authorization request. A request starts {@code PENDING} or, under the
 * auto-approval threshold, {@code APPROVED}; only {@code PENDING} can still move, and decisions are
 * final.
 */
public enum PreauthStatus {
    PENDING,
    APPROVED,
    DECLINED;

    public boolean canMoveTo(PreauthStatus target) {
        return this == PENDING && (target == APPROVED || target == DECLINED);
    }
}
