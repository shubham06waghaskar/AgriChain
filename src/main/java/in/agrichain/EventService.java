package in.agrichain;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.time.temporal.ChronoUnit;

@Service
@Validated
public class EventService {
    private final Clock clock;
    private final Accounts accounts;
    private final Batches batches;
    private final Events events;
    private final BatchService service;
    private final LedgerService ledger;
    private final HashService hashes;

    EventService(Clock clock, Accounts accounts, Batches batches, Events events,
                 BatchService service, HashService hashes, LedgerService ledger) {
        this.ledger=ledger;
        this.clock = clock;
        this.accounts = accounts;
        this.batches = batches;
        this.events = events;
        this.service = service;
        this.hashes = hashes;
    }

    @Transactional
    public void add(String code, Account actor, @Valid Forms.Update form) {
        // Serialize writers for this batch, then check the exact head displayed in the form.
        CropBatch b = batches.lockByCode(BatchService.normalize(code))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        boolean decision=form.type().decision();
        Account allowed=decision ? b.pending : b.holder;
        if (!actor.enabled || allowed==null || !allowed.id.equals(actor.id) || b.sample
                || actor.isConsumer() || actor.isAdmin())
            throw new AccessDeniedException("Only the current handler or the requested recipient can perform this action.");
        if (form.type()==EventType.REQUEST)
            throw new IllegalArgumentException("Choose Handoff to request a transfer.");
        if (!decision && b.pending!=null)
            throw new IllegalArgumentException("Waiting for the recipient to accept or decline.");
        var trace=service.audit(b);
        if (!trace.proof().allowsChange() && trace.check().valid())
            throw new IllegalArgumentException(trace.proof().message());
        if (!trace.check().valid())
            throw new IllegalArgumentException("Chain verification failed. Updates are locked.");
        if (!b.head.equals(form.head()))
            throw new IllegalArgumentException("A newer event was recorded. Review the timeline before submitting again.");
        if (b.status.equals("Delivered"))
            throw new IllegalArgumentException("This batch is already delivered.");
        if (form.location().strip().length() < 2)
            throw new IllegalArgumentException("Enter an event location.");
        Account recipient = decision ? b.pending : null;
        if (form.type() == EventType.HANDOFF) {
            if (form.recipient() == null || form.recipient().isBlank())
                throw new IllegalArgumentException("Enter the next handler’s account email.");
            recipient = accounts.findByEmail(AccountService.normalize(form.recipient()))
                    .filter(r -> r.enabled && r.role.canReceive() && !r.id.equals(actor.id))
                    .orElseThrow(() -> new IllegalArgumentException("Choose another registered distributor or retailer."));
        }
        if (form.type() == EventType.DELIVERED && actor.role != Role.RETAILER)
            throw new IllegalArgumentException("Only a retailer can mark delivery.");
        var now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS);
        if (now.isBefore(b.updatedAt)) throw new IllegalArgumentException("Check the server clock before adding an event.");
        EventType action=form.type()==EventType.HANDOFF && b.isConfirmationRequired() ?
                EventType.REQUEST : form.type();
        append(b, action, recipient, form.location().strip(),
                form.note() == null ? "" : form.note().strip(), now);
    }

    // Also used inside the single transaction that creates the read-only examples.
    void append(CropBatch b, EventType type, Account recipient, String location, String note, LocalDateTime at) {
        SupplyEvent e = new SupplyEvent();
        e.batch = b;
        e.step = ++b.eventCount;
        e.type = type;
        e.handler = b.holder;
        e.recipient = recipient;
        e.location = location;
        e.note = note;
        e.occurredAt = at;
        e.previousHash = b.head;
        b.head = e.eventHash = hashes.event(b.code, e);
        b.status = type.status(recipient);
        b.updatedAt = at;
        if (type.transfers()) b.holder = recipient;
        b.pending = type==EventType.REQUEST ? recipient : null;
        events.save(e);
        ledger.enqueue(b,e);
    }
}
