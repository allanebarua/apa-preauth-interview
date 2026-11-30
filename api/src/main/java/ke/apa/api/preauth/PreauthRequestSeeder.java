package ke.apa.api.preauth;

import java.math.BigDecimal;
import ke.apa.api.preauth.PreauthRequestDtos.DeclinePreauthRequest;
import ke.apa.api.preauth.PreauthRequestDtos.SubmitPreauthRequest;
import ke.apa.api.preauth.PreauthRequestDtos.SubmitResult;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * Seeds one request per status through the service, so the threshold rule and transitions apply
 * exactly as for real submissions. Re-running is harmless: submits are idempotent by hospital and reference.
 */
@Component
public class PreauthRequestSeeder implements CommandLineRunner {

    private final PreauthRequestService service;

    public PreauthRequestSeeder(PreauthRequestService service) {
        this.service = service;
    }

    @Override
    public void run(String... args) {
        service.submit(new SubmitPreauthRequest(
                "AKH-2026-004417",
                "APA-551203",
                "Aga Khan University Hospital, Nairobi",
                "Outpatient MRI, lumbar spine",
                new BigDecimal("12500.00")));

        service.submit(new SubmitPreauthRequest(
                "KNH-2026-000123",
                "APA-778812",
                "Kenyatta National Hospital",
                "Knee arthroscopy",
                new BigDecimal("185000.00")));

        SubmitResult declined = service.submit(new SubmitPreauthRequest(
                "MPH-2026-010958",
                "APA-903317",
                "The Mombasa Hospital",
                "Elective rhinoplasty",
                new BigDecimal("320000.00")));
        if (declined.created()) {
            service.decline(
                    declined.request().id(),
                    new DeclinePreauthRequest("Cosmetic procedures are not covered under the member's plan"));
        }
    }
}
