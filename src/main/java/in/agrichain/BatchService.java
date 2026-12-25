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
    private final HashService hashes;
    private final VerificationService verifier;
    private final SecureRandom random = new SecureRandom();

    BatchService(Clock clock, Batches batches, Events events, HashService hashes, VerificationService verifier) {
        this.clock = clock;
        this.batches = batches;
        this.events = events;
        this.hashes = hashes;
        this.verifier = verifier;
    }

    public record Trace(CropBatch batch, List<SupplyEvent> events, VerificationService.Result check) {
        public boolean writableBy(Account a) {
            return a != null && !batch.sample && check.valid() && batch.holder.id.equals(a.id)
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
        batch.registeredAt = batch.updatedAt = at;
        batch.status = "Registered";
        batch.head = batch.batchHash = hashes.batch(batch);
        return batches.save(batch);
    }

    Trace audit(CropBatch batch) {
        var history = events.findByBatchOrderByStepAsc(batch);
        return new Trace(batch, history, verifier.verify(batch, history));
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public Trace trace(String code) {
        var batch = batches.findById(normalize(code))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return audit(batch);
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public List<Trace> dashboard(Account actor) {
        var list = actor.isAdmin() ? batches.findAllByOrderByUpdatedAtDesc() : batches.forParticipant(actor);
        return list.stream().map(this::audit).toList();
    }
}
