package ke.apa.api.preauth;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import ke.apa.api.preauth.PreauthRequestDtos.DeclinePreauthRequest;
import ke.apa.api.preauth.PreauthRequestDtos.PreauthRequestResponse;
import ke.apa.api.preauth.PreauthRequestDtos.SubmitPreauthRequest;
import ke.apa.api.preauth.PreauthRequestDtos.SubmitResult;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PreauthRequestService {

    private final PreauthRequestRepository repository;
    private final TransactionTemplate writeTx;
    private final TransactionTemplate readTx;

    public PreauthRequestService(PreauthRequestRepository repository, PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.writeTx = new TransactionTemplate(transactionManager);
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
    }

    /**
     * Creates a request, or returns the stored one unchanged when the same hospital has already
     * submitted this reference, so a hospital can safely resend a submit.
     *
     * <p>Deliberately not {@code @Transactional}: when two submits for the same hospital and reference race past
     * the lookup, the loser's insert fails on the unique constraint and rolls back its own
     * transaction. The re-read must then run in a fresh transaction, which is why the steps use
     * separate {@link TransactionTemplate} calls rather than one surrounding transaction.
     */
    public SubmitResult submit(SubmitPreauthRequest submit) {
        String hospital = submit.hospitalName();
        String reference = submit.hospitalPreauthReference();
        PreauthRequestResponse existing = findExisting(hospital, reference);
        if (existing != null) {
            return new SubmitResult(existing, false);
        }
        try {
            PreauthRequestResponse created =
                    writeTx.execute(status -> PreauthRequestResponse.from(repository.saveAndFlush(new PreauthRequest(
                            reference,
                            submit.memberNumber(),
                            hospital,
                            submit.procedure(),
                            submit.estimatedCost(),
                            now()))));
            return new SubmitResult(created, true);
        } catch (DataIntegrityViolationException e) {
            PreauthRequestResponse winner = findExisting(hospital, reference);
            if (winner == null) {
                throw e;
            }
            return new SubmitResult(winner, false);
        }
    }

    @Transactional(readOnly = true)
    public List<PreauthRequestResponse> list(PreauthStatus status) {
        List<PreauthRequest> requests = status == null
                ? repository.findAllByOrderByCreatedAtDescIdDesc()
                : repository.findByStatusOrderByCreatedAtDescIdDesc(status);
        return requests.stream().map(PreauthRequestResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public PreauthRequestResponse get(long id) {
        return PreauthRequestResponse.from(load(id));
    }

    @Transactional
    public PreauthRequestResponse approve(long id) {
        PreauthRequest request = load(id);
        request.approve(now());
        return PreauthRequestResponse.from(request);
    }

    @Transactional
    public PreauthRequestResponse decline(long id, DeclinePreauthRequest decline) {
        PreauthRequest request = load(id);
        request.decline(decline.reason(), now());
        return PreauthRequestResponse.from(request);
    }

    private PreauthRequestResponse findExisting(String hospital, String reference) {
        return readTx.execute(status -> repository
                .findByHospitalNameAndHospitalPreauthReference(hospital, reference)
                .map(PreauthRequestResponse::from)
                .orElse(null));
    }

    private PreauthRequest load(long id) {
        return repository.findById(id).orElseThrow(() -> new PreauthRequestNotFoundException(id));
    }

    /** Truncated to what the database stores, so the create response matches later reads. */
    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
