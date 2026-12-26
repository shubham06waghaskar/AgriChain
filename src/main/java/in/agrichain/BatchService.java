package in.agrichain;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@Validated
public class BatchService {
    private final Clock clock;
    private final Batches batches;
    private final Events events;
    private final LedgerService ledger;
    @org.springframework.beans.factory.annotation.Value("${agrichain.confirm-handoffs:false}")
    private boolean confirm;
    private final HashService hashes;
    private final VerificationService verifier;
    private final SecureRandom random = new SecureRandom();

    BatchService(Clock clock, Batches batches, Events events, HashService hashes, VerificationService verifier, LedgerService ledger) {
        this.ledger=ledger;
        this.clock = clock;
        this.batches = batches;
        this.events = events;
        this.hashes = hashes;
        this.verifier = verifier;
    }

    public record Trace(CropBatch batch, List<SupplyEvent> events, VerificationService.Result check, LedgerService.Proof proof) {
        public boolean waitingFor(Account a) {
            return a!=null && batch.pending!=null && a.id.equals(batch.pending.id) && check.valid()
                && proof.allowsChange();
        }
        public boolean writableBy(Account a) {
            return a != null && batch.pending==null && proof.allowsChange() && !batch.sample && check.valid() && batch.holder.id.equals(a.id)
                    && !"Delivered".equals(batch.status);
        }
    }

    static String normalize(String code) {
        return code.strip().toUpperCase(Locale.ROOT);
    }

    @Transactional
    public CropBatch register(Account actor, @Valid Forms.Batch form) {
        if (!actor.isFarmer() || !actor.enabled) throw new AccessDeniedException("Farmers only");
        if (form.harvest().isAfter(LocalDate.now(clock)) || form.harvest().getYear() < 1900)
            throw new IllegalArgumentException("Choose a harvest date from 1900 through today.");
        if (form.crop().strip().length() < 2 || form.origin().strip().length() < 2)
            throw new IllegalArgumentException("Enter the crop and the place of origin.");
        byte[] id = new byte[5];
        random.nextBytes(id);
        return create("AC-" + HexFormat.of().withUpperCase().formatHex(id), actor, form,
                LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS), false);
    }

    CropBatch create(String code, Account farmer, Forms.Batch form, LocalDateTime at, boolean sample) {
        var batch = new CropBatch();
        batch.code = code;
        batch.crop = form.crop().strip();
        batch.quantity = form.quantity().setScale(2);
        batch.harvest = form.harvest();
        batch.origin = form.origin().strip();
        batch.farmer = batch.holder = farmer;
        batch.sample = sample;
        batch.anchored = ledger.enabled() && (!sample || InitialData.FABRIC_SAMPLE.equals(code));
        batch.confirmationRequired = batch.isAnchored() || (!sample && confirm);
        batch.registeredAt = batch.updatedAt = at;
        batch.status = "Registered";
        batch.head = batch.batchHash = hashes.batch(batch);
        CropBatch saved=batches.save(batch);
        ledger.enqueue(saved,null);
        return saved;
    }

    Trace audit(CropBatch batch) { return audit(batch,false); }

    private Trace audit(CropBatch batch, boolean full) {
        var history = events.findByBatchOrderByStepAsc(batch);
        var result=verifier.verify(batch,history);
        return new Trace(batch,history,result,ledger.check(batch,history,result.valid(),full));
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public Trace trace(String code) {
        var batch = batches.findById(normalize(code))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return audit(batch,true);
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public List<Trace> dashboard(Account actor) {
        var list = actor.isAdmin() ? batches.findAllByOrderByUpdatedAtDesc() : batches.forParticipant(actor);
        return list.stream().map(this::audit).toList();
    }
}
