package in.agrichain;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

interface LedgerRecords extends JpaRepository<LedgerRecord,String> {
    List<LedgerRecord> findTop10ByTxIdIsNullAndNextAttemptLessThanEqualOrderByNextAttemptAscStepAsc(long now);
    boolean existsByCodeAndStepLessThanAndTxIdIsNull(String code, int step);
    List<LedgerRecord> findByCodeOrderByStepAsc(String code);
}
