package ke.apa.api.preauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import ke.apa.api.preauth.PreauthRequestDtos.SubmitPreauthRequest;
import ke.apa.api.preauth.PreauthRequestDtos.SubmitResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
class PreauthRequestConcurrencyTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PreauthRequestService service;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoSpyBean
    private PreauthRequestRepository repository;

    /**
     * Forces the race deterministically: the loser's lookup "misses" the winner's row, so its insert
     * hits the unique constraint and the service has to recover by re-reading.
     */
    @Test
    void submitThatLosesTheInsertRaceReturnsTheWinner() throws Exception {
        String ref = "RACE-" + UUID.randomUUID();
        SubmitResult winner = service.submit(submit(ref, "185000.00"));
        PreauthRequest stored = repository.findById(winner.request().id()).orElseThrow();
        doReturn(Optional.empty(), Optional.of(stored))
                .when(repository)
                .findByHospitalNameAndHospitalPreauthReference("Kenyatta National Hospital", ref);

        mockMvc.perform(post("/api/preauth-requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                        {
                          "hospitalPreauthReference": "%s",
                          "memberNumber": "APA-778812",
                          "hospitalName": "Kenyatta National Hospital",
                          "procedure": "Knee arthroscopy",
                          "estimatedCost": 999.00
                        }
                        """.formatted(ref)))
                .andExpect(status().isOk())
                .andExpect(header().string(
                                "Location",
                                "/api/preauth-requests/" + winner.request().id()))
                .andExpect(jsonPath("$.id").value(winner.request().id()))
                .andExpect(jsonPath("$.estimatedCost").value(185000.00))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void simultaneousSubmitsCreateExactlyOneRequest() throws Exception {
        String ref = "PAR-" + UUID.randomUUID();
        int threads = 8;
        CountDownLatch start = new CountDownLatch(1);
        Callable<SubmitResult> task = () -> {
            start.await();
            return service.submit(submit(ref, "185000.00"));
        };
        List<SubmitResult> results;
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<SubmitResult>> futures =
                    IntStream.range(0, threads).mapToObj(i -> pool.submit(task)).toList();
            start.countDown();
            results = futures.stream()
                    .map(future -> {
                        try {
                            return future.get();
                        } catch (Exception e) {
                            throw new AssertionError(e);
                        }
                    })
                    .toList();
        }

        assertThat(results).filteredOn(SubmitResult::created).hasSize(1);
        assertThat(results)
                .extracting(r -> r.request().id())
                .containsOnly(results.getFirst().request().id());
    }

    /** A decision made from a stale read must fail rather than overwrite a decision that won first. */
    @Test
    void staleDecisionFailsOptimisticLock() {
        long id = service.submit(submit("LOCK-" + UUID.randomUUID(), "185000.00"))
                .request()
                .id();
        TransactionTemplate outer = new TransactionTemplate(transactionManager);
        TransactionTemplate separate = new TransactionTemplate(transactionManager);
        separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        assertThatThrownBy(() -> outer.executeWithoutResult(tx -> {
                    PreauthRequest stale = repository.findById(id).orElseThrow();
                    separate.executeWithoutResult(inner -> service.approve(id));
                    stale.decline("Not covered", Instant.now());
                    repository.flush();
                }))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);

        assertThat(service.get(id).status()).isEqualTo(PreauthStatus.APPROVED);
    }

    private static SubmitPreauthRequest submit(String reference, String cost) {
        return new SubmitPreauthRequest(
                reference, "APA-778812", "Kenyatta National Hospital", "Knee arthroscopy", new BigDecimal(cost));
    }
}
