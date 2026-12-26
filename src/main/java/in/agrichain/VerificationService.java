package in.agrichain;

import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class VerificationService {
    private final HashService hashes;
    VerificationService(HashService hashes) { this.hashes = hashes; }

    public record Result(boolean valid, String message) {}

    public Result verify(CropBatch b, List<SupplyEvent> events) {
        if (!hashes.batch(b).equals(b.batchHash) || !b.farmer.isFarmer())
            return new Result(false, "The original crop record has changed.");
        String previous = b.batchHash;
        Account holder = b.farmer;
        Account pending = null;
        String status = "Registered";
        var last = b.registeredAt;
        int index = 0;
        for (SupplyEvent e : events) {
            index++;
            boolean handoff = e.type.hasRecipient();
            if ((pending!=null) != e.type.decision()
                    || (pending!=null && (e.recipient==null || !pending.id.equals(e.recipient.id)))
                    || (b.isConfirmationRequired() && e.type==EventType.HANDOFF)
                    || (!b.isConfirmationRequired() && e.type==EventType.REQUEST))
                return new Result(false,"Invalid handoff sequence at event "+index+".");
            if (e.step != index || !previous.equals(e.previousHash)
                    || !hashes.event(b.code, e).equals(e.eventHash)
                    || !holder.id.equals(e.handler.id) || e.occurredAt.isBefore(last)
                    || status.equals("Delivered") || handoff != (e.recipient != null)
                    || (handoff && (!e.recipient.role.canReceive() || e.recipient.id.equals(holder.id)))
                    || (e.type == EventType.DELIVERED && holder.role != Role.RETAILER))
                return new Result(false, "Verification failed at event " + index + ".");
            previous = e.eventHash;
            if (e.type.transfers()) holder = e.recipient;
            pending = e.type==EventType.REQUEST ? e.recipient : null;
            status = e.type.status(e.recipient);
            last = e.occurredAt;
        }
        if (!java.util.Objects.equals(pending==null?null:pending.id,b.pending==null?null:b.pending.id)
                || index != b.eventCount || !previous.equals(b.head) || !holder.id.equals(b.holder.id)
                || !status.equals(b.status) || !last.equals(b.updatedAt))
            return new Result(false, "The stored summary does not match the event history.");
        return new Result(true, "The crop record and all linked events match their stored hashes.");
    }
}
