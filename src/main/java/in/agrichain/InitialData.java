package in.agrichain;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.*;
import java.util.UUID;

@Component
class InitialData implements ApplicationRunner {
    static final String FABRIC_SAMPLE = "AC-FAB0000001";
    final LedgerService ledger;
    final Accounts accounts;
    final Batches batches;
    final BatchService crops;
    final EventService events;
    final PasswordEncoder encoder;
    final Clock clock;

    @Value("${agrichain.samples:true}") boolean samples;
    @Value("${agrichain.admin.email:}") String adminEmail;
    @Value("${agrichain.admin.password:}") String adminPassword;

    InitialData(Accounts accounts, Batches batches, BatchService crops, EventService events,
                PasswordEncoder encoder, Clock clock, LedgerService ledger) {
        this.ledger = ledger;
        this.accounts = accounts;
        this.batches = batches;
        this.crops = crops;
        this.events = events;
        this.encoder = encoder;
        this.clock = clock;
    }

    Account example(String name, Role role) {
        return accounts.save(new Account(UUID.randomUUID()+"@example.invalid", name, null, null,
                "disabled", role, false));
    }

    // These fictional accounts are disabled. The outbox submits every step in order.
    // A pending sample is shown as pending until the network actually commits it.
    private void createLedgerExample() {
        var farm = example("Nira Valley Farm", Role.FARMER);
        var truck = example("Deccan Fresh Logistics", Role.DISTRIBUTOR);
        var shop = example("Pune Cane Market", Role.RETAILER);
        LocalDate day = LocalDate.now(clock).minusDays(2);
        var cane = crops.create(FABRIC_SAMPLE, farm, new Forms.Batch("Sugarcane",
                new BigDecimal("1750.50"), day, "Baramati, Maharashtra"), day.atTime(6,30), true);
        events.append(cane, EventType.REQUEST, truck, "Baramati", "Pickup requested.", day.atTime(7,0));
        events.append(cane, EventType.REJECT, truck, "Baramati", "Truck unavailable until 9 am.", day.atTime(7,15));
        events.append(cane, EventType.REQUEST, truck, "Baramati", "Pickup rescheduled.", day.atTime(8,50));
        events.append(cane, EventType.ACCEPT, truck, "Baramati", "Load received and weighed.", day.atTime(9,0));
        events.append(cane, EventType.TRANSPORT, null, "Daund", "Truck en route to Pune.", day.atTime(10,0));
        events.append(cane, EventType.REQUEST, shop, "Market Yard, Pune", "Ready to unload.", day.atTime(12,0));
        events.append(cane, EventType.ACCEPT, shop, "Market Yard, Pune", "Weight confirmed.", day.atTime(12,15));
        events.append(cane, EventType.DELIVERED, null, "Market Yard, Pune", "Stock received.", day.atTime(12,30));
    }

    @Override @Transactional
    public void run(ApplicationArguments args) {
        if (!adminEmail.isBlank() || !adminPassword.isBlank()) {
            if (!adminEmail.contains("@") || adminPassword.length()<12
                    || adminPassword.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)
                throw new IllegalArgumentException("Provide an admin email and a 12–72 byte password.");
            var email = AccountService.normalize(adminEmail);
            var existing = accounts.findByEmail(email);
            if (existing.isEmpty()) accounts.save(new Account(email, "Network auditor", null, null,
                    encoder.encode(adminPassword), Role.ADMIN, true));
            else if (!existing.get().isAdmin())
                throw new IllegalStateException("Admin email belongs to a member. Choose another.");
        }
        if (!samples) return;
        if (ledger.enabled() && !batches.existsById(FABRIC_SAMPLE)) createLedgerExample();
        if (batches.existsById("AC-1001")) return;
        var farm = example("Sahyadri Farms", Role.FARMER);
        var carrier = example("Deccan Fresh Logistics", Role.DISTRIBUTOR);
        var shop = example("Green Basket Market", Role.RETAILER);
        LocalDate day = LocalDate.now(clock).minusDays(4);
        var tomatoes = crops.create("AC-1001", farm, new Forms.Batch("Tomatoes", new BigDecimal("450"),
                day, "Nashik, Maharashtra"), day.atTime(7,30), true);
        events.append(tomatoes, EventType.HANDOFF, carrier, "Nashik packing centre",
                "30 crates collected for the Pune route.", day.atTime(9,15));
        events.append(tomatoes, EventType.TRANSPORT, null, "Sangamner, Maharashtra",
                "Truck departed the sorting hub.", day.atTime(12,30));
        events.append(tomatoes, EventType.HANDOFF, shop, "Market Yard, Pune",
                "All 30 crates received.", day.atTime(17,45));
        events.append(tomatoes, EventType.DELIVERED, null, "Kothrud, Pune",
                "Produce stocked for sale.", day.plusDays(1).atTime(8,10));
        var grapes = crops.create("AC-1002", example("Krishna Valley Vineyard", Role.FARMER),
                new Forms.Batch("Black grapes", new BigDecimal("280"), day.plusDays(2),
                        "Sangli, Maharashtra"), day.plusDays(2).atTime(7,10), true);
        events.append(grapes, EventType.HANDOFF, carrier, "Sangli collection point",
                "Pre-cooled and packed.", day.plusDays(2).atTime(9,5));
        events.append(grapes, EventType.TRANSPORT, null, "Karad, Maharashtra",
                "Refrigerated truck on the way to Satara.", day.plusDays(2).atTime(11,20));
        crops.create("AC-1003", example("Bhima Valley Growers", Role.FARMER),
                new Forms.Batch("Red onions", new BigDecimal("800"), day.plusDays(3),
                        "Pune, Maharashtra"), day.plusDays(3).atTime(8,50), true);
    }
}
