package ke.apa.api.preauth;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PreauthRequestRepository extends JpaRepository<PreauthRequest, Long> {

    Optional<PreauthRequest> findByHospitalNameAndHospitalPreauthReference(
            String hospitalName, String hospitalPreauthReference);

    List<PreauthRequest> findAllByOrderByCreatedAtDescIdDesc();

    List<PreauthRequest> findByStatusOrderByCreatedAtDescIdDesc(PreauthStatus status);
}
