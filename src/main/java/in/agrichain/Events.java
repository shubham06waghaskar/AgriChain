package in.agrichain;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

interface Events extends JpaRepository<SupplyEvent, Long> {
    List<SupplyEvent> findByBatchOrderByStepAsc(CropBatch batch);
}
