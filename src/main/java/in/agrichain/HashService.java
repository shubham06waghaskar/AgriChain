package in.agrichain;

import org.springframework.stereotype.Service;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.HexFormat;

@Service
public class HashService {
    private static final String ROOT = "0".repeat(64);

    // UTF-8 byte lengths make field boundaries unambiguous, including in multilingual text.
    private String digest(Object... fields) {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            for (Object field : fields) {
                byte[] data = field.toString().getBytes(StandardCharsets.UTF_8);
                hash.update(ByteBuffer.allocate(4).putInt(data.length).array());
                hash.update(data);
            }
            return HexFormat.of().formatHex(hash.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    String batch(CropBatch b) {
        return digest("agrichain/batch/v1", b.code, b.crop, b.quantity.toPlainString(),
                b.harvest, b.origin, b.farmer.id, b.farmer.name, b.farmer.role,
                b.registeredAt, b.sample, ROOT);
    }

    String event(String code, SupplyEvent e) {
        Account r = e.recipient;
        return digest("agrichain/event/v1", code, e.step, e.handler.id, e.handler.name,
                e.handler.role, e.type, e.location, e.occurredAt, e.note,
                r == null ? "" : r.id, r == null ? "" : r.name,
                r == null ? "" : r.role, e.previousHash);
    }
}
