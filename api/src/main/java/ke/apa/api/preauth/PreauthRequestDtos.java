package ke.apa.api.preauth;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Request and response bodies for {@code /api/preauth-requests}.
 *
 * <p>Request records trim their strings in the compact constructor, so {@code @NotBlank} and
 * {@code @Size} judge the value that will actually be stored and compared for uniqueness.
 */
public final class PreauthRequestDtos {

    private PreauthRequestDtos() {}

    public record SubmitPreauthRequest(
            @NotBlank @Size(max = 50) String hospitalPreauthReference,
            @NotBlank @Size(max = 30) String memberNumber,
            @NotBlank @Size(max = 120) String hospitalName,
            @NotBlank @Size(max = 200) String procedure,

            @NotNull @Positive @Digits(integer = 12, fraction = 2)
            BigDecimal estimatedCost) {

        public SubmitPreauthRequest {
            hospitalPreauthReference = trim(hospitalPreauthReference);
            memberNumber = trim(memberNumber);
            hospitalName = trim(hospitalName);
            procedure = trim(procedure);
        }
    }

    public record DeclinePreauthRequest(
            @NotBlank @Size(max = 500) String reason) {

        public DeclinePreauthRequest {
            reason = trim(reason);
        }
    }

    /**
     * Every field is always present, so each is marked required in the OpenAPI spec; without that the
     * generated client types make them all optional. {@code declineReason} and {@code decidedAt} are
     * present but null until a decision is made.
     */
    public record PreauthRequestResponse(
            @Schema(requiredMode = RequiredMode.REQUIRED) long id,
            @Schema(requiredMode = RequiredMode.REQUIRED) String hospitalPreauthReference,
            @Schema(requiredMode = RequiredMode.REQUIRED) String memberNumber,
            @Schema(requiredMode = RequiredMode.REQUIRED) String hospitalName,
            @Schema(requiredMode = RequiredMode.REQUIRED) String procedure,
            @Schema(requiredMode = RequiredMode.REQUIRED) BigDecimal estimatedCost,
            @Schema(requiredMode = RequiredMode.REQUIRED) PreauthStatus status,

            @Schema(
                    requiredMode = RequiredMode.REQUIRED,
                    types = {"string", "null"})
            String declineReason,

            @Schema(requiredMode = RequiredMode.REQUIRED) boolean autoApproved,
            @Schema(requiredMode = RequiredMode.REQUIRED) Instant createdAt,

            @Schema(
                    requiredMode = RequiredMode.REQUIRED,
                    types = {"string", "null"},
                    format = "date-time")
            Instant decidedAt) {

        static PreauthRequestResponse from(PreauthRequest request) {
            return new PreauthRequestResponse(
                    request.getId(),
                    request.getHospitalPreauthReference(),
                    request.getMemberNumber(),
                    request.getHospitalName(),
                    request.getProcedure(),
                    request.getEstimatedCost(),
                    request.getStatus(),
                    request.getDeclineReason(),
                    request.isAutoApproved(),
                    request.getCreatedAt(),
                    request.getDecidedAt());
        }
    }

    /** Outcome of a submit: {@code created} is false when an existing request was returned. */
    public record SubmitResult(PreauthRequestResponse request, boolean created) {}

    private static String trim(String value) {
        return value == null ? null : value.strip();
    }
}
