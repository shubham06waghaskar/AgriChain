package in.agrichain;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import java.util.*;

interface Batches extends JpaRepository<CropBatch, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from CropBatch b where b.code = :code")
    Optional<CropBatch> lockByCode(String code);

    List<CropBatch> findBySampleTrueOrderByCodeAsc();
    List<CropBatch> findAllByOrderByUpdatedAtDesc();

    @Query("""
        select b from CropBatch b where b.farmer=:actor or b.holder=:actor
        or exists (select e from SupplyEvent e where e.batch=b and
                       (e.handler=:actor or e.recipient=:actor))
        order by b.updatedAt desc
        """)
    List<CropBatch> forParticipant(Account actor);
}
