package ke.apa.api.preauth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PreauthStatusTest {

    @ParameterizedTest
    @CsvSource({
        "PENDING, PENDING, false",
        "PENDING, APPROVED, true",
        "PENDING, DECLINED, true",
        "APPROVED, PENDING, false",
        "APPROVED, APPROVED, false",
        "APPROVED, DECLINED, false",
        "DECLINED, PENDING, false",
        "DECLINED, APPROVED, false",
        "DECLINED, DECLINED, false",
    })
    void onlyPendingCanBeDecided(PreauthStatus from, PreauthStatus to, boolean allowed) {
        assertThat(from.canMoveTo(to)).isEqualTo(allowed);
    }
}
