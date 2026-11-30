package ke.apa.api.preauth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * A hospital's request to approve a procedure before performing it.
 *
 * <p>The initial status is decided on construction by the auto-approval rule: anything strictly
 * under {@link #AUTO_APPROVE_BELOW} is approved immediately. After that the status only changes via
 * {@link #approve} and {@link #decline}, which defer to {@link PreauthStatus#canMoveTo}. The
 * {@code @Version} column makes a second concurrent decision fail instead of silently overwriting
 * the first. A hospital's reference is only unique within that hospital, so uniqueness is on the
 * pair (hospital name, reference).
 */
@Entity
@Table(
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_preauth_hospital_reference",
                        columnNames = {"hospitalName", "hospitalPreauthReference"}))
public class PreauthRequest {

    public static final BigDecimal AUTO_APPROVE_BELOW = new BigDecimal("50000.00");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String hospitalPreauthReference;

    @Column(nullable = false, length = 30)
    private String memberNumber;

    @Column(nullable = false, length = 120)
    private String hospitalName;

    @Column(name = "procedure_name", nullable = false, length = 200)
    private String procedure;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal estimatedCost;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PreauthStatus status;

    @Column(length = 500)
    private String declineReason;

    @Column(nullable = false)
    private boolean autoApproved;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant decidedAt;

    @Version
    private long version;

    protected PreauthRequest() {}

    public PreauthRequest(
            String hospitalPreauthReference,
            String memberNumber,
            String hospitalName,
            String procedure,
            BigDecimal estimatedCost,
            Instant createdAt) {
        this.hospitalPreauthReference = hospitalPreauthReference;
        this.memberNumber = memberNumber;
        this.hospitalName = hospitalName;
        this.procedure = procedure;
        // Validation already limits cost to 2 decimals; this only normalises "100" to "100.00".
        this.estimatedCost = estimatedCost.setScale(2, RoundingMode.UNNECESSARY);
        this.createdAt = createdAt;
        if (qualifiesForAutoApproval(this.estimatedCost)) {
            this.status = PreauthStatus.APPROVED;
            this.autoApproved = true;
            this.decidedAt = createdAt;
        } else {
            this.status = PreauthStatus.PENDING;
        }
    }

    /** True when the cost is strictly below {@link #AUTO_APPROVE_BELOW}. */
    public static boolean qualifiesForAutoApproval(BigDecimal estimatedCost) {
        return estimatedCost.compareTo(AUTO_APPROVE_BELOW) < 0;
    }

    public void approve(Instant now) {
        moveTo(PreauthStatus.APPROVED, now);
    }

    public void decline(String reason, Instant now) {
        moveTo(PreauthStatus.DECLINED, now);
        this.declineReason = reason;
    }

    private void moveTo(PreauthStatus target, Instant now) {
        if (!status.canMoveTo(target)) {
            throw new PreauthRequestAlreadyDecidedException(status);
        }
        this.status = target;
        this.decidedAt = now;
    }

    public Long getId() {
        return id;
    }

    public String getHospitalPreauthReference() {
        return hospitalPreauthReference;
    }

    public String getMemberNumber() {
        return memberNumber;
    }

    public String getHospitalName() {
        return hospitalName;
    }

    public String getProcedure() {
        return procedure;
    }

    public BigDecimal getEstimatedCost() {
        return estimatedCost;
    }

    public PreauthStatus getStatus() {
        return status;
    }

    public String getDeclineReason() {
        return declineReason;
    }

    public boolean isAutoApproved() {
        return autoApproved;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}
