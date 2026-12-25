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
        String status = "Registered";
        var last = b.registeredAt;
        int index = 0;
        for (SupplyEvent e : events) {
            index++;
            boolean handoff = e.type == EventType.HANDOFF;
            if (e.step != index || !previous.equals(e.previousHash)
                    || !hashes.event(b.code, e).equals(e.eventHash)
                    || !holder.id.equals(e.handler.id) || e.occurredAt.isBefore(last)
                    || status.equals("Delivered") || handoff != (e.recipient != null)
                    || (handoff && (!e.recipient.role.canReceive() || e.recipient.id.equals(holder.id)))
                    || (e.type == EventType.DELIVERED && holder.role != Role.RETAILER))
                return new Result(false, "Verification failed at event " + index + ".");
            previous = e.eventHash;
            if (handoff) holder = e.recipient;
            status = e.type.status(e.recipient);
            last = e.occurredAt;
        }
        if (index != b.eventCount || !previous.equals(b.head) || !holder.id.equals(b.holder.id)
                || !status.equals(b.status) || !last.equals(b.updatedAt))
            return new Result(false, "The stored summary does not match the event history.");
        return new Result(true, "The crop record and all linked events match their stored hashes.");
    }
}
