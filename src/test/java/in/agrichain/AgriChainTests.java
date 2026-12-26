package in.agrichain;

import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={
        "spring.datasource.url=jdbc:h2:mem:test;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop", "agrichain.samples=true",
        "agrichain.base-url=https://demo.example.org", "agrichain.admin.email=", "agrichain.admin.password="})
@AutoConfigureMockMvc
class AgriChainTests {
    @Autowired Accounts accounts;
    @Autowired AccountService people;
    @Autowired BatchService batches;
    @Autowired EventService updates;
    @Autowired QrService qr;
    @Autowired Clock clock;
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate sql;
    @Autowired PasswordEncoder passwords;
    Account farmer, distributor, retailer;
    CropBatch crop;

    private Account person(Role role) {
        return accounts.save(new Account(UUID.randomUUID() + "@example.org", "Demo "+role,
                "Private address", "9999999999", "unused", role, true));
    }

    @BeforeEach
    void setup() {
        farmer = person(Role.FARMER);
        distributor = person(Role.DISTRIBUTOR);
        retailer = person(Role.RETAILER);
        crop = batches.register(farmer, new Forms.Batch("Sugarcane", new BigDecimal("4200.50"),
                LocalDate.now(clock), "बारामती, पुणे"));
    }

    private Forms.Update transport() {
        return new Forms.Update(EventType.TRANSPORT, "Pune", null, "Unloaded | sorted", crop.head);
    }

    private void transfer() {
        updates.add(crop.code, farmer, new Forms.Update(EventType.HANDOFF, "Pune",
                distributor.email, "Received", crop.head));
    }

    @Test void registerLoginAndPasswordStorage() throws Exception {
        String email = UUID.randomUUID() + "@example.org";
        String password = "ValidExample9";
        mvc.perform(post("/register").with(csrf()).param("email",email.toUpperCase(Locale.ROOT))
                .param("name","Fresh Produce").param("role","FARMER").param("password", password))
                .andExpect(redirectedUrl("/login?created"));
        var member = accounts.findByEmail(email).orElseThrow();
        assertThat(member.passwordHash).isNotEqualTo(password);
        assertThat(passwords.matches(password, member.passwordHash)).isTrue();
        mvc.perform(post("/login").param("email",email).param("password",password).with(csrf()))
                .andExpect(authenticated()).andExpect(redirectedUrl("/dashboard"));
    }

