package in.agrichain;

import jakarta.persistence.*;
import java.util.Arrays;

@Entity
@Table(name="ledger_outbox",uniqueConstraints=@UniqueConstraint(columnNames={"batch_code","step_no"}))
class LedgerRecord {
    @Id String id;
    @Column(name="batch_code", nullable=false) String code;
    @Column(name="step_no", nullable=false) int step;
    @Column(nullable=false,length=512,updatable=false) String payload;
    @Column(length=64) String txId;
    @Column(nullable=false) long nextAttempt;
    @Version Long version;

    protected LedgerRecord() {}
    static String ref(Account a) { return a==null?"-":a.role.name()+":"+a.id; }
    static LedgerRecord from(CropBatch batch, SupplyEvent event) {
        var r=new LedgerRecord();
        r.code=batch.code;
        r.step=event==null?0:event.step;
        r.id=r.code+":"+r.step;
        String op=event==null?"RegisterBatch":switch(event.type) {
            case REQUEST -> "RequestHandoff";
            case ACCEPT -> "AcceptHandoff";
            case REJECT -> "RejectHandoff";
            case TRANSPORT -> "AddTransportEvent";
            case DELIVERED -> "MarkDelivered";
            case HANDOFF -> throw new IllegalArgumentException("Fabric requires acceptance.");
        };
        r.payload=String.join("|",r.code,""+r.step,op,
            event==null?"0".repeat(64):event.previousHash,
            event==null?batch.batchHash:event.eventHash,
            ref(event==null?batch.farmer:event.handler),ref(event==null?null:event.recipient));
        return r;
    }
    String[] args() { return payload.split("\\|",-1); }
    Role signer() {
        String[] a=args();
        return Role.valueOf(a[a[2].equals("AcceptHandoff") || a[2].equals("RejectHandoff")?6:5].split(":")[0]);
    }
    String validateReceipt(String receipt) {
        String[] parts=receipt.split("\\|",-1);
        if (parts.length!=11 || !Arrays.equals(args(), Arrays.copyOf(parts,7)) || !parts[7].matches("[0-9a-f]{64}"))
            throw new IllegalArgumentException("Unexpected Fabric receipt");
        return parts[7];
    }
}
