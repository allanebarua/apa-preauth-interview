package ke.apa.api.preauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PreauthRequestTest {

    private static final Instant CREATED = Instant.parse("2026-11-30T09:15:00Z");
    private static final Instant LATER = Instant.parse("2026-11-30T10:00:00Z");

    @ParameterizedTest
    @CsvSource({
        "0.01, true",
        "49999.99, true",
        "50000.00, false",
        "50000, false",
        "50000.01, false",
        "185000.00, false",
    })
    void autoApprovalIsStrictlyUnderFiftyThousand(String cost, boolean expected) {
        assertThat(PreauthRequest.qualifiesForAutoApproval(new BigDecimal(cost)))
                .isEqualTo(expected);
    }

    @Test
    void costUnderThresholdIsApprovedOnSubmit() {
        PreauthRequest request = request("49999.99");

        assertThat(request.getStatus()).isEqualTo(PreauthStatus.APPROVED);
        assertThat(request.isAutoApproved()).isTrue();
        assertThat(request.getDecidedAt()).isEqualTo(CREATED);
    }

    @Test
    void costAtThresholdStaysPending() {
        PreauthRequest request = request("50000.00");

        assertThat(request.getStatus()).isEqualTo(PreauthStatus.PENDING);
        assertThat(request.isAutoApproved()).isFalse();
        assertThat(request.getDecidedAt()).isNull();
    }

    @Test
    void costIsNormalisedToTwoDecimals() {
        assertThat(request("50000").getEstimatedCost()).hasToString("50000.00");
    }

    @Test
    void approvingPendingSetsDecidedAtButNotAutoApproved() {
        PreauthRequest request = request("185000.00");

        request.approve(LATER);

        assertThat(request.getStatus()).isEqualTo(PreauthStatus.APPROVED);
        assertThat(request.getDecidedAt()).isEqualTo(LATER);
        assertThat(request.isAutoApproved()).isFalse();
        assertThat(request.getDeclineReason()).isNull();
    }

    @Test
    void decliningPendingStoresReason() {
        PreauthRequest request = request("185000.00");

        request.decline("Not covered", LATER);

        assertThat(request.getStatus()).isEqualTo(PreauthStatus.DECLINED);
        assertThat(request.getDeclineReason()).isEqualTo("Not covered");
        assertThat(request.getDecidedAt()).isEqualTo(LATER);
    }

    @Test
    void decidedRequestsAreFinal() {
        PreauthRequest autoApproved = request("100.00");
        assertThatThrownBy(() -> autoApproved.approve(LATER))
                .isInstanceOf(PreauthRequestAlreadyDecidedException.class)
                .hasMessage("Request is already APPROVED and can't change");
        assertThatThrownBy(() -> autoApproved.decline("x", LATER))
                .isInstanceOf(PreauthRequestAlreadyDecidedException.class);

        PreauthRequest declined = request("185000.00");
        declined.decline("Not covered", LATER);
        assertThatThrownBy(() -> declined.approve(LATER))
                .isInstanceOf(PreauthRequestAlreadyDecidedException.class)
                .hasMessage("Request is already DECLINED and can't change");
        assertThatThrownBy(() -> declined.decline("Again", LATER))
                .isInstanceOf(PreauthRequestAlreadyDecidedException.class);
        assertThat(declined.getDeclineReason()).isEqualTo("Not covered");
    }

    private static PreauthRequest request(String cost) {
        return new PreauthRequest(
                "KNH-1", "APA-1", "Kenyatta National Hospital", "Knee arthroscopy", new BigDecimal(cost), CREATED);
    }
}
