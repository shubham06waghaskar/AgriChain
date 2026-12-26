package in.agrichain;

import java.util.*;
import org.slf4j.*;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Scheduled;

@Service
class LedgerService {
    private static final Logger LOG=LoggerFactory.getLogger(LedgerService.class);
    private final FabricClient client;
    private final LedgerRecords records;
    LedgerService(FabricClient client,LedgerRecords records) {
        this.client=client;
        this.records=records;
    }
    boolean enabled() { return client.enabled(); }
    void enqueue(CropBatch b,SupplyEvent event) {
        if (b.isAnchored()) records.save(LedgerRecord.from(b,event));
    }
    @Scheduled(fixedDelay=1500,initialDelay=1500)
    public void publish() {
        if (!enabled()) return;
        for (LedgerRecord r: records.findTop10ByTxIdIsNullAndNextAttemptLessThanEqualOrderByNextAttemptAscStepAsc(System.currentTimeMillis())) {
            if (r.step > 0 && records.existsByCodeAndStepLessThanAndTxIdIsNull(r.code, r.step)) continue;
            try {
                r.txId=client.commit(r);
            } catch (Exception ex) {
                r.nextAttempt=System.currentTimeMillis()+15000;
                LOG.warn("Pending ledger receipt {} ({})",r.id,ex.getClass().getSimpleName());
            }
            records.save(r);
        }
    }
    public record Receipt(int step,String operation,String txId) {}
    public record Proof(String state,String message,List<Receipt> receipts) {
        public boolean matches() { return state.equals("Confirmed"); }
        public boolean allowsChange() { return matches() || state.equals("Local"); }
    }
    private Proof proof(String state,String msg,List<LedgerRecord> list) {
        return new Proof(state,msg,list.stream().map(x -> new Receipt(x.step,x.args()[2],x.txId)).toList());
    }
    // Reconstruct the submitted payloads from verified domain events. Never trust a cached
    // green badge or present a pending database write as a blockchain transaction.
    Proof check(CropBatch b,List<SupplyEvent> events,boolean valid,boolean full) {
        if (!valid) return proof("Mismatch","Local history failed verification.",List.of());
        if (!b.isAnchored()) return proof("Local","Local hash chain only. No Fabric transaction.",List.of());
        List<LedgerRecord> rows=records.findByCodeOrderByStepAsc(b.code);
        if (rows.size()!=events.size()+1) return proof("Mismatch","Missing transaction records.",List.of());
        for(int i=0;i<rows.size();i++) {
            if (!rows.get(i).payload.equals(LedgerRecord.from(b,i==0?null:events.get(i-1)).payload))
                return proof("Mismatch","Event and ledger request differ.",List.of());
        }
        if (!enabled()) return proof("Offline","Reconnect to the original Fabric network.",rows);
        if (rows.stream().anyMatch(x->x.txId==null))
            return proof("Pending","Awaiting Fabric commit. Refresh to check. Updates are paused.",rows);
        try {
            if (full) {
                String[] history=client.query("GetBatchHistory",b.code).lines().toArray(String[]::new);
                if (history.length!=rows.size()) return proof("Mismatch","Different history length.",rows);
                for (int i=0;i<rows.size();i++) {
                    var r=rows.get(i);
                    if (!r.txId.equals(r.validateReceipt(history[i])))
                        return proof("Mismatch","Transaction ID differs.",rows);
                }
            }
            LedgerRecord last=rows.get(rows.size()-1);
            String expected=last.payload+"|"+last.txId+"|"+LedgerRecord.ref(b.holder)+"|"+
                LedgerRecord.ref(b.pending)+"|"+"Delivered".equals(b.status);
            if (!expected.equals(client.query("VerifyBatch",b.code)))
                return proof("Mismatch","Local state differs from the Fabric ledger.",rows);
            return proof("Confirmed",full?"Every transaction and the current holder match Fabric.":"Current head matches Fabric.",rows);
        } catch (IllegalArgumentException ex) {
            return proof("Mismatch","Fabric recorded a different event.",rows);
        } catch (Exception ex) {
            return proof("Offline","Fabric is unreachable. Verification and updates are paused.",rows);
        }
    }
}