    @Test void unauthorizedWritesAndForgeryBlocked() throws Exception {
        mvc.perform(get("/dashboard")).andExpect(status().is3xxRedirection());
        mvc.perform(post("/batches").with(user(farmer.email).roles("FARMER"))).andExpect(status().isForbidden());
        mvc.perform(post("/batches").with(csrf()).with(user(retailer.email).roles("RETAILER")))
                .andExpect(status().isForbidden());
        assertThatThrownBy(() -> people.register(new Forms.Signup("Demo","fake@example.org",
                "", "", Role.ADMIN,"ExamplePass9"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> people.register(new Forms.Signup("Demo","fake@example.org",
                "", "", Role.FARMER,"short"))).isInstanceOf(ConstraintViolationException.class);
    }

    @Test void inputsValidated() {
        assertThatThrownBy(() -> batches.register(farmer, new Forms.Batch("Rice",
                new BigDecimal("-5"), LocalDate.now(clock),"Pune"))).isInstanceOf(ConstraintViolationException.class);
        assertThatThrownBy(() -> batches.register(farmer, new Forms.Batch("Rice",
                BigDecimal.ONE, LocalDate.now(clock).plusDays(1),"Pune"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> batches.register(distributor, new Forms.Batch("Rice",
                BigDecimal.ONE, LocalDate.now(clock),"Pune"))).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> updates.add(crop.code,farmer,new Forms.Update(
                EventType.HANDOFF,"Pune",farmer.email,"",crop.head))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void publicPagesAndPrivateContactDetails() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(content().string(containsString("AC-1001")));
        mvc.perform(get("/trace/AC-1001")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Hash chain verified")));
        mvc.perform(get("/trace/"+crop.code)).andExpect(status().isOk())
                .andExpect(content().string(containsString("बारामती")))
                .andExpect(content().string(not(containsString(farmer.email))))
                .andExpect(content().string(not(containsString(farmer.mobile))))
                .andExpect(content().string(not(containsString(farmer.address))));
        mvc.perform(get("/trace/AC-0000")).andExpect(status().isNotFound());
        mvc.perform(get("/trace").param("code"," ac-1001 ")).andExpect(redirectedUrl("/trace/AC-1001"));
    }

    @Test void completeJourneyAndCustody() {
        transfer();
        var after = batches.trace(crop.code);
        assertThat(after.events().get(0).previousHash).isEqualTo(crop.batchHash);
        assertThatThrownBy(() -> updates.add(crop.code,farmer,transport())).isInstanceOf(AccessDeniedException.class);
        updates.add(crop.code, distributor, new Forms.Update(EventType.TRANSPORT,"Wai",null,"",after.batch().head));
        updates.add(crop.code, distributor, new Forms.Update(EventType.HANDOFF,"Pune",retailer.email,"",
                batches.trace(crop.code).batch().head));
        updates.add(crop.code, retailer, new Forms.Update(EventType.DELIVERED,"Pune",null,"Sold",
                batches.trace(crop.code).batch().head));
        var end = batches.trace(crop.code);
        assertThat(end.check().valid()).isTrue();
        assertThat(end.events()).hasSize(4);
        assertThat(end.writableBy(retailer)).isFalse();
        assertThat(batches.dashboard(distributor)).hasSize(1);
        assertThatThrownBy(() -> updates.add(crop.code,retailer,new Forms.Update(
                EventType.TRANSPORT, "Pune",null,"",end.batch().head))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void competingSubmissionsHaveOneWinner() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        Callable<Boolean> task = () -> {
            start.await();
            try {
                updates.add(crop.code,farmer,transport());
                return true;
            } catch (IllegalArgumentException stale) {
                assertThat(stale).hasMessageContaining("newer event");
                return false;
            }
        };
        try {
            var a = pool.submit(task);
            var b = pool.submit(task);
            start.countDown();
            assertThat(List.of(a.get(10,TimeUnit.SECONDS),b.get(10,TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true,false);
            assertThat(batches.trace(crop.code).events()).hasSize(1);
            assertThat(batches.trace(crop.code).check().valid()).isTrue();
        } finally { pool.shutdownNow(); }
    }

    @Test void detectsChangedOriginal() {
        sql.update("update crop_batches set quantity = 12 where code=?", crop.code);
        assertThat(batches.trace(crop.code).check().valid()).isFalse();
        assertThatThrownBy(() -> updates.add(crop.code,farmer,transport()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("verification failed");
    }

    @Test void detectsAlteredEventAndWarnsConsumer() throws Exception {
        updates.add(crop.code,farmer,transport());
        sql.update("update supply_events set location='Changed' where batch_code=?", crop.code);
        assertThat(batches.trace(crop.code).check().valid()).isFalse();
        mvc.perform(get("/trace/"+crop.code)).andExpect(content().string(containsString("Integrity warning")));
    }

    @Test void detectsLinkChange() {
        transfer();
        sql.update("update supply_events set previous_hash=? where batch_code=?","0".repeat(64),crop.code);
        assertThat(batches.trace(crop.code).check().valid()).isFalse();
    }

    @Test void detectsDeletedTail() {
        transfer();
        sql.update("delete from supply_events where batch_code=?", crop.code);
        assertThat(batches.trace(crop.code).check().valid()).isFalse();
    }

    @Test void detectsSummaryDrift() {
        transfer();
        sql.update("update crop_batches set status='Delivered' where code=?",crop.code);
        assertThat(batches.trace(crop.code).check().valid()).isFalse();
    }

    @Test void qrRoundTrip() throws Exception {
        byte[] image = mvc.perform(get("/trace/"+crop.code+"/qr.png"))
                .andExpect(status().isOk()).andExpect(content().contentType("image/png"))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(qr.url(crop.code)).isEqualTo("https://demo.example.org/trace/"+crop.code);
        var file = new MockMultipartFile("photo","label.png","image/png",image);
        mvc.perform(multipart("/scan").file(file).with(csrf()))
                .andExpect(redirectedUrl("/trace/"+crop.code));
        assertThatThrownBy(() -> qr.extract("https://example.org/unrelated"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test void auditorSeesAllAndConsumerCannotWrite() throws Exception {
        Account admin = person(Role.ADMIN);
        Account consumer = person(Role.CONSUMER);
        mvc.perform(get("/dashboard").with(user(admin.email).roles("ADMIN")))
                .andExpect(content().string(containsString("Network audit")))
                .andExpect(content().string(containsString(crop.code)));
        mvc.perform(post("/batches/"+crop.code+"/events").with(csrf())
                .with(user(consumer.email).roles("CONSUMER"))).andExpect(status().isForbidden());
        assertThat(batches.dashboard(consumer)).isEmpty();
    }

    @Test void confirmedHandoffRequiresNamedRecipientAndFreezesHolder() {
        sql.update("update crop_batches set confirmation_required=true where code=?",crop.code);
        transfer();
        var open=batches.trace(crop.code);
        assertThat(open.waitingFor(distributor)).isTrue();
        assertThat(open.writableBy(farmer)).isFalse();
        assertThat(open.waitingFor(retailer)).isFalse();
        var accept=new Forms.Update(EventType.ACCEPT,"Pune",null,"",open.batch().head);
        assertThatThrownBy(()->updates.add(crop.code,retailer,accept)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(()->updates.add(crop.code,farmer,transport())).isInstanceOf(IllegalArgumentException.class);
        updates.add(crop.code,distributor,accept);
        assertThat(batches.trace(crop.code).writableBy(distributor)).isTrue();
        assertThatThrownBy(()->updates.add(crop.code,distributor,accept)).isInstanceOf(AccessDeniedException.class);
    }

    @Test void rejectionKeepsCustodyAndPendingTamperIsDetected() {
        sql.update("update crop_batches set confirmation_required=true where code=?",crop.code);
        transfer();
        String head=batches.trace(crop.code).batch().head;
        updates.add(crop.code,distributor,new Forms.Update(EventType.REJECT,"Pune",null,"",head));
        assertThat(batches.trace(crop.code).writableBy(farmer)).isTrue();
        sql.update("update crop_batches set pending_id=? where code=?",retailer.id,crop.code);
        assertThat(batches.trace(crop.code).check().valid()).isFalse();
    }

    @Test void fabricPayloadOmitsPrivateDataAndBindsReceipts() {
        var registration=LedgerRecord.from(crop,null);
        assertThat(registration.payload).doesNotContain(farmer.email,farmer.name,farmer.mobile,farmer.address);
        assertThat(registration.signer()).isEqualTo(Role.FARMER);
        var receipt=registration.payload+"|"+"f".repeat(64)+"|FARMER:"+farmer.id+"|-|false";
        assertThat(registration.validateReceipt(receipt)).isEqualTo("f".repeat(64));
        assertThatThrownBy(()->registration.validateReceipt(receipt.replace(crop.code,"AC-0000000000")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(org.hyperledger.fabric.protos.msp.SerializedIdentity.getDefaultInstance()).isNotNull();
    }
}
